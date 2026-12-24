package com.sanobld.suite.files.data

/** The little of XML that office files need: tags, their attributes and the text between them. */
internal sealed interface Xml {
    class Open(val name: String, val attributes: Map<String, String>) : Xml
    class Close(val name: String) : Xml
    class Chars(val text: String) : Xml
}

private val attribute = Regex("""([\w:.-]+)\s*=\s*(?:"([^"]*)"|'([^']*)')""")

internal fun unescape(s: String): String {
    if ('&' !in s) return s
    return Regex("&(#x?[0-9a-fA-F]+|\\w+);").replace(s) { m ->
        val v = m.groupValues[1]
        when {
            v == "lt" -> "<"
            v == "gt" -> ">"
            v == "amp" -> "&"
            v == "quot" -> "\""
            v == "apos" -> "'"
            v.startsWith("#") -> {
                val code = if (v.startsWith("#x")) v.drop(2).toIntOrNull(16) else v.drop(1).toIntOrNull()
                when {
                    code == null || code !in 0..0x10FFFF -> m.value
                    code < 0x10000 -> code.toChar().toString()
                    else -> charArrayOf((0xD800 + ((code - 0x10000) shr 10)).toChar(), (0xDC00 + ((code - 0x10000) and 0x3FF)).toChar()).concatToString()
                }
            }
            else -> m.value
        }
    }
}

/** Reads [text] one tag at a time. A tag that closes itself gives an Open then a Close. Never expands a DTD. */
internal fun xml(text: String): Sequence<Xml> = sequence {
    var i = 0
    while (i < text.length) {
        if (text[i] != '<') {
            val end = text.indexOf('<', i).let { if (it < 0) text.length else it }
            yield(Xml.Chars(unescape(text.substring(i, end))))
            i = end
            continue
        }
        if (text.startsWith("<!--", i)) {
            i = text.indexOf("-->", i).let { if (it < 0) text.length else it + 3 }
            continue
        }
        if (text.startsWith("<![CDATA[", i)) {
            val end = text.indexOf("]]>", i).let { if (it < 0) text.length else it }
            yield(Xml.Chars(text.substring(i + 9, end)))
            i = end + 3
            continue
        }
        val end = text.indexOf('>', i)
        if (end < 0) break
        val tag = text.substring(i + 1, end)
        i = end + 1
        if (tag.startsWith("?") || tag.startsWith("!")) continue
        if (tag.startsWith("/")) {
            yield(Xml.Close(tag.drop(1).trim()))
            continue
        }
        val closed = tag.endsWith("/")
        val body = tag.removeSuffix("/")
        val space = body.indexOfFirst { it.isWhitespace() }
        val name = if (space < 0) body else body.substring(0, space)
        val attributes = if (space < 0) emptyMap() else attribute.findAll(body.substring(space)).associate {
            it.groupValues[1] to unescape(it.groupValues[2].ifEmpty { it.groupValues[3] })
        }
        yield(Xml.Open(name, attributes))
        if (closed) yield(Xml.Close(name))
    }
}
