package io.ltr8.internet;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A host name or an IP address, each member keeping its own equality. */
class HostTest {

    private static String refused(String text) {
        return assertThrows(HostSyntaxException.class, () -> HostFormat.STANDARD.readHost(text)).getMessage();
    }

    @Test
    void theThreeMembers() {
        assertInstanceOf(HostName.class, HostFormat.STANDARD.readHost("localhost"));
        assertEquals("127.0.0.1", HostFormat.STANDARD.readHost("127.0.0.1").text());
        assertEquals("::1", HostFormat.STANDARD.readHost("::1").text());
    }

    @Test
    void anIpv6AddressComparesByItsOctets() {
        assertEquals(HostFormat.STANDARD.readHost("::1"), HostFormat.STANDARD.readHost("0:0:0:0:0:0:0:1"));
        assertEquals("::1", HostFormat.STANDARD.readHost("0:0:0:0:0:0:0:1").text());
    }

    @Test
    void bracketsAreASecondSpellingWrittenBackBare() {
        assertEquals(HostFormat.STANDARD.readHost("::1"), HostFormat.STANDARD.readHost("[::1]"));
        assertEquals("::1", HostFormat.STANDARD.readHost("[::1]").text());
    }

    @Test
    void theFamiliesNeverMeet() {
        assertNotEquals(HostFormat.STANDARD.readHost("127.0.0.1"), HostFormat.STANDARD.readHost("::ffff:127.0.0.1"));
        assertNotEquals(HostFormat.STANDARD.readHost("localhost"), HostFormat.STANDARD.readHost("127.0.0.1"));
    }

    @Test
    void aNameComparesByName() {
        assertEquals(HostFormat.STANDARD.readHost("xn--bcher-kva.example"),
                HostFormat.STANDARD.readHost("b\u00FCcher.example"));
    }

    @Test
    void refusals() {
        assertTrue(refused("fe80::1%eth0").contains("zone identifier"));
        assertTrue(refused("[fe80::1%25eth0]").contains("zone identifier"));
        assertTrue(refused("[::1").contains("IPv6"));
        assertTrue(refused("1::2::3").contains("IPv6"));
        assertTrue(refused("256.0.0.1").contains("IPv4"));
        assertTrue(refused("_bad.example").contains("other than a letter, a digit and a hyphen"));
    }
}
