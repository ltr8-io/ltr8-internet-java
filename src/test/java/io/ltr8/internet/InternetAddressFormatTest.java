package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.internet.InternetAddressConstraintException.Constraint;
import io.ltr8.internet.InternetAddressSyntaxException.Reason;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * {@link Inet4AddressFormat} and {@link Inet6AddressFormat}: what each writes reads back to the same address under
 * the same options, each reads as the parser of the same options reads and refuses with its reason, index and
 * constraint, and a write the options refuse appends nothing.
 */
class InternetAddressFormatTest {

    private static final List<CidrInet4Network> WITHIN4 = List.of(CidrInet4Network.parse("10.0.0.0/8"),
            CidrInet4Network.parse("192.0.2.0/24"));
    private static final List<CidrInet4Network> EXCLUDING4 = List.of(CidrInet4Network.parse("10.1.0.0/16"));
    private static final List<CidrInet6Network> WITHIN6 = List.of(CidrInet6Network.parse("2001:db8::/32"),
            CidrInet6Network.parse("::ffff:0:0/96"));
    private static final List<CidrInet6Network> EXCLUDING6 = List.of(CidrInet6Network.parse("2001:db8:1::/48"));

    private static final List<String> TEXTS4 = List.of("192.0.2.1", "10.0.0.1", "10.1.2.3", "8.8.8.8", "0.0.0.0",
            "255.255.255.255", "01.2.3.4", "1.2.3", "1.2.3.4.5", "256.1.1.1", "1.2.3.-4", "", "1..2.3", "\uFF11.2.3.4",
            "1.2.3.4 ");
    private static final List<String> TEXTS6 = List.of("2001:db8::1", "2001:DB8:0:0:0:0:0:1", "2001:db8:1::5", "::",
            "::1", "::ffff:192.0.2.1", "::192.0.2.1", "1:2:3:4:5:6:7:8", "1:2:3:4:5:6:7", "1::2::3", "12345::",
            "fe80::1%eth0", "2001:0db8:0000:0000:0000:ff00:0042:8329", "", ":", "g::", "1:2:3:4:5:6:7:8:9");

    @Test
    void anIpv4WriteReadsBackToTheSameAddress() {
        SplittableRandom random = new SplittableRandom(4);
        Inet4AddressFormat format = Inet4AddressFormat.STANDARD;
        for (int i = 0; i < 5_000; i++) {
            int address = random.nextInt();
            StringBuilder sink = new StringBuilder();
            format.write(sink, address);
            String text = sink.toString();
            Inet4Address read = format.readInet4Address(text);
            assertEquals(address, (int) Networks.low(read.getAddress()), text);
            assertEquals(InternetAddress.text(read), text, "the format writes what the static writer writes");
            StringBuilder again = new StringBuilder();
            format.write(again, read);
            assertEquals(text, again.toString());
            byte[] octets = new byte[20];
            int end = format.write(octets, 1, address);
            assertEquals(text, new String(octets, 1, end - 1, StandardCharsets.US_ASCII));
            assertEquals(address, (int) format.readValue(text, bits -> bits));
        }
    }

    @Test
    void anIpv6WriteReadsBackToTheSameAddress() {
        SplittableRandom random = new SplittableRandom(6);
        Inet6AddressFormat format = Inet6AddressFormat.STANDARD;
        for (int i = 0; i < 5_000; i++) {
            // Groups of zero, often, so that the compression is tried at every place and length.
            long high = sparse(random);
            long low = i % 50 == 0 ? 0xFFFF00000000L | random.nextLong() & 0xFFFFFFFFL : sparse(random);
            StringBuilder sink = new StringBuilder();
            format.write(sink, high, low);
            String text = sink.toString();
            Inet6Address read = format.readInet6Address(text);
            assertEquals(high, Networks.high(read.getAddress()), text);
            assertEquals(low, Networks.low(read.getAddress()), text);
            assertEquals(InternetAddress.text(read), text, "the format writes what the static writer writes");
            StringBuilder again = new StringBuilder();
            format.write(again, read);
            assertEquals(text, again.toString());
            byte[] octets = new byte[50];
            int end = format.write(octets, 3, high, low);
            assertEquals(text, new String(octets, 3, end - 3, StandardCharsets.US_ASCII));
            assertEquals(List.of(high, low), format.readValue(text, List::of));
        }
    }

