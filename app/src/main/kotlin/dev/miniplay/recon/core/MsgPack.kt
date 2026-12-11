package dev.miniplay.recon.core

import java.io.ByteArrayOutputStream

/**
 * 最小 MessagePack 编解码，覆盖 conn 帧用到的类型：
 * nil / bool / int / float64 / str / bin / array / map。
 *
 * 编码宽度与客户端一致（小整数用定长标签，字符串走 str8/str16 的分界），
 * 服务端按标准 MessagePack 解析，不会因为宽度选择而拒绝。
 */
object MsgPack {

    class DecodeError(message: String) : Exception(message)

    fun pack(value: Any?): ByteArray {
        val out = ByteArrayOutputStream()
        write(out, value)
        return out.toByteArray()
    }

    private fun write(out: ByteArrayOutputStream, value: Any?) {
        when (value) {
            null -> out.write(0xC0)
            is Boolean -> out.write(if (value) 0xC3 else 0xC2)
            is Byte, is Short, is Int, is Long -> writeInt(out, (value as Number).toLong())
            is Float, is Double -> {
                out.write(0xCB)
                val bits = java.lang.Double.doubleToLongBits((value as Number).toDouble())
                for (i in 7 downTo 0) out.write(((bits ushr (i * 8)) and 0xFF).toInt())
            }
            is String -> writeText(out, value)
            is ByteArray -> writeBin(out, value)
            is List<*> -> {
                writeArrayHeader(out, value.size)
                for (item in value) write(out, item)
            }
            is Map<*, *> -> {
                writeMapHeader(out, value.size)
                for ((k, v) in value) {
                    write(out, k)
                    write(out, v)
                }
            }
            else -> writeText(out, value.toString())
        }
    }

    private fun writeInt(out: ByteArrayOutputStream, v: Long) {
        when {
            v in 0..0x7F -> out.write(v.toInt())
            v in -32..-1 -> out.write((v and 0xFF).toInt())
            v in 0..0xFF -> { out.write(0xCC); out.write(v.toInt()) }
            v in 0..0xFFFF -> { out.write(0xCD); out.write((v ushr 8).toInt()); out.write((v and 0xFF).toInt()) }
            v in 0..0xFFFFFFFFL -> {
                out.write(0xCE)
                for (i in 3 downTo 0) out.write(((v ushr (i * 8)) and 0xFF).toInt())
            }
            v >= 0 -> {
                out.write(0xCF)
                for (i in 7 downTo 0) out.write(((v ushr (i * 8)) and 0xFF).toInt())
            }
            v >= -0x80 -> { out.write(0xD0); out.write((v and 0xFF).toInt()) }
            v >= -0x8000 -> {
                out.write(0xD1); out.write(((v ushr 8) and 0xFF).toInt()); out.write((v and 0xFF).toInt())
            }
            v >= -0x80000000L -> {
                out.write(0xD2)
                for (i in 3 downTo 0) out.write(((v ushr (i * 8)) and 0xFF).toInt())
            }
            else -> {
                out.write(0xD3)
                for (i in 7 downTo 0) out.write(((v ushr (i * 8)) and 0xFF).toInt())
            }
        }
    }

    private fun writeText(out: ByteArrayOutputStream, text: String) {
        val raw = text.toByteArray(Charsets.UTF_8)
        if (raw.size <= 0x1F) out.write(0xA0 or raw.size)
        else if (raw.size <= 0xFF) { out.write(0xD9); out.write(raw.size) }
        else if (raw.size <= 0xFFFF) {
            out.write(0xDA); out.write((raw.size ushr 8) and 0xFF); out.write(raw.size and 0xFF)
        } else {
            out.write(0xDB)
            for (i in 3 downTo 0) out.write((raw.size ushr (i * 8)) and 0xFF)
        }
        out.write(raw)
    }

    private fun writeBin(out: ByteArrayOutputStream, raw: ByteArray) {
        if (raw.size <= 0xFF) { out.write(0xC4); out.write(raw.size) }
        else if (raw.size <= 0xFFFF) {
            out.write(0xC5); out.write((raw.size ushr 8) and 0xFF); out.write(raw.size and 0xFF)
        } else {
            out.write(0xC6)
            for (i in 3 downTo 0) out.write((raw.size ushr (i * 8)) and 0xFF)
        }
        out.write(raw)
    }

    private fun writeArrayHeader(out: ByteArrayOutputStream, count: Int) {
        if (count <= 0x0F) out.write(0x90 or count)
        else if (count <= 0xFFFF) {
            out.write(0xDC); out.write((count ushr 8) and 0xFF); out.write(count and 0xFF)
        } else {
            out.write(0xDD)
            for (i in 3 downTo 0) out.write((count ushr (i * 8)) and 0xFF)
        }
    }

