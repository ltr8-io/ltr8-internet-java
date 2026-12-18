package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The windows' reads: a unit, the code point at an index and the index after it, of UTF-16 and of UTF-8 in an array, a
 * direct buffer and a buffer read where it is, each over a range that starts inside what it is a window of.
 */
class InputTest {

    /** {@code text} at {@code [pad, pad + length)} of an array padded on each side with ASCII. */
    private static byte[] padded(int pad, int... octets) {
        byte[] padded = new byte[pad + octets.length + pad];
        java.util.Arrays.fill(padded, (byte) 'z');
        for (int i = 0; i < octets.length; i++) {
            padded[pad + i] = (byte) octets[i];
        }
        return padded;
    }

    /** Every window of octets over {@code [from, to)} of {@code octets}: an array, a direct buffer, a slice. */
    private static List<Input> octetWindows(byte[] octets, int from, int to) {
        ByteBuffer direct = ByteBuffer.allocateDirect(octets.length).put(octets).clear();
        ByteBuffer outer = ByteBuffer.allocate(octets.length + 5);
        outer.position(5);
        ByteBuffer slice = outer.slice().put(octets).clear();
        return List.of(Input.of(octets, from, to), Input.of(direct, from, to), Input.of(slice, from, to),
                Input.of(ByteBuffer.wrap(octets).asReadOnlyBuffer(), from, to));
    }

    @Test
    void aBufferIsReadAsItsArrayOnlyWhereTheArrayIsItFromItsFirstElement() {
        byte[] octets = {'a', 'b'};
        assertInstanceOf(Utf8Array.class, Input.of(ByteBuffer.wrap(octets), 0, 2));
        assertInstanceOf(Utf8Buffer.class, Input.of(ByteBuffer.allocateDirect(2), 0, 2));
        assertInstanceOf(Utf8Buffer.class, Input.of(ByteBuffer.wrap(octets).asReadOnlyBuffer(), 0, 2));
        ByteBuffer outer = ByteBuffer.allocate(4);
        outer.position(1);
        assertInstanceOf(Utf8Buffer.class, Input.of(outer.slice(), 0, 2));
    }

    @Test
    void asciiIsItsUnitInEveryWindow() {
        String text = "aZ~%/";
        byte[] octets = text.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        List<Input> windows = new ArrayList<>(octetWindows(octets, 0, octets.length));
        windows.add(Input.of(text));
        windows.add(Input.of(new StringBuilder(text)));
        for (Input window : windows) {
            for (int i = 0; i < text.length(); i++) {
                assertEquals(text.charAt(i), window.unit(i), window + " " + i);
                assertEquals(text.charAt(i), window.codePointAt(i), window + " " + i);
                assertEquals(i + 1, window.next(i), window + " " + i);
            }
            assertEquals(3, window.indexOf('%', 0, 5));
            assertEquals(-1, window.indexOf('%', 0, 3));
            assertEquals(-1, window.indexOf('%', 4, 5));
        }
    }

    @Test
    void aUnitOfOctetsIsUnsigned() {
        for (Input window : octetWindows(new byte[] {(byte) 0xFF, (byte) 0x80}, 0, 2)) {
            assertEquals(0xFF, window.unit(0));
            assertEquals(0x80, window.unit(1));
        }
    }

    @Test
    void sequencesOfTwoThreeAndFourOctetsAreDecodedAndSteppedPast() {
        int[][] sequences = {{0xC2, 0x80}, {0xC3, 0xA9}, {0xDF, 0xBF}, {0xE0, 0xA0, 0x80}, {0xE2, 0x82, 0xAC},
                {0xED, 0x9F, 0xBF}, {0xEE, 0x80, 0x80}, {0xEF, 0xBF, 0xBF}, {0xF0, 0x90, 0x80, 0x80},
                {0xF0, 0x9F, 0x98, 0x80}, {0xF4, 0x8F, 0xBF, 0xBF}};
        int[] codePoints = {0x80, 0xE9, 0x7FF, 0x800, 0x20AC, 0xD7FF, 0xE000, 0xFFFF, 0x10000, 0x1F600, 0x10FFFF};
        for (int s = 0; s < sequences.length; s++) {
            byte[] octets = padded(3, sequences[s]);
            for (Input window : octetWindows(octets, 3, 3 + sequences[s].length)) {
                assertEquals(sequences[s][0], window.unit(3));
                assertEquals(codePoints[s], window.codePointAt(3), window + " " + s);
                assertEquals(3 + sequences[s].length, window.next(3), window + " " + s);
            }
        }
    }

