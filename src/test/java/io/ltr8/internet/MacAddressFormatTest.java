package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.internet.MacAddressFormat.Width;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

/**
 * {@link MacAddressFormat}: what it writes reads back to the same address, it reads as the parser reads and refuses
 * with the parser's reason and index, and its quiet reads call no refusal.
 */
class MacAddressFormatTest {

    private static final MacAddressFormat EUI64 = MacAddressFormat.builder().width(Width.EUI_64).build();

    /** Texts of both widths, admitted and refused, ASCII and not, to hold each read to the parser's. */
    private static final List<String> TEXTS = List.of("00-00-5E-00-53-01", "00:00:5e:00:53:01", "aa-BB-cc-DD-ee-FF",
            "00-00-5E-00-53", "00-00-5E-00-53-01-", "00-00-5E:00-53-01", "00:00:5E:00:53:0G", "00 00 5E 00 53 01",
            "", "0", "00-00-5E-00-53-01-02-03", "00:00:5E:00:53:01:02:03", "00-00-5E-00-53-01-02", "\u00E9\u00E9-00",
            "\uFF10\uFF10-00-5E-00-53-01", "00-00-5E-00-53-0\uD83D\uDE00", "FF-FF-FF-FF-FF-FF-FF-FF");

    @Test
    void aWriteReadsBackToTheSameAddress() {
        SplittableRandom random = new SplittableRandom(48);
        for (int i = 0; i < 2_000; i++) {
            long bits = random.nextLong();
            for (MacAddressFormat format : List.of(MacAddressFormat.STANDARD, EUI64)) {
                long address = format.width() == Width.EUI_48 ? bits >>> 16 : bits;
                StringBuilder sink = new StringBuilder("> ");
                format.write(sink, address);
                String text = sink.substring(2);
                assertEquals(address, format.readLong(text), text);
                assertEquals(address, format.readLong(sink, 2, sink.length()), text);
                byte[] octets = format.readBytes(text);
                StringBuilder again = new StringBuilder();
                format.write(again, octets);
                assertEquals(text, again.toString());
                byte[] destination = new byte[30];
                int end = format.write(destination, 3, address);
                assertEquals(text, new String(destination, 3, end - 3, StandardCharsets.US_ASCII));
                byte[] parser = new byte[23];
                int parserEnd = format.width() == Width.EUI_48 ? MacAddress.writeEui48(address, parser, 0)
                        : MacAddress.writeEui64(address, parser, 0);
                assertEquals(new String(parser, 0, parserEnd, StandardCharsets.US_ASCII), text,
                        "the format writes what the static writer writes");
            }
        }
    }

    /** RFC 9542's notation is the one spelling a write chooses: uppercase digits and hyphens. */
    @Test
    void aWriteChoosesUppercaseAndHyphens() {
        StringBuilder sink = new StringBuilder();
        MacAddressFormat.STANDARD.write(sink, MacAddressFormat.STANDARD.readBytes("0a:bc:de:f0:12:34"));
        assertEquals("0A-BC-DE-F0-12-34", sink.toString());
    }

    @Test
    void eachReadAnswersAndRefusesAsTheParserDoes() {
        for (String text : TEXTS) {
            for (MacAddressFormat format : List.of(MacAddressFormat.STANDARD, EUI64)) {
                MacAddressParser<byte[]> parser = (format.width() == Width.EUI_48 ? MacAddress.eui48Parser()
                        : MacAddress.eui64Parser()).build();
                String parsed = outcome(() -> parser.parse(text));
                assertEquals(parsed, outcome(() -> format.readBytes(text)), text);
                String buffer = "ab" + text + "c";
                assertEquals(outcome(() -> parser.parse(buffer, 2, text.length() + 2)),
                        outcome(() -> format.readBytes(buffer, 2, text.length() + 2)), text);
                byte[] octets = text.getBytes(StandardCharsets.UTF_8);
                assertEquals(outcome(() -> parser.parse(octets, 0, octets.length)),
                        outcome(() -> format.readBytes(octets, 0, octets.length)), text);
                assertEquals(parser.isValid(text), format.isValid(text), text);
                assertEquals(parser.isValid(text), format.isValid(octets, 0, octets.length), text);
                assertEquals(parser.tryParse(text).isPresent(), format.tryReadBytes(text).isPresent(), text);
                assertEquals(parser.tryParse(text).isPresent(), format.tryReadLong(text).isPresent(), text);
                assertEquals(parser.isValid(text) ? Optional.of(text) : Optional.empty(), format.tryReadString(text));
                if (parser.isValid(text)) {
                    assertSame(text, format.readString(text), "a whole String is answered itself");
                    assertEquals(text, format.readString(octets, 0, octets.length));
                }
                assertEquals(parsed, outcome(() -> {
                    format.readString(text);
                    return parser.parse(text);
                }), text);
                assertEquals(parsed, outcome(() -> {
                    StringBuilder sink = new StringBuilder();
                    format.write(sink, text);
                    assertEquals(text, sink.toString());
                    return parser.parse(text);
                }), text);
            }
        }
    }

