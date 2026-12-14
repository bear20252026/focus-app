package com.focus.app.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * 生产 JSON 编解码：走 Android 内置 org.json（[JSONObject] / [JSONArray]，零新增依赖）。
 * 仅在设备 / 模拟器运行时使用；本地纯 JVM 单测用 [KotlinJsonCodec]。
 */
class OrgJsonCodec : JsonCodec {

    private fun Any?.toNative(): Any? = when (this) {
        null -> null
        is Map<*, *> -> JSONObject(this.mapValues { it.value.toNative() })
        is List<*> -> JSONArray(this.map { it.toNative() })
        is Number, is Boolean, is String -> this
        else -> this.toString()
    }

    private fun Any?.fromNative(): Any? = when (this) {
        null -> null
        is JSONObject -> this.toMap().mapValues { it.value.fromNative() }
        is JSONArray -> this.toList().map { it.fromNative() }
        else -> this
    }

    private fun JSONObject.toMap(): Map<String, Any?> =
        keys().asSequence().associateWith { this@toMap.opt(it) }

    private fun JSONArray.toList(): List<Any?> =
        (0 until length()).map { opt(it) }

    override fun encodeArray(list: List<JsonObj>): String =
        JSONArray(list.map { it.toNative() }).toString()

    override fun encodeObject(obj: JsonObj): String =
        JSONObject(obj.mapValues { it.value.toNative() }).toString()

    override fun decodeArray(text: String): List<JsonObj> {
        val arr = JSONArray(text)
        return arr.toList().map { it.fromNative() as JsonObj }
    }

    override fun decodeObject(text: String): JsonObj {
        val obj = JSONObject(text)
        return obj.fromNative() as JsonObj
    }

    override fun encodeStrings(list: List<String>): String =
        JSONArray(list).toString()

    override fun decodeStrings(text: String): List<String> =
        JSONArray(text).toList().map { it.toString() }
}
