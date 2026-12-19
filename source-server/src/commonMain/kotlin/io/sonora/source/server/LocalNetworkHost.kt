package io.sonora.source.server

/** Whether [host] names a machine on the user's own network: a private or loopback address, or a name no public DNS serves. */
internal fun isLocalNetworkHost(host: String): Boolean {
    val name = host.trim().trim('[', ']').lowercase().removePrefix("::ffff:")
    if (name.isEmpty()) return false
    val octets = name.split('.').map { it.toIntOrNull()?.takeIf { n -> n in 0..255 } }
    if (octets.size == 4 && octets.all { it != null }) {
        val (a, b) = octets.map { it!! }
        return a == 10 || a == 127 || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 169 && b == 254) || (a == 100 && b in 64..127)
    }
    if (':' in name) return name == "::1" || name.startsWith("fc") || name.startsWith("fd") || name.startsWith("fe80:")
    return '.' !in name || LOCAL_SUFFIXES.any { name.endsWith(it) }
}

/** Names a home router or a private overlay network serves; a Tailscale name is reached through its own encryption. */
private val LOCAL_SUFFIXES = listOf(".local", ".lan", ".home", ".internal", ".home.arpa", ".localdomain", ".fritz.box", ".ts.net")
