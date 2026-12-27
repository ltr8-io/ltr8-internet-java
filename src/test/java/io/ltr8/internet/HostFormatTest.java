package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * {@link HostFormat}: what it writes reads back to the same host, and each form of a read answers as the read of the
 * whole text does.
 */
class HostFormatTest {

    private static final List<String> TEXTS = List.of("example.com", "Example.COM", "bücher.example", "192.0.2.1",
            "[2001:db8::1]", "2001:DB8::1", "::ffff:127.0.0.1", "[::1", "fe80::1%eth0", "1.2.3", "256.1.1.1",
            "[]", "a..b", "", "[192.0.2.1]");

    @Test
    void aWriteReadsBackToTheSameHost() {
        SplittableRandom random = new SplittableRandom(3986);
        for (int i = 0; i < 3_000; i++) {
            Host host = switch (random.nextInt(3)) {
                case 0 -> new Host.Address(InternetAddress.inet4Address(random.nextInt()));
                case 1 -> new Host.Address(InternetAddress.inet6Address(random.nextInt(3) == 0 ? 0 : random.nextLong(),
                        random.nextInt(3) == 0 ? 0xFFFF00000000L | random.nextInt() & 0xFFFFFFFFL : random.nextLong()));
                default -> HostNameFormat.STANDARD.readHostName("h" + Integer.toString(random.nextInt() >>> 1, 36)
                        + ".example");
            };
            StringBuilder sink = new StringBuilder();
            HostFormat.STANDARD.write(sink, host);
            assertEquals(host.text(), sink.toString(), "the format writes the host's canonical text");
            assertEquals(host, HostFormat.STANDARD.readHost(sink), sink.toString());
        }
        for (int i = 0; i < 1_000; i++) {
            int ipv4 = random.nextInt();
            long high = random.nextLong();
            long low = random.nextLong();
            StringBuilder four = new StringBuilder();
            HostFormat.STANDARD.write(four, ipv4);
            assertEquals(ipv4, (int) HostFormat.STANDARD.readValue(four, value(ipv4)));
            StringBuilder six = new StringBuilder();
            HostFormat.STANDARD.write(six, high, low);
            assertEquals(List.of(high, low), HostFormat.STANDARD.readValue(six, value(0)));
        }
    }

    private static HostValue<Object> value(int unused) {
        return HostValue.of((text, from, to, idn) -> text.subSequence(from, to).toString(), address -> address,
                (high, low) -> List.of(high, low));
    }

    @Test
    void aHostIsWrittenInItsMembersCanonicalText() {
        assertEquals("2001:db8::1", written(HostFormat.STANDARD.readHost("[2001:DB8:0::1]")), "unbracketed");
        assertEquals("::ffff:127.0.0.1", written(HostFormat.STANDARD.readHost("::FFFF:7f00:1")));
        assertEquals("bücher.example", written(HostFormat.STANDARD.readHost("XN--BCHER-KVA.example")));
        assertEquals("[2001:DB8:0::1]", HostFormat.STANDARD.readString("[2001:DB8:0::1]"));
        StringBuilder sink = new StringBuilder();
        HostFormat.STANDARD.write(sink, "[2001:DB8:0::1]");
        assertEquals("[2001:DB8:0::1]", sink.toString());
    }

    private static String written(Host host) {
        StringBuilder sink = new StringBuilder();
        HostFormat.STANDARD.write(sink, host);
        return sink.toString();
    }

    @Test
    void eachReadOfATextAnswersAndRefusesAsTheWholeReadDoes() {
        HostFormat format = HostFormat.STANDARD;
        for (String text : TEXTS) {
            HostNameFormatTest.eachFormAgrees(text, HostFormatTest::outcome, format::readHost, format::readHost,
                    format::readHost, format::isValid, format::readString, (sink, t) -> format.write(sink, t));
            assertEquals(format.isValid(text) ? Optional.of(format.readHost(text)) : Optional.empty(),
                    format.tryReadHost(text), text);
        }
    }

    static String outcome(Supplier<Object> read) {
        try {
            return "value " + read.get();
        } catch (HostSyntaxException e) {
            return "syntax " + e.reason() + " at " + e.index() + ": " + e.getMessage();
        }
    }