    @Test
    void aRefusedWriteLeavesTheSinkAsItWas() {
        StringBuilder sink = new StringBuilder("kept");
        MacAddressSyntaxException refused = assertThrows(MacAddressSyntaxException.class,
                () -> MacAddressFormat.STANDARD.write(sink, "00-00-5E-00-53:01"));
        assertEquals(MacAddressSyntaxException.Reason.SEPARATOR, refused.reason());
        assertEquals(14, refused.index());
        assertThrows(IllegalArgumentException.class, () -> MacAddressFormat.STANDARD.write(sink, new byte[8]),
                "an array of another width is no EUI-48 address");
        assertThrows(IllegalArgumentException.class, () -> MacAddressFormat.STANDARD.write(sink, 1L << 48),
                "a bit above the 48th is no EUI-48 address");
        assertThrows(IllegalArgumentException.class,
                () -> MacAddressFormat.STANDARD.write(new byte[17], 0, -1L));
        assertThrows(IndexOutOfBoundsException.class, () -> EUI64.write(new byte[22], 0, 0L));
        assertEquals("kept", sink.toString());
        StringBuilder full = new StringBuilder();
        EUI64.write(full, -1L);
        assertEquals("FF-FF-FF-FF-FF-FF-FF-FF", full.toString(), "every long is an EUI-64 address");
        assertEquals(-1L, EUI64.readLong(full));
        assertEquals(OptionalLong.of(-1L), EUI64.tryReadLong(full));
    }

    @Test
    void aFormatThrowsWhatItsRefusalsAnswer() {
        RuntimeException read = new RuntimeException("read");
        RuntimeException write = new RuntimeException("write");
        int[] handed = new int[3];
        MacAddressFormat format = MacAddressFormat.builder().width(Width.EUI_64)
                .readRefusal((text, from, to, bits, reason, index) -> {
                    handed[0] = bits;
                    handed[1] = from;
                    handed[2] = index;
                    return read;
                })
                .writeRefusal((text, bits, reason, index) -> write).build();
        assertSame(read, assertThrows(RuntimeException.class, () -> format.readBytes("xx00-00-5E-00", 2, 13)));
        assertArrayEquals(new int[] {64, 2, 13}, handed);
        assertSame(write, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(), "00")));
    }

    @Test
    void theQuietReadsCallNoRefusalAndTheValueIsMadeOnceOfAnAddressAdmitted() {
        MacAddressFormat.ReadRefusal never = (text, from, to, bits, reason, index) -> {
            throw new AssertionError("a quiet read called the refusal");
        };
        MacAddressFormat format = MacAddressFormat.builder().readRefusal(never).build();
        int[] calls = new int[1];
        MacAddressValue<Long> counted = address -> {
            calls[0]++;
            return address;
        };
        assertFalse(format.isValid("00-00-5E-00-53"));
        assertEquals(Optional.empty(), format.tryReadBytes("00-00-5E-00-53"));
        assertEquals(OptionalLong.empty(), format.tryReadLong("00-00-5E-00-53"));
        assertEquals(Optional.empty(), format.tryReadValue("00-00-5E-00-53", counted));
        assertEquals(Optional.empty(), format.tryReadString("00-00-5E-00-53"));
        assertEquals(0, calls[0]);
        assertEquals(0x00005E005301L, format.readValue("00-00-5e-00-53-01", counted));
        assertEquals(1, calls[0]);
        assertEquals(Optional.empty(), format.tryReadValue("00-00-5E-00-53-01", address -> null),
                "a value function's null is answered empty");
        assertTrue(format.isValid("00-00-5E-00-53-01"));
    }

    @Test
    void theBuilderDefaultsToEui48AndTheLibrarysRefusals() {
        assertEquals(Width.EUI_48, MacAddressFormat.STANDARD.width());
        assertEquals(Width.EUI_48, MacAddressFormat.builder().build().width());
        assertEquals(48, Width.EUI_48.bits());
        assertEquals(64, Width.EUI_64.bits());
        assertSame(MacAddressFormat.ReadRefusal.throwing(), MacAddressFormat.ReadRefusal.throwing());
        assertThrows(NullPointerException.class, () -> MacAddressFormat.builder().width(null));
        assertThrows(NullPointerException.class, () -> MacAddressFormat.builder().readRefusal(null));
        assertThrows(NullPointerException.class, () -> MacAddressFormat.STANDARD.readValue("x", null));
        assertThrows(NullPointerException.class, () -> MacAddressFormat.STANDARD.write(null, 0L));
    }

    /** What a read answered, as text: the octets in hexadecimal, or the refusal's type, reason and index. */
    static String outcome(java.util.function.Supplier<Object> read) {
        try {
            Object answer = read.get();
            return answer instanceof byte[] octets ? java.util.HexFormat.of().formatHex(octets) : String.valueOf(answer);
        } catch (MacAddressSyntaxException e) {
            return "refused " + e.reason() + " at " + e.index() + ": " + e.getMessage();
        }
    }
}
