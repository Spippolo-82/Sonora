package io.ymusic.ui.files

typealias EmbeddedPicture = io.sonora.core.spi.tags.EmbeddedPicture

typealias FileTags = io.sonora.core.spi.tags.FileTags

typealias RangeRead = io.sonora.core.spi.tags.RangeRead

internal fun String.audioExtension(): String = substringAfterLast('/').substringAfterLast('.', "").lowercase()

internal val AUDIO_EXTENSIONS = setOf("mp3", "flac", "ogg", "oga", "opus", "m4a", "mp4", "aac", "alac", "wav", "wma", "aiff", "aif")
