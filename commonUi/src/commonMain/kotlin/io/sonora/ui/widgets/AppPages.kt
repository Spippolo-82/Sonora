package io.sonora.ui.widgets

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import io.sonora.core.design.DetailHeroPage
import io.sonora.core.design.MenuEntry
import io.sonora.core.design.SavedLoad
import io.sonora.core.design.ShelfRefresh
import io.sonora.core.design.ShowcaseButton
import io.sonora.core.design.ShowcasePage
import io.sonora.core.design.SonoraPages
import io.ymusic.ui.AppTextField
import io.ymusic.ui.DetailChip
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.LocalShareLink
import io.ymusic.ui.LocalShelfLayout
import io.ymusic.ui.ShelfCodec
import io.ymusic.ui.ShelfTitleStyle
import io.ymusic.ui.ShowcaseAction
import io.ymusic.ui.ShowcaseCoverShape
import io.ymusic.ui.ShowcaseSlide
import io.ymusic.ui.StaleContentNotice
import io.ymusic.ui.StaleShelvesNotice
import io.ymusic.ui.formatShortDate
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.itemPress
import io.ymusic.ui.rememberCachedLoad
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_share
import org.jetbrains.compose.resources.stringResource

/** The app's page-level pieces, for the pages the features draw. */
internal object AppPages : SonoraPages {
    override val showcaseCoverShape: Shape = ShowcaseCoverShape

    @Composable
    override fun miniPlayerInset(): Dp = LocalMiniPlayerInset.current

    @Composable
    override fun shelfScale(): Float = LocalShelfLayout.current.scale

    @Composable
    override fun shelfTitleStyle(): TextStyle = ShelfTitleStyle

    @Composable
    override fun shortDate(epochMs: Long): String = formatShortDate(epochMs)

    @Composable
    override fun <T> rememberSavedLoad(
        key: String,
        encode: (T) -> String,
        decode: (String) -> T,
        retry: Int,
        refresh: ShelfRefresh?,
        load: suspend () -> T,
    ): SavedLoad<T> {
        val loaded = rememberCachedLoad(key, ShelfCodec(encode, decode), retry, refresh, load = load)
        return SavedLoad(loaded.value, loaded.error, loaded.stale)
    }

    @Composable
    override fun StaleNotice(refresh: ShelfRefresh) {
        StaleShelvesNotice(refresh)
    }

    @Composable
    override fun StaleNotice(refresh: ShelfRefresh, text: String, action: ShowcaseButton) {
        if (refresh.showsNotice) StaleContentNotice(text, action.label, action.onClick)
    }

    @Composable
    override fun <T> Showcase(items: List<T>, key: (T) -> Any?, page: @Composable (T) -> ShowcasePage) {
        val share = LocalShareLink.current
        val shareLabel = stringResource(Res.string.cd_share)
        io.ymusic.ui.Showcase(items, busy = false, key = key, atTop = true) { item ->
            val p = page(item)
            val shareAction = p.shareLink?.let { link -> share?.let { s -> ShowcaseAction(Symbols.Outlined.Share, shareLabel, { s(link) }) } }
            ShowcaseSlide(
                title = p.title,
                subtitle = p.subtitle,
                facts = p.facts,
                onOpen = p.onOpen,
                primary = ShowcaseAction(p.primary.icon, p.primary.label, p.primary.onClick),
                secondary = p.secondary?.let { ShowcaseAction(it.icon, it.label, it.onClick) } ?: shareAction,
                art = p.art,
                cover = p.cover,
            )
        }
    }

    @Composable
    override fun <T> ShelfItems(items: List<T>, key: (T) -> Any, item: @Composable (T) -> Unit) {
        io.ymusic.ui.ShelfItems(items, key, content = item)
    }

    @Composable
    override fun PageSlide(page: Any?, depth: Int, content: @Composable () -> Unit) {
        io.ymusic.ui.PageSlide(page, depth, content = content)
    }

    @Composable
    override fun NestedBackHandler(enabled: Boolean, onBack: () -> Unit) {
        io.ymusic.ui.NestedBackHandler(enabled, onBack = onBack)
    }

    @Composable
    override fun ActionIcon(icon: ImageVector, label: String, tint: Color, iconSize: Dp, hitSize: Dp, onClick: () -> Unit) {
        io.ymusic.ui.ActionIcon(icon, label, iconSize = iconSize, hitSize = hitSize, tint = tint, onClick = onClick)
    }

    @Composable
    override fun MoreMenu(title: String, entries: List<MenuEntry>) {
        if (entries.isNotEmpty()) io.ymusic.ui.MoreMenu(ItemActions(entries, title = title), inFocusableItem = false)
    }

    @Composable
    override fun itemPress(title: String, entries: List<MenuEntry>, onClick: () -> Unit): Modifier = Modifier.itemPress(onClick, ItemActions(entries, title = title))

    @Composable
    override fun DetailHero(page: DetailHeroPage) {
        io.ymusic.ui.DetailHero(
            title = page.title,
            cover = page.cover,
            subtitle = page.subtitle,
            facts = page.facts,
            art = page.art,
            onPlay = page.onPlay,
            onShuffle = page.onShuffle,
            chips = page.actions.map { DetailChip(it.icon, it.label, it.onClick) },
        )
    }

    @Composable
    override fun PageNotice(icon: ImageVector, title: String, detail: String?, action: ShowcaseButton?, modifier: Modifier) {
        io.sonora.ui.widgets.PageNotice(icon, title, detail, modifier, secondary = action?.let { PageNoticeAction(it.label, it.icon, it.onClick) })
    }

    @Composable
    override fun PageNotice(icon: ImageVector, title: String, detail: String?, primary: ShowcaseButton?, tertiary: ShowcaseButton?, modifier: Modifier) {
        PageNotice(icon, title, detail, null, primary, tertiary, modifier)
    }

    @Composable
    override fun PageNotice(
        icon: ImageVector,
        title: String,
        detail: String?,
        secondary: ShowcaseButton?,
        primary: ShowcaseButton?,
        tertiary: ShowcaseButton?,
        modifier: Modifier,
    ) {
        io.sonora.ui.widgets.PageNotice(
            icon,
            title,
            detail,
            modifier,
            secondary = secondary?.let { PageNoticeAction(it.label, it.icon, it.onClick) },
            primary = primary?.let { PageNoticeAction(it.label, it.icon, it.onClick) },
            tertiary = tertiary?.let { PageNoticeAction(it.label, it.icon, it.onClick) },
        )
    }

    @Composable
    override fun SearchField(value: String, onValueChange: (String) -> Unit, label: String, autoFocus: Boolean, onSearch: () -> Unit, modifier: Modifier) {
        AppTextField(
            value = value,
            onValueChange = onValueChange,
            label = label,
            modifier = modifier,
            autoFocus = autoFocus,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }, onDone = { onSearch() }),
        )
    }
}
