package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P0 回归：[KotlinJsonCodec] 边界输入（截断 / 坏转义 / 尾垃圾 / NaN / Infinity）。
 *
 * 覆盖 issue #5 §5（Json.kt）：`\u` 长度与代理对校验、十六进制合法性、
 * 根值后尾部垃圾拒绝、NaN / Infinity 拒绝；合法 JSON 仍正常往返。
 */
class P0JsonCodecTest {

    private fun fails(block: () -> Unit): Boolean = runCatching(block).isFailure

    // ---------- 数组 ----------

    @Test
    fun truncatedArray_isRejected() {
        assertTrue(fails { KotlinJsonCodec.decodeArray("[{\"id\":\"x\",") })
    }

    @Test
    fun trailingGarbageAfterArray_isRejected() {
        assertTrue(fails { KotlinJsonCodec.decodeArray("[{\"id\":\"x\"}] xxx") })
        assertTrue(fails { KotlinJsonCodec.decodeStrings("[\"a\",]") })
    }

    @Test
    fun trailingGarbageAfterObject_isRejected() {
        assertTrue(fails { KotlinJsonCodec.decodeObject("{\"a\":1} noise") })
    }

    @Test
    fun nanAndInfinity_areRejected() {
        assertTrue(fails { KotlinJsonCodec.decodeArray("[NaN]") })
        assertTrue(fails { KotlinJsonCodec.decodeArray("[Infinity]") })
        assertTrue(fails { KotlinJsonCodec.decodeArray("[-Infinity]") })
        assertTrue(fails { KotlinJsonCodec.decodeArray("[+Infinity]") })
    }

    // ---------- \u 转义 ----------

    @Test
    fun unicodeEscapeTooShort_isRejected() {
        assertTrue(fails { KotlinJsonCodec.decodeStrings("[\"\\u12\"]") })
        assertTrue(fails { KotlinJsonCodec.decodeStrings("[\"\\uD83\"]") })
    }

    @Test
    fun unicodeEscapeNonHex_isRejected() {
        assertTrue(fails { KotlinJsonCodec.decodeStrings("[\"\\uGGGG\"]") })
        assertTrue(fails { KotlinJsonCodec.decodeStrings("[\"\\u123$\"]") })
    }

    @Test
    fun unicodeEscapeLeadingSign_isRejected() {
        assertTrue(fails { KotlinJsonCodec.decodeStrings("[\"\\u+123\"]") })
        assertTrue(fails { KotlinJsonCodec.decodeStrings("[\"\\u-001\"]") })
    }

    @Test
    fun validSurrogatePair_roundTrips() {
        val encoded = KotlinJsonCodec.encodeStrings(listOf("\uD83D\uDE00"))
        val decoded = KotlinJsonCodec.decodeStrings(encoded)
        assertEquals("\uD83D\uDE00", decoded.first())
    }

    // ---------- 合法路径 ----------

    @Test
    fun validObjectWithNull_roundTrips() {
        val obj = mapOf("id" to "t1", "note" to null, "done" to false, "sec" to 60)
        val text = KotlinJsonCodec.encodeObject(obj)
        val back = KotlinJsonCodec.decodeObject(text)
        assertEquals("t1", back["id"])
        assertNull(back["note"])
        assertEquals(false, back["done"])
        assertEquals(60, (back["sec"] as Number).toInt())
    }

    @Test
    fun emptyArray_decodesToEmptyList() {
        assertEquals(emptyList<String>(), KotlinJsonCodec.decodeStrings("[]"))
        assertEquals(0, KotlinJsonCodec.decodeArray("[]").size)
    }

    @Test
    fun stringsWithPipeAndEscapes_roundTrip() {
        val list = listOf("a|b\tc\"d\\e", "中文，逗号")
        val text = KotlinJsonCodec.encodeStrings(list)
        assertEquals(list, KotlinJsonCodec.decodeStrings(text))
    }
}
