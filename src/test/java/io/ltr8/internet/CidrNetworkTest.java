package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.internet.CidrSyntaxException.Reason;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** A CIDR network's text, read to a value of its family, and the value's containment. */
class CidrNetworkTest {

    private static final Inet4AddressFormat IPV4 = Inet4AddressFormat.STANDARD;
    private static final Inet6AddressFormat IPV6 = Inet6AddressFormat.STANDARD;

    @Test
    void aNetworkIsAValueWithContainment() {
        CidrInet4Network ten = CidrInet4Network.parse("10.0.0.0/8");
        assertEquals(ten, CidrInet4Network.parse("10.0.0.0/8"));
        assertTrue(ten.contains(CidrInet4Network.parse("10.1.0.0/16")));
        assertFalse(CidrInet4Network.parse("10.1.0.0/16").contains(ten));
        assertTrue(ten.hostBitsAreZero());
        assertFalse(CidrInet4Network.parse("10.1.0.0/8").hostBitsAreZero());
        assertEquals(CidrInet6Network.parse("2001:db8::/32"), CidrInet6Network.parse("2001:0db8:0000::/32"));
        assertEquals("2001:db8::/32", CidrInet6Network.parse("2001:0db8:0000::/32").text());
    }

    @Test
    void aNetworkContainsAnAddressOfItsFamily() {
        CidrInet4Network ten = CidrInet4Network.parse("10.0.0.0/8");
        assertTrue(ten.contains(IPV4.readInet4Address("10.255.0.1")));
        assertFalse(ten.contains(IPV4.readInet4Address("11.0.0.1")));
        CidrInet6Network documentation = CidrInet6Network.parse("2001:db8::/32");
        assertTrue(documentation.contains(IPV6.readInet6Address("2001:db8:ffff::1")));
        assertFalse(documentation.contains(IPV6.readInet6Address("2001:db9::1")));
        assertTrue(CidrInet6Network.parse("::ffff:0:0/96").contains(IPV6.readInet6Address("::ffff:192.0.2.1")));
    }

    /** Host bits are the value's question, not the text's. */
    @ParameterizedTest
    @ValueSource(strings = {"10.0.0.0/8", "0.0.0.0/0", "203.0.113.5/32", "192.0.2.128/25", "10.1.0.0/8"})
    void readsAnIpv4Network(String text) {
        assertEquals(text, CidrInet4Network.parse(text).text());
        assertEquals(CidrInet4Network.parse(text), CidrInet4Network.tryParse(text).orElseThrow());
        assertTrue(CidrInet4Network.isWellFormed(text));
    }

    @ParameterizedTest
    @ValueSource(strings = {"2001:db8::/32", "::/0", "fe80::/10", "::ffff:192.0.2.0/120",
        "2001:db8:abcd:1234:5678:9abc:def0:1/128", "2001:db8::1/32"})
    void readsAnIpv6Network(String text) {
        assertEquals(text, CidrInet6Network.parse(text).text());
        assertEquals(CidrInet6Network.parse(text), CidrInet6Network.tryParse(text).orElseThrow());
        assertTrue(CidrInet6Network.isWellFormed(text));
    }

    @ParameterizedTest
    @CsvSource(value = {
        "10.0.0.0       | SLASH              | 8",
        "''             | SLASH              | 0",
        "10.0.0.0/8/16  | SLASH              | 10",
        "10.0.0.0/      | PREFIX_LENGTH      | 9",
        "10.0.0.0/08    | PREFIX_LENGTH      | 10",
        "10.0.0.0/+8    | PREFIX_LENGTH      | 9",
        "10.0.0.0/ 8    | PREFIX_LENGTH      | 9",
        "10.0.0.0/8a    | PREFIX_LENGTH      | 10",
        "10.0.0.0/1000  | PREFIX_LENGTH      | 12",
        "10.0.0.0/33    | PREFIX_ABOVE_WIDTH | 9",
        "10.0.0.0/999   | PREFIX_ABOVE_WIDTH | 9",
        "10.0.0/999     | PREFIX_ABOVE_WIDTH | 7",
        "10.0.0/1000    | PREFIX_LENGTH      | 10",
        "10.0.0/8       | ADDRESS            | 6",
        "/8             | ADDRESS            | 0",
        "0177.0.0.0/8   | ADDRESS            | 1",
        "2001:db8::/32  | ADDRESS            | 3"}, delimiter = '|')
    void refusesTextNotAnIpv4Network(String text, Reason reason, int index) {
        CidrSyntaxException thrown = assertThrows(CidrSyntaxException.class, () -> CidrInet4Network.parse(text));
        assertEquals(reason, thrown.reason(), text);
        assertEquals(index, thrown.index(), text);
        assertTrue(CidrInet4Network.tryParse(text).isEmpty());
        assertFalse(CidrInet4Network.isWellFormed(text));
        assertTrue(CidrInet4NetworkFormat.STANDARD.tryReadCidrInet4Network(text).isEmpty());
    }

