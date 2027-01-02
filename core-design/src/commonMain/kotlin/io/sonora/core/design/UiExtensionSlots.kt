package io.sonora.core.design

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.spi.Episode
import io.sonora.core.spi.Podcast
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerKind
import org.jetbrains.compose.resources.StringResource

/**
 * A piece of UI a source (`:source-*`) or a feature (`:feature-*`) adds to a screen of the app.
 * [id] is unique within its slot type; [ownerId] is the source instance or feature that registered
 * it, so all of its slots go when it does. Lower [order] comes first.
 */
interface UiExtensionSlot {
    val id: String
    val ownerId: String
    val order: Int get() = 0
}

/** An entry of a track's context menu. */
interface TrackActionSlot : UiExtensionSlot {
    val icon: ImageVector
    val label: StringResource

    fun isAvailableFor(track: CanonicalTrack): Boolean = true

    suspend fun onAction(track: CanonicalTrack)
}

/**
 * A button of the Now Playing screen; [badge], when set, draws over it (a count, an "on" dot).
 * With a [panel], the button opens it in a sheet instead of running [onAction], and the desktop
 * side panel can show it as a tab.
 */
interface NowPlayingActionSlot : UiExtensionSlot {
    val icon: ImageVector
    val label: StringResource
    val badge: (@Composable (CanonicalTrack) -> Unit)? get() = null
    val panel: NowPlayingPanel? get() = null

    /** For an on/off button: its state for what plays, or null while there is nothing to turn, which hides it. */
    val toggle: (@Composable () -> NowPlayingToggle?)? get() = null

    fun isAvailableFor(track: CanonicalTrack): Boolean = true

    suspend fun onAction(track: CanonicalTrack) {}
}

/** An on/off button's state: [on] lights it, [description] says what it does now, [onToggle] turns it. */
class NowPlayingToggle(val on: Boolean, val description: String, val onToggle: () -> Unit)

/** What a [NowPlayingActionSlot] shows about the playing item; [showTitle] is false where a tab names it. */
interface NowPlayingPanel {
    @Composable
    fun Content(showTitle: Boolean, modifier: Modifier)
}

/** A line under Now Playing's artwork about what plays; it may draw nothing. */
interface NowPlayingLineSlot : UiExtensionSlot {
    @Composable
    fun Content(modifier: Modifier)
}

/** Which of the shell's tabs a [LibraryTabSlot]'s page shows under: its own Home, Library or Search. */
enum class LibraryPage { Home, Library, Search }

/** An extra tab of the unified Library, with a page for each of the shell's tabs ([LibraryPage]). */
interface LibraryTabSlot : UiExtensionSlot {
    val label: StringResource
    val icon: ImageVector? get() = null

    @Composable
    fun Content(page: LibraryPage)

    /** Buttons beside the unified Library's sort while it lists this tab's items; [openPage] shows one of its pages. */
    @Composable
    fun Actions(openPage: (LibraryPage) -> Unit) {}
}

/** A section of the unified Home; [title] is null for a section that draws its own. */
interface HomeSectionSlot : UiExtensionSlot {
    val title: StringResource?

    @Composable
    fun Content()
}

/** An entry of Settings that opens the source's or feature's own settings page. */
interface SettingsSectionSlot : UiExtensionSlot {
    val title: StringResource
    val summary: StringResource? get() = null
    val icon: ImageVector? get() = null

    @Composable
    fun Content(onBack: () -> Unit)
}

/**
 * A row a search of the settings finds in a source's or feature's own rows: [title] as the row shows it, so the
 * row can be pointed out when it opens, its [summary], and other [keywords] it answers to.
 */
class SettingsSearchItem(val title: String, val summary: String? = null, val keywords: List<String> = emptyList())

/** Rows of the Sources page's linked services, for an account a feature signs in to (scrobbling). */
interface LinkedServiceSlot : UiExtensionSlot {
    @Composable
    fun Content()

    /** The rows of [Content] a search of the settings finds. */
    @Composable
    fun searchItems(): List<SettingsSearchItem> = emptyList()
}

/** What a source or feature shows over the app while it needs to, such as a dialog its action opened. */
interface OverlaySlot : UiExtensionSlot {
    @Composable
    fun Content()
}

/** Where a [ConnectSectionSlot] goes on the Connect page: among its switches, or as a section under them. */
enum class ConnectPlacement { Settings, Section }

/** A part of the Connect page that the app or another feature adds, such as a sync switch or listening rooms. */
interface ConnectSectionSlot : UiExtensionSlot {
    val placement: ConnectPlacement

    @Composable
    fun Content()
}

/**
 * A feature's rows of the Devices sheet, where the music plays: [Linked] under this device, [Other] at the
 * sheet's end. [onDone] closes the sheet; [openPage] shows the feature's own page.
 */
interface DevicesSheetSlot : UiExtensionSlot {
    @Composable
    fun Linked(onDone: () -> Unit, openPage: () -> Unit)

    @Composable
    fun Other(openPage: () -> Unit)
}

/**
 * The form that adds a music server or edits [editing]: it signs in before [onSignedIn] gets the account,
 * which the caller then saves. [newKind] preselects a kind for a new server; [kindIcon] is the app's icon
 * for each kind; [onCancel] null hides Cancel.
 */
interface ServerAccountFormSlot : UiExtensionSlot {
    @Composable
    fun Content(
        editing: ServerAccount?,
        newKind: ServerKind?,
        kindIcon: (ServerKind) -> ImageVector,
        onCancel: (() -> Unit)?,
        onSignedIn: suspend (ServerAccount) -> Unit,
    )

    /** The fields and rows the form shows when it edits [account], for a search of the settings. */
    @Composable
    fun searchItems(account: ServerAccount): List<SettingsSearchItem> = emptyList()
}

/**
 * The sheet that shows the certificate [account]'s server presents now, against the one the user trusted
 * if any, and lets them trust it: [onTrusted] follows that choice, [onDismiss] closes the sheet.
 */
interface ServerCertificateSlot : UiExtensionSlot {
    @Composable
    fun Content(account: ServerAccount, onDismiss: () -> Unit, onTrusted: () -> Unit)
}

/** The ⋮ of podcasts and their episodes, the same wherever the app lists one. */
interface PodcastMenuSlot : UiExtensionSlot {
    @Composable
    fun episode(podcast: Podcast, episode: Episode): List<MenuEntry>

    /** What can be done with the newest episodes of [podcast] together. */
    @Composable
    fun podcast(podcast: Podcast): List<MenuEntry>
}
