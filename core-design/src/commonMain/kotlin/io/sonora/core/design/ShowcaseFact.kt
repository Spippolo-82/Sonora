package io.sonora.core.design

/** What a showcase fact says, which picks the icon beside it in the pill. */
enum class ShowcaseFactKind { Plain, Author, Tracks, Duration, Date, Views, Progress }

/** One entry of a showcase page's pill of facts. */
class ShowcaseFact(val text: String, val kind: ShowcaseFactKind = ShowcaseFactKind.Plain) {
    companion object {
        /** A running time as "48 min" or "1 h 02 min"; null when unknown. */
        fun duration(ms: Long?): ShowcaseFact? {
            if (ms == null || ms <= 0) return null
            val minutes = (ms / 60_000).coerceAtLeast(1)
            val text = if (minutes >= 60) "${minutes / 60} h ${(minutes % 60).toString().padStart(2, '0')} min" else "$minutes min"
            return ShowcaseFact(text, ShowcaseFactKind.Duration)
        }
    }
}
