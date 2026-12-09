package com.example.nanolink.canvas

import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException

/** Canvas accepts numeric LAN destinations only. Never resolve a supplied hostname. */
internal fun localCanvasHost(input: String): String? {
    val host = input.trim().removeSurrounding("[", "]")
    if (':' in host) {
        if (!IPV6_LITERAL.matches(host)) return null
        val address = try {
            // A name containing a colon is parsed as an IPv6 literal by InetAddress.
            InetAddress.getByName(host) as? Inet6Address ?: return null
        } catch (_: UnknownHostException) {
            return null
        }
        // Unique-local IPv6. Link-local IPv6 would require an interface scope.
        return address.hostAddress.takeIf { address.address[0].toInt() and 0xfe == 0xfc }
    }

    val parts = host.split('.')
    if (parts.size != 4 || parts.any { !IPV4_OCTET.matches(it) }) return null
    val octets = parts.map(String::toInt)
    if (octets.any { it > 255 }) return null
    val (first, second) = octets
    val local = first == 10 ||
        (first == 172 && second in 16..31) ||
        (first == 192 && second == 168) ||
        (first == 169 && second == 254)
    return host.takeIf { local && !input.trim().startsWith('[') }
}

private val IPV4_OCTET = Regex("0|[1-9][0-9]{0,2}")
private val IPV6_LITERAL = Regex("[0-9a-fA-F:]{2,39}")
