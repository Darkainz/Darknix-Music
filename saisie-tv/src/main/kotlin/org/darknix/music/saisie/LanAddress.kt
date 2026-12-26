package org.darknix.music.saisie

import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketException

/**
 * Une adresse IPv4 de l'appareil sur un réseau local, avec la taille de son sous-réseau. Seul [lanAddresses]
 * en fabrique : le serveur ne peut pas être ouvert ailleurs.
 */
class LanAddress internal constructor(
    val address: Inet4Address,
    val prefixLength: Int,
) {
    /** [other] est-il sur le même sous-réseau ? */
    fun contains(other: InetAddress): Boolean {
        if (other !is Inet4Address) return false
        val mask = -1 shl (Int.SIZE_BITS - prefixLength)
        return other.bits() and mask == address.bits() and mask
    }

    private fun Inet4Address.bits() = this.address.fold(0) { bits, byte -> (bits shl 8) or (byte.toInt() and 0xff) }
}

/**
 * Les adresses où un téléphone du même réseau peut joindre l'appareil : la meilleure d'abord (câble, puis
 * Wi-Fi). Liste vide : pas de réseau local, rien à ouvrir. Lit le système : à appeler hors du fil principal.
 */
fun lanAddresses(): List<LanAddress> =
    try {
        val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        selectLanAddresses(interfaces.mapNotNull { it.candidate() })
    } catch (e: SocketException) {
        emptyList()
    }

/** Ce qu'on lit d'une interface réseau. */
internal class NetworkCandidate(
    val name: String,
    val isUp: Boolean,
    val isLoopback: Boolean,
    val isPointToPoint: Boolean,
    val isVirtual: Boolean,
    /** Chaque adresse avec la longueur de son préfixe. */
    val addresses: List<Pair<InetAddress, Int>>,
)

internal fun selectLanAddresses(candidates: List<NetworkCandidate>): List<LanAddress> =
    candidates
        .filter { it.isUsable() }
        .sortedWith(compareBy<NetworkCandidate> { it.rank() }.thenBy { it.name })
        .flatMap { card ->
            card.addresses.mapNotNull { (address, prefix) ->
                // « Locale au site » : 10/8, 172.16/12 et 192.168/16, et elles seules en IPv4.
                if (address !is Inet4Address || !address.isSiteLocalAddress) return@mapNotNull null
                LanAddress(address, if (prefix in PREFIXES) prefix else DEFAULT_PREFIX)
            }
        }

private fun NetworkCandidate.isUsable() =
    isUp && !isLoopback && !isPointToPoint && !isVirtual && NOT_LAN.none { name.startsWith(it) }

private fun NetworkCandidate.rank() =
    when {
        name.startsWith("eth") -> 0
        name.startsWith("wlan") -> 1
        else -> 2
    }

private fun NetworkInterface.candidate(): NetworkCandidate? =
    try {
        NetworkCandidate(
            name,
            isUp,
            isLoopback,
            isPointToPoint,
            isVirtual,
            interfaceAddresses.mapNotNull { it?.address?.to(it.networkPrefixLength.toInt()) },
        )
    } catch (e: SocketException) {
        // Interface disparue entre-temps.
        null
    }

/** Tunnels, VPN, réseau mobile, Wi-Fi Direct et réseaux internes de conteneurs : le téléphone n'y est pas. */
private val NOT_LAN =
    listOf("tun", "tap", "ppp", "wg", "rmnet", "ccmni", "p2p", "dummy", "docker", "br-", "veth", "virbr")

private val PREFIXES = 8..32
private const val DEFAULT_PREFIX = 24
