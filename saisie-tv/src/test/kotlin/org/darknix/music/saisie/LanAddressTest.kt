package org.darknix.music.saisie

import java.net.Inet4Address
import java.net.InetAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Adresses écrites en octets : aucune ne vient d'un réseau réel. */
private fun ip(
    a: Int,
    b: Int,
    c: Int,
    d: Int,
): InetAddress = InetAddress.getByAddress(byteArrayOf(a.toByte(), b.toByte(), c.toByte(), d.toByte()))

private fun card(
    name: String,
    address: InetAddress,
    prefix: Int = 24,
    isUp: Boolean = true,
    isLoopback: Boolean = false,
    isPointToPoint: Boolean = false,
    isVirtual: Boolean = false,
) = NetworkCandidate(name, isUp, isLoopback, isPointToPoint, isVirtual, listOf(address to prefix))

private fun chosen(vararg cards: NetworkCandidate) = selectLanAddresses(cards.toList()).map { it.address }

class LanAddressTest {
    @Test
    fun privateRangesAreAccepted() {
        for (address in listOf(ip(10, 0, 0, 2), ip(172, 16, 0, 2), ip(172, 31, 255, 2), ip(192, 168, 0, 2))) {
            assertEquals(listOf(address), chosen(card("eth0", address)))
        }
    }

    @Test
    fun nonLocalAddressesAreRefused() {
        val refused =
            listOf(
                ip(0, 0, 0, 0),
                ip(127, 0, 0, 1),
                // Adresses publiques réservées à la documentation.
                ip(192, 0, 2, 1),
                ip(203, 0, 113, 1),
                // Partagée par les opérateurs.
                ip(100, 64, 0, 1),
                // Attribuée sans réseau.
                ip(169, 254, 1, 1),
                ip(172, 32, 0, 1),
                InetAddress.getByAddress(ByteArray(16).also { it[0] = 0xfd.toByte() }),
            )
        for (address in refused) assertEquals(emptyList<Inet4Address>(), chosen(card("eth0", address)))
    }

    @Test
    fun unusableInterfacesAreRefused() {
        val address = ip(192, 168, 0, 2)

        assertEquals(emptyList(), chosen(card("eth0", address, isUp = false)))
        assertEquals(emptyList(), chosen(card("eth0", address, isLoopback = true)))
        assertEquals(emptyList(), chosen(card("eth0", address, isPointToPoint = true)))
        assertEquals(emptyList(), chosen(card("eth0", address, isVirtual = true)))
        val tunnels = listOf("tun0", "tap0", "ppp0", "wg0", "rmnet0", "p2p-wlan0-0", "docker0", "br-1a2b", "veth1")
        for (name in tunnels) assertEquals(emptyList(), chosen(card(name, address)), name)
    }

    @Test
    fun noNetworkGivesNoAddress() {
        assertEquals(emptyList(), selectLanAddresses(emptyList()))
    }

    @Test
    fun cableComesBeforeWifiThenTheRest() {
        val cable = ip(192, 168, 0, 2)
        val wifi = ip(192, 168, 1, 2)
        val secondWifi = ip(192, 168, 2, 2)
        val other = ip(10, 0, 0, 2)

        val order = chosen(card("ap0", other), card("wlan1", secondWifi), card("wlan0", wifi), card("eth0", cable))

        assertEquals(listOf(cable, wifi, secondWifi, other), order)
    }

    @Test
    fun onlyTheSameSubnetIsContained() {
        val address = selectLanAddresses(listOf(card("eth0", ip(192, 168, 4, 2), prefix = 22))).single()

        assertTrue(address.contains(ip(192, 168, 7, 200)))
        assertFalse(address.contains(ip(192, 168, 8, 1)))
        assertFalse(address.contains(ip(203, 0, 113, 1)))
        assertFalse(address.contains(InetAddress.getByAddress(ByteArray(16))))
    }

    /** Certains appareils annoncent un préfixe absurde, qui laisserait entrer n'importe quelle adresse. */
    @Test
    fun absurdPrefixesAreReplaced() {
        for (prefix in listOf(-1, 0, 7, 33)) {
            val address = selectLanAddresses(listOf(card("eth0", ip(192, 168, 0, 2), prefix))).single()

            assertEquals(24, address.prefixLength, "préfixe $prefix")
        }
    }

    @Test
    fun theSystemListOnlyHoldsPrivateAddresses() {
        assertTrue(lanAddresses().all { it.address.isSiteLocalAddress })
    }
}
