package com.focus.app.core

import android.content.Context

/**
 * 持久化抽象：生产走 SharedPreferences，测试走内存实现。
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

/** SharedPreferences 实现；键前缀与旧版一致（`focus`）。 */
class PrefsStore(context: Context) : Store {
    private val prefs = context.getSharedPreferences("focus", Context.MODE_PRIVATE)
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putString(key: String, value: String) = prefs.edit().putString(key, value).apply()
    override fun getInt(key: String, def: Int): Int = prefs.getInt(key, def)
    override fun putInt(key: String, value: Int) = prefs.edit().putInt(key, value).apply()
    override fun getBoolean(key: String, def: Boolean): Boolean = prefs.getBoolean(key, def)
    override fun putBoolean(key: String, value: Boolean) = prefs.edit().putBoolean(key, value).apply()
}