    @ParameterizedTest
    @CsvSource(value = {
        "2001:db8::        | SLASH              | 10",
        "2001:db8::/32/48  | SLASH              | 13",
        "2001:db8::/032    | PREFIX_LENGTH      | 12",
        "2001:db8::/1000   | PREFIX_LENGTH      | 14",
        "2001:db8::/129    | PREFIX_ABOVE_WIDTH | 11",
        "2001:db8::/999    | PREFIX_ABOVE_WIDTH | 11",
        "2001:db8:::/32    | ADDRESS            | 10",
        "fe80::1%eth0/64   | ADDRESS            | 7",
        "10.0.0.0/8        | ADDRESS            | 2"}, delimiter = '|')
    void refusesTextNotAnIpv6Network(String text, Reason reason, int index) {
        CidrSyntaxException thrown = assertThrows(CidrSyntaxException.class, () -> CidrInet6Network.parse(text));
        assertEquals(reason, thrown.reason(), text);
        assertEquals(index, thrown.index(), text);
        assertTrue(CidrInet6Network.tryParse(text).isEmpty());
        assertFalse(CidrInet6Network.isWellFormed(text));
    }

    /** The prefix length's text runs from the index to the end, which is how a caller quotes it. */
    @Test
    void anOverlongPrefixLengthIsTheTextFromTheIndex() {
        CidrSyntaxException thrown =
                assertThrows(CidrSyntaxException.class, () -> CidrInet4Network.parse("10.0.0/999"));
        assertEquals("999", "10.0.0/999".substring(thrown.index()));
    }

    @Test
    void anAddressRefusalCarriesTheAddressReasonAsItsCause() {
        CidrSyntaxException thrown =
                assertThrows(CidrSyntaxException.class, () -> CidrInet4Network.parse("0177.0.0.0/8"));
        InternetAddressSyntaxException cause = assertInstanceOf(InternetAddressSyntaxException.class, thrown.getCause());
        assertEquals(InternetAddressSyntaxException.Reason.LEADING_ZERO, cause.reason());
        assertEquals(1, cause.index());
        assertNull(assertThrows(CidrSyntaxException.class, () -> CidrInet4Network.parse("10.0.0.0/33")).getCause());
    }

    @Test
    void nullIsRefusedAtEntry() {
        assertThrows(NullPointerException.class, () -> CidrInet4Network.parse(null));
        assertThrows(NullPointerException.class, () -> CidrInet6Network.tryParse(null));
        assertThrows(NullPointerException.class, () -> CidrInet6Network.isWellFormed(null));
    }

    /** Halving masks first: a host bit of the network is in neither half, which would otherwise repeat it. */
    @ParameterizedTest
    @CsvSource({
        "10.1.2.3/8, 10.0.0.0/9, 10.128.0.0/9",
        "10.128.0.0/8, 10.0.0.0/9, 10.128.0.0/9",
        "255.255.255.255/0, 0.0.0.0/1, 128.0.0.0/1",
        "192.0.2.255/31, 192.0.2.254/32, 192.0.2.255/32",
        "::1/127, ::/128, ::1/128",
        "2001:db8::1/32, 2001:db8::/33, 2001:db8:8000::/33",
        "ffff:ffff:ffff:ffff:ffff:ffff:ffff:ffff/0, ::/1, 8000::/1",
    })
    void theHalvesAreOfTheNetworksBlockLowerFirst(String network, String lower, String upper) {
        assertEquals(List.of(network(lower), network(upper)), network(network).halves());
    }

    @ParameterizedTest
    @ValueSource(strings = {"10.1.2.3/8", "255.255.255.255/0", "0.0.0.0/0", "192.0.2.128/25", "203.0.113.5/32",
        "::1/0", "2001:db8::1/32", "ffff:ffff:ffff:ffff:ffff:ffff:ffff:ffff/0", "::/0", "2001:db8:ab:cd:ef::7/64"})
    void atEveryLengthShortOfTheWidthTheHalvesAreTheMaskedNetworkSplitAtOneMoreBit(String text) {
        byte[] octets = network(text).prefix();
        for (int length = 0; length < octets.length * 8; length++) {
            CidrNetwork network = CidrNetwork.of(octets, length);
            byte[] masked = octets.clone();
            for (int bit = length; bit < masked.length * 8; bit++) {
                masked[bit / 8] &= (byte) ~(0x80 >> (bit % 8));
            }
            byte[] withBit = masked.clone();
            withBit[length / 8] |= (byte) (0x80 >> (length % 8));
            List<CidrNetwork> halves = network.halves();
            String at = network.text();
            assertEquals(CidrNetwork.of(masked, length + 1), halves.get(0), at);
            assertEquals(CidrNetwork.of(withBit, length + 1), halves.get(1), at);
            assertNotEquals(halves.get(0), halves.get(1), at);
            assertTrue(network.contains(halves.get(0)), at);
            assertTrue(network.contains(halves.get(1)), at);
        }
        CidrNetwork single = CidrNetwork.of(octets, octets.length * 8);
        assertThrows(IllegalStateException.class, single::halves);
    }

    private static CidrNetwork network(String text) {
        return text.indexOf(':') < 0 ? CidrInet4Network.parse(text) : CidrInet6Network.parse(text);
    }
}
