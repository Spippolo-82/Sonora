package io.ymusic.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ymusic.dynamicengine.yt.ytLoginStatus
import io.ymusic.ui.connect.Backup
import io.ymusic.ui.connect.BackupCipher
import io.ymusic.ui.connect.BackupFile
import io.ymusic.ui.connect.InvalidBackupException
import io.ymusic.ui.connect.WrongBackupPasswordException
import io.ymusic.ui.connect.backupCipher
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.backup_choose_file
import io.ymusic.ui.resources.backup_export
import io.ymusic.ui.resources.backup_export_hint
import io.ymusic.ui.resources.backup_invalid
import io.ymusic.ui.resources.backup_password
import io.ymusic.ui.resources.backup_password_hint
import io.ymusic.ui.resources.backup_password_mismatch
import io.ymusic.ui.resources.backup_password_repeat
import io.ymusic.ui.resources.backup_password_short
import io.ymusic.ui.resources.backup_pick
import io.ymusic.ui.resources.backup_restore
import io.ymusic.ui.resources.backup_restore_action
import io.ymusic.ui.resources.backup_restore_hint
import io.ymusic.ui.resources.backup_restore_password_hint
import io.ymusic.ui.resources.backup_restore_pick_hint
import io.ymusic.ui.resources.backup_restored
import io.ymusic.ui.resources.backup_restored_from
import io.ymusic.ui.resources.backup_save
import io.ymusic.ui.resources.backup_saved
import io.ymusic.ui.resources.backup_saved_hint
import io.ymusic.ui.resources.backup_unlock_hint
import io.ymusic.ui.resources.backup_working
import io.ymusic.ui.resources.backup_wrong_password
import io.ymusic.ui.resources.backup_youtube_failed
import io.ymusic.ui.resources.cd_close
import io.ymusic.ui.resources.dialog_cancel
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import okio.buffer
import okio.use
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.errorCode
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

private const val MIN_PASSWORD = 8

/** Sources and accounts › Backup: save the accounts and settings to a password-sealed file, or restore one. */
@Composable
internal fun BackupRows(graph: AppGraph, signedIn: Boolean) {
    val cipher = backupCipher ?: return
    var exporting by remember { mutableStateOf(false) }
    var restoring by remember { mutableStateOf(false) }
    if (graph.createDocument != null) {
        SettingsLinkRow(Res.string.backup_export, Res.string.backup_export_hint) { exporting = true }
    }
    if (graph.openDocument != null) {
        SettingsLinkRow(Res.string.backup_restore, Res.string.backup_restore_hint) { restoring = true }
    }
    if (exporting) ExportBackupDialog(graph, cipher, signedIn) { exporting = false }
    if (restoring) RestoreBackupDialog(graph, cipher) { restoring = false }
}

@OptIn(ExperimentalTime::class)
@Composable
private fun ExportBackupDialog(graph: AppGraph, cipher: BackupCipher, signedIn: Boolean, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val log = remember(graph) { graph.logger?.fork("backup-export") }
    val picks = remember(graph) { AccountPicks(graph, signedIn) }
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scroll = rememberScrollState()

    suspend fun export() {
        error = null
        busy = true
        try {
            val accounts = picks.collect(graph, getString(Res.string.backup_unlock_hint)) { error = it } ?: return
            val now = Clock.System.now()
            val day = now.toLocalDateTime(TimeZone.currentSystemDefault()).date
            val sink = graph.createDocument!!("sonora-backup-$day.${BackupFile.EXTENSION}", BackupFile.MIME_TYPE) ?: return
            val text = withContext(Dispatchers.Default) { BackupFile.write(cipher, accounts, password, now.toEpochMilliseconds()) }
            withContext(Dispatchers.IO) { sink.buffer().use { it.writeUtf8(text) } }
            saved = true
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "exporting a backup failed", e)
            error = errorText(e.errorCode() ?: "E93004").load()
        } finally {
            busy = false
        }
    }

    val tooShort = password.length < MIN_PASSWORD
    val mismatch = repeat.isNotEmpty() && repeat != password
    ElevatedBarDialog(
        title = stringResource(Res.string.backup_export),
        onDismiss = onDismiss,
        canScrollBackward = scroll.canScrollBackward,
        canScrollForward = scroll.canScrollForward,
        buttons = {
            DialogSecondaryButton(stringResource(if (saved) Res.string.cd_close else Res.string.dialog_cancel), onClick = onDismiss)
        },
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(scroll).padding(vertical = DesignSpacing.Space16),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.Space8),
        ) {
            val inset = Modifier.padding(horizontal = DesignSpacing.DialogRowHorizontal)
            if (saved) {
                BackupMessage(stringResource(Res.string.backup_saved), inset)
                Hint(stringResource(Res.string.backup_saved_hint), inset)
                return@Column
            }
            BackupMessage(stringResource(Res.string.backup_pick), inset)
            AccountPickList(picks)
            Column(inset.padding(top = DesignSpacing.Space8), verticalArrangement = Arrangement.spacedBy(DesignSpacing.Space8)) {
                PasswordField(password, { password = it }, stringResource(Res.string.backup_password))
                PasswordField(repeat, { repeat = it }, stringResource(Res.string.backup_password_repeat))
                Hint(
                    stringResource(
                        when {
                            mismatch -> Res.string.backup_password_mismatch
                            tooShort -> Res.string.backup_password_short
                            else -> Res.string.backup_password_hint
                        },
                        MIN_PASSWORD,
                    ),
                    Modifier,
                )
                AccentButton(
                    stringResource(Res.string.backup_save),
                    enabled = !busy && picks.any && !tooShort && repeat == password,
                ) { scope.launch { export() } }
            }
            if (busy) Busy(stringResource(Res.string.backup_working), inset)
            error?.let { ErrorLine(it, inset) }
        }
    }
}