    @Test
    void illFormedOctetsAreNegative() {
        int[][] illFormed = {
                {0x80}, {0xBF}, // a continuation with no lead
                {0xC0, 0x80}, {0xC1, 0xBF}, // a lead that can only be overlong
                {0xE0, 0x80, 0x80}, {0xE0, 0x9F, 0xBF}, // three octets overlong
                {0xF0, 0x80, 0x80, 0x80}, {0xF0, 0x8F, 0xBF, 0xBF}, // four octets overlong
                {0xED, 0xA0, 0x80}, {0xED, 0xBF, 0xBF}, // an encoded surrogate
                {0xF4, 0x90, 0x80, 0x80}, {0xF5, 0x80, 0x80, 0x80}, {0xFF}, // beyond U+10FFFF
                {0xC3, 0x41}, {0xE2, 0x82, 0x41}, {0xF0, 0x9F, 0x98, 0x41}, {0xE2, 0xC0, 0xAC}, // a bad continuation
        };
        for (int[] sequence : illFormed) {
            byte[] octets = padded(2, sequence);
            for (Input window : octetWindows(octets, 2, 2 + sequence.length)) {
                assertTrue(window.codePointAt(2) < 0, () -> window + " " + java.util.Arrays.toString(sequence));
                assertTrue(window.next(2) > 2, "a step always moves on");
            }
        }
    }

    @Test
    void aSequenceTheWindowsEndCutsIsNegativeAndTheOctetsAfterItAreNotRead() {
        int[][] whole = {{0xC3, 0xA9}, {0xE2, 0x82, 0xAC}, {0xF0, 0x9F, 0x98, 0x80}};
        for (int[] sequence : whole) {
            byte[] octets = padded(1, sequence);
            for (int cut = 1; cut < sequence.length; cut++) {
                for (Input window : octetWindows(octets, 1, 1 + cut)) {
                    assertTrue(window.codePointAt(1) < 0, () -> window + " " + java.util.Arrays.toString(sequence));
                }
            }
            for (Input window : octetWindows(octets, 1, 1 + sequence.length)) {
                assertTrue(window.codePointAt(1) > 0x7F);
            }
        }
    }

    @Test
    void aSurrogatePairIsOneCodePointAndALoneSurrogateIsItself() {
        String text = "a😀b\uD800c\uDC00\uDBFF";
        for (CharSequence sequence : List.of(text, new StringBuilder(text))) {
            Input window = Input.of(sequence);
            assertEquals(0xD83D, window.unit(1));
            assertEquals(0x1F600, window.codePointAt(1));
            assertEquals(3, window.next(1));
            assertEquals(0xDE00, window.codePointAt(2), "a low surrogate read alone");
            assertEquals(0xD800, window.codePointAt(4));
            assertEquals(5, window.next(4));
            assertEquals(0xDC00, window.codePointAt(6));
            assertEquals(7, window.next(6));
            assertEquals(0xDBFF, window.codePointAt(7), "a high surrogate at the end");
            assertEquals(8, window.next(7));
        }
    }

    @Test
    void aPairTheWindowsEndCutsIsItsHighSurrogateAndTheLowOneIsNotRead() {
        StringBuilder text = new StringBuilder("x😀");
        CharSequence guarded = new CharSequence() {
            @Override
            public int length() {
                return text.length();
            }

            @Override
            public char charAt(int index) {
                if (index == 2) {
                    throw new AssertionError("read past the window");
                }
                return text.charAt(index);
            }

            @Override
            public CharSequence subSequence(int start, int end) {
                throw new AssertionError("copied");
            }
        };
        Input window = Input.of(guarded, 1, 2);
        assertEquals(0xD83D, window.codePointAt(1));
        assertEquals(2, window.next(1));
    }

