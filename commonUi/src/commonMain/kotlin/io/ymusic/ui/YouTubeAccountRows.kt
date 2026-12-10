package io.ymusic.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.ymusic.dynamicengine.yt.YtAccountInfo
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.account_sign_out
import io.ymusic.ui.resources.account_switch
import io.ymusic.ui.resources.dialog_cancel
import io.ymusic.ui.resources.settings_youtube_account
import io.ymusic.ui.resources.settings_youtube_sign_in
import io.ymusic.ui.resources.settings_youtube_sign_in_hint
import io.ymusic.ui.resources.settings_youtube_sign_out_body
import io.ymusic.ui.resources.settings_youtube_sign_out_title
import io.ymusic.ui.resources.settings_youtube_signed_in
import io.ymusic.ui.resources.settings_youtube_switch_hint
import org.jetbrains.compose.resources.stringResource

/** Signing in to YouTube, or the signed-in account with switch and sign out. */
@Composable
internal fun YouTubeAccountRows(
    signedIn: Boolean,
    account: YtAccountInfo?,
    onLogin: () -> Unit,
    onSwitchAccount: () -> Unit,
    onSignOut: () -> Unit,
) {
    if (!signedIn) {
        AccountRow(stringResource(Res.string.settings_youtube_sign_in), stringResource(Res.string.settings_youtube_sign_in_hint), onLogin)
        return
    }
    var confirmingSignOut by remember { mutableStateOf(false) }
    val name = account?.name ?: account?.handle ?: account?.email
    AccountRow(
        stringResource(Res.string.settings_youtube_account),
        name?.let { stringResource(Res.string.settings_youtube_signed_in, it) },
        onClick = null,
    )
    AccountRow(stringResource(Res.string.account_switch), stringResource(Res.string.settings_youtube_switch_hint), onSwitchAccount)
    AccountRow(stringResource(Res.string.account_sign_out), null) { confirmingSignOut = true }
    if (confirmingSignOut) {
        AppAlertDialog(
            onDismissRequest = { confirmingSignOut = false },
            title = { Text(stringResource(Res.string.settings_youtube_sign_out_title)) },
            text = { Text(stringResource(Res.string.settings_youtube_sign_out_body)) },
            dismissButton = { TextButton(onClick = { confirmingSignOut = false }) { Text(stringResource(Res.string.dialog_cancel)) } },
            confirmButton = {
                TextButton(onClick = {
                    confirmingSignOut = false
                    onSignOut()
                }) { Text(stringResource(Res.string.account_sign_out)) }
            },
        )
    }
}

@Composable
private fun AccountRow(title: String, hint: String?, onClick: (() -> Unit)?) {
    Column(
        Modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = DesignSpacing.SettingsRowHorizontal, vertical = DesignSpacing.SettingsRowVertical),
    ) {
        Text(title, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink))
        if (hint != null) {
            Text(hint, style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary), modifier = Modifier.padding(top = DesignSpacing.Space2))
        }
    }
}
