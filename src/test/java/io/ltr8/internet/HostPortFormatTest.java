package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.internet.HostPortConstraintException.Constraint;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.SplittableRandom;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * {@link HostPortFormat}: what it writes reads back to the same value, it reads as the parser of the same options
 * does, and a value the options refuse is not written.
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
                default -> HostName.parse(random.nextBoolean() ? "bücher.example" : "h" + i + ".example");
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
    void eachReadAnswersAndRefusesAsTheParserOfTheSameOptionsDoes() {
        HostPortParser<HostPort> bounded = HostPort.parser().allowIdn(false).allowNoPort(false).minPort(80)
                .maxPort(1023).build();
        for (String text : TEXTS) {
            for (HostPortFormat format : List.of(HostPortFormat.STANDARD, BOUNDED)) {
                HostPortParser<HostPort> parser = format == BOUNDED ? bounded : HostPortParser.ANY;
                InternetAddressFormatTest.same(text, parser::parse, parser::parse, parser::parse, parser::isValid,
                        format::readHostPort, format::readHostPort, format::readHostPort, format::isValid,
                        format::readString, (sink, t) -> format.write(sink, t));
                assertEquals(outcome(() -> parser.parse(text)), outcome(() -> format.readHostPort(text)));
                assertEquals(parser.tryParse(text), format.tryReadHostPort(text), text);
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
        HostName idn = HostName.parse("bücher.example");
        HostName ldh = HostName.parse("example.com");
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
        assertThrows(IllegalArgumentException.class, () -> HostPortFormat.STANDARD.write(sink, 0, 65536));
        assertThrows(IllegalArgumentException.class, () -> HostPortFormat.STANDARD.write(sink, 0, 0, -2));
        assertEquals("kept", sink.toString());
        assertEquals(Optional.of(Constraint.MAX_PORT), BOUNDED.violation(HostPort.of(ldh, 8080)));
        assertEquals(Optional.empty(), BOUNDED.violation(HostPort.of(ldh, 443)));
    }

    @Test
    void aFormatThrowsWhatItsRefusalsAnswerAndItsQuietReadsCallNone() {
        RuntimeException answered = new RuntimeException();
        HostPortFormat format = HostPortFormat.builder().maxPort(1023)
                .readRefusal(new HostPortFormat.ReadRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, int from, int to,
                            HostPortSyntaxException.Reason reason, int index) {
                        return answered;
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint) {
                        return answered;
                    }
                })
                .writeRefusal(new HostPortFormat.WriteRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, HostPortSyntaxException.Reason reason,
                            int index) {
                        return answered;
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, Constraint constraint) {
                        return answered;
                    }

                    @Override
                    public RuntimeException constraint(HostPort hostPort, Constraint constraint) {
                        return answered;
                    }

                    @Override
                    public RuntimeException constraint(long address, long port, Constraint constraint) {
                        return answered;
                    }

                    @Override
                    public RuntimeException constraint(long high, long low, long port, Constraint constraint) {
                        return answered;
                    }
                }).build();
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.readHostPort("example.com:8080")));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.readHostPort("::1")));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(), 0, 8080)));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(), "::1")));
        assertFalse(format.isValid("example.com:8080"));
        assertEquals(Optional.empty(), format.tryReadValue("example.com:8080", PARTS));
        assertEquals(Optional.empty(), format.tryReadString("::1"));
        assertThrows(IllegalArgumentException.class, () -> HostPortFormat.builder().minPort(2).maxPort(1).build());
        assertThrows(IllegalArgumentException.class, () -> HostPortFormat.builder().maxPort(65536).build());
    }
}
