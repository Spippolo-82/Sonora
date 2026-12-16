package io.ymusic.ui

import androidx.compose.ui.graphics.vector.ImageVector
import io.ymusic.ui.icons.Symbols

/** The icon of each menu command, so one command looks the same in every menu and sheet. */
internal object MenuIcons {
    val Play: ImageVector get() = Symbols.Default.PlayArrow
    val PlayFromBeginning: ImageVector get() = Symbols.Default.Replay
    val PlayNext: ImageVector get() = Symbols.AutoMirrored.Filled.PlaylistPlay
    val AddToQueue: ImageVector get() = Symbols.AutoMirrored.Outlined.QueueMusic
    val Radio: ImageVector get() = Symbols.Outlined.Radio
    val AddToPlaylist: ImageVector get() = Symbols.AutoMirrored.Outlined.PlaylistAdd
    val QuickAddToPlaylist: ImageVector get() = Symbols.Outlined.LibraryAdd
    val RemoveFromPlaylist: ImageVector get() = Symbols.Default.PlaylistRemove
    val Remove: ImageVector get() = Symbols.Outlined.RemoveCircleOutline
    val Delete: ImageVector get() = Symbols.Outlined.DeleteOutline
    val Rename: ImageVector get() = Symbols.Outlined.Edit
    val Edit: ImageVector get() = Symbols.Default.Tune
    val EditTags: ImageVector get() = Symbols.Outlined.Edit
    val GoToArtist: ImageVector get() = Symbols.Outlined.Person
    val GoToAlbum: ImageVector get() = Symbols.Outlined.Album
    val ShowInFolder: ImageVector get() = Symbols.Outlined.Folder
    val RevealInFileManager: ImageVector get() = Symbols.AutoMirrored.Outlined.OpenInNew
    val Download: ImageVector get() = Symbols.Default.Download
    val QuickDownload: ImageVector get() = Symbols.Outlined.FileDownload
    val DownloadLocation: ImageVector get() = Symbols.Default.SdStorage
    val Share: ImageVector get() = Symbols.Outlined.Share
    val CopyLink: ImageVector get() = Symbols.Outlined.Link
    val Select: ImageVector get() = Symbols.Outlined.CheckCircle
    val Subscribe: ImageVector get() = Symbols.Outlined.Subscriptions
    val Unsubscribe: ImageVector get() = Symbols.Outlined.RemoveCircleOutline
    val Include: ImageVector get() = Symbols.Outlined.Visibility
    val Exclude: ImageVector get() = Symbols.Outlined.VisibilityOff
    val Retry: ImageVector get() = Symbols.Default.Refresh
    val Info: ImageVector get() = Symbols.Outlined.Info
    val Pause: ImageVector get() = Symbols.Filled.Pause
    val Resume: ImageVector get() = Symbols.Default.PlayArrow
    val Cancel: ImageVector get() = Symbols.Outlined.Close
    val OtherFormat: ImageVector get() = Symbols.Outlined.HighQuality
    val RevealInLibrary: ImageVector get() = Symbols.Outlined.LibraryMusic
    val SwitchAccount: ImageVector get() = Symbols.Outlined.AccountCircle
    val SignOut: ImageVector get() = Symbols.AutoMirrored.Outlined.Logout
    val Import: ImageVector get() = Symbols.Default.Download
    val Backup: ImageVector get() = Symbols.Outlined.Upload
    val Restore: ImageVector get() = Symbols.Default.Restore
}
