package com.focus.app.core

import android.content.Context
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.Charset
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 持久化抽象：生产走文件原子写（[FileStore]），测试走内存实现（[MemoryStore]）。
 * 这样 core 状态机可以在纯 JVM 单测里冷启动重建，不依赖 Android Context。
 *
 * 线程约束：生产 [FileStore] 的读走进程级内存镜像（写穿缓存），写默认投递到**单线程 IO 队列**
 * 异步落盘。同一键的连续写入在队列里合并为最后一次（滑块拖拽不排队刷盘）。应用退后台（onStop）
 * 与 ViewModel 清理时调用 [flush] 同步排空队列。熔断标记等崩溃关键路径用 `asyncWrites = false`
 * 保持原同步语义。[MemoryStore] 仅供单测 / fixtures，不承诺线程安全。
 */
interface Store {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun getInt(key: String, def: Int): Int
    fun putInt(key: String, value: Int)
    fun getBoolean(key: String, def: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)

    /** 读取备份（`.bak`）；无备份 / 备份为空或损坏时返回 null。 */
    fun getBackupString(key: String): String? = null

    /** 主备都损坏时隔离主文件（`*.corrupt.<ts>`）；无可隔离文件返回 null。 */
    fun quarantine(key: String): File? = null
}

/** 内存实现：单测 / fixtures 注入用。 */
class MemoryStore : Store {
    private val map = mutableMapOf<String, Any?>()
    private val backups = mutableMapOf<String, String>()

    override fun getString(key: String): String? = map[key] as? String
    override fun putString(key: String, value: String) { map[key] = value }
    override fun getInt(key: String, def: Int): Int = (map[key] as? Int) ?: def
    override fun putInt(key: String, value: Int) { map[key] = value }
    override fun getBoolean(key: String, def: Boolean): Boolean = (map[key] as? Boolean) ?: def
    override fun putBoolean(key: String, value: Boolean) { map[key] = value }

    override fun getBackupString(key: String): String? = backups[key]
    override fun quarantine(key: String): File? {
        map.remove(key)
        return null
    }

    /** 测试种子：写入备份（`.bak` 等价物），供主文件损坏回退路径断言。 */
    fun putBackupString(key: String, value: String) { backups[key] = value }
}

/**
 * 文件实现：每个键落在 `filesDir/focus/<key>` 一个文件。
 *
 * 写入（C2 原子写）：先写 `<key>.tmp`，刷盘后 rename 覆盖目标；
 * POSIX 下 rename 覆盖已存在目标是原子的，避免中途被杀导致文件截断。
 * 写入前把上一份**完好且非空**副本备份到 `<key>.bak`；主文件损坏 / 截断时回退备份，
 * 避免半截 JSON 丢整包；备份本身走 `bak.tmp` → fsync → rename 原子替换。
 *
 * 旧版数据在 SharedPreferences（`focus`）里；文件缺失时回退读一次旧 prefs，
 * 作为 v1/v2 迁移来源，读到后随新格式落盘，之后不再读 prefs。
 */
