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
 * {@link MacAddressFormat}: what it writes reads back to the same address, each form of a read answers and refuses
 * with the same reason and index, and its quiet reads call no refusal.
 */
class MacAddressFormatTest {

    private static final MacAddressFormat EUI64 = MacAddressFormat.builder().width(Width.EUI_64).build();

    /** Texts of both widths, admitted and refused, ASCII and not, and what an EUI-48 and an EUI-64 format read. */
    private static final String[][] READS = {
        {"00-00-5E-00-53-01", "00005e005301", "refused LENGTH at 17"},
        {"00:00:5e:00:53:01", "00005e005301", "refused LENGTH at 17"},
        {"aa-BB-cc-DD-ee-FF", "aabbccddeeff", "refused LENGTH at 17"},
        {"00-00-5E-00-53", "refused LENGTH at 14", "refused LENGTH at 14"},
        {"00-00-5E-00-53-01-", "refused LENGTH at 17", "refused LENGTH at 18"},
        {"00-00-5E:00-53-01", "refused SEPARATOR at 8", "refused SEPARATOR at 8"},
        {"00:00:5E:00:53:0G", "refused DIGIT at 16", "refused DIGIT at 16"},
        {"00 00 5E 00 53 01", "refused SEPARATOR at 2", "refused SEPARATOR at 2"},
        {"", "refused LENGTH at 0", "refused LENGTH at 0"},
        {"0", "refused LENGTH at 1", "refused LENGTH at 1"},
        {"00-00-5E-00-53-01-02-03", "refused LENGTH at 17", "00005e0053010203"},
        {"00:00:5E:00:53:01:02:03", "refused LENGTH at 17", "00005e0053010203"},
        {"00-00-5E-00-53-01-02", "refused LENGTH at 17", "refused LENGTH at 20"},
        {"\u00E9\u00E9-00", "refused DIGIT at 0", "refused DIGIT at 0"},
        {"\uFF10\uFF10-00-5E-00-53-01", "refused DIGIT at 0", "refused DIGIT at 0"},
        {"00-00-5E-00-53-0\uD83D\uDE00", "refused DIGIT at 16", "refused DIGIT at 16"},
        {"FF-FF-FF-FF-FF-FF-FF-FF", "refused LENGTH at 17", "ffffffffffffffff"}};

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
    void eachReadAnswersAndRefusesWithItsReasonAndIndex() {
        for (String[] row : READS) {
            for (MacAddressFormat format : List.of(MacAddressFormat.STANDARD, EUI64)) {
                String text = row[0];
                String expected = row[format == EUI64 ? 2 : 1];
                boolean admitted = !expected.startsWith("refused");
                assertEquals(expected, outcome(() -> format.readBytes(text), 0), text);
                String buffer = "ab" + text + "c";
                assertEquals(expected, outcome(() -> format.readBytes(buffer, 2, text.length() + 2), 2), text);
                byte[] octets = text.getBytes(StandardCharsets.UTF_8);
                assertEquals(expected, outcome(() -> format.readBytes(octets, 0, octets.length), 0), text);
                assertEquals(admitted, format.isValid(text), text);
                assertEquals(admitted, format.isValid(octets, 0, octets.length), text);
                assertEquals(admitted, format.tryReadBytes(text).isPresent(), text);
                assertEquals(admitted, format.tryReadLong(text).isPresent(), text);
                assertEquals(admitted ? Optional.of(text) : Optional.empty(), format.tryReadString(text));
                if (admitted) {
                    assertSame(text, format.readString(text), "a whole String is answered itself");
                    assertEquals(text, format.readString(octets, 0, octets.length));
                }
                assertEquals(expected, outcome(() -> {
                    format.readString(text);
                    return format.readBytes(text);
                }, 0), text);
                assertEquals(expected, outcome(() -> {
                    StringBuilder sink = new StringBuilder();
                    format.write(sink, text);
                    assertEquals(text, sink.toString());
                    return format.readBytes(text);
                }, 0), text);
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
        assertEquals(InternetTextException.Reason.EUI_WIDTH, assertThrows(InternetTextException.class,
                () -> MacAddressFormat.STANDARD.write(sink, new byte[8]),
                "an array of another width is no EUI-48 address").reason());
        assertEquals(InternetTextException.Reason.EUI_WIDTH, assertThrows(InternetTextException.class,
                () -> MacAddressFormat.STANDARD.write(sink, 1L << 48),
                "a bit above the 48th is no EUI-48 address").reason());
        assertEquals(InternetTextException.Reason.EUI_WIDTH, assertThrows(InternetTextException.class,
                () -> MacAddressFormat.STANDARD.write(new byte[17], 0, -1L)).reason());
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
        Object[] formats = new Object[2];
        MacAddressFormat format = MacAddressFormat.builder().width(Width.EUI_64)
                .readRefusal((text, from, to, refusing, reason, index) -> {
                    handed[0] = refusing.width().bits();
                    handed[1] = from;
                    handed[2] = index;
                    formats[0] = refusing;
                    return read;
                })
                .writeRefusal(new MacAddressFormat.WriteRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, MacAddressFormat refusing,
                            MacAddressSyntaxException.Reason reason, int index) {
                        formats[1] = refusing;
                        return write;
                    }

                    @Override
                    public RuntimeException unwritable(MacAddressFormat refusing, InternetTextException.Reason reason) {
                        formats[1] = refusing;
                        return write;
                    }
                }).build();
        assertSame(read, assertThrows(RuntimeException.class, () -> format.readBytes("xx00-00-5E-00", 2, 13)));
        assertArrayEquals(new int[] {64, 2, 13}, handed);
        assertSame(write, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(), "00")));
        assertSame(format, formats[0], "the read's refusal is handed the format, which carries the width");
        assertSame(format, formats[1], "the write's refusal is handed the format, which carries the width");
    }

    @Test
    void anAddressIsWritableExactlyWhereItHasTheFormatsWidth() {
        assertTrue(MacAddressFormat.STANDARD.isWritable(new byte[6]));
        assertFalse(MacAddressFormat.STANDARD.isWritable(new byte[8]));
        assertTrue(EUI64.isWritable(new byte[8]));
        assertFalse(EUI64.isWritable(new byte[6]));
        assertFalse(MacAddressFormat.STANDARD.isWritable((byte[]) null));
        assertFalse(EUI64.isWritable((byte[]) null));
        assertFalse(EUI64.isWritable((CharSequence) null));
        assertTrue(EUI64.isWritable("00-00-5E-FF-FE-00-53-01"));
        assertFalse(EUI64.isWritable("00-00-5E-00-53-01"));
        assertTrue(MacAddressFormat.STANDARD.isWritable(0xFFFF_FFFF_FFFFL));
        assertFalse(MacAddressFormat.STANDARD.isWritable(1L << 48));
        assertFalse(MacAddressFormat.STANDARD.isWritable(-1L));
        assertTrue(EUI64.isWritable(-1L));
        assertEquals(Width.EUI_48, MacAddressFormat.STANDARD.width());
        assertEquals(Width.EUI_64, EUI64.width());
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
        assertEquals("MacAddressValue answered null, which no read answers", assertThrows(NullPointerException.class,
                () -> format.tryReadValue("00-00-5E-00-53-01", address -> null)).getMessage(),
                "a value function's null is refused, as a read refuses it");
        assertEquals("MacAddressValue answered null, which no read answers", assertThrows(NullPointerException.class,
                () -> format.readValue("00-00-5E-00-53-01", address -> null)).getMessage());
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

    /** What a read answered, as text: the octets in hexadecimal, or the refusal's reason and index from {@code from}. */
    static String outcome(java.util.function.Supplier<Object> read, int from) {
        try {
            Object answer = read.get();
            return answer instanceof byte[] octets ? java.util.HexFormat.of().formatHex(octets) : String.valueOf(answer);
        } catch (MacAddressSyntaxException e) {
            return "refused " + e.reason() + " at " + (e.index() - from);
        }
    }
}
