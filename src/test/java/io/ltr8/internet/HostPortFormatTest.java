package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.internet.HostPortConstraintException.Constraint;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.SplittableRandom;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * {@link HostPortFormat}: what it writes reads back to the same value, each form of a read answers as the read of the
 * whole text does, and a value the options refuse is not written.
 */
class HostPortFormatTest {

    private static final List<String> TEXTS = List.of("example.com:8080", "example.com", "example.com:",
            "bücher.example:80", "XN--BCHER-KVA.example:080", "192.0.2.1:443", "[2001:db8::1]:443", "[::1]",
            "::1", "2001:db8::1:443", "[::1]x", "[::1", "example.com:65536", "example.com:8o", "a..b:1", "", ":80",
            "example.com:79", "example.com:1024");
    private static final HostPortFormat BOUNDED = HostPortFormat.builder().allowIdn(false).allowNoPort(false)
            .minPort(80).maxPort(1023).build();

    @Test
    void aWriteReadsBackToTheSameValue() {
        SplittableRandom random = new SplittableRandom(6335);
        for (int i = 0; i < 3_000; i++) {
            Host host = switch (random.nextInt(3)) {
                case 0 -> new Host.Address(InternetAddress.inet4Address(random.nextInt()));
                case 1 -> new Host.Address(InternetAddress.inet6Address(random.nextLong(), random.nextInt(3) == 0 ? 0
                        : random.nextLong()));
                default -> HostNameFormat.STANDARD.readHostName(random.nextBoolean() ? "bücher.example"
                        : "h" + i + ".example");
            };
            HostPort value = random.nextInt(4) == 0 ? HostPort.of(host) : HostPort.of(host, random.nextInt(65536));
            StringBuilder sink = new StringBuilder();
            HostPortFormat.STANDARD.write(sink, value);
            assertEquals(value.text(), sink.toString(), "the format writes the value's canonical text");
            assertEquals(value, HostPortFormat.STANDARD.readHostPort(sink), sink.toString());
        }
        for (int i = 0; i < 1_000; i++) {
            int address = random.nextInt();
            long high = random.nextLong();
            long low = random.nextLong();
            int port = random.nextInt(65537) - 1;
            StringBuilder four = new StringBuilder();
            HostPortFormat.STANDARD.write(four, address, port);
            assertEquals(List.of(address, port), HostPortFormat.STANDARD.readValue(four, PARTS));
            StringBuilder six = new StringBuilder();
            HostPortFormat.STANDARD.write(six, high, low, port);
            assertEquals(List.of(high, low, port), HostPortFormat.STANDARD.readValue(six, PARTS));
        }
    }

    private static final HostPortValue<List<Object>> PARTS = new HostPortValue<>() {
        @Override
        public List<Object> name(CharSequence text, int from, int to, boolean idn, int port) {
            return List.of(text.subSequence(from, to).toString(), port);
        }

        @Override
        public List<Object> ipv4(int address, int port) {
            return List.of(address, port);
        }

        @Override
        public List<Object> ipv6(long high, long low, int port) {
            return List.of(high, low, port);
        }
    };

    @Test
    void aValueIsWrittenAsItsCanonicalTextAndAStringAsGiven() {
        assertEquals("bücher.example:80", written(HostPortFormat.STANDARD.readHostPort("XN--BCHER-KVA.example:080")));
        assertEquals("example.com", written(HostPortFormat.STANDARD.readHostPort("example.com:")), "an empty port");
        assertEquals("[2001:db8::1]:443", written(HostPortFormat.STANDARD.readHostPort("[2001:DB8:0::1]:443")));
        assertEquals("example.com:", HostPortFormat.STANDARD.readString("example.com:"));
        StringBuilder sink = new StringBuilder();
        HostPortFormat.STANDARD.write(sink, "[2001:DB8:0::1]:0443");
        assertEquals("[2001:DB8:0::1]:0443", sink.toString());
    }

    private static String written(HostPort value) {
        StringBuilder sink = new StringBuilder();
        HostPortFormat.STANDARD.write(sink, value);
        return sink.toString();
    }

