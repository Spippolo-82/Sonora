package io.sonora.feature.podcast

import io.sonora.core.spi.Podcast
import projectcommon.xml.XmlElement
import projectcommon.xml.parseXml

/** OPML 2.0 with one `rss` outline per subscription, as AntennaPod and other podcast apps exchange it. */
internal fun writeOpml(podcasts: List<Podcast>): String = buildString {
    append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
    append("""<opml version="2.0">""").append('\n')
    append("  <head><title>Sonora podcasts</title></head>\n")
    append("  <body>\n")
    podcasts.forEach { p ->
        append("""    <outline type="rss" text="${attr(p.title)}" title="${attr(p.title)}" xmlUrl="${attr(p.feedUrl)}"""")
        p.imageUrl?.let { append(""" imageUrl="${attr(it)}"""") }
        append("/>\n")
    }
    append("  </body>\n</opml>\n")
}

internal class InvalidOpmlException(message: String) : Exception(message)

/** Every outline with a feed address, however deeply nested in folders. */
internal fun readOpml(text: String): List<Podcast> {
    val body = parseXml(text).child("opml")?.child("body") ?: throw InvalidOpmlException("no opml body")
    val found = LinkedHashMap<String, Podcast>()
    fun walk(element: XmlElement) {
        element.all("outline").forEach { outline ->
            val url = outline.attr("xmlUrl")?.trim()?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            if (url != null) {
                val title = outline.attr("title") ?: outline.attr("text") ?: url
                found.getOrPut(url) { Podcast(url, title, "", outline.attr("imageUrl")) }
            }
            walk(outline)
        }
    }
    walk(body)
    return found.values.toList()
}

private fun XmlElement.attr(name: String): String? =
    attributes.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value?.takeIf { it.isNotBlank() }

private fun attr(text: String): String =
    text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
