package dev.miniplay.recon.core

/**
 * 最小 Lua 表解析器：接口大量返回 Lua 表字面量
 * （`{["k"]="v", n=1, [1]={...}}`），JSON 解不了，这里按 Lua 语法直接构建。
 *
 * 只支持数据表：字符串、数字、布尔、nil、表；不执行任何表达式。
 */
object LuaTable {

    class ParseError(message: String) : Exception(message)

    fun parse(text: String): Any? {
        var src = text.trim()
        if (src.startsWith("return ")) src = src.removePrefix("return ").trim()
        val parser = Parser(src)
        val value = parser.value()
        return value
    }

    private class Parser(private val s: String) {
        private var i = 0

        private fun ws() {
            while (i < s.length && s[i].isWhitespace()) i++
        }

        private fun peek(): Char {
            ws()
            return if (i < s.length) s[i] else '\u0000'
        }

        private fun eat(ch: Char) {
            ws()
            if (i >= s.length || s[i] != ch) {
                throw ParseError("期望 '$ch'，位置 $i，附近：${s.substring(i, minOf(i + 24, s.length))}")
            }
            i++
        }

        fun value(): Any? {
            val c = peek()
            return when {
                c == '{' -> table()
                c == '"' || c == '\'' -> string()
                c.isDigit() || c == '-' -> number()
                c == 't' && s.startsWith("true", i) -> { i += 4; true }
                c == 'f' && s.startsWith("false", i) -> { i += 5; false }
                c == 'n' && s.startsWith("nil", i) -> { i += 3; null }
                else -> throw ParseError("无法解析的值，位置 $i，附近：${s.substring(i, minOf(i + 24, s.length))}")
            }
        }

        private fun string(): String {
            val quote = s[i]
            i++
            val sb = StringBuilder()
            while (i < s.length) {
                val c = s[i]
                if (c == '\\') {
                    val n = if (i + 1 < s.length) s[i + 1] else ' '
                    sb.append(
                        when (n) {
                            'n' -> '\n'
                            't' -> '\t'
                            'r' -> '\r'
                            '\\' -> '\\'
                            '"' -> '"'
                            '\'' -> '\''
                            else -> n
                        },
                    )
                    i += 2
                    continue
                }
                if (c == quote) {
                    i++
                    return sb.toString()
                }
                sb.append(c)
                i++
            }
            throw ParseError("字符串未闭合")
        }

        private fun number(): Number {
            val start = i
            if (i < s.length && (s[i] == '-' || s[i] == '+')) i++
            while (i < s.length && (s[i].isDigit() || s[i] == '.' || s[i] == 'e' || s[i] == 'E' ||
                    ((s[i] == '-' || s[i] == '+') && i > start && (s[i - 1] == 'e' || s[i - 1] == 'E')))
            ) {
                i++
            }
            val text = s.substring(start, i)
            return text.toLongOrNull() ?: text.toDoubleOrNull() ?: 0L
        }

        private fun table(): Any {
            eat('{')
            val list = ArrayList<Any?>()
            val map = LinkedHashMap<Any?, Any?>()
            while (true) {
                val c = peek()
                if (c == '}') {
                    i++
                    break
                }
                if (c == '\u0000') throw ParseError("表未闭合")
                if (c == '[') {
                    i++
                    val key = value()
                    eat(']')
                    eat('=')
                    map[key] = value()
                } else if (c.isLetter() || c == '_') {
                    // 可能是 name=value 也可能是裸字符串值
                    val save = i
                    val name = identifier()
                    if (peek() == '=') {
                        i++
                        map[name] = value()
                    } else {
                        i = save
                        list.add(value())
                    }
                } else {
                    list.add(value())
                }
                val sep = peek()
                if (sep == ',' || sep == ';') i++
            }
            if (list.isNotEmpty() && map.isEmpty()) return list
            if (list.isNotEmpty()) {
                list.forEachIndexed { index, item -> map[index + 1] = item }
            }
            return map
        }

        private fun identifier(): String {
            val start = i
            while (i < s.length && (s[i].isLetterOrDigit() || s[i] == '_')) i++
            return s.substring(start, i)
        }
    }
}
