package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.internet.CidrConstraintException.Constraint;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.SplittableRandom;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * {@link CidrInet4NetworkFormat} and {@link CidrInet6NetworkFormat}: what each writes reads back to the same network,
 * each form of a read answers and refuses as the whole read does, and a network of host bits set, or one the options
 * refuse, is not written.
 */
class CidrNetworkFormatTest {

    /** Texts of IPv4 networks, admitted and refused, and what the standard format and {@link #FOUR} read. */
    private static final String[][] READS4 = {
        {"10.0.0.0/8", "value 10.0.0.0/8", "constraint EXCLUDING"},
        {"10.0.0.1/8", "constraint ZERO_HOST_BITS", "constraint ZERO_HOST_BITS"},
        {"192.0.2.0/24", "value 192.0.2.0/24", "constraint WITHIN"},
        {"192.0.2.0/33", "syntax PREFIX_ABOVE_WIDTH at 10", "syntax PREFIX_ABOVE_WIDTH at 10"},
        {"192.0.2.0", "syntax SLASH at 9", "syntax SLASH at 9"},
        {"192.0.2.0/", "syntax PREFIX_LENGTH at 10", "syntax PREFIX_LENGTH at 10"},
        {"192.0.2.0/024", "syntax PREFIX_LENGTH at 11", "syntax PREFIX_LENGTH at 11"},
        {"192.0.2/24", "syntax ADDRESS at 7, caused by UNEXPECTED_END at 7",
            "syntax ADDRESS at 7, caused by UNEXPECTED_END at 7"},
        {"0.0.0.0/0", "value 0.0.0.0/0", "constraint MIN_PREFIX"},
        {"10.1.0.0/16", "value 10.1.0.0/16", "constraint EXCLUDING"},
        {"10.0.0.0/7", "value 10.0.0.0/7", "constraint MIN_PREFIX"},
        {"10.2.0.0/30", "value 10.2.0.0/30", "value 10.2.0.0/30"},
        {"1.2.3.4/32/1", "syntax SLASH at 10", "syntax SLASH at 10"},
        {"\uFF11.2.3.4/32", "syntax ADDRESS at 0, caused by UNEXPECTED_CHARACTER at 0",
            "syntax ADDRESS at 0, caused by UNEXPECTED_CHARACTER at 0"}};

    /** Texts of IPv6 networks, and what the standard format and {@link #SIX} read. */
    private static final String[][] READS6 = {
        {"2001:db8::/32", "value 2001:db8::/32", "constraint EXCLUDING"},
        {"2001:db8::1/32", "constraint ZERO_HOST_BITS", "constraint ZERO_HOST_BITS"},
        {"2001:db8:1::/48", "value 2001:db8:1::/48", "constraint EXCLUDING"},
        {"2001:DB8::/32", "value 2001:db8::/32", "constraint EXCLUDING"},
        {"::/0", "value ::/0", "constraint MIN_PREFIX"},
        {"::/129", "syntax PREFIX_ABOVE_WIDTH at 3", "syntax PREFIX_ABOVE_WIDTH at 3"},
        {"2001:db8::/032", "syntax PREFIX_LENGTH at 12", "syntax PREFIX_LENGTH at 12"},
        {"2001:db8::", "syntax SLASH at 10", "syntax SLASH at 10"},
        {"2001:db8::/64", "value 2001:db8::/64", "value 2001:db8::/64"},
        {"2001:db8:1:2::/64", "value 2001:db8:1:2::/64", "constraint EXCLUDING"},
        {"fe80::/10", "value fe80::/10", "constraint MIN_PREFIX"},
        {"1::2::3/64", "syntax ADDRESS at 5, caused by SECOND_COMPRESSION at 5",
            "syntax ADDRESS at 5, caused by SECOND_COMPRESSION at 5"}};

    private static final CidrInet4NetworkFormat FOUR = CidrInet4NetworkFormat.builder().minPrefix(8).maxPrefix(30)
            .within(List.of(CidrInet4Network.parse("10.0.0.0/8"))).excluding(List.of(CidrInet4Network.parse(
                    "10.1.0.0/16"))).build();
    private static final CidrInet6NetworkFormat SIX = CidrInet6NetworkFormat.builder().minPrefix(16).maxPrefix(64)
            .within(List.of(CidrInet6Network.parse("2001:db8::/32"))).excluding(List.of(CidrInet6Network.parse(
                    "2001:db8:1::/48"))).build();