    private static long sparse(SplittableRandom random) {
        long bits = 0;
        for (int group = 0; group < 4; group++) {
            bits = bits << 16 | (random.nextInt(3) == 0 ? random.nextInt(0x10000) : 0);
        }
        return bits;
    }

    /** RFC 5952's text is the one spelling a write chooses, of the many a read takes. */
    @Test
    void anIpv6WriteChoosesRfc5952sSpelling() {
        assertEquals("2001:db8::ff00:42:8329", written6("2001:0DB8:0000:0000:0000:FF00:0042:8329"));
        assertEquals("2001:db8::1:0:0:1", written6("2001:db8:0:0:1:0:0:1"));
        assertEquals("2001:0:0:1::1", written6("2001:0:0:1:0:0:0:1"));
        assertEquals("::ffff:192.0.2.1", written6("::FFFF:c000:0201"));
        assertEquals("::c000:201", written6("::192.0.2.1"));
        assertEquals("1:2:3:4:5:6:7:0", written6("1:2:3:4:5:6:7::"));
    }

    private static String written6(String text) {
        StringBuilder sink = new StringBuilder();
        Inet6AddressFormat.STANDARD.write(sink, Inet6AddressFormat.STANDARD.readInet6Address(text));
        return sink.toString();
    }

    @Test
    void eachReadAnswersAndRefusesAsTheParserOfTheSameOptionsDoes() {
        Inet4AddressFormat four = Inet4AddressFormat.builder().within(WITHIN4).excluding(EXCLUDING4).build();
        InternetAddressParser<Inet4Address, CidrInet4Network, Inet4Address> parser4 = InternetAddress.ipv4Parser()
                .within(WITHIN4).excluding(EXCLUDING4).build();
        for (Inet4AddressFormat format : List.of(Inet4AddressFormat.STANDARD, four)) {
            InternetAddressParser<Inet4Address, CidrInet4Network, Inet4Address> parser =
                    format == four ? parser4 : InternetAddressParser.IPV4;
            for (String text : TEXTS4) {
                same(text, parser::parse, parser::parse, parser::parse, parser::isValid, format::readInet4Address,
                        format::readInet4Address, format::readInet4Address, format::isValid, format::readString,
                        (sink, t) -> format.write(sink, t));
                assertEquals(parser.tryParse(text), format.tryReadInet4Address(text), text);
                assertEquals(parser.isValid(text) ? Optional.of(text) : Optional.empty(), format.tryReadString(text));
            }
        }
        Inet6AddressFormat six = Inet6AddressFormat.builder().within(WITHIN6).excluding(EXCLUDING6).build();
        InternetAddressParser<Inet6Address, CidrInet6Network, Inet6Address> parser6 = InternetAddress.ipv6Parser()
                .within(WITHIN6).excluding(EXCLUDING6).build();
        for (Inet6AddressFormat format : List.of(Inet6AddressFormat.STANDARD, six)) {
            InternetAddressParser<Inet6Address, CidrInet6Network, Inet6Address> parser =
                    format == six ? parser6 : InternetAddressParser.IPV6;
            for (String text : TEXTS6) {
                same(text, parser::parse, parser::parse, parser::parse, parser::isValid, format::readInet6Address,
                        format::readInet6Address, format::readInet6Address, format::isValid, format::readString,
                        (sink, t) -> format.write(sink, t));
                assertEquals(parser.tryParse(text), format.tryReadInet6Address(text), text);
            }
        }
        assertEquals(List.of(), Inet4AddressFormat.STANDARD.within());
        assertEquals(WITHIN4, four.within());
        assertEquals(EXCLUDING6, six.excluding());
    }

    interface Whole {
        Object read(CharSequence text);
    }

    interface Ranged {
        Object read(CharSequence text, int from, int to);
    }

    interface Octets {
        Object read(byte[] text, int from, int to);
    }

    interface Check {
        boolean check(CharSequence text);
    }

    interface Write {
        void write(StringBuilder sink, String text);
    }

