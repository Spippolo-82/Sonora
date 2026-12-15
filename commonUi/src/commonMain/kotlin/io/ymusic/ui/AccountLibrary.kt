package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.sonora.core.design.MenuEntry
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.ListTileChevron
import io.sonora.ui.youtube.ExploreFeed
import io.ymusic.dynamicengine.yt.YtAccountInfo
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.account_library_empty
import io.ymusic.ui.resources.account_liked_videos
import io.ymusic.ui.resources.account_my_channel
import io.ymusic.ui.resources.account_sign_out
import io.ymusic.ui.resources.account_subscriptions
import io.ymusic.ui.resources.account_switch
import io.ymusic.ui.resources.account_watch_history
import io.ymusic.ui.resources.account_watch_later
import org.jetbrains.compose.resources.stringResource

/**
 * The signed-in YouTube Library: the account in a tile with its menu, the account's own pages as grouped tiles, then
 * the library's sections (History, Playlists, Watch later, Liked videos) as shelves.
 */
@Composable
internal fun AccountLibraryScreen(
    session: FeedSession,
    coordinator: PlaybackCoordinator,
    account: YtAccountInfo?,
    onSignOut: () -> Unit,
    onSwitchAccount: () -> Unit,
    onOpen: ((YtFeedItem) -> Unit)?,
    onDeeplink: ((link: String, title: String?) -> Unit)?,
    topContent: @Composable () -> Unit,
) {
    ExploreFeed(
        session.pager,
        coordinator,
        emptyMessage = stringResource(Res.string.account_library_empty),
        onOpen = onOpen,
        listState = session.listState,
        onDeeplink = onDeeplink,
        topContent = {
            Column {
                topContent()
                account?.let { AccountLibraryHeader(it, onSignOut, onSwitchAccount, onDeeplink) }
            }
        },
    )
}

@Composable
private fun AccountLibraryHeader(
    account: YtAccountInfo,
    onSignOut: () -> Unit,
    onSwitchAccount: () -> Unit,
    onDeeplink: ((link: String, title: String?) -> Unit)?,
) {
    // The nav targets are the app's OWN links in the one scheme it parses (Deeplink.kt): the account's channel, its
    // own feeds, and YouTube's eternal Watch-later/Liked pseudo-playlists.
    val name = account.name
    val navRows = buildList {
        account.channelId?.let {
            add(NavTarget(Symbols.Outlined.AccountCircle, stringResource(Res.string.account_my_channel), "/channel/$it", name))
        }
        add(NavTarget(Symbols.Outlined.History, stringResource(Res.string.account_watch_history), "/feed/history", null))
        add(NavTarget(Symbols.Outlined.Schedule, stringResource(Res.string.account_watch_later), "/playlist?list=WL", null))
        add(NavTarget(Symbols.Outlined.ThumbUp, stringResource(Res.string.account_liked_videos), "/playlist?list=LL", null))
        add(NavTarget(Symbols.Outlined.Subscriptions, stringResource(Res.string.account_subscriptions), "/feed/subscriptions", null))
    }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SegmentedList(Modifier.fillMaxWidth()) { AccountTile(account, onSignOut, onSwitchAccount) }
        SegmentedList(Modifier.fillMaxWidth()) {
            navRows.forEach { target ->
                ListTile(target.label, icon = target.icon, trailing = { ListTileChevron() }) {
                    onDeeplink?.invoke(target.url, target.seedTitle ?: target.label)
                }
            }
        }
    }
}

private class NavTarget(
    val icon: ImageVector,
    val label: String,
    val url: String,
    /** Seeds the opened page's header while it loads (the account name for My channel). */
    val seedTitle: String?,
)

@Composable
private fun BoxScope.AccountAvatarFallback(name: String?) {
    Box(
        Modifier.matchParentSize().background(MaterialTheme.colorScheme.primary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val initial = name?.firstOrNull()?.uppercaseChar()
        if (initial != null) {
            Text(initial.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimary)
        } else {
            Icon(Symbols.Filled.Person, null, tint = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

@Composable
private fun AccountTile(account: YtAccountInfo, onSignOut: () -> Unit, onSwitchAccount: () -> Unit) {
    ListTile(
        account.name.orEmpty(),
        supporting = account.email ?: account.handle,
        lead = {
            Box(Modifier.size(48.dp).a11ySilent()) {
                // The disc only backs the fallback: under the photo its AA edge bleeds through as a dark ring.
                val fallback: @Composable BoxScope.() -> Unit = { AccountAvatarFallback(account.name) }
                if (account.thumbs.isNotEmpty()) ThumbImage(account.thumbs, CircleShape, fallback) else fallback()
            }
        },
        trailing = {
            MoreMenu(
                ItemActions(
                    buildList {
                        if (platformUsesTouch) {
                            add(MenuEntry(stringResource(Res.string.account_switch), MenuIcons.SwitchAccount, onSwitchAccount))
                        }
                        add(MenuEntry(stringResource(Res.string.account_sign_out), MenuIcons.SignOut, onSignOut))
                    },
                ),
                inFocusableItem = false,
            )
        },
    )
}