    @Test
    void aWriteReadsBackToTheSameNetwork() {
        SplittableRandom random = new SplittableRandom(32);
        for (int i = 0; i < 5_000; i++) {
            int length4 = random.nextInt(33);
            int address = length4 == 0 ? 0 : random.nextInt() & -1 << 32 - length4;
            StringBuilder sink = new StringBuilder();
            CidrInet4NetworkFormat.STANDARD.write(sink, address, length4);
            String text = sink.toString();
            CidrInet4Network network = CidrInet4NetworkFormat.STANDARD.readCidrInet4Network(text);
            assertEquals(CidrInet4Network.of(address, length4), network, text);
            assertEquals(network.text(), text, "the format writes what the value's text is");
            StringBuilder again = new StringBuilder();
            CidrInet4NetworkFormat.STANDARD.write(again, network);
            assertEquals(text, again.toString());
            byte[] octets = new byte[24];
            int end = CidrInet4NetworkFormat.STANDARD.write(octets, 2, address, length4);
            assertEquals(text, new String(octets, 2, end - 2, StandardCharsets.US_ASCII));

            int length6 = random.nextInt(129);
            long high = random.nextInt(4) == 0 ? 0 : random.nextLong();
            long low = random.nextInt(2) == 0 ? 0 : random.nextLong();
            long highMask = length6 >= 64 ? -1L : length6 == 0 ? 0 : -1L << 64 - length6;
            long lowMask = length6 <= 64 ? 0 : length6 == 128 ? -1L : -1L << 128 - length6;
            high &= highMask;
            low &= lowMask;
            StringBuilder six = new StringBuilder();
            CidrInet6NetworkFormat.STANDARD.write(six, high, low, length6);
            String text6 = six.toString();
            CidrInet6Network network6 = CidrInet6NetworkFormat.STANDARD.readCidrInet6Network(text6);
            assertEquals(CidrInet6Network.of(high, low, length6), network6, text6);
            assertEquals(network6.text(), text6);
            byte[] octets6 = new byte[60];
            int end6 = CidrInet6NetworkFormat.STANDARD.write(octets6, 1, high, low, length6);
            assertEquals(text6, new String(octets6, 1, end6 - 1, StandardCharsets.US_ASCII));
            assertEquals(List.of(high, low, length6), CidrInet6NetworkFormat.STANDARD.readValue(text6, List::of));
        }
    }

    @Test
    void eachReadAnswersAndRefusesWithItsReasonIndexAndConstraint() {
        for (String[] row : READS4) {
            for (CidrInet4NetworkFormat format : List.of(CidrInet4NetworkFormat.STANDARD, FOUR)) {
                String text = row[0];
                String expected = row[format == FOUR ? 2 : 1];
                InternetAddressFormatTest.same(text, expected, CidrNetworkFormatTest::outcome,
                        format::readCidrInet4Network, format::readCidrInet4Network, format::readCidrInet4Network,
                        format::isValid, format::readString, (sink, t) -> format.write(sink, t));
                assertEquals(expected.startsWith("value"), format.tryReadCidrInet4Network(text).isPresent(), text);
                format.tryReadCidrInet4Network(text).ifPresent(network ->
                        assertEquals(network, format.readCidrInet4Network(text), text));
            }
        }
        for (String[] row : READS6) {
            for (CidrInet6NetworkFormat format : List.of(CidrInet6NetworkFormat.STANDARD, SIX)) {
                String text = row[0];
                String expected = row[format == SIX ? 2 : 1];
                InternetAddressFormatTest.same(text, expected, CidrNetworkFormatTest::outcome,
                        format::readCidrInet6Network, format::readCidrInet6Network, format::readCidrInet6Network,
                        format::isValid, format::readString, (sink, t) -> format.write(sink, t));
                assertEquals(expected.startsWith("value"), format.tryReadCidrInet6Network(text).isPresent(), text);
                format.tryReadCidrInet6Network(text).ifPresent(network ->
                        assertEquals(network, format.readCidrInet6Network(text), text));
            }
        }
        assertEquals(OptionalLong.of(8), FOUR.minPrefix());
        assertEquals(OptionalLong.of(64), SIX.maxPrefix());
        assertEquals(OptionalLong.empty(), CidrInet6NetworkFormat.STANDARD.minPrefix());
        assertEquals(OptionalLong.empty(), CidrInet4NetworkFormat.STANDARD.maxPrefix());
        assertEquals(Optional.of(List.of(CidrInet4Network.parse("10.0.0.0/8"))), FOUR.within());
        assertEquals(Optional.of(List.of(CidrInet6Network.parse("2001:db8:1::/48"))), SIX.excluding());
        assertEquals(Optional.empty(), CidrInet4NetworkFormat.STANDARD.within());
        assertEquals(Optional.empty(), CidrInet6NetworkFormat.STANDARD.excluding());
    }