    @Test
    void eachReadOfATextAnswersAndRefusesAsTheWholeReadDoes() {
        for (String text : TEXTS) {
            for (HostPortFormat format : List.of(HostPortFormat.STANDARD, BOUNDED)) {
                HostNameFormatTest.eachFormAgrees(text, HostPortFormatTest::outcome, format::readHostPort,
                        format::readHostPort, format::readHostPort, format::isValid, format::readString,
                        (sink, t) -> format.write(sink, t));
                assertEquals(format.isValid(text) ? Optional.of(format.readHostPort(text)) : Optional.empty(),
                        format.tryReadHostPort(text), text);
            }
        }
        assertEquals(false, BOUNDED.allowIdn());
        assertEquals(false, BOUNDED.allowNoPort());
        assertEquals(OptionalInt.of(80), BOUNDED.minPort());
        assertEquals(OptionalInt.of(1023), BOUNDED.maxPort());
        assertEquals(OptionalInt.empty(), HostPortFormat.STANDARD.maxPort());
    }

    static String outcome(Supplier<Object> read) {
        try {
            return "value " + read.get();
        } catch (HostPortSyntaxException e) {
            return "syntax " + e.reason() + " at " + e.index() + ": " + e.getMessage();
        } catch (HostPortConstraintException e) {
            return "constraint " + e.constraint() + ": " + e.getMessage();
        }
    }

    @Test
    void aWriteOfAValueTheOptionsRefuseAppendsNothing() {
        StringBuilder sink = new StringBuilder("kept");
        HostName idn = HostNameFormat.STANDARD.readHostName("bücher.example");
        HostName ldh = HostNameFormat.STANDARD.readHostName("example.com");
        assertEquals(Constraint.ALLOW_IDN, assertThrows(HostPortConstraintException.class,
                () -> BOUNDED.write(sink, HostPort.of(idn, 80))).constraint());
        assertEquals(Constraint.ALLOW_NO_PORT, assertThrows(HostPortConstraintException.class,
                () -> BOUNDED.write(sink, HostPort.of(ldh))).constraint());
        assertEquals(Constraint.MIN_PORT, assertThrows(HostPortConstraintException.class,
                () -> BOUNDED.write(sink, 0, 79)).constraint());
        assertEquals(Constraint.MAX_PORT, assertThrows(HostPortConstraintException.class,
                () -> BOUNDED.write(sink, 0, 0, 1024)).constraint());
        assertEquals(Constraint.ALLOW_NO_PORT, assertThrows(HostPortConstraintException.class,
                () -> BOUNDED.write(sink, 0, 0, -1)).constraint());
        assertEquals(Constraint.ALLOW_NO_PORT, assertThrows(HostPortConstraintException.class,
                () -> BOUNDED.write(sink, "example.com:")).constraint());
        assertEquals(HostPortSyntaxException.Reason.UNBRACKETED_IPV6, assertThrows(HostPortSyntaxException.class,
                () -> HostPortFormat.STANDARD.write(sink, "::1")).reason());
        for (Runnable write : List.<Runnable>of(() -> HostPortFormat.STANDARD.write(sink, 0, 65536),
                () -> HostPortFormat.STANDARD.write(sink, 0, -2), () -> HostPortFormat.STANDARD.write(sink, 0, 0, -2),
                () -> HostPortFormat.STANDARD.write(sink, 0, 0, Integer.MAX_VALUE))) {
            HostPortSyntaxException e = assertThrows(HostPortSyntaxException.class, write::run);
            assertEquals(HostPortSyntaxException.Reason.PORT_RANGE, e.reason());
            assertEquals(-1, e.index(), "a value has no text, so no index into one");
        }
        assertEquals("kept", sink.toString());
        assertFalse(BOUNDED.isWritable(HostPort.of(ldh, 8080)));
        assertTrue(BOUNDED.isWritable(HostPort.of(ldh, 443)));
        assertFalse(BOUNDED.isWritable(HostPort.of(idn, 80)));
        assertFalse(BOUNDED.isWritable(HostPort.of(ldh)));
        assertFalse(BOUNDED.isWritable(0, 79));
        assertTrue(BOUNDED.isWritable(0, 80));
        assertFalse(BOUNDED.isWritable(0, 0, 1024));
        assertTrue(BOUNDED.isWritable(0, 0, 1023));
        assertFalse(HostPortFormat.STANDARD.isWritable(0, 65536));
        assertFalse(HostPortFormat.STANDARD.isWritable(0, -2));
        assertFalse(HostPortFormat.STANDARD.isWritable(0, 0, -2));
        assertTrue(HostPortFormat.STANDARD.isWritable(0, -1));
        assertTrue(HostPortFormat.STANDARD.isWritable(0, 0, 65535));
        assertFalse(HostPortFormat.STANDARD.isWritable((HostPort) null));
        assertFalse(HostPortFormat.STANDARD.isWritable((CharSequence) null));
        assertTrue(BOUNDED.isWritable("example.com:443"));
        assertFalse(BOUNDED.isWritable("example.com:8080"));
    }

