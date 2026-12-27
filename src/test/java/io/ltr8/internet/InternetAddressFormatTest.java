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
 * the same options, each form of a read answers and refuses as the whole read does, with its reason, index and
 * constraint, and a write the options refuse appends nothing.
 */
class InternetAddressFormatTest {

    private static final Inet4AddressFormat IPV4 = Inet4AddressFormat.STANDARD;
    private static final Inet6AddressFormat IPV6 = Inet6AddressFormat.STANDARD;

    private static final List<CidrInet4Network> WITHIN4 = List.of(CidrInet4Network.parse("10.0.0.0/8"),
            CidrInet4Network.parse("192.0.2.0/24"));
    private static final List<CidrInet4Network> EXCLUDING4 = List.of(CidrInet4Network.parse("10.1.0.0/16"));
    private static final List<CidrInet6Network> WITHIN6 = List.of(CidrInet6Network.parse("2001:db8::/32"),
            CidrInet6Network.parse("::ffff:0:0/96"));
    private static final List<CidrInet6Network> EXCLUDING6 = List.of(CidrInet6Network.parse("2001:db8:1::/48"));

    /** Texts of IPv4 addresses, admitted and refused, and what the standard format and the format of options read. */
    private static final String[][] READS4 = {
        {"192.0.2.1", "value 192.0.2.1", "value 192.0.2.1"},
        {"10.0.0.1", "value 10.0.0.1", "value 10.0.0.1"},
        {"10.1.2.3", "value 10.1.2.3", "constraint EXCLUDING"},
        {"8.8.8.8", "value 8.8.8.8", "constraint WITHIN"},
        {"0.0.0.0", "value 0.0.0.0", "constraint WITHIN"},
        {"255.255.255.255", "value 255.255.255.255", "constraint WITHIN"},
        {"01.2.3.4", "syntax LEADING_ZERO at 1", "syntax LEADING_ZERO at 1"},
        {"1.2.3", "syntax UNEXPECTED_END at 5", "syntax UNEXPECTED_END at 5"},
        {"1.2.3.4.5", "syntax OCTET_COUNT at 7", "syntax OCTET_COUNT at 7"},
        {"256.1.1.1", "syntax OCTET_ABOVE_255 at 2", "syntax OCTET_ABOVE_255 at 2"},
        {"1.2.3.-4", "syntax UNEXPECTED_CHARACTER at 6", "syntax UNEXPECTED_CHARACTER at 6"},
        {"", "syntax UNEXPECTED_END at 0", "syntax UNEXPECTED_END at 0"},
        {"1..2.3", "syntax UNEXPECTED_CHARACTER at 2", "syntax UNEXPECTED_CHARACTER at 2"},
        {"\uFF11.2.3.4", "syntax UNEXPECTED_CHARACTER at 0", "syntax UNEXPECTED_CHARACTER at 0"},
        {"1.2.3.4 ", "syntax UNEXPECTED_CHARACTER at 7", "syntax UNEXPECTED_CHARACTER at 7"}};