    /**
     * What a read answered: its value, or the refusal's kind and its reason and index, with those of the address's
     * refusal that caused it, or its constraint.
     */
    static String outcome(Supplier<Object> read, int from) {
        try {
            return "value " + read.get();
        } catch (CidrSyntaxException e) {
            String cause = e.getCause() instanceof InternetAddressSyntaxException address
                    ? ", caused by " + address.reason() + " at " + (address.index() - from) : "";
            return "syntax " + e.reason() + " at " + (e.index() - from) + cause;
        } catch (CidrConstraintException e) {
            return "constraint " + e.constraint();
        }
    }

    /** Host bits set are no network of the format: a write refuses them as the read of the text refuses them. */
    @Test
    void aWriteOfHostBitsOrOfANetworkTheOptionsRefuseAppendsNothing() {
        StringBuilder sink = new StringBuilder("kept");
        assertEquals(Constraint.ZERO_HOST_BITS, assertThrows(CidrConstraintException.class,
                () -> CidrInet4NetworkFormat.STANDARD.write(sink, CidrInet4Network.parse("192.0.2.1/24")))
                .constraint());
        assertEquals(Constraint.ZERO_HOST_BITS, assertThrows(CidrConstraintException.class,
                () -> CidrInet6NetworkFormat.STANDARD.write(sink, CidrInet6Network.parse("2001:db8::1/32")))
                .constraint());
        assertEquals(Constraint.MIN_PREFIX, assertThrows(CidrConstraintException.class,
                () -> FOUR.write(sink, 0x0A000000, 7)).constraint());
        assertEquals(Constraint.MAX_PREFIX, assertThrows(CidrConstraintException.class,
                () -> FOUR.write(sink, 0x0A000000, 31)).constraint());
        assertEquals(Constraint.WITHIN, assertThrows(CidrConstraintException.class,
                () -> FOUR.write(sink, 0x0B000000, 8)).constraint());
        assertEquals(Constraint.EXCLUDING, assertThrows(CidrConstraintException.class,
                () -> FOUR.write(new byte[20], 0, 0x0A000000, 8)).constraint(), "overlap, not containment");
        assertEquals(Constraint.EXCLUDING, assertThrows(CidrConstraintException.class,
                () -> SIX.write(sink, 0x20010DB800010000L, 0, 48)).constraint());
        assertEquals(Constraint.WITHIN, assertThrows(CidrConstraintException.class,
                () -> SIX.write(new byte[60], 0, 0x20010DB900000000L, 0, 32)).constraint());
        assertEquals(InternetTextException.Reason.PREFIX_LENGTH, assertThrows(InternetTextException.class,
                () -> CidrInet4NetworkFormat.STANDARD.write(sink, 0, 33)).reason());
        assertEquals(InternetTextException.Reason.PREFIX_LENGTH, assertThrows(InternetTextException.class,
                () -> CidrInet6NetworkFormat.STANDARD.write(sink, 0, 0, -1)).reason());
        assertEquals(InternetTextException.Reason.PREFIX_LENGTH, assertThrows(InternetTextException.class,
                () -> CidrInet6NetworkFormat.STANDARD.write(new byte[50], 0, 0, 0, 129)).reason());
        assertEquals(InternetTextException.Reason.PREFIX_LENGTH, assertThrows(InternetTextException.class,
                () -> CidrInet4NetworkFormat.STANDARD.write(new byte[20], 0, 0, -1)).reason());
        assertEquals("kept", sink.toString());
        assertFalse(CidrInet6NetworkFormat.STANDARD.isWritable(0, 0, 129));
        assertFalse(CidrInet6NetworkFormat.STANDARD.isWritable(0, 0, -1));
        assertFalse(CidrInet4NetworkFormat.STANDARD.isWritable(0, 33));
        assertFalse(CidrInet4NetworkFormat.STANDARD.isWritable(0, -1));
        assertTrue(CidrInet6NetworkFormat.STANDARD.isWritable(0, 0, 128));
        assertTrue(CidrInet4NetworkFormat.STANDARD.isWritable(0, 32));
        assertFalse(CidrInet4NetworkFormat.STANDARD.isWritable(1, 31), "host bits set");
        assertTrue(FOUR.isWritable(CidrInet4Network.parse("10.2.0.0/16")));
        assertFalse(FOUR.isWritable(0x0A000000, 31));
        assertFalse(SIX.isWritable(CidrInet6Network.parse("2001:db9::/32")));
        assertTrue(SIX.isWritable(0x20010DB800020000L, 0, 48));
        assertFalse(SIX.isWritable(0x20010DB800010000L, 0, 48));
        assertFalse(FOUR.isWritable((CidrInet4Network) null));
        assertFalse(SIX.isWritable((CidrInet6Network) null));
        assertFalse(SIX.isWritable((CharSequence) null));
        assertTrue(FOUR.isWritable("10.2.0.0/16"));
        assertFalse(FOUR.isWritable("10.2.0.0/31"));
        assertFalse(FOUR.isWritable("10.2.0.0/33"));
    }