    @Test
    void aWindowIsReAimedInPlaceAndCheckedOnceThere() {
        byte[] octets = "abcédef".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        Utf8Array array = Input.of(octets, 0, 2);
        assertSame(array, array.window(3, 5));
        assertEquals(3, array.from());
        assertEquals(5, array.to());
        assertEquals(0xE9, array.codePointAt(3));
        assertThrows(IndexOutOfBoundsException.class, () -> array.window(5, octets.length + 1));
        assertThrows(IndexOutOfBoundsException.class, () -> array.window(2, 1));

        ByteBuffer buffer = ByteBuffer.allocateDirect(octets.length).put(octets).flip();
        buffer.position(4);
        Utf8Buffer direct = (Utf8Buffer) Input.of(buffer, 0, 1);
        assertSame(direct, direct.window(3, 5));
        assertEquals(0xE9, direct.codePointAt(3));
        assertEquals(4, buffer.position(), "a buffer's position is left as it was");
        assertEquals(octets.length, buffer.limit());
        buffer.limit(4);
        assertThrows(IndexOutOfBoundsException.class, () -> direct.window(3, 5), "a window is within the limit");

        ByteBuffer heap = ByteBuffer.wrap(octets);
        heap.limit(4);
        assertThrows(IndexOutOfBoundsException.class, () -> Input.of(heap, 0, 5), "an array's window is too");
        Chars chars = Input.of("abcdef", 1, 2);
        assertSame(chars, chars.window(4, 6));
        assertThrows(IndexOutOfBoundsException.class, () -> chars.window(4, 7));
    }

    /** A buffer's decoding is an array's, over every lead and second octet and the bounds of the third and fourth. */
    @Test
    void aBufferDecodesAsAnArrayDoes() {
        int[] continuations = {0x00, 0x7F, 0x80, 0x8F, 0x90, 0x9F, 0xA0, 0xBF, 0xC0, 0xFF};
        byte[] octets = new byte[4];
        ByteBuffer direct = ByteBuffer.allocateDirect(4);
        Utf8Buffer buffer = new Utf8Buffer(direct, 0, 4);
        for (int lead = 0; lead <= 0xFF; lead++) {
            for (int second = 0; second <= 0xFF; second++) {
                for (int third : continuations) {
                    for (int fourth : continuations) {
                        octets[0] = (byte) lead;
                        octets[1] = (byte) second;
                        octets[2] = (byte) third;
                        octets[3] = (byte) fourth;
                        direct.clear().put(octets).clear();
                        for (int to = 1; to <= 4; to++) {
                            int expected = Utf8Array.codePointAt(octets, 0, to);
                            if (expected != buffer.window(0, to).codePointAt(0)) {
                                assertEquals(expected, buffer.codePointAt(0),
                                        "%02X %02X %02X %02X to %d".formatted(lead, second, third, fourth, to));
                            }
                        }
                        assertEquals(Input.of(octets, 0, 4).next(0), buffer.window(0, 4).next(0));
                    }
                }
            }
        }
    }

    @Test
    void aBuffersViewIsItsOctetsAndReadsAsUtf8() {
        byte[] octets = "aé€".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        ByteBuffer direct = ByteBuffer.allocateDirect(octets.length + 2).put(new byte[] {'x', 'y'}).put(octets).flip();
        Utf8Buffer.View view = new Utf8Buffer(direct, 0, direct.limit()).text();
        assertEquals(direct.limit(), view.length());
        assertEquals(0xC3, view.charAt(3));
        assertEquals("aé€", Octets.string(view, 2, direct.limit()));
        assertEquals("é", Octets.string(view, 3, 5));
        assertSame(view, Octets.of(view));
        assertEquals("�", Octets.string(view, 3, 4), "an ill-formed subpart is U+FFFD, as of an array");
    }
}