    @Test
    void anAddressWithAScopeIsNotWritable() throws Exception {
        Inet6Address scoped = Inet6Address.getByAddress(null, InetAddress.getByName("fe80::1").getAddress(), 3);
        HostPort value = HostPort.of(new Host.Address(scoped), 80);
        assertFalse(HostPortFormat.STANDARD.isWritable(value));
        StringBuilder sink = new StringBuilder("kept");
        HostPortSyntaxException e = assertThrows(HostPortSyntaxException.class,
                () -> HostPortFormat.STANDARD.write(sink, value));
        assertEquals(HostPortSyntaxException.Reason.HOST, e.reason());
        assertEquals(-1, e.index());
        assertEquals(HostSyntaxException.Reason.ZONE_IDENTIFIER, ((HostSyntaxException) e.getCause()).reason());
        assertEquals("kept", sink.toString());
        assertTrue(HostPortFormat.STANDARD.isWritable(HostPortFormat.STANDARD.readHostPort("[fe80::1]:80")));
    }

    @Test
    void aFormatThrowsWhatItsRefusalsAnswerAndItsQuietReadsCallNone() {
        RuntimeException answered = new RuntimeException();
        List<Object> formats = new ArrayList<>();
        HostPortFormat format = HostPortFormat.builder().maxPort(1023)
                .readRefusal(new HostPortFormat.ReadRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, int from, int to, HostPortFormat format,
                            HostPortSyntaxException.Reason reason, int index) {
                        formats.add(format);
                        return answered;
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, int from, int to, HostPortFormat format,
                            Constraint constraint) {
                        formats.add(format);
                        return answered;
                    }

                    @Override
                    public RuntimeException bound(CharSequence text, int from, int to, HostPortFormat format,
                            Constraint constraint, int port, int bound) {
                        formats.add(format);
                        return answered;
                    }
                })
                .writeRefusal(new HostPortFormat.WriteRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, HostPortFormat format,
                            HostPortSyntaxException.Reason reason, int index) {
                        formats.add(format);
                        return answered;
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, HostPortFormat format,
                            Constraint constraint) {
                        formats.add(format);
                        return answered;
                    }

                    @Override
                    public RuntimeException bound(CharSequence text, HostPortFormat format, Constraint constraint,
                            int port, int bound) {
                        formats.add(format);
                        return answered;
                    }

                    @Override
                    public RuntimeException unwritable(HostPortFormat format, HostPortSyntaxException.Reason reason) {
                        formats.add(format);
                        return answered;
                    }
                }).build();
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.readHostPort("example.com:8080")));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.readHostPort("::1")));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(), 0, 8080)));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(), "::1")));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(), "a:8080")));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(),
                HostPort.of(HostNameFormat.STANDARD.readHostName("a"), 8080))));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(), 0, 0,
                8080)));
        assertEquals(7, formats.size());
        for (Object handed : formats) {
            assertSame(format, handed, "each refusal is handed the format that refused");
        }
        assertFalse(format.isValid("example.com:8080"));
        assertEquals(Optional.empty(), format.tryReadValue("example.com:8080", PARTS));
        assertEquals(Optional.empty(), format.tryReadString("::1"));
        assertThrows(IllegalArgumentException.class, () -> HostPortFormat.builder().minPort(2).maxPort(1).build());
        assertThrows(IllegalArgumentException.class, () -> HostPortFormat.builder().maxPort(65536).build());
    }
}
