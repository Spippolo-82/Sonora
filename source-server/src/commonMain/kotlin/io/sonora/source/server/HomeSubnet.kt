package io.sonora.source.server

/** An IPv4 network written as `192.168.1.0/24`, the other kind of home network a server account can name. */
internal class HomeSubnet private constructor(private val network: Int, private val prefix: Int) {
    operator fun contains(address: String): Boolean = ipv4(address)?.let { it and mask(prefix) == network } == true

    override fun toString(): String = "${dotted(network)}/$prefix"

    companion object {
        fun parse(text: String): HomeSubnet? {
            val parts = text.trim().split('/')
            if (parts.size != 2) return null
            val prefix = parts[1].toIntOrNull()?.takeIf { it in 0..32 } ?: return null
            return ipv4(parts[0])?.let { of(it, prefix) }
        }

        /** The network [address] (with its [prefix] length) sits in. */
        fun around(address: String, prefix: Int): HomeSubnet? = prefix.takeIf { it in 0..32 }?.let { p -> ipv4(address)?.let { of(it, p) } }

        private fun of(address: Int, prefix: Int) = HomeSubnet(address and mask(prefix), prefix)

        private fun mask(prefix: Int): Int = if (prefix == 0) 0 else -1 shl (32 - prefix)

        private fun ipv4(text: String): Int? {
            val octets = text.trim().split('.')
            if (octets.size != 4) return null
            return octets.fold(0) { acc, octet ->
                val value = octet.toIntOrNull()?.takeIf { it in 0..255 && octet.length <= 3 } ?: return null
                acc shl 8 or value
            }
        }

        private fun dotted(value: Int) = (3 downTo 0).joinToString(".") { ((value ushr (it * 8)) and 0xFF).toString() }
    }
}

/** The subnet of the device's first IPv4 address on the active network, as the form offers it. */
internal fun currentHomeSubnet(): HomeSubnet? = HomeNetwork.localAddresses().firstNotNullOfOrNull { (address, prefix) -> HomeSubnet.around(address, prefix) }
