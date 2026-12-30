package io.nekohasekai.sagernet.group

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.InetAddress

/**
 * Patch 55 (upstream 4e2c061d): a subscription served from this device (127.0.0.0/8,
 * localhost, ::1 — e.g. a local bridge app) is always fetched locally and directly. It never
 * needs the proxy, never triggers the cleartext/proxy warning and never goes through external
 * DNS or socket protect. Every other subscription keeps the normal update-mode rules.
 */
internal fun isLoopbackSubscriptionUrl(link: String?): Boolean {
    val raw = link?.trim().orEmpty()
    if (raw.isEmpty()) return false
    val host = raw.toHttpUrlOrNull()?.host?.trimEnd('.')?.lowercase() ?: return false
    if (host == "localhost" || host == "::1") return true
    val parts = host.split('.')
    if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) {
        return parts[0].toInt() == 127
    }
    if (host.contains(':')) {
        return runCatching { InetAddress.getByName(host).isLoopbackAddress }.getOrDefault(false)
    }
    return false
}
