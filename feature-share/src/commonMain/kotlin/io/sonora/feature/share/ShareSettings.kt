package io.sonora.feature.share

import androidx.compose.ui.graphics.vector.ImageVector
import io.sonora.core.design.ExtensionOption
import io.sonora.core.design.ExtensionSlot
import io.sonora.feature.share.resources.Res
import io.sonora.feature.share.resources.share_card_colors
import io.sonora.feature.share.resources.share_cards
import io.sonora.feature.share.resources.share_cards_hint
import io.sonora.feature.share.resources.share_colors_dynamic
import io.sonora.feature.share.resources.share_colors_static
import io.sonora.feature.share.resources.share_colors_theme
import io.sonora.feature.share.resources.share_links
import io.sonora.feature.share.resources.share_links_hint
import io.sonora.feature.share.resources.share_switch_hint
import io.sonora.feature.share.resources.share_title
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import io.ymusic.settings.put
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.resources.StringResource

private const val CARDS = "share.cards"
private const val LINKS = "share.links"
private const val CARD_COLORS = "share.card_colors"

/** What the user chose for sharing: on or off, its cards and links, and the cards' colors. */
internal class ShareSettings(private val settings: SettingsStore) {
    val enabled: StateFlow<Boolean> = settings.flow(AppSettings.shareEnabled)
    val cards: StateFlow<Boolean> = settings.boolean(CARDS, true)
    val links: StateFlow<Boolean> = settings.boolean(LINKS, true)
    val cardColors: StateFlow<String> = settings.string(CARD_COLORS, CardColors.Dynamic.name)

    fun initialColors(): CardColors = CardColors.entries.firstOrNull { it.name == cardColors.value } ?: CardColors.Dynamic

    suspend fun setEnabled(on: Boolean) = settings.put(AppSettings.shareEnabled, on)

    suspend fun setCards(on: Boolean) = settings.putBoolean(CARDS, on)

    suspend fun setLinks(on: Boolean) = settings.putBoolean(LINKS, on)

    suspend fun setCardColors(colors: String) = settings.putString(CARD_COLORS, colors)
}

/** Sharing's group on the Extensions page; the card entries show only where the shell shares pictures. */
internal class ShareExtension(private val prefs: ShareSettings, pictures: Boolean) : ExtensionSlot {
    override val id = SHARE_FEATURE
    override val ownerId = SHARE_FEATURE
    override val order = 10
    override val title: StringResource = Res.string.share_title
    override val summary: StringResource = Res.string.share_switch_hint
    override val icon: ImageVector get() = ShareIcon
    override val enabled: StateFlow<Boolean> = prefs.enabled
    override val options: List<ExtensionOption> = listOfNotNull(
        ExtensionOption.Switch("cards", Res.string.share_cards, Res.string.share_cards_hint, prefs.cards, prefs::setCards).takeIf { pictures },
        ExtensionOption.Choice(
            "card_colors",
            Res.string.share_card_colors,
            listOf(
                CardColors.Dynamic.name to Res.string.share_colors_dynamic,
                CardColors.Theme.name to Res.string.share_colors_theme,
                CardColors.Static.name to Res.string.share_colors_static,
            ),
            prefs.cardColors,
            prefs::setCardColors,
        ).takeIf { pictures },
        ExtensionOption.Switch("links", Res.string.share_links, Res.string.share_links_hint, prefs.links, prefs::setLinks),
    )

    override suspend fun setEnabled(enabled: Boolean) = prefs.setEnabled(enabled)
}