    /** Texts of IPv6 addresses, as {@link #READS4} holds those of IPv4. */
    private static final String[][] READS6 = {
        {"2001:db8::1", "value 2001:db8:0:0:0:0:0:1", "value 2001:db8:0:0:0:0:0:1"},
        {"2001:DB8:0:0:0:0:0:1", "value 2001:db8:0:0:0:0:0:1", "value 2001:db8:0:0:0:0:0:1"},
        {"2001:db8:1::5", "value 2001:db8:1:0:0:0:0:5", "constraint EXCLUDING"},
        {"::", "value 0:0:0:0:0:0:0:0", "constraint WITHIN"},
        {"::1", "value 0:0:0:0:0:0:0:1", "constraint WITHIN"},
        {"::ffff:192.0.2.1", "value 0:0:0:0:0:ffff:c000:201", "value 0:0:0:0:0:ffff:c000:201"},
        {"::192.0.2.1", "value 0:0:0:0:0:0:c000:201", "constraint WITHIN"},
        {"1:2:3:4:5:6:7:8", "value 1:2:3:4:5:6:7:8", "constraint WITHIN"},
        {"1:2:3:4:5:6:7", "syntax UNEXPECTED_END at 13", "syntax UNEXPECTED_END at 13"},
        {"1::2::3", "syntax SECOND_COMPRESSION at 5", "syntax SECOND_COMPRESSION at 5"},
        {"12345::", "syntax GROUP_TOO_LONG at 4", "syntax GROUP_TOO_LONG at 4"},
        {"fe80::1%eth0", "syntax UNEXPECTED_CHARACTER at 7", "syntax UNEXPECTED_CHARACTER at 7"},
        {"2001:0db8:0000:0000:0000:ff00:0042:8329", "value 2001:db8:0:0:0:ff00:42:8329",
            "value 2001:db8:0:0:0:ff00:42:8329"},
        {"", "syntax UNEXPECTED_END at 0", "syntax UNEXPECTED_END at 0"},
        {":", "syntax UNEXPECTED_END at 1", "syntax UNEXPECTED_END at 1"},
        {"g::", "syntax UNEXPECTED_CHARACTER at 0", "syntax UNEXPECTED_CHARACTER at 0"},
        {"1:2:3:4:5:6:7:8:9", "syntax GROUP_COUNT at 15", "syntax GROUP_COUNT at 15"}};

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
    void eachReadAnswersAndRefusesWithItsReasonIndexAndConstraint() {
        Inet4AddressFormat four = Inet4AddressFormat.builder().within(WITHIN4).excluding(EXCLUDING4).build();
        for (String[] row : READS4) {
            for (Inet4AddressFormat format : List.of(Inet4AddressFormat.STANDARD, four)) {
                String text = row[0];
                String expected = row[format == four ? 2 : 1];
                same(text, expected, InternetAddressFormatTest::outcome, format::readInet4Address,
                        format::readInet4Address, format::readInet4Address, format::isValid, format::readString,
                        (sink, t) -> format.write(sink, t));
                assertEquals(expected.startsWith("value"), format.tryReadInet4Address(text).isPresent(), text);
                format.tryReadInet4Address(text).ifPresent(address ->
                        assertEquals(address, format.readInet4Address(text), text));
                assertEquals(expected.startsWith("value") ? Optional.of(text) : Optional.empty(),
                        format.tryReadString(text));
            }
        }
        Inet6AddressFormat six = Inet6AddressFormat.builder().within(WITHIN6).excluding(EXCLUDING6).build();
        for (String[] row : READS6) {
            for (Inet6AddressFormat format : List.of(Inet6AddressFormat.STANDARD, six)) {
                String text = row[0];
                String expected = row[format == six ? 2 : 1];
                same(text, expected, InternetAddressFormatTest::outcome, format::readInet6Address,
                        format::readInet6Address, format::readInet6Address, format::isValid, format::readString,
                        (sink, t) -> format.write(sink, t));
                assertEquals(expected.startsWith("value"), format.tryReadInet6Address(text).isPresent(), text);
                format.tryReadInet6Address(text).ifPresent(address ->
                        assertEquals(address, format.readInet6Address(text), text));
            }
        }
        assertEquals(Optional.empty(), Inet4AddressFormat.STANDARD.within());
        assertEquals(Optional.empty(), Inet4AddressFormat.STANDARD.excluding());
        assertEquals(Optional.of(WITHIN4), four.within());
        assertEquals(Optional.of(EXCLUDING6), six.excluding());
        assertEquals(Optional.empty(), Inet6AddressFormat.builder().excluding(List.of()).build().excluding(),
                "an empty list given is no exclusion, which excluding() answers as none set");
        assertEquals(Optional.empty(), Inet4AddressFormat.builder().excluding(List.of()).build().excluding());
        assertEquals(Optional.empty(), CidrInet4NetworkFormat.builder().excluding(List.of()).build().excluding());
        assertEquals(Optional.empty(), CidrInet6NetworkFormat.builder().excluding(List.of()).build().excluding());
        assertEquals(Optional.of(EXCLUDING6), Inet6AddressFormat.builder().excluding(List.of())
                .excluding(EXCLUDING6).build().excluding(), "the last list given is the one held");
        assertEquals(Optional.empty(), Inet6AddressFormat.builder().excluding(EXCLUDING6).excluding(List.of())
                .build().excluding());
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

    interface Outcome {
        /** What {@code read} answered, its value or its refusal, an index counted from {@code from}. */
        String of(Supplier<Object> read, int from);
    }

    /**
     * Every read of {@code text} by the format answers {@code expected}, as {@code outcome} spells it: the read of the
     * whole, of a range, of the octets of a range, the check, the read of the string and its write.
     */
    static void same(String text, String expected, Outcome outcome, Whole read, Ranged readRange,
            Octets readOctets, Check isValid, Whole readString, Write write) {
        assertEquals(expected, outcome.of(() -> read.read(text), 0), text);
        assertEquals(expected, outcome.of(() -> read.read(new StringBuilder(text)), 0), text);
        String buffer = "<<" + text + ">";
        assertEquals(expected, outcome.of(() -> readRange.read(buffer, 2, buffer.length() - 1), 2), text);
        byte[] octets = buffer.getBytes(StandardCharsets.UTF_8);
        assertEquals(expected, outcome.of(() -> readOctets.read(octets, 2, octets.length - 1), 2), text);
        boolean admitted = expected.startsWith("value");
        assertEquals(admitted, isValid.check(text), text);
        assertEquals(expected, outcome.of(() -> {
            Object string = readString.read(text);
            assertSame(text, string, "a whole String is answered itself");
            return read.read(text);
        }, 0), text);
        StringBuilder sink = new StringBuilder("x");
        assertEquals(expected, outcome.of(() -> {
            write.write(sink, text);
            assertEquals("x" + text, sink.toString());
            return read.read(text);
        }, 0), text);
        if (!admitted) {
            assertEquals("x", sink.toString(), "a refused write appends nothing");
        }
    }

    /** What a read answered: its value, or the refusal's kind and its reason and index or its constraint. */
    static String outcome(Supplier<Object> read, int from) {
        try {
            Object answer = read.get();
            return "value " + (answer instanceof InetAddress address ? address.getHostAddress() : answer);
        } catch (InternetAddressSyntaxException e) {
            return "syntax " + e.reason() + " at " + (e.index() - from);
        } catch (InternetAddressConstraintException e) {
            return "constraint " + e.constraint();
        }
    }

    @Test
    void aWriteTheOptionsRefuseAppendsNothing() {
        Inet4AddressFormat four = Inet4AddressFormat.builder().within(WITHIN4).excluding(EXCLUDING4).build();
        StringBuilder sink = new StringBuilder("kept");
        assertEquals(Constraint.WITHIN, assertThrows(InternetAddressConstraintException.class,
                () -> four.write(sink, IPV4.readInet4Address("8.8.8.8"))).constraint());
        assertEquals(Constraint.EXCLUDING, assertThrows(InternetAddressConstraintException.class,
                () -> four.write(sink, 0x0A010203)).constraint());
        assertEquals(Constraint.EXCLUDING, assertThrows(InternetAddressConstraintException.class,
                () -> four.write(sink, "10.1.2.3")).constraint());
        assertEquals(Reason.LEADING_ZERO, assertThrows(InternetAddressSyntaxException.class,
                () -> four.write(sink, "10.01.2.3")).reason());
        assertThrows(InternetAddressConstraintException.class, () -> four.write(new byte[15], 0, 0x08080808));
        Inet6AddressFormat six = Inet6AddressFormat.builder().within(WITHIN6).excluding(EXCLUDING6).build();
        assertEquals(Constraint.EXCLUDING, assertThrows(InternetAddressConstraintException.class,
                () -> six.write(sink, IPV6.readInet6Address("2001:db8:1::1"))).constraint());
        assertEquals(Constraint.WITHIN, assertThrows(InternetAddressConstraintException.class,
                () -> six.write(sink, 0, 1)).constraint());
        assertThrows(InternetAddressConstraintException.class, () -> six.write(new byte[45], 0, 0, 1));
        assertEquals("kept", sink.toString());
        assertFalse(four.isWritable(0x0A010203));
        assertTrue(four.isWritable(IPV4.readInet4Address("10.2.0.1")));
        assertFalse(four.isWritable(IPV4.readInet4Address("8.8.8.8")));
        assertFalse(six.isWritable(IPV6.readInet6Address("::1")));
        assertTrue(six.isWritable(0x20010DB800000000L, 1));
        assertFalse(six.isWritable(0, 1));
        assertFalse(four.isWritable((Inet4Address) null));
        assertFalse(six.isWritable((Inet6Address) null));
        assertFalse(six.isWritable((CharSequence) null));
        assertTrue(four.isWritable("10.2.0.1"));
        assertFalse(four.isWritable("8.8.8.8"));
        assertFalse(four.isWritable("10.02.0.1"));
        assertThrows(IndexOutOfBoundsException.class, () -> Inet4AddressFormat.STANDARD.write(new byte[6], 0,
                0x0A000001));
    }

    @Test
    void anAddressWithAScopeIsNotWritten() throws Exception {
        Inet6Address scoped = Inet6Address.getByAddress(null, IPV6.readInet6Address("fe80::1").getAddress(), 3);
        StringBuilder sink = new StringBuilder("kept");
        InternetTextException refused = assertThrows(InternetTextException.class,
                () -> Inet6AddressFormat.STANDARD.write(sink, scoped));
        assertEquals(InternetTextException.Reason.SCOPED_ADDRESS, refused.reason());
        assertEquals("kept", sink.toString());
        assertFalse(Inet6AddressFormat.STANDARD.isWritable(scoped));
        assertTrue(Inet6AddressFormat.STANDARD.isWritable(IPV6.readInet6Address("fe80::1")));
        // The JDK scopes a link-local address by an interface with a link-local IPv6 address of its own, which not every
        // host has (a CI runner's interfaces may have none); a host without one skips this part.
        NetworkInterface any = NetworkInterface.networkInterfaces().filter(nif -> nif.inetAddresses().anyMatch(
                address -> address instanceof Inet6Address six && six.isLinkLocalAddress())).findFirst().orElse(null);
        if (any != null) {
            Inet6Address onInterface = Inet6Address.getByAddress(null, scoped.getAddress(), any);
            assertEquals(InternetTextException.Reason.SCOPED_ADDRESS, assertThrows(InternetTextException.class,
                    () -> Inet6AddressFormat.STANDARD.write(sink, onInterface)).reason());
            assertFalse(Inet6AddressFormat.STANDARD.isWritable(onInterface));
        }
    }

    @Test
    void aFormatThrowsWhatItsRefusalsAnswerAndItsQuietReadsCallNone() {
        RuntimeException syntax = new RuntimeException("syntax");
        RuntimeException constraint = new RuntimeException("constraint");
        int[] handed = new int[2];
        Object[] formats = new Object[4];
        Inet4AddressFormat four = Inet4AddressFormat.builder().within(WITHIN4)
                .readRefusal(new Inet4AddressFormat.ReadRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, int from, int to, Inet4AddressFormat format,
                            Reason reason, int index) {
                        handed[0] = index;
                        formats[0] = format;
                        return syntax;
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, int from, int to, Inet4AddressFormat format,
                            Constraint broken) {
                        handed[1] = broken.ordinal();
                        formats[1] = format;
                        return constraint;
                    }
                })
                .writeRefusal(new Inet4AddressFormat.WriteRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, Inet4AddressFormat format, Reason reason,
                            int index) {
                        formats[2] = format;
                        return syntax;
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, Inet4AddressFormat format,
                            Constraint broken) {
                        formats[3] = format;
                        return constraint;
                    }
                }).build();
        assertSame(syntax, assertThrows(RuntimeException.class, () -> four.readInet4Address("ip 1.2.3", 3, 8)));
        assertEquals(8, handed[0]);
        assertSame(constraint, assertThrows(RuntimeException.class, () -> four.readInet4Address("8.8.4.4")));
        assertEquals(Constraint.WITHIN.ordinal(), handed[1]);
        assertSame(constraint, assertThrows(RuntimeException.class, () -> four.write(new StringBuilder(), 0)));
        assertSame(syntax, assertThrows(RuntimeException.class, () -> four.write(new StringBuilder(), "1")));
        assertSame(constraint, assertThrows(RuntimeException.class,
                () -> four.write(new StringBuilder(), IPV4.readInet4Address("8.8.4.4"))));
        assertSame(constraint, assertThrows(RuntimeException.class, () -> four.write(new StringBuilder(), "8.8.4.4")));
        for (Object format : formats) {
            assertSame(four, format, "each refusal is handed the format that refused");
        }
        Inet6AddressFormat never = Inet6AddressFormat.builder().within(WITHIN6)
                .readRefusal(new Inet6AddressFormat.ReadRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, int from, int to, Inet6AddressFormat format,
                            Reason reason, int index) {
                        throw new AssertionError("a quiet read called the refusal");
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, int from, int to, Inet6AddressFormat format,
                            Constraint broken) {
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
        assertEquals("Inet6AddressValue answered null, which no read answers", assertThrows(
                NullPointerException.class, () -> never.tryReadValue("2001:db8::1", (high, low) -> null)).getMessage());
        assertEquals("Inet6AddressValue answered null, which no read answers", assertThrows(
                NullPointerException.class, () -> never.readValue("2001:db8::1", (high, low) -> null)).getMessage());
    }

    @Test
    void theBuilderRefusesAnEmptyWithinAndANullRefusal() {
        assertThrows(IllegalArgumentException.class, () -> Inet4AddressFormat.builder().within(List.of()).build());
        assertEquals("within is empty, so the format would admit nothing", assertThrows(IllegalArgumentException.class,
                () -> Inet6AddressFormat.builder().within(List.of()).build()).getMessage());
        assertThrows(NullPointerException.class, () -> Inet4AddressFormat.builder().readRefusal(null));
        assertThrows(NullPointerException.class, () -> Inet6AddressFormat.builder().writeRefusal(null));
        assertThrows(NullPointerException.class, () -> Inet6AddressFormat.STANDARD.write(new StringBuilder(),
                (Inet6Address) null));
    }
}
