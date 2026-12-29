package io.nekohasekai.sagernet.utils

import android.net.LinkProperties
import android.net.NetworkCapabilities
import io.nekohasekai.sagernet.SagerNet
import libcore.Libcore
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

/**
 * Inspects the default physical underlying network's [LinkProperties] to determine whether
 * usable IPv4 and routable global-unicast IPv6 (2000::/3) exist, and synchronizes the live
 * IPv6 state to Go (`libcore`).
 */
object NetworkIPv6Detector {

    data class NetworkIpCapabilities(
        val hasIPv4: Boolean,
        val hasPublicIPv6: Boolean,
    )

    internal fun isPublicIPv6Address(addr: InetAddress): Boolean {
        if (addr !is Inet6Address) return false
        if (addr.isLoopbackAddress || addr.isLinkLocalAddress || addr.isSiteLocalAddress || addr.isMulticastAddress) {
            return false
        }
        val bytes = addr.address
        if (bytes.size != 16) return false
        val firstByte = bytes[0].toInt() and 0xFF
        // Exclude Unique Local Addresses (fc00::/7)
        if ((firstByte and 0xFE) == 0xFC) return false
        // Require global unicast prefix (2000::/3)
        return (firstByte and 0xE0) == 0x20
    }

    internal fun isUsableIPv4Address(addr: InetAddress): Boolean {
        return addr is Inet4Address &&
            !addr.isLoopbackAddress &&
            !addr.isLinkLocalAddress &&
            !addr.isMulticastAddress &&
            !addr.isAnyLocalAddress
    }

    internal fun normalizeIPv6Prefix64(addr: Inet6Address): String {
        val bytes = addr.address.copyOf()
        for (i in 8 until 16) {
            bytes[i] = 0
        }
        val prefixAddr = InetAddress.getByAddress(bytes).hostAddress
        return "$prefixAddr/64"
    }

    internal fun buildAddressSignature(addresses: Iterable<InetAddress?>): String {
        val usable = ArrayList<String>()
        for (addr in addresses) {
            if (addr == null) continue
            if (isUsableIPv4Address(addr)) {
                addr.hostAddress?.let { usable.add(it) }
            } else if (isPublicIPv6Address(addr)) {
                usable.add(normalizeIPv6Prefix64(addr as Inet6Address))
            }
        }
        return usable.distinct().sorted().joinToString(",")
    }

    fun buildAddressSignature(linkProperties: LinkProperties?): String {
        if (linkProperties == null) return ""
        return buildAddressSignature(linkProperties.linkAddresses.mapNotNull { it.address })
    }

    internal fun evaluateCapabilities(
        addresses: Collection<InetAddress>,
        hasRoutesInfo: Boolean,
        hasDefaultIPv6Route: Boolean,
    ): NetworkIpCapabilities {
        val hasIPv4 = addresses.any { isUsableIPv4Address(it) }
        val hasGlobalV6Addr = addresses.any { isPublicIPv6Address(it) }
        val hasPublicIPv6 = hasGlobalV6Addr && (!hasRoutesInfo || hasDefaultIPv6Route)
        return NetworkIpCapabilities(hasIPv4 = hasIPv4, hasPublicIPv6 = hasPublicIPv6)
    }

    fun inspectLinkProperties(lp: LinkProperties?): NetworkIpCapabilities {
        if (lp == null) {
            return NetworkIpCapabilities(hasIPv4 = true, hasPublicIPv6 = false)
        }
        val addresses = lp.linkAddresses.mapNotNull { it.address }
        val routes = lp.routes
        val hasRoutesInfo = routes.isNotEmpty()
        val hasDefaultIPv6Route = routes.any { route ->
            route.isDefaultRoute && route.destination?.address is Inet6Address
        }
        return evaluateCapabilities(
            addresses = addresses,
            hasRoutesInfo = hasRoutesInfo,
            hasDefaultIPv6Route = hasDefaultIPv6Route,
        )
    }

    /**
     * Whether [caps] describes a usable physical (non-VPN) data network. Mirrors the request
     * used by [DefaultNetworkListener] so both paths agree on what "the underlying network" is.
     */
    internal fun isPhysicalNetworkCapabilities(caps: NetworkCapabilities?): Boolean {
        if (caps == null) return false
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) return false
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return false
        return true
    }

    /**
     * Picks the capabilities that describe the device's physical IPv6 connectivity from a list of
     * candidate networks ordered preferred-first (validated networks before unvalidated ones).
     *
     * A candidate that actually carries global IPv6 wins, because wrongly reporting "no public
     * IPv6" makes the Go guard drop every AAAA answer on dns-direct and breaks IPv6-only nodes,
     * while wrongly reporting IPv6 only costs a failed dial that falls back to IPv4.
     */
    internal fun choosePhysicalCapabilities(
        candidates: List<NetworkIpCapabilities>,
    ): NetworkIpCapabilities? = candidates.firstOrNull { it.hasPublicIPv6 } ?: candidates.firstOrNull()

    fun inspectDefaultPhysicalNetwork(): NetworkIpCapabilities {
        val cm = SagerNet.connectivity
        // 1) The listener-provided underlying network is authoritative when it really is physical.
        //    While the VPN is up in the :main process it can be missing (or be the VPN itself),
        //    and blindly trusting it made every IPv6-only node's URL test fail permanently.
        val underlying = SagerNet.underlyingNetwork
        if (underlying != null) {
            val caps = runCatching { cm.getNetworkCapabilities(underlying) }.getOrNull()
            if (isPhysicalNetworkCapabilities(caps)) {
                val lp = runCatching { cm.getLinkProperties(underlying) }.getOrNull()
                return inspectLinkProperties(lp)
            }
        }

        // 2) Fall back to scanning every connected physical network, preferring validated ones
        //    (same approach as LocalResolverImpl.resolveUnderlyingNetwork()).
        val validated = ArrayList<NetworkIpCapabilities>()
        val unvalidated = ArrayList<NetworkIpCapabilities>()
        val networks = runCatching { cm.allNetworks }.getOrNull().orEmpty()
        for (network in networks) {
            val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull() ?: continue
            if (!isPhysicalNetworkCapabilities(caps)) continue
            val lp = runCatching { cm.getLinkProperties(network) }.getOrNull() ?: continue
            val inspected = inspectLinkProperties(lp)
            if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                validated.add(inspected)
            } else {
                unvalidated.add(inspected)
            }
        }
        return choosePhysicalCapabilities(validated + unvalidated)
            ?: NetworkIpCapabilities(hasIPv4 = true, hasPublicIPv6 = false)
    }

    @Volatile
    private var lastSyncedPublicIPv6: Boolean? = null

    fun syncToCore(lp: LinkProperties? = null): NetworkIpCapabilities {
        val caps = if (lp != null) inspectLinkProperties(lp) else inspectDefaultPhysicalNetwork()
        if (lastSyncedPublicIPv6 != caps.hasPublicIPv6) {
            runCatching { Libcore.setDirectNetworkIPv6Available(caps.hasPublicIPv6) }
                .onSuccess { lastSyncedPublicIPv6 = caps.hasPublicIPv6 }
        }
        return caps
    }
}