    private fun writeMapHeader(out: ByteArrayOutputStream, count: Int) {
        if (count <= 0x0F) out.write(0x80 or count)
        else if (count <= 0xFFFF) {
            out.write(0xDE); out.write((count ushr 8) and 0xFF); out.write(count and 0xFF)
        } else {
            out.write(0xDF)
            for (i in 3 downTo 0) out.write((count ushr (i * 8)) and 0xFF)
        }
    }

    // -------------------------------------------------------------- unpack

    fun unpack(data: ByteArray): Any? {
        val cursor = Cursor(data)
        return read(cursor)
    }

    private class Cursor(val data: ByteArray) {
        var pos = 0

        fun byte(): Int {
            if (pos >= data.size) throw DecodeError("数据提前结束")
            return data[pos++].toInt() and 0xFF
        }

        fun bytes(n: Int): ByteArray {
            if (n < 0 || pos + n > data.size) throw DecodeError("长度越界：$n")
            val out = data.copyOfRange(pos, pos + n)
            pos += n
            return out
        }

        fun u16(): Int = (byte() shl 8) or byte()
        fun u32(): Long = (byte().toLong() shl 24) or (byte().toLong() shl 16) or
            (byte().toLong() shl 8) or byte().toLong()
        fun i32(): Int = (byte() shl 24) or (byte() shl 16) or (byte() shl 8) or byte()
        fun i64(): Long {
            var v = 0L
            repeat(8) { v = (v shl 8) or byte().toLong() }
            return v
        }
    }

    private fun read(c: Cursor): Any? {
        val tag = c.byte()
        return when {
            tag <= 0x7F -> tag.toLong()
            tag >= 0xE0 -> (tag - 0x100).toLong()
            tag in 0x80..0x8F -> readMap(c, tag and 0x0F)
            tag in 0x90..0x9F -> readArray(c, tag and 0x0F)
            tag in 0xA0..0xBF -> String(c.bytes(tag and 0x1F), Charsets.UTF_8)
            tag == 0xC0 -> null
            tag == 0xC2 -> false
            tag == 0xC3 -> true
            tag == 0xC4 -> c.bytes(c.byte())
            tag == 0xC5 -> c.bytes(c.u16())
            tag == 0xC6 -> c.bytes(c.u32().toInt())
            tag == 0xCA -> {
                var bits = 0
                repeat(4) { bits = (bits shl 8) or c.byte() }
                java.lang.Float.intBitsToFloat(bits).toDouble()
            }
            tag == 0xCB -> java.lang.Double.longBitsToDouble(c.i64())
            tag == 0xCC -> c.byte().toLong()
            tag == 0xCD -> c.u16().toLong()
            tag == 0xCE -> c.u32()
            tag == 0xCF -> c.i64()
            tag == 0xD0 -> c.byte().toByte().toLong()
            tag == 0xD1 -> c.u16().toShort().toLong()
            tag == 0xD2 -> c.i32().toLong()
            tag == 0xD3 -> c.i64()
            tag == 0xD9 -> String(c.bytes(c.byte()), Charsets.UTF_8)
            tag == 0xDA -> String(c.bytes(c.u16()), Charsets.UTF_8)
            tag == 0xDB -> String(c.bytes(c.u32().toInt()), Charsets.UTF_8)
            tag == 0xDC -> readArray(c, c.u16())
            tag == 0xDD -> readArray(c, c.u32().toInt())
            tag == 0xDE -> readMap(c, c.u16())
            tag == 0xDF -> readMap(c, c.u32().toInt())
            else -> throw DecodeError("不支持的 MessagePack 标签 0x%02X".format(tag))
        }
    }

    private fun readArray(c: Cursor, count: Int): List<Any?> {
        if (count < 0) throw DecodeError("数组长度非法：$count")
        return List(count) { read(c) }
    }

    private fun readMap(c: Cursor, count: Int): Map<Any?, Any?> {
        if (count < 0) throw DecodeError("映射长度非法：$count")
        val out = LinkedHashMap<Any?, Any?>(count)
        repeat(count) { out[read(c)] = read(c) }
        return out
    }

    // ------------------------------------------------------- 取值辅助

    @Suppress("UNCHECKED_CAST")
    fun asMap(value: Any?): Map<String, Any?>? {
        if (value !is Map<*, *>) return null
        val out = LinkedHashMap<String, Any?>(value.size)
        for ((k, v) in value) out[k.toString()] = v
        return out
    }

    fun asLong(value: Any?): Long? = when (value) {
        is Long -> value
        is Int -> value.toLong()
        is Double -> value.toLong()
        is Float -> value.toLong()
        is String -> value.trim().toLongOrNull()
        else -> null
    }

    fun asString(value: Any?): String? = when (value) {
        null -> null
        is String -> value
        is ByteArray -> String(value, Charsets.UTF_8)
        else -> value.toString()
    }
}
