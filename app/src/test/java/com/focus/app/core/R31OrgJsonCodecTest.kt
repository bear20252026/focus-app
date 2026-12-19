package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R31 #5：[OrgJsonCodec] 真实 org.json 路径 JVM 回归。
 *
 * 纯 JVM classpath 经 testImplementation 引入 org.json:json，使生产实现 OrgJsonCodec
 * （而非 KotlinJsonCodec 兜底）真跑：roundtrip / null / 嵌套对象 / 字符串列表 / 非法 JSON。
 */
class R31OrgJsonCodecTest {

    private val codec = OrgJsonCodec()

    @Test
    fun objectRoundTrip_preservesTypes() {
        val obj = mapOf(
            "id" to "t1",
            "note" to null,
            "done" to false,
            "sec" to 60,
            "ratio" to 0.5,
        )
        val back = codec.decodeObject(codec.encodeObject(obj))
        assertEquals("t1", back["id"])
        assertNull(back["note"])
        assertEquals(false, back["done"])
        assertEquals(60, (back["sec"] as Number).toInt())
        assertEquals(0.5, (back["ratio"] as Number).toDouble(), 1e-9)
    }

    @Test
    fun arrayRoundTrip_preservesObjects() {
        val list = listOf(
            mapOf("id" to "a", "minutes" to 25),
            mapOf("id" to "b", "minutes" to 30, "label" to "读书"),
        )
        val back = codec.decodeArray(codec.encodeArray(list))
        assertEquals(2, back.size)
        assertEquals("a", back[0]["id"])
        assertEquals(25, (back[0]["minutes"] as Number).toInt())
        assertEquals("b", back[1]["id"])
        assertEquals("读书", back[1]["label"])
    }

    @Test
    fun nestedObjectRoundTrip() {
        val obj = mapOf("snapshot" to mapOf("title" to "x", "plannedMinutes" to 90))
        val back = codec.decodeObject(codec.encodeObject(obj))
        @Suppress("UNCHECKED_CAST")
        val snapshot = back["snapshot"] as Map<String, Any?>
        assertEquals("x", snapshot["title"])
        assertEquals(90, (snapshot["plannedMinutes"] as Number).toInt())
    }

    @Test
    fun stringsRoundTrip() {
        val list = listOf("a|b", "中文，逗号", "quote \"q\"")
        assertEquals(list, codec.decodeStrings(codec.encodeStrings(list)))
    }

    @Test
    fun emptyArray_decodesEmpty() {
        assertEquals(0, codec.decodeArray("[]").size)
        assertEquals(emptyList<String>(), codec.decodeStrings("[]"))
    }

    @Test
    fun illegalJson_throws() {
        // 跨类型载荷：数组入口收到对象 / 对象入口收到数组，org.json 严格解析应抛 JSONException。
        assertTrue(runCatching { codec.decodeArray("{\"a\":1}") }.isFailure)
        assertTrue(runCatching { codec.decodeObject("[1,2]") }.isFailure)
        // 非 JSON 文本（既非 `[` 也非 `{` 起始）。
        assertTrue(runCatching { codec.decodeStrings("not a json array") }.isFailure)
    }

    @Test
    fun nullFieldSurvivesRoundTrip() {
        val back = codec.decodeObject(codec.encodeObject(mapOf("color" to null)))
        assertNull(back["color"])
    }
}