    /** Every read of {@code text} by the format answers as the parser's read: the value, or the same refusal. */
    static void same(String text, Whole parse, Ranged parseRange, Octets parseOctets, Check isValid, Whole read,
            Ranged readRange, Octets readOctets, Check formatIsValid, Whole readString, Write write) {
        String expected = outcome(() -> parse.read(text));
        assertEquals(expected, outcome(() -> read.read(text)), text);
        assertEquals(expected, outcome(() -> read.read(new StringBuilder(text))), text);
        String buffer = "<<" + text + ">";
        assertEquals(outcome(() -> parseRange.read(buffer, 2, buffer.length() - 1)),
                outcome(() -> readRange.read(buffer, 2, buffer.length() - 1)), text);
        byte[] octets = buffer.getBytes(StandardCharsets.UTF_8);
        if (readOctets != null) {
            assertEquals(outcome(() -> parseOctets.read(octets, 2, octets.length - 1)),
                    outcome(() -> readOctets.read(octets, 2, octets.length - 1)), text);
        }
        assertEquals(isValid.check(text), formatIsValid.check(text), text);
        assertEquals(expected, outcome(() -> {
            Object string = readString.read(text);
            assertSame(text, string, "a whole String is answered itself");
            return parse.read(text);
        }), text);
        StringBuilder sink = new StringBuilder("x");
        assertEquals(expected, outcome(() -> {
            write.write(sink, text);
            assertEquals("x" + text, sink.toString());
            return parse.read(text);
        }), text);
        if (!expected.startsWith("value")) {
            assertEquals("x", sink.toString(), "a refused write appends nothing");
        }
    }

    /** What a read answered: its value, or the refusal's kind, reason or constraint, index and message. */
    static String outcome(Supplier<Object> read) {
        try {
            Object answer = read.get();
            return "value " + (answer instanceof InetAddress address ? address.getHostAddress() : answer);
        } catch (InternetAddressSyntaxException e) {
            return "syntax " + e.reason() + " at " + e.index() + ": " + e.getMessage();
        } catch (InternetAddressConstraintException e) {
            return "constraint " + e.constraint() + ": " + e.getMessage();
        } catch (IllegalArgumentException e) {
            return e.getClass().getSimpleName() + ": " + e.getMessage();
        }
    }

    @Test
    void aWriteTheOptionsRefuseAppendsNothing() {
        Inet4AddressFormat four = Inet4AddressFormat.builder().within(WITHIN4).excluding(EXCLUDING4).build();
        StringBuilder sink = new StringBuilder("kept");
        assertEquals(Constraint.WITHIN, assertThrows(InternetAddressConstraintException.class,
                () -> four.write(sink, InternetAddress.parseIpv4("8.8.8.8"))).constraint());
        assertEquals(Constraint.EXCLUDING, assertThrows(InternetAddressConstraintException.class,
                () -> four.write(sink, 0x0A010203)).constraint());
        assertEquals(Constraint.EXCLUDING, assertThrows(InternetAddressConstraintException.class,
                () -> four.write(sink, "10.1.2.3")).constraint());
        assertEquals(Reason.LEADING_ZERO, assertThrows(InternetAddressSyntaxException.class,
                () -> four.write(sink, "10.01.2.3")).reason());
        assertThrows(InternetAddressConstraintException.class, () -> four.write(new byte[15], 0, 0x08080808));
        Inet6AddressFormat six = Inet6AddressFormat.builder().within(WITHIN6).excluding(EXCLUDING6).build();
        assertEquals(Constraint.EXCLUDING, assertThrows(InternetAddressConstraintException.class,
                () -> six.write(sink, InternetAddress.parseIpv6("2001:db8:1::1"))).constraint());
        assertEquals(Constraint.WITHIN, assertThrows(InternetAddressConstraintException.class,
                () -> six.write(sink, 0, 1)).constraint());
        assertThrows(InternetAddressConstraintException.class, () -> six.write(new byte[45], 0, 0, 1));
        assertEquals("kept", sink.toString());
        assertEquals(Optional.of(Constraint.EXCLUDING), four.violation(0x0A010203));
        assertEquals(Optional.empty(), four.violation(InternetAddress.parseIpv4("10.2.0.1")));
        assertEquals(Optional.of(Constraint.WITHIN), six.violation(InternetAddress.parseIpv6("::1")));
        assertEquals(Optional.empty(), six.violation(0x20010DB800000000L, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> Inet4AddressFormat.STANDARD.write(new byte[6], 0,
                0x0A000001));
    }

    @Test
    void anAddressWithAScopeIsNotWritten() throws Exception {
        Inet6Address scoped = Inet6Address.getByAddress(null, InternetAddress.parseIpv6("fe80::1").getAddress(), 3);
        StringBuilder sink = new StringBuilder("kept");
        assertThrows(IllegalArgumentException.class, () -> Inet6AddressFormat.STANDARD.write(sink, scoped));
        assertEquals("kept", sink.toString());
        NetworkInterface any = NetworkInterface.networkInterfaces().findFirst().orElse(null);
        if (any != null) {
            Inet6Address onInterface = Inet6Address.getByAddress(null, scoped.getAddress(), any);
            assertThrows(IllegalArgumentException.class, () -> Inet6AddressFormat.STANDARD.write(sink, onInterface));
        }
    }

    @Test
    void aFormatThrowsWhatItsRefusalsAnswerAndItsQuietReadsCallNone() {
        RuntimeException syntax = new RuntimeException("syntax");
        RuntimeException constraint = new RuntimeException("constraint");
        int[] handed = new int[2];
        Inet4AddressFormat four = Inet4AddressFormat.builder().within(WITHIN4)
                .readRefusal(new Inet4AddressFormat.ReadRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, int from, int to, Reason reason, int index) {
                        handed[0] = index;
                        return syntax;
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, int from, int to, Constraint broken,
                            int address) {
                        handed[1] = address;
                        return constraint;
                    }
                })
                .writeRefusal(new Inet4AddressFormat.WriteRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, Reason reason, int index) {
                        return syntax;
                    }

