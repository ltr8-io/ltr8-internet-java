package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.internet.CidrConstraintException.Constraint;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.SplittableRandom;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * {@link CidrInet4NetworkFormat} and {@link CidrInet6NetworkFormat}: what each writes reads back to the same network,
 * each reads as the parser of the same options does, and a network of host bits set, or one the options refuse, is
 * not written.
 */
class CidrNetworkFormatTest {

    private static final List<String> TEXTS4 = List.of("10.0.0.0/8", "10.0.0.1/8", "192.0.2.0/24", "192.0.2.0/33",
            "192.0.2.0", "192.0.2.0/", "192.0.2.0/024", "192.0.2/24", "0.0.0.0/0", "10.1.0.0/16", "10.0.0.0/7",
            "10.2.0.0/30", "1.2.3.4/32/1", "\uFF11.2.3.4/32");
    private static final List<String> TEXTS6 = List.of("2001:db8::/32", "2001:db8::1/32", "2001:db8:1::/48",
            "2001:DB8::/32", "::/0", "::/129", "2001:db8::/032", "2001:db8::", "2001:db8::/64", "2001:db8:1:2::/64",
            "fe80::/10", "1::2::3/64");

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
    void eachReadAnswersAndRefusesAsTheParserOfTheSameOptionsDoes() {
        CidrNetworkParser<CidrInet4Network, CidrInet4Network> four = CidrInet4Network.parser().minPrefix(8)
                .maxPrefix(30).within(FOUR.within()).excluding(FOUR.excluding()).build();
        for (String text : TEXTS4) {
            for (CidrInet4NetworkFormat format : List.of(CidrInet4NetworkFormat.STANDARD, FOUR)) {
                CidrNetworkParser<CidrInet4Network, CidrInet4Network> parser =
                        format == FOUR ? four : CidrNetworkParser.IPV4;
                InternetAddressFormatTest.same(text, parser::parse, parser::parse, parser::parse, parser::isValid,
                        format::readCidrInet4Network, format::readCidrInet4Network, format::readCidrInet4Network,
                        format::isValid, format::readString, (sink, t) -> format.write(sink, t));
                assertEquals(outcome(() -> parser.parse(text)), outcome(() -> format.readCidrInet4Network(text)));
                assertEquals(parser.tryParse(text), format.tryReadCidrInet4Network(text), text);
            }
        }
        CidrNetworkParser<CidrInet6Network, CidrInet6Network> six = CidrInet6Network.parser().minPrefix(16)
                .maxPrefix(64).within(SIX.within()).excluding(SIX.excluding()).build();
        for (String text : TEXTS6) {
            for (CidrInet6NetworkFormat format : List.of(CidrInet6NetworkFormat.STANDARD, SIX)) {
                CidrNetworkParser<CidrInet6Network, CidrInet6Network> parser =
                        format == SIX ? six : CidrNetworkParser.IPV6;
                InternetAddressFormatTest.same(text, parser::parse, parser::parse, parser::parse, parser::isValid,
                        format::readCidrInet6Network, format::readCidrInet6Network, format::readCidrInet6Network,
                        format::isValid, format::readString, (sink, t) -> format.write(sink, t));
                assertEquals(outcome(() -> parser.parse(text)), outcome(() -> format.readCidrInet6Network(text)));
                assertEquals(parser.tryParse(text), format.tryReadCidrInet6Network(text), text);
            }
        }
        assertEquals(OptionalInt.of(8), FOUR.minPrefix());
        assertEquals(OptionalInt.of(64), SIX.maxPrefix());
        assertEquals(OptionalInt.empty(), CidrInet6NetworkFormat.STANDARD.minPrefix());
    }

    static String outcome(Supplier<Object> read) {
        try {
            return "value " + read.get();
        } catch (CidrSyntaxException e) {
            return "syntax " + e.reason() + " at " + e.index() + ": " + e.getMessage() + ", caused by "
                    + e.getCause();
        } catch (CidrConstraintException e) {
            return "constraint " + e.constraint() + ": " + e.getMessage();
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
        assertThrows(IllegalArgumentException.class, () -> CidrInet4NetworkFormat.STANDARD.write(sink, 0, 33));
        assertThrows(IllegalArgumentException.class, () -> CidrInet6NetworkFormat.STANDARD.write(sink, 0, 0, -1));
        assertThrows(IllegalArgumentException.class, () -> CidrInet6NetworkFormat.STANDARD.violation(0, 0, 129));
        assertEquals("kept", sink.toString());
        assertEquals(Optional.of(Constraint.ZERO_HOST_BITS), CidrInet4NetworkFormat.STANDARD.violation(1, 31));
        assertEquals(Optional.empty(), FOUR.violation(CidrInet4Network.parse("10.2.0.0/16")));
        assertEquals(Optional.of(Constraint.WITHIN), SIX.violation(CidrInet6Network.parse("2001:db9::/32")));
    }

    @Test
    void aFormatThrowsWhatItsRefusalsAnswerAndItsQuietReadsCallNone() {
        RuntimeException answered = new RuntimeException();
        int[] handed = new int[2];
        CidrInet4NetworkFormat format = CidrInet4NetworkFormat.builder().maxPrefix(24)
                .readRefusal(new CidrInet4NetworkFormat.ReadRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, int from, int to,
                            CidrSyntaxException.Reason reason, int index) {
                        throw new AssertionError("refused as syntax");
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint,
                            int address, int prefixLength) {
                        handed[0] = address;
                        handed[1] = prefixLength;
                        return answered;
                    }
                })
                .writeRefusal(new CidrInet4NetworkFormat.WriteRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, CidrSyntaxException.Reason reason, int index) {
                        return answered;
                    }

                    @Override
                    public RuntimeException constraint(CidrInet4Network network, Constraint constraint) {
                        return answered;
                    }

                    @Override
                    public RuntimeException constraint(long address, long prefixLength, Constraint constraint) {
                        return answered;
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, Constraint constraint) {
                        return answered;
                    }
                }).build();
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.readCidrInet4Network("10.0.0.0/25")));
        assertEquals(0x0A000000, handed[0]);
        assertEquals(25, handed[1]);
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(), 0, 25)));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(), "x")));
        assertFalse(format.isValid("10.0.0.0/25"));
        assertFalse(format.isValid("10.0.0.0/2x"));
        assertEquals(Optional.empty(), format.tryReadValue("10.0.0.0/25", (address, prefixLength) -> {
            throw new AssertionError("a value made of a network refused");
        }));
        assertEquals(Optional.empty(), format.tryReadString("10.0.0.1/24"));
    }

    @Test
    void theBuilderRefusesWhatTheParsersBuilderRefuses() {
        assertThrows(IllegalArgumentException.class, () -> CidrInet4NetworkFormat.builder().minPrefix(33).build());
        assertThrows(IllegalArgumentException.class, () -> CidrInet6NetworkFormat.builder().minPrefix(64)
                .maxPrefix(32).build());
        assertThrows(IllegalArgumentException.class, () -> CidrInet6NetworkFormat.builder().within(List.of()).build());
    }
}