@OptIn(ExperimentalTime::class)
@Composable
private fun RestoreBackupDialog(graph: AppGraph, cipher: BackupCipher, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val log = remember(graph) { graph.logger?.fork("backup-restore") }
    var text by remember { mutableStateOf<String?>(null) }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var restored by remember { mutableStateOf<Backup?>(null) }
    var youtubeFailed by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scroll = rememberScrollState()

    suspend fun guarded(what: String, block: suspend () -> Unit) {
        error = null
        busy = true
        try {
            block()
        } catch (c: CancellationException) {
            throw c
        } catch (e: WrongBackupPasswordException) {
            log?.log(Logger.Level.INFO, "$what: wrong password", e)
            error = getString(Res.string.backup_wrong_password)
        } catch (e: InvalidBackupException) {
            log?.log(Logger.Level.INFO, "$what: not a backup", e)
            error = getString(Res.string.backup_invalid)
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "$what failed", e)
            error = errorText(e.errorCode() ?: "E93005").load()
        } finally {
            busy = false
        }
    }

    suspend fun pick() = guarded("reading a backup file") {
        val source = graph.openDocument!!(listOf(BackupFile.MIME_TYPE, "application/json", "text/plain")) ?: return@guarded
        text = withContext(Dispatchers.IO) { source.buffer().use { it.readUtf8() } }
    }

    suspend fun restore() = guarded("restoring a backup") {
        val backup = withContext(Dispatchers.Default) { BackupFile.read(cipher, text!!, password) }
        graph.playback.importAccounts(backup.accounts.copy(youtube = emptyList()))
        if (backup.accounts.youtube.isNotEmpty()) {
            val import = graph.importSessionCookies
            youtubeFailed = import == null || !backup.accounts.youtube.looksSignedIn() || run {
                import(backup.accounts.youtube)
                !graph.engines.ytLoginStatus()
            }
        }
        restored = backup
    }

    ElevatedBarDialog(
        title = stringResource(Res.string.backup_restore),
        onDismiss = onDismiss,
        canScrollBackward = scroll.canScrollBackward,
        canScrollForward = scroll.canScrollForward,
        buttons = {
            DialogSecondaryButton(stringResource(if (restored != null) Res.string.cd_close else Res.string.dialog_cancel), onClick = onDismiss)
        },
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(scroll).padding(vertical = DesignSpacing.Space16),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.Space8),
        ) {
            val inset = Modifier.padding(horizontal = DesignSpacing.DialogRowHorizontal)
            val done = restored
            when {
                done != null -> {
                    BackupMessage(stringResource(Res.string.backup_restored), inset)
                    if (done.createdAtMs > 0) {
                        Hint(stringResource(Res.string.backup_restored_from, formatBackupDate(done.createdAtMs)), inset)
                    }
                    if (youtubeFailed) ErrorLine(stringResource(Res.string.backup_youtube_failed), inset)
                }
                text == null -> {
                    Hint(stringResource(Res.string.backup_restore_pick_hint), inset)
                    Column(inset.padding(top = DesignSpacing.Space8)) {
                        AccentButton(stringResource(Res.string.backup_choose_file), enabled = !busy) { scope.launch { pick() } }
                    }
                }
                else -> {
                    Hint(stringResource(Res.string.backup_restore_password_hint), inset)
                    Column(inset.padding(top = DesignSpacing.Space8), verticalArrangement = Arrangement.spacedBy(DesignSpacing.Space8)) {
                        PasswordField(password, { password = it }, stringResource(Res.string.backup_password))
                        AccentButton(stringResource(Res.string.backup_restore_action), enabled = !busy && password.isNotEmpty()) {
                            scope.launch { restore() }
                        }
                    }
                }
            }
            if (busy) Busy(stringResource(Res.string.backup_working), inset)
            error?.let { ErrorLine(it, inset) }
        }
    }
}

@OptIn(ExperimentalTime::class)
private fun formatBackupDate(epochMs: Long): String {
    val at = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(TimeZone.currentSystemDefault())
    return "${at.date} ${formatTimeOfDay(epochMs)}"
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, label: String) {
    AppTextField(
        value,
        onChange,
        label,
        Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        visualTransformation = PasswordVisualTransformation(),
    )
}

@Composable
private fun BackupMessage(text: String, modifier: Modifier) {
    Text(text, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink), modifier = modifier)
}

@Composable
private fun Hint(text: String, modifier: Modifier) {
    Text(text, style = TextStyle(fontSize = 13.sp, color = DesignColors.InkMuted), modifier = modifier)
}

@Composable
private fun ErrorLine(text: String, modifier: Modifier) {
    Text(text, style = TextStyle(fontSize = 13.sp, color = MaterialTheme.colorScheme.error), modifier = modifier)
}

@Composable
private fun Busy(text: String, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space8)) {
        CircularProgressIndicator(Modifier.size(18.dp), color = DesignColors.Accent, strokeWidth = 2.dp)
        Text(text, style = TextStyle(fontSize = 13.sp, color = DesignColors.InkMuted))
    }
}