                    @Override
                    public RuntimeException constraint(Inet4Address address, Constraint broken) {
                        return constraint;
                    }

                    @Override
                    public RuntimeException constraint(long address, Constraint broken) {
                        return constraint;
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, Constraint broken) {
                        return constraint;
                    }
                }).build();
        assertSame(syntax, assertThrows(RuntimeException.class, () -> four.readInet4Address("ip 1.2.3", 3, 8)));
        assertEquals(8, handed[0]);
        assertSame(constraint, assertThrows(RuntimeException.class, () -> four.readInet4Address("8.8.4.4")));
        assertEquals(0x08080404, handed[1]);
        assertSame(constraint, assertThrows(RuntimeException.class, () -> four.write(new StringBuilder(), 0)));
        assertSame(syntax, assertThrows(RuntimeException.class, () -> four.write(new StringBuilder(), "1")));
        Inet6AddressFormat never = Inet6AddressFormat.builder().within(WITHIN6)
                .readRefusal(new Inet6AddressFormat.ReadRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, int from, int to, Reason reason, int index) {
                        throw new AssertionError("a quiet read called the refusal");
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, int from, int to, Constraint broken,
                            long high, long low) {
                        throw new AssertionError("a quiet read called the refusal");
                    }
                }).build();
        int[] calls = new int[1];
        Inet6AddressValue<String> counted = (high, low) -> {
            calls[0]++;
            return "made";
        };
        for (String text : List.of("1::2::3", "::1")) {
            assertFalse(never.isValid(text));
            assertEquals(Optional.empty(), never.tryReadInet6Address(text));
            assertEquals(Optional.empty(), never.tryReadValue(text, counted));
            assertEquals(Optional.empty(), never.tryReadString(text));
        }
        assertEquals(0, calls[0], "no value is made of a refused text");
        assertEquals("made", never.readValue("2001:db8::1", counted));
        assertEquals(1, calls[0]);
        assertTrue(never.isValid("::ffff:10.0.0.1"));
        assertEquals(Optional.empty(), never.tryReadValue("2001:db8::1", (high, low) -> null));
    }

    @Test
    void theBuilderRefusesWhatTheParsersBuilderRefuses() {
        assertThrows(IllegalArgumentException.class, () -> Inet4AddressFormat.builder().within(List.of()).build());
        assertThrows(IllegalArgumentException.class, () -> Inet6AddressFormat.builder().within(List.of()).build());
        assertThrows(NullPointerException.class, () -> Inet4AddressFormat.builder().readRefusal(null));
        assertThrows(NullPointerException.class, () -> Inet6AddressFormat.builder().writeRefusal(null));
        assertThrows(NullPointerException.class, () -> Inet6AddressFormat.STANDARD.write(new StringBuilder(),
                (Inet6Address) null));
    }
}
