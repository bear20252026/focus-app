package com.focus.app.core

/**
 * 中立 JSON 模型：编解码只在 Kotlin 原始类型与嵌套 [Map] / [List] 之间转换，
 * 不直接触碰 Android 的 org.json 类，便于核心层在纯 JVM 单测里重建。
 */
typealias JsonObj = Map<String, Any?>

/**
 * JSON 编解码接口。
 * - 生产实现 [OrgJsonCodec] 走 Android 内置 org.json（零新增依赖）；
 * - 测试 / 兜底实现 [KotlinJsonCodec] 为纯 Kotlin 最小编解码。
 */
interface JsonCodec {
    fun encodeArray(list: List<JsonObj>): String
    fun encodeObject(obj: JsonObj): String
    fun decodeArray(text: String): List<JsonObj>
    fun decodeObject(text: String): JsonObj

    /** 字符串列表（如 Dashboard 顺序 / 显隐键）的独立编解码。 */
    fun encodeStrings(list: List<String>): String
    fun decodeStrings(text: String): List<String>
}

/** 纯 Kotlin 最小 JSON 编解码（仅覆盖本应用模型发出的类型：字符串 / 整数 / 长整型 / 布尔 / null / 对象 / 数组）。 */
object KotlinJsonCodec : JsonCodec {

    override fun encodeArray(list: List<JsonObj>): String =
        list.joinToString(prefix = "[", postfix = "]", separator = ",") { encodeObject(it) }

    override fun encodeObject(obj: JsonObj): String = buildString {
        append('{')
        var first = true
        for ((k, v) in obj) {
            if (!first) append(',')
            first = false
            append(encodeString(k))
            append(':')
            append(encodeValue(v))
        }
        append('}')
    }

    private fun encodeValue(v: Any?): String = when (v) {
        null -> "null"
        is Boolean -> if (v) "true" else "false"
        is Number -> v.toString()
        is String -> encodeString(v)
        is Map<*, *> -> encodeObject(v.entries.associate { (k, x) -> k.toString() to x })
        is List<*> -> v.joinToString(prefix = "[", postfix = "]", separator = ",") { encodeValue(it) }
        else -> encodeString(v.toString())
    }

    private fun encodeString(s: String): String = buildString {
        append('"')
        for (ch in s) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else -> if (ch.code < 0x20) append("\\u%04X".format(ch.code)) else append(ch)
            }
        }
        append('"')
    }

    override fun decodeArray(text: String): List<JsonObj> {
        val p = Parser(text)
        p.skipWs()
        p.expect('[')
        val out = mutableListOf<JsonObj>()
        p.skipWs()
        if (p.peek() == ']') { p.next(); p.expectEof(); return out }
        while (true) {
            p.skipWs()
            out.add(p.readObject())
            p.skipWs()
            when (p.next()) {
                ',' -> continue
                ']' -> { p.expectEof(); return out }
                else -> p.fail("期望 ',' 或 ']'")
            }
        }
    }

    override fun decodeObject(text: String): JsonObj {
        val p = Parser(text)
        p.skipWs()
        val obj = p.readObject()
        p.expectEof()
        return obj
    }

    override fun encodeStrings(list: List<String>): String =
        list.joinToString(prefix = "[", postfix = "]", separator = ",") { encodeString(it) }

    override fun decodeStrings(text: String): List<String> {
        val p = Parser(text)
        p.skipWs()
        p.expect('[')
        val out = mutableListOf<String>()
        p.skipWs()
        if (p.peek() == ']') { p.next(); p.expectEof(); return out }
        while (true) {
            p.skipWs()
            out.add(p.readString())
            p.skipWs()
            when (p.next()) {
                ',' -> continue
                ']' -> { p.expectEof(); return out }
                else -> p.fail("期望 ',' 或 ']'")
            }
        }
    }

    /** 递归下降解析器；仅服务 [KotlinJsonCodec]，语法按 RFC 7159 最小子集实现。 */
    private class Parser(private val text: String) {
        private var pos = 0

        fun peek(): Char = if (pos < text.length) text[pos] else '\u0000'
        fun next(): Char = if (pos < text.length) text[pos++] else '\u0000'

        fun skipWs() {
            while (pos < text.length && text[pos].isWhitespace()) pos++
        }

        fun expect(c: Char) {
            if (next() != c) fail("期望 '$c'")
        }

        /** 根值结束后必须到达 EOF；残留任何字符（含尾逗号 / 垃圾文本）都判损坏。 */
        fun expectEof() {
            skipWs()
            if (pos < text.length) fail("根值后存在尾部垃圾 @$pos")
        }

        fun fail(msg: String): Nothing = throw IllegalArgumentException("JSON 解析失败 @$pos: $msg")

        fun readObject(): JsonObj {
            val out = LinkedHashMap<String, Any?>()
            expect('{')
            skipWs()
            if (peek() == '}') { next(); return out }
            while (true) {
                skipWs()
                val key = readString()
                skipWs()
                expect(':')
                skipWs()
                out[key] = readValue()
                skipWs()
                when (next()) {
                    ',' -> continue
                    '}' -> return out
                    else -> fail("期望 ',' 或 '}'")
                }
            }
        }

        private fun readValue(): Any? {
            skipWs()
            return when (peek()) {
                '"' -> readString()
                '{' -> readObject()
                '[' -> {
                    next()
                    val list = mutableListOf<Any?>()
                    skipWs()
                    if (peek() == ']') { next(); return list }
                    while (true) {
                        list.add(readValue())
                        skipWs()
                        when (next()) {
                            ',' -> continue
                            ']' -> return list
                            else -> fail("期望 ',' 或 ']'")
                        }
                    }
                }
                't' -> { next(); expectLiteral("rue"); true }
                'f' -> { next(); expectLiteral("alse"); false }
                'n' -> { next(); expectLiteral("ull"); null }
                else -> readNumber()
            }
        }

        private fun expectLiteral(lit: String) {
            for (c in lit) if (next() != c) fail("字面量损坏")
        }

        private fun readNumber(): Any {
            val start = pos
            while (pos < text.length && (text[pos].isDigit() || text[pos] in "-+.eE")) pos++
            val raw = text.substring(start, pos)
            if (raw == "NaN" || raw == "Infinity" || raw == "-Infinity" || raw == "+Infinity") {
                fail("非法数字: $raw")
            }
            val asLong = raw.toLongOrNull()
            if (asLong != null) return asLong
            val d = raw.toDoubleOrNull() ?: fail("数字损坏: $raw")
            if (d.isNaN() || d.isInfinite()) fail("非法数字: $raw")
            return d
        }

        fun readString(): String {
            expect('"')
            val sb = StringBuilder()
            while (true) {
                val c = next()
                when {
                    c == '"' -> return sb.toString()
                    c == '\\' -> when (next()) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'n' -> sb.append('\n')
                        't' -> sb.append('\t')
                        'r' -> sb.append('\r')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'u' -> {
                            if (pos + 4 > text.length) fail("\\u 转义长度不足")
                            val hex = text.substring(pos, pos + 4)
                            val isHex = hex.all {
                                it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F'
                            }
                            if (!isHex) fail("非法 \\u 转义: $hex")
                            pos += 4
                            sb.append(hex.toInt(16).toChar())
                        }
                        else -> fail("非法转义")
                    }
                    c.code < 0x20 -> fail("字符串内非法控制字符")
                    else -> sb.append(c)
                }
            }
        }
    }
}