    @Test
    void aFormatThrowsWhatItsRefusalsAnswerAndItsQuietReadsCallNone() {
        RuntimeException answered = new RuntimeException();
        int[] handed = new int[2];
        List<Object> formats = new ArrayList<>();
        CidrInet4NetworkFormat format = CidrInet4NetworkFormat.builder().maxPrefix(24)
                .readRefusal(new CidrInet4NetworkFormat.ReadRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                            CidrSyntaxException.Reason reason, int index) {
                        throw new AssertionError("refused as syntax");
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, int from, int to,
                            CidrInet4NetworkFormat format, Constraint constraint) {
                        throw new AssertionError("refused for " + constraint + ", which is a bound");
                    }

                    @Override
                    public RuntimeException hostBits(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                            long prefixLength) {
                        throw new AssertionError("refused for host bits, which is no bound");
                    }

                    @Override
                    public RuntimeException bound(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                            Constraint constraint, long prefixLength, long bound) {
                        handed[0] = (int) prefixLength;
                        handed[1] = (int) bound;
                        formats.add(format);
                        return answered;
                    }
                })
                .writeRefusal(new CidrInet4NetworkFormat.WriteRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, CidrInet4NetworkFormat format,
                            CidrSyntaxException.Reason reason, int index) {
                        formats.add(format);
                        return answered;
                    }

                    @Override
                    public RuntimeException bound(CharSequence text, CidrInet4NetworkFormat format,
                            Constraint constraint, long prefixLength, long bound) {
                        formats.add(format);
                        return answered;
                    }

                    @Override
                    public RuntimeException unwritable(CidrInet4NetworkFormat format,
                            InternetTextException.Reason reason) {
                        formats.add(format);
                        return answered;
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, CidrInet4NetworkFormat format,
                            Constraint constraint) {
                        formats.add(format);
                        return answered;
                    }

                    @Override
                    public RuntimeException hostBits(CharSequence text, CidrInet4NetworkFormat format,
                            long prefixLength) {
                        formats.add(format);
                        return answered;
                    }
                }).build();
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.readCidrInet4Network("10.0.0.0/25")));
        assertEquals(25, handed[0], "the prefix length read");
        assertEquals(24, handed[1], "the bound it broke");
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(), 0, 25)));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(), "x")));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(),
                "10.0.0.0/25")));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(),
                CidrInet4Network.parse("10.0.0.0/25"))));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(), 0, 33)));
        assertEquals(6, formats.size());
        for (Object handedFormat : formats) {
            assertSame(format, handedFormat, "each refusal is handed the format that refused");
        }
        assertFalse(format.isValid("10.0.0.0/25"));
        assertFalse(format.isValid("10.0.0.0/2x"));
        assertEquals(Optional.empty(), format.tryReadValue("10.0.0.0/25", (address, prefixLength) -> {
            throw new AssertionError("a value made of a network refused");
        }));
        assertEquals(Optional.empty(), format.tryReadString("10.0.0.1/24"));
    }

    @Test
    void theBuilderRefusesIncoherentOptions() {
        assertEquals("minPrefix 33 is outside 0-32, the prefix lengths of an IPv4 network", assertThrows(
                IllegalArgumentException.class, () -> CidrInet4NetworkFormat.builder().minPrefix(33).build())
                .getMessage());
        assertEquals("maxPrefix 4294967424 is outside 0-128, the prefix lengths of an IPv6 network", assertThrows(
                IllegalArgumentException.class, () -> CidrInet6NetworkFormat.builder().maxPrefix(0x1_0000_0080L)
                        .build()).getMessage(), "a long beyond an int is refused, not cut to one");
        assertThrows(IllegalArgumentException.class, () -> CidrInet6NetworkFormat.builder().minPrefix(64)
                .maxPrefix(32).build());
        assertEquals("within is empty, so the format would admit nothing", assertThrows(IllegalArgumentException.class,
                () -> CidrInet6NetworkFormat.builder().within(List.of()).build()).getMessage());
    }
}
