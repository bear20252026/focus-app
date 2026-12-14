package com.focus.app.core

import android.content.Context
import java.io.File
import java.io.FileOutputStream

/**
 * 持久化抽象：生产走文件原子写（[FileStore]），测试走内存实现（[MemoryStore]）。
 * 这样 core 状态机可以在纯 JVM 单测里冷启动重建，不依赖 Android Context。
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
 *
 * 旧版数据在 SharedPreferences（`focus`）里；文件缺失时回退读一次旧 prefs，
 * 作为 v1/v2 迁移来源，读到后随新格式落盘，之后不再读 prefs。
 */
class FileStore(context: Context) : Store {
    private val dir = File(context.filesDir, "focus").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("focus", Context.MODE_PRIVATE)

    private fun fileOf(key: String): File = File(dir, key)

    override fun getString(key: String): String? {
        val f = fileOf(key)
        if (f.exists()) return runCatching { f.readText() }.getOrNull()
        // 旧 prefs 一次性迁移来源。
        return prefs.getString(key, null)
    }

    override fun putString(key: String, value: String) {
        val target = fileOf(key)
        val tmp = File(dir, "$key.tmp")
        runCatching {
            FileOutputStream(tmp).use { os ->
                os.write(value.toByteArray())
                os.fd.sync()
            }
            // rename 直接覆盖目标；不再先删，避免删除→rename 之间出现空文件窗口。
            tmp.renameTo(target)
        }
    }

    override fun getInt(key: String, def: Int): Int =
        getString(key)?.toIntOrNull() ?: def

    override fun putInt(key: String, value: Int) = putString(key, value.toString())

    override fun getBoolean(key: String, def: Boolean): Boolean =
        getString(key)?.toBooleanStrictOrNull() ?: def

    override fun putBoolean(key: String, value: Boolean) = putString(key, value.toString())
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
