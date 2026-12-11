package de.scriptknight.drollery.core

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

enum class AddressProblem { EMPTY, NOT_AN_ADDRESS, NEEDS_HTTPS }

sealed interface Address {
    data class Ok(val url: String) : Address
    data class Bad(val problem: AddressProblem) : Address
}

/**
 * The server address as someone typed it, made tidy. The API key travels with every request, so it has to be https;
 * plain http is only for a server in your own network. An address typed without either gets https, or http when local.
 */
fun normalizeServer(input: String): Address {
    val text = input.trim()
    if (text.isEmpty()) return Address.Bad(AddressProblem.EMPTY)
    val typed = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(text)
    var url = (if (typed) text else "http://$text").toHttpUrlOrNull() ?: return Address.Bad(AddressProblem.NOT_AN_ADDRESS)
    if (!typed && !isLocalHost(url.host)) url = "https://$text".toHttpUrlOrNull() ?: return Address.Bad(AddressProblem.NOT_AN_ADDRESS)
    if (url.username.isNotEmpty() || url.password.isNotEmpty()) return Address.Bad(AddressProblem.NOT_AN_ADDRESS)
    if (!url.isHttps && !isLocalHost(url.host)) return Address.Bad(AddressProblem.NEEDS_HTTPS)
    return Address.Ok(url.newBuilder().query(null).fragment(null).build().toString().trimEnd('/'))
}

/** True for a name or address that only means something inside your own network, or on this device. */
fun isLocalHost(host: String): Boolean {
    val h = host.lowercase().removeSuffix(".").removePrefix("[").removeSuffix("]")
    if (':' in h) return h == "::1" || Regex("^(f[cd][0-9a-f]{2}|fe[89ab][0-9a-f]):.*").matches(h)
    val ip = Regex("^(\\d+)\\.(\\d+)\\.\\d+\\.\\d+$").find(h)
    if (ip != null) {
        val a = ip.groupValues[1].toInt()
        val b = ip.groupValues[2].toInt()
        return a == 10 || a == 127 || (a == 192 && b == 168) || (a == 172 && b in 16..31) || (a == 169 && b == 254) ||
            (a == 100 && b in 64..127)                      // shared address space, which Tailscale uses
    }
    return '.' !in h || Regex(".*\\.(localhost|local|lan|internal|home\\.arpa|fritz\\.box)$").matches(h)
}
