package io.ymusic.ui

import androidx.compose.ui.text.intl.Locale

/**
 * A new GitHub issue with the app version, the device and the language filled in, under room for the
 * user's own words; no logs, no ids. English keys whatever the UI language, so every report reads the same.
 */
internal fun reportProblemUrl(graph: AppGraph, issueUrl: String): String {
    val app = listOfNotNull(
        "Sonora" + (graph.appVersionName?.let { name -> " $name" + (graph.appVersionCode?.let { " ($it)" } ?: "") } ?: ""),
        graph.platformInfo,
    ).joinToString(" · ")
    val info = "```\nApp: $app\nLanguage: ${Locale.current.toLanguageTag()}\n```"
    return "$issueUrl${if ('?' in issueUrl) '&' else '?'}body=${percentEncode("\n\n---\n$info")}"
}

/** Every byte but RFC 3986 unreserved — `+` stays encoded, which form decoders would read as a space. */
internal fun percentEncode(value: String): String = buildString {
    for (byte in value.encodeToByteArray()) {
        val code = byte.toInt() and 0xFF
        val char = code.toChar()
        if (char in 'A'..'Z' || char in 'a'..'z' || char in '0'..'9' || char in "-._~") {
            append(char)
        } else {
            append('%')
            append(HEX[code shr 4])
            append(HEX[code and 0x0F])
        }
    }
}

private const val HEX = "0123456789ABCDEF"
