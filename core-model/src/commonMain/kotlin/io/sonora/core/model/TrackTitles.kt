package io.sonora.core.model

/** Artist and song out of a video's own title and channel, as people name music videos. */
object TrackTitles {
    val DASHES = listOf(" - ", " – ", " — ")

    private val VIDEO_TAG = Regex(
        """\s*[(\[][^)\]]*\b(official|video|audio|lyrics?|visuali[sz]er|hd|4k|mv|m/v|testo|videoclip|clip)\b[^)\]]*[)\]]""",
        RegexOption.IGNORE_CASE,
    )

    /** [title] without its "(Official Video)" kind of tags, its " | …" tail and its quotes. */
    fun cleanTitle(title: String): String = title.replace(VIDEO_TAG, "").substringBefore(" | ").trim().trim('"', '“', '”')

    /**
     * From an "Artist - Topic" channel, or from an "Artist - Title" name; otherwise the channel is
     * the artist. Null when either part comes out empty.
     */
    fun ofVideo(title: String, channel: String): Pair<String, String>? {
        val name = title.trim()
        val owner = channel.trim()
        if (name.isEmpty()) return null
        val parsed = when {
            owner.endsWith(" - Topic") -> owner.removeSuffix(" - Topic").trim() to cleanTitle(name)
            else -> {
                val dash = DASHES.mapNotNull { d -> name.indexOf(d).takeIf { it > 0 }?.let { it to d.length } }.minByOrNull { it.first }
                if (dash != null) {
                    name.substring(0, dash.first).trim() to cleanTitle(name.substring(dash.first + dash.second))
                } else {
                    owner.removeSuffix("VEVO").removeSuffix(" Official").removeSuffix(" - Official").trim() to cleanTitle(name)
                }
            }
        }
        return parsed.takeIf { it.first.isNotEmpty() && it.second.isNotEmpty() }
    }
}
