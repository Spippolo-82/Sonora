package io.ymusic.ui.podcast

/** An XML element: [name] keeps its namespace prefix (`itunes:image`), [text] is its own character data. */
internal class XmlElement(val name: String, val attributes: Map<String, String>) {
    val children = mutableListOf<XmlElement>()
    private val textBuilder = StringBuilder()
    val text: String get() = textBuilder.toString().trim()

    internal fun append(chars: String) {
        textBuilder.append(chars)
    }

    fun child(name: String): XmlElement? = children.firstOrNull { it.name.equals(name, ignoreCase = true) }

    fun all(name: String): List<XmlElement> = children.filter { it.name.equals(name, ignoreCase = true) }

    fun childText(name: String): String? = child(name)?.text?.takeIf { it.isNotEmpty() }
}

/**
 * A forgiving parser for feeds: elements, attributes, text, CDATA and entities. Comments, processing
 * instructions and doctypes are skipped; an unclosed element is closed at the end of input.
 */
internal fun parseXml(input: String): XmlElement {
    val root = XmlElement("#document", emptyMap())
    val stack = ArrayDeque<XmlElement>().apply { addLast(root) }
    var i = 0
    val n = input.length
    while (i < n) {
        val lt = input.indexOf('<', i)
        if (lt < 0) {
            stack.last().append(decodeEntities(input.substring(i)))
            break
        }
        if (lt > i) stack.last().append(decodeEntities(input.substring(i, lt)))
        when {
            input.startsWith("<!--", lt) -> i = input.indexOf("-->", lt).let { if (it < 0) n else it + 3 }
            input.startsWith("<![CDATA[", lt) -> {
                val end = input.indexOf("]]>", lt).let { if (it < 0) n else it }
                stack.last().append(input.substring(lt + 9, end))
                i = minOf(n, end + 3)
            }
            input.startsWith("<?", lt) -> i = input.indexOf("?>", lt).let { if (it < 0) n else it + 2 }
            input.startsWith("<!", lt) -> i = input.indexOf('>', lt).let { if (it < 0) n else it + 1 }
            input.startsWith("</", lt) -> {
                val end = input.indexOf('>', lt).let { if (it < 0) n else it }
                val name = input.substring(lt + 2, end).trim()
                val open = stack.indexOfLast { it.name.equals(name, ignoreCase = true) }
                if (open > 0) repeat(stack.size - open) { stack.removeLast() }
                i = minOf(n, end + 1)
            }
            else -> {
                val end = tagEnd(input, lt + 1)
                val body = input.substring(lt + 1, end)
                val selfClosing = body.endsWith("/")
                val content = if (selfClosing) body.dropLast(1) else body
                val nameEnd = content.indexOfFirst { it.isWhitespace() }.let { if (it < 0) content.length else it }
                val element = XmlElement(content.substring(0, nameEnd), attributes(content.substring(nameEnd)))
                stack.last().children += element
                if (!selfClosing) stack.addLast(element)
                i = minOf(n, end + 1)
            }
        }
    }
    return root
}

/** The `>` closing a start tag, skipping any inside quoted attribute values. */
private fun tagEnd(input: String, from: Int): Int {
    var quote: Char? = null
    for (j in from until input.length) {
        val c = input[j]
        when {
            quote != null -> if (c == quote) quote = null
            c == '"' || c == '\'' -> quote = c
            c == '>' -> return j
        }
    }
    return input.length
}

private val attributePattern = Regex("""([^\s=]+)\s*=\s*(?:"([^"]*)"|'([^']*)')""")

private fun attributes(text: String): Map<String, String> =
    attributePattern.findAll(text).associate { m -> m.groupValues[1] to decodeEntities(m.groupValues[2].ifEmpty { m.groupValues[3] }) }

internal fun decodeEntities(text: String): String {
    if ('&' !in text) return text
    val out = StringBuilder(text.length)
    var i = 0
    while (i < text.length) {
        val c = text[i]
        val semi = if (c == '&') text.indexOf(';', i) else -1
        if (semi < 0 || semi - i > 10) {
            out.append(c)
            i++
            continue
        }
        val entity = text.substring(i + 1, semi)
        val decoded = when {
            entity == "amp" -> "&"
            entity == "lt" -> "<"
            entity == "gt" -> ">"
            entity == "quot" -> "\""
            entity == "apos" -> "'"
            entity == "nbsp" -> " "
            entity.startsWith("#x", ignoreCase = true) -> entity.substring(2).toIntOrNull(16)?.let(::codePoint)
            entity.startsWith("#") -> entity.substring(1).toIntOrNull()?.let(::codePoint)
            else -> null
        }
        if (decoded == null) {
            out.append(c)
            i++
        } else {
            out.append(decoded)
            i = semi + 1
        }
    }
    return out.toString()
}

private fun codePoint(cp: Int): String? = when {
    cp < 0 || cp > 0x10FFFF -> null
    cp < 0x10000 -> cp.toChar().toString()
    else -> {
        val v = cp - 0x10000
        charArrayOf((0xD800 + (v shr 10)).toChar(), (0xDC00 + (v and 0x3FF)).toChar()).concatToString()
    }
}