class FileStore internal constructor(
    private val dir: File,
    private val legacy: Store?,
    private val asyncWrites: Boolean = true,
) : Store {

    /** Android 生产入口：filesDir/focus 目录 + 旧 prefs 迁移来源。 */
    constructor(context: Context, asyncWrites: Boolean = true) :
        this(File(context.filesDir, "focus").apply { mkdirs() }, PrefsStore(context), asyncWrites)

    private fun fileOf(key: String): File = File(dir, key)
    private fun backupOf(key: String): File = File(dir, "$key.bak")

    override fun getString(key: String): String? {
        val target = fileOf(key)
        synchronized(memLock) {
            // 写穿缓存：本进程写过的值直接命中（异步落盘尚未完成时也不会读到旧盘面）。
            mem[target.absolutePath]?.let { return it }
            val disk = runCatching { if (target.exists()) target.readText() else null }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
            if (disk != null) {
                mem[target.absolutePath] = disk
                return disk
            }
            // 主文件损坏 / 截断：回退上一份非空备份，避免半截 JSON 导致整包丢失。
            getBackupString(key)?.let { return it }
            return legacy?.getString(key)
        }
    }

    override fun putString(key: String, value: String) {
        val target = fileOf(key)
        synchronized(memLock) { mem[target.absolutePath] = value }
        if (!asyncWrites) {
            // 崩溃关键路径（熔断标记）：保持同步落盘语义。先摘掉同键未排空的旧待写值，
            // 防止 IO 线程稍后把更旧的排队值覆写本次同步新值。
            synchronized(ioLock) {
                pending.remove(target.absolutePath)
                writeTo(target, value)
            }
            return
        }
        synchronized(ioLock) { pending[target.absolutePath] = value }
        scheduleDrain()
    }

    override fun getInt(key: String, def: Int): Int =
        getString(key)?.toIntOrNull() ?: def

    override fun putInt(key: String, value: Int) = putString(key, value.toString())

    override fun getBoolean(key: String, def: Boolean): Boolean =
        getString(key)?.toBooleanStrictOrNull() ?: def

    override fun putBoolean(key: String, value: Boolean) = putString(key, value.toString())

    override fun getBackupString(key: String): String? {
        val bak = backupOf(key)
        if (!bak.exists()) return null
        return runCatching { bak.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    override fun quarantine(key: String): File? {
        val target = fileOf(key)
        if (!target.exists()) return null
        val quarantined = File(dir, "$key.corrupt.${System.currentTimeMillis()}")
        val moved = runCatching { target.renameTo(quarantined) }.getOrDefault(false)
        if (!moved) {
            WarnLog.w(TAG, "隔离损坏文件失败 key=$key")
            return null
        }
        synchronized(memLock) { mem.remove(target.absolutePath) }
        return quarantined
    }

    companion object {
        private const val TAG = "FocusApp.FileStore"
        private val UTF8: Charset = Charsets.UTF_8

        /** 进程级写穿缓存（绝对路径 → 值）；多个 FileStore 实例（如 PanicFlags）共享同一份。 */
        private val mem = ConcurrentHashMap<String, String>()

        /** 待落盘队列（绝对路径 → 最新值）：同键连续写只保留最后一次。 */
        private val pending = ConcurrentHashMap<String, String>()
        private val draining = AtomicBoolean(false)

        /** 内存镜像读写锁：防止缺缓存的旧盘面读回覆盖更新后的 putString 值。 */
        private val memLock = Any()

        /** 同步写与 IO 队列共用锁：保证同步新值不被排队旧值覆写。 */
        private val ioLock = Any()

        /** 单线程 IO 队列：所有异步落盘串行执行，保序、无并发写半截 JSON。 */
        private val io = Executors.newSingleThreadExecutor { r ->
            Thread(r, "focus-store-io").apply { isDaemon = true }
        }

        /** 仅 IO 队列线程 / 同步模式调用：原子写 tmp → fsync → rename → 目录 fsync，并备份旧文件。 */
        private fun writeTo(target: File, value: String) {
            val root = target.parentFile ?: return
            runCatching {
                backupGoodCopy(target, File(root, "${target.name}.bak"))
                val tmp = File(root, "${target.name}.tmp")
                FileOutputStream(tmp).use { os ->
                    os.write(value.toByteArray(UTF8))
                    os.fd.sync()
                }
                if (tmp.renameTo(target)) {
                    runCatching { dirFsync(root) }
                } else {
                    // rename 失败不静默：回退直接写目标（尽力而为），并清理残留 tmp。
                    WarnLog.w(TAG, "rename 失败，回退直写 target=${target.name}")
                    runCatching {
                        FileOutputStream(target).use { it.write(value.toByteArray(UTF8)) }
                    }
                    runCatching { tmp.delete() }
                }
            }.onFailure { e ->
                // R19-P1：写盘失败不再静默吞掉；落 warning 日志并清理残留 tmp，供排查。
                WarnLog.w(TAG, "写盘失败 key=${target.name}: ${e.message}")
                runCatching { File(root, "${target.name}.tmp").delete() }
            }
        }

        /** 备份上一份完好非空副本；bak 自身走 bak.tmp → fsync → rename 原子替换。 */
        private fun backupGoodCopy(target: File, bak: File) {
            if (!target.exists() || target.length() == 0L) return
            val current = runCatching { target.readText() }.getOrNull() ?: return
            if (current.isBlank()) return
            val bakTmp = File(bak.parentFile, "${bak.name}.tmp")
            runCatching {
                FileOutputStream(bakTmp).use { os ->
                    os.write(current.toByteArray(UTF8))
                    os.fd.sync()
                }
                if (!bakTmp.renameTo(bak)) runCatching { bakTmp.delete() }
            }.onFailure { runCatching { bakTmp.delete() } }
        }

        private fun dirFsync(root: File) {
            val fd = Os.open(root.absolutePath, OsConstants.O_RDONLY, 0)
            try {
                Os.fsync(fd)
            } finally {
                Os.close(fd)
            }
        }

        private fun drainOnceLocked() {
            for (path in pending.keys.toList()) {
                val value = pending.remove(path) ?: continue
                writeTo(File(path), value)
            }
        }

        private fun scheduleDrain() {
            if (!draining.compareAndSet(false, true)) return
            io.execute {
                while (true) {
                    synchronized(ioLock) { drainOnceLocked() }
                    draining.set(false)
                    if (pending.isEmpty() || !draining.compareAndSet(false, true)) break
                }
            }
        }

        /**
         * 同步排空待落盘队列（应用退后台 / ViewModel 清理时调用，最多等 [timeoutMs] 毫秒）。
         * 普通代码路径无需调用：写入本身已入队，进程存活期内保证落盘。
         * 超时不再静默忽略：落 warning 日志记录队列未排空风险。
         */
        fun flush(timeoutMs: Long = 3000L) {
            val latch = CountDownLatch(1)
            io.execute {
                try {
                    synchronized(ioLock) { drainOnceLocked() }
                } finally {
                    latch.countDown()
                }
            }
            val finished = runCatching { latch.await(timeoutMs, TimeUnit.MILLISECONDS) }
                .getOrDefault(false)
            if (!finished) {
                WarnLog.w(TAG, "flush 等待超时 ${timeoutMs}ms，IO 队列可能未排空")
            }
        }

        /**
         * 异步排空待落盘队列：把排空任务投递到单线程 IO 队列后立即返回，**不在主线程阻塞等待**。
         * 供 `onStop` 这类退后台路径调用；待写值已在写穿缓存 / 待写队列中，IO 线程串行落盘。
         * 注意：不等待意味着进程在 IO 排空前被强杀时，最后一批排队写盘仍可能丢失；
         * 崩溃关键路径（熔断标记等）应继续走同步写（`asyncWrites = false`）或 [flush]。
         */
        fun flushAsync() {
            io.execute {
                runCatching { synchronized(ioLock) { drainOnceLocked() } }
                    .onFailure { WarnLog.w(TAG, "flushAsync 排空失败: ${it.message}") }
            }
        }
    }
}

/** SharedPreferences 兼容实现；键前缀与旧版一致（`focus`）。保留供旧路径与对照使用。 */
class PrefsStore(context: Context) : Store {
    private val prefs = context.getSharedPreferences("focus", Context.MODE_PRIVATE)
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putString(key: String, value: String) = prefs.edit().putString(key, value).apply()
    override fun getInt(key: String, def: Int): Int = prefs.getInt(key, def)
    override fun putInt(key: String, value: Int) = prefs.edit().putInt(key, value).apply()
    override fun getBoolean(key: String, def: Boolean): Boolean = prefs.getBoolean(key, def)
    override fun putBoolean(key: String, value: Boolean) = prefs.edit().putBoolean(key, value).apply()
}

/**
 * 逐行容错解析纯函数：按行切分，单行解码失败仅跳过该行并记日志，好行保留，
 * 整包不回退清空。[decode] 入参为（去空白后的行，行号）；返回 null 表示该行损坏。
 */
internal inline fun <T> decodeLinesLenient(
    raw: String,
    crossinline decode: (line: String, index: Int) -> T?,
): List<T> {
    val out = ArrayList<T>()
    raw.split("\n").forEachIndexed { i, line ->
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return@forEachIndexed
        val item = decode(trimmed, i)
        if (item != null) {
            out.add(item)
        } else {
            WarnLog.w("decodeLinesLenient", "跳过损坏行: $line")
        }
    }
    return out
}

/** 判断原始载荷是否为 JSON 文本（数组或对象）。仅用于区分 v3 JSON 与 v1/v2 `|` 文本。 */
internal fun looksLikeJson(raw: String): Boolean {
    val t = raw.trimStart()
    return t.startsWith("[") || t.startsWith("{")
}
