package io.ymusic.logstore

/** Masks credentials in a log line: secret URL query values, user:password@ in URLs, auth headers and tokens. */
internal object Redaction {
    private const val MASK = "***"

    private val queryParam = Regex(
        """([?&](?:u|t|s|p|password|pass|passwd|token|access_token|refresh_token|api_key|apikey|key|sig|signature|authtoken|x-plex-token|x-emby-token)=)[^&\s"'#<>]+""",
        RegexOption.IGNORE_CASE,
    )
    private val userInfo = Regex("""\b([a-z][a-z0-9+.-]*://)[^/\s:@]+:[^/\s@]+@""", RegexOption.IGNORE_CASE)
    private val authHeader = Regex(
        """((?:authorization|x-plex-token|x-emby-token|x-mediabrowser-token|cookie)["']?\s*[:=]\s*["']?)(?:(bearer|basic|mediabrowser)\s+)?[^\r\n"',]+""",
        RegexOption.IGNORE_CASE,
    )
    private val tokenField = Regex("""(\btoken\s*=\s*")[^"]*(")""", RegexOption.IGNORE_CASE)

    fun redact(text: String): String {
        if (text.isEmpty()) return text
        var out = queryParam.replace(text) { it.groupValues[1] + MASK }
        out = userInfo.replace(out) { it.groupValues[1] + MASK + "@" }
        out = tokenField.replace(out) { it.groupValues[1] + MASK + it.groupValues[2] }
        out = authHeader.replace(out) { m ->
            val scheme = m.groupValues[2]
            m.groupValues[1] + (if (scheme.isEmpty()) "" else "$scheme ") + MASK
        }
        return out
    }
}