    @Test
    void aWriteOfAScopedAddressOrOfAStringTheReadRefusesAppendsNothing() throws UnknownHostException {
        InetAddress any = InetAddress.getByName("fe80::1");
        Inet6Address scoped = Inet6Address.getByAddress(null, any.getAddress(), 3);
        StringBuilder sink = new StringBuilder("kept");
        HostSyntaxException unwritable = assertThrows(HostSyntaxException.class,
                () -> HostFormat.STANDARD.write(sink, new Host.Address(scoped)));
        assertEquals(HostSyntaxException.Reason.ZONE_IDENTIFIER, unwritable.reason());
        assertEquals(-1, unwritable.index(), "a value has no text, so no index into one");
        assertEquals(HostSyntaxException.Reason.ZONE_IDENTIFIER, assertThrows(HostSyntaxException.class,
                () -> HostFormat.STANDARD.write(sink, (Host) new Host.Address(scoped))).reason());
        assertFalse(HostFormat.STANDARD.isWritable(new Host.Address(scoped)));
        assertFalse(HostFormat.STANDARD.isWritable((Host) new Host.Address(scoped)));
        assertEquals(HostSyntaxException.Reason.ZONE_IDENTIFIER, assertThrows(HostSyntaxException.class,
                () -> HostFormat.STANDARD.write(sink, "fe80::1%eth0")).reason());
        assertEquals("kept", sink.toString());
    }

    @Test
    void aFormatThrowsWhatItsRefusalsAnswerAndItsQuietReadsCallNone() {
        RuntimeException answered = new RuntimeException();
        int[] at = new int[1];
        Object[] handed = new Object[2];
        HostFormat format = HostFormat.builder().readRefusal((text, from, to, refusing, reason, index) -> {
            at[0] = index;
            handed[0] = refusing;
            return answered;
        }).writeRefusal(new HostFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, HostFormat refusing, HostSyntaxException.Reason reason,
                    int index) {
                handed[1] = refusing;
                return answered;
            }

            @Override
            public RuntimeException unwritable(HostFormat refusing, HostSyntaxException.Reason reason) {
                return answered;
            }
        }).build();
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.readHost("[::1]x", 0, 6)));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(), "a..b")));
        assertSame(format, handed[0], "the read's refusal is handed the format that refused");
        assertSame(format, handed[1], "the write's refusal is handed the format that refused");
        assertFalse(format.isValid("a..b"));
        assertFalse(HostFormat.builder().readRefusal((text, from, to, refusing, reason, index) -> {
            throw new AssertionError("a quiet read called the refusal");
        }).build().isValid("[::1"));
        assertEquals(Optional.empty(), format.tryReadValue("1.2.3.256", HostValue.of((text, from, to, idn) -> 0,
                address -> {
                    throw new AssertionError("a value made of a host refused");
                }, (high, low) -> 0)));
        assertEquals(Optional.of("[::1]"), format.tryReadString("[::1]"));
    }

    /** An address is written as the host it is, without its brackets, and as a write of its parts writes it. */
    @Test
    void anAddressIsWrittenAsTheHostItIs() throws Exception {
        for (String text : List.of("192.0.2.1", "2001:db8::1", "::ffff:192.0.2.1", "fe80::1")) {
            Host.Address address = (Host.Address) HostFormat.STANDARD.readHost(text);
            StringBuilder written = new StringBuilder();
            HostFormat.STANDARD.write(written, address);
            StringBuilder host = new StringBuilder();
            HostFormat.STANDARD.write(host, (Host) address);
            assertEquals(host.toString(), written.toString(), text);
            assertEquals(address, HostFormat.STANDARD.readHost(written), text);
            assertTrue(HostFormat.STANDARD.isWritable(address), text);
        }
        StringBuilder parts = new StringBuilder();
        HostFormat.STANDARD.write(parts, 0x20010DB800000000L, 1L);
        assertEquals("2001:db8::1", parts.toString());
        parts.setLength(0);
        HostFormat.STANDARD.write(parts, 0xC0000201);
        assertEquals("192.0.2.1", parts.toString());
    }

    /** The format has no option to refuse a host, so every host is writable but an IPv6 address with a scope. */
    @Test
    void everyHostButAScopedAddressIsWritable() {
        for (String text : List.of("example.com", "b\u00FCcher.example", "192.0.2.1", "[2001:db8::1]", "::1",
                "fe80::1")) {
            Host host = HostFormat.STANDARD.readHost(text);
            assertTrue(HostFormat.STANDARD.isWritable(host), text);
        }
        assertTrue(HostFormat.STANDARD.isWritable(0xC0000201));
        assertTrue(HostFormat.STANDARD.isWritable(0x20010DB800000000L, 1));
        assertFalse(HostFormat.STANDARD.isWritable((Host) null));
        assertFalse(HostFormat.STANDARD.isWritable((Host.Address) null));
        assertFalse(HostFormat.STANDARD.isWritable((CharSequence) null));
        assertTrue(HostFormat.STANDARD.isWritable("[::1]"));
        assertFalse(HostFormat.STANDARD.isWritable("fe80::1%eth0"));
    }
}
