package io.sonora.core.design

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

class ShowcaseButton(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/** One page of a showcase: [cover] fills the cover box, cut to [SonoraPages.showcaseCoverShape]. */
class ShowcasePage(
    val title: String,
    val subtitle: String?,
    val facts: List<ShowcaseFact>,
    val onOpen: () -> Unit,
    val primary: ShowcaseButton,
    val secondary: ShowcaseButton?,
    /** The cover's address, whose colors tint the showcase. */
    val art: String? = null,
    /** A link the page's Share button hands to the platform; no button without one. */
    val shareLink: String? = null,
    val cover: @Composable BoxScope.() -> Unit,
)

/**
 * The app's page-level pieces (shelves, the showcase, page motion), so a feature's screens look like
 * the app's own. The app provides its implementation; [PlainPages] stands in where none is.
 */
interface SonoraPages {
    val showcaseCoverShape: Shape

    /** The space the mini-player takes at the bottom of a page. */
    @Composable
    fun miniPlayerInset(): Dp

    /** How much bigger than their own size the shelf's cards are drawn. */
    @Composable
    fun shelfScale(): Float

    @Composable
    fun shelfTitleStyle(): TextStyle

    /** An epoch-millis instant as a short date ("Jul 31, 2026"). */
    @Composable
    fun shortDate(epochMs: Long): String

    /**
     * [load]'s result under [key], starting from what [key] held last so a page opens filled; a fresh
     * result replaces it and is saved. A failed refresh keeps the saved content and tells [refresh].
     */
    @Composable
    fun <T> rememberSavedLoad(
        key: String,
        encode: (T) -> String,
        decode: (String) -> T,
        retry: Int,
        refresh: ShelfRefresh?,
        load: suspend () -> T,
    ): SavedLoad<T>

    /** Shown above a page's shelves while some show saved content because they could not refresh. */
    @Composable
    fun StaleNotice(refresh: ShelfRefresh)

    /** A [StaleNotice] whose cause is known: [text] says it, and [action] is what helps rather than a retry. */
    @Composable
    fun StaleNotice(refresh: ShelfRefresh, text: String, action: ShowcaseButton) = StaleNotice(refresh)

    /** The full-width band of pages at the top of a source's home; its colors reach up behind the app bar. */
    @Composable
    fun <T> Showcase(items: List<T>, key: (T) -> Any?, page: @Composable (T) -> ShowcasePage)

    /** A shelf's cards as the Home lays them out. */
    @Composable
    fun <T> ShelfItems(items: List<T>, key: (T) -> Any, item: @Composable (T) -> Unit)

    /** [content] slides in when [page] changes, from the side [depth] says. */
    @Composable
    fun PageSlide(page: Any?, depth: Int, content: @Composable () -> Unit)

    /** Back steps out of a page within the screen while [enabled]. */
    @Composable
    fun NestedBackHandler(enabled: Boolean, onBack: () -> Unit)

    @Composable
    fun ActionIcon(icon: ImageVector, label: String, tint: Color, iconSize: Dp, hitSize: Dp, onClick: () -> Unit)

    /** A ⋮ menu of [entries], headed [title]. */
    @Composable
    fun MoreMenu(title: String, entries: List<MenuEntry>)

    /** A tap runs [onClick]; on touch screens a long press opens [entries] as a [MoreMenu] does. */
    @Composable
    fun itemPress(title: String, entries: List<MenuEntry>, onClick: () -> Unit): Modifier

    /** The head of a detail page, as the app draws an album's. */
    @Composable
    fun DetailHero(page: DetailHeroPage)

    /** A page with nothing to show (failed, empty): [icon], what happened, the category or code, and [action] (Retry). */
    @Composable
    fun PageNotice(icon: ImageVector, title: String, detail: String?, action: ShowcaseButton?, modifier: Modifier)

    /** A [PageNotice] that offers the page's main action, [primary], filled, and [tertiary], a way elsewhere, as a text button under it. */
    @Composable
    fun PageNotice(icon: ImageVector, title: String, detail: String?, primary: ShowcaseButton?, tertiary: ShowcaseButton?, modifier: Modifier) =
        PageNotice(icon, title, detail, primary, modifier)

    /** A [PageNotice] with [secondary] (Retry) as a tonal button beside the filled [primary]. */
    @Composable
    fun PageNotice(
        icon: ImageVector,
        title: String,
        detail: String?,
        secondary: ShowcaseButton?,
        primary: ShowcaseButton?,
        tertiary: ShowcaseButton?,
        modifier: Modifier,
    ) = PageNotice(icon, title, detail, primary, tertiary, modifier)

    @Composable
    fun SearchField(value: String, onValueChange: (String) -> Unit, label: String, autoFocus: Boolean, onSearch: () -> Unit, modifier: Modifier)
}

object PlainPages : SonoraPages {
    override val showcaseCoverShape: Shape = RoundedCornerShape(16.dp)

    @Composable
    override fun miniPlayerInset(): Dp = 0.dp

    @Composable
    override fun shelfScale(): Float = 1f

    @Composable
    override fun shelfTitleStyle(): TextStyle = MaterialTheme.typography.titleLarge

    @Composable
    override fun shortDate(epochMs: Long): String = epochMs.toString()

    @Composable
    override fun <T> rememberSavedLoad(
        key: String,
        encode: (T) -> String,
        decode: (String) -> T,
        retry: Int,
        refresh: ShelfRefresh?,
        load: suspend () -> T,
    ): SavedLoad<T> {
        var loaded by remember(key, retry) { mutableStateOf<SavedLoad<T>>(SavedLoad(null, null, false)) }
        androidx.compose.runtime.LaunchedEffect(key, retry) {
            loaded = try {
                SavedLoad(load(), null, false)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                SavedLoad(null, e, false)
            }
        }
        return loaded
    }

    @Composable
    override fun StaleNotice(refresh: ShelfRefresh) {}

    @Composable
    override fun <T> Showcase(items: List<T>, key: (T) -> Any?, page: @Composable (T) -> ShowcasePage) {}

    @Composable
    override fun <T> ShelfItems(items: List<T>, key: (T) -> Any, item: @Composable (T) -> Unit) {
        LazyRow { items(items.size, key = { key(items[it]) }) { item(items[it]) } }
    }

    @Composable
    override fun PageSlide(page: Any?, depth: Int, content: @Composable () -> Unit) = content()

    @Composable
    override fun NestedBackHandler(enabled: Boolean, onBack: () -> Unit) {}

    @Composable
    override fun ActionIcon(icon: ImageVector, label: String, tint: Color, iconSize: Dp, hitSize: Dp, onClick: () -> Unit) {
        IconButton(onClick, Modifier.size(hitSize)) { Icon(icon, label, Modifier.size(iconSize), tint = tint) }
    }

    @Composable
    override fun itemPress(title: String, entries: List<MenuEntry>, onClick: () -> Unit): Modifier = Modifier.clickable(onClick = onClick)

    @Composable
    override fun MoreMenu(title: String, entries: List<MenuEntry>) {
        var open by remember { mutableStateOf(false) }
        Box {
            IconButton(onClick = { open = true }) { Text("⋮") }
            DropdownMenu(open, onDismissRequest = { open = false }) {
                entries.forEach { entry ->
                    DropdownMenuItem(text = { Text(entry.label) }, leadingIcon = { Icon(entry.icon, null) }, onClick = {
                        open = false
                        entry.onClick()
                    })
                }
            }
        }
    }

    @Composable
    override fun DetailHero(page: DetailHeroPage) {
        Column(Modifier.padding(16.dp)) {
            Box(Modifier.size(120.dp)) { page.cover(this, showcaseCoverShape) }
            Text(page.title, style = MaterialTheme.typography.headlineSmall)
            page.subtitle?.let { Text(it) }
        }
    }

    @Composable
    override fun PageNotice(icon: ImageVector, title: String, detail: String?, action: ShowcaseButton?, modifier: Modifier) {
        Column(modifier.padding(24.dp)) {
            Icon(icon, null)
            Text(title)
            detail?.let { Text(it) }
            action?.let { TextButton(onClick = it.onClick) { Text(it.label) } }
        }
    }

    @Composable
    override fun SearchField(value: String, onValueChange: (String) -> Unit, label: String, autoFocus: Boolean, onSearch: () -> Unit, modifier: Modifier) {
        androidx.compose.material3.TextField(
            value,
            onValueChange,
            modifier,
            label = { Text(label) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }, onDone = { onSearch() }),
        )
    }
}

val LocalSonoraPages = staticCompositionLocalOf<SonoraPages> { PlainPages }
