package com.focus.app.core

import android.content.Context
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.io.FileOutputStream

/**
 * 持久化抽象：生产走文件原子写（[FileStore]），测试走内存实现（[MemoryStore]）。
 * 这样 core 状态机可以在纯 JVM 单测里冷启动重建，不依赖 Android Context。
 *
 * 线程约束：生产 [FileStore] 每个读写方法都标 `@Synchronized`，同一实例上的 get/put
 * 经对象锁互斥，避免并发写半截 JSON；[MemoryStore] 仅供单测 / fixtures，不承诺线程安全。
 * 主线程文件 IO 的下沉属于高风险 durability 改造，本轮保持现状（见 R23-P2 回报）。
 */
interface Store {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun getInt(key: String, def: Int): Int
    fun putInt(key: String, value: Int)
    fun getBoolean(key: String, def: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)
}

/** 内存实现：单测 / fixtures 注入用。 */
class MemoryStore : Store {
    private val map = mutableMapOf<String, Any?>()
    override fun getString(key: String): String? = map[key] as? String
    override fun putString(key: String, value: String) { map[key] = value }
    override fun getInt(key: String, def: Int): Int = (map[key] as? Int) ?: def
    override fun putInt(key: String, value: Int) { map[key] = value }
    override fun getBoolean(key: String, def: Boolean): Boolean = (map[key] as? Boolean) ?: def
    override fun putBoolean(key: String, value: Boolean) { map[key] = value }
}

/**
 * 文件实现：每个键落在 `filesDir/focus/<key>` 一个文件。
 *
 * 写入（C2 原子写）：先写 `<key>.tmp`，刷盘后 rename 覆盖目标；
 * POSIX 下 rename 覆盖已存在目标是原子的，避免中途被杀导致文件截断。
 * 写入前把上一份完好副本备份到 `<key>.bak`；主文件损坏 / 截断时回退备份，避免半截 JSON 丢整包。
 *
 * 旧版数据在 SharedPreferences（`focus`）里；文件缺失时回退读一次旧 prefs，
 * 作为 v1/v2 迁移来源，读到后随新格式落盘，之后不再读 prefs。
 */
class FileStore(context: Context) : Store {
    private val dir = File(context.filesDir, "focus").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("focus", Context.MODE_PRIVATE)

    private fun fileOf(key: String): File = File(dir, key)
    private fun backupOf(key: String): File = File(dir, "$key.bak")

    @Synchronized
    override fun getString(key: String): String? {
        val f = fileOf(key)
        if (f.exists()) {
            runCatching { f.readText() }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return it }
            // 主文件损坏 / 截断：回退上一份备份，避免半截 JSON 导致整包丢失。
            val bak = backupOf(key)
            if (bak.exists()) return runCatching { bak.readText() }.getOrNull()
            return null
        }
        // 旧 prefs 一次性迁移来源。
        return prefs.getString(key, null)
    }

    @Synchronized
    override fun putString(key: String, value: String) {
        val target = fileOf(key)
        val tmp = File(dir, "$key.tmp")
        val bak = backupOf(key)
        runCatching {
            // 写入前保留上一份完好副本，供主文件损坏时兜底。
            if (target.exists() && target.length() > 0L) {
                runCatching { target.copyTo(bak, overwrite = true) }
            }
            FileOutputStream(tmp).use { os ->
                os.write(value.toByteArray())
                os.fd.sync()
            }
            if (tmp.renameTo(target)) {
                fsyncDir()
            } else {
                runCatching { tmp.delete() }
            }
        }.onFailure { e ->
            // R19-P1：写盘失败不再静默吞掉；落 warning 日志并清理残留 tmp，供排查。
            WarnLog.w(TAG, "写盘失败 key=$key: ${e.message}")
            runCatching { tmp.delete() }
        }
    }

    /** rename 后对父目录做一次 fsync，降低异常掉电时目录项未落盘的 durability 缺口（失败忽略）。 */
    private fun fsyncDir() {
        runCatching {
            val fd = Os.open(dir.absolutePath, OsConstants.O_RDONLY, 0)
            try {
                Os.fsync(fd)
            } finally {
                Os.close(fd)
            }
        }
    }

    override fun getInt(key: String, def: Int): Int =
        getString(key)?.toIntOrNull() ?: def

    override fun putInt(key: String, value: Int) = putString(key, value.toString())

    override fun getBoolean(key: String, def: Boolean): Boolean =
        getString(key)?.toBooleanStrictOrNull() ?: def

    override fun putBoolean(key: String, value: Boolean) = putString(key, value.toString())

    companion object {
        private const val TAG = "FocusApp.FileStore"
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
