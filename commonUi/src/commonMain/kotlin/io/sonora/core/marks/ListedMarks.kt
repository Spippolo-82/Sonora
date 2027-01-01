package io.sonora.core.marks

import androidx.compose.runtime.Immutable
import io.sonora.core.model.MediaUri
import io.ymusic.ui.playhistory.ItemMark
import io.ymusic.ui.starsOr

/** The heart and the 0 to 5 stars an item shows in a list. */
@Immutable
data class CoverMark(val liked: Boolean = false, val stars: Int = 0)

/** An item with a heart and stars, and the ones its source's list gives it, null where that does not tell. */
@Immutable
data class MarkedItem(val uri: MediaUri, val liked: Boolean? = null, val stars: Int? = null)

/** The keys whose heart or stars their source has answered since the app opened: those are newer than any list. */
data class HeardMarks(val likes: Set<String> = emptySet(), val ratings: Set<String> = emptySet())

/** Joins the marks [kept] on this device with what a source's list says of its items. */
class ListedMarks(val kept: Map<String, ItemMark>, private val heard: HeardMarks) {
    /** [liked] and [stars] are the list's own; null where it does not tell. */
    fun of(uri: MediaUri, liked: Boolean?, stars: Int?): CoverMark {
        val key = SourceMarks.keyOf(uri)
        val mark = kept[key]
        val told = liked != null && mark?.likeWaiting != true && key !in heard.likes
        return CoverMark(
            liked = if (told) liked else mark?.liked == true,
            stars = if (key in heard.ratings) mark?.rating ?: 0 else mark.starsOr(stars),
        )
    }

    fun of(item: MarkedItem): CoverMark = of(item.uri, item.liked, item.stars)
}
