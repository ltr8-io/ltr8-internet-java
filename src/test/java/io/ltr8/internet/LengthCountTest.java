package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.unicode.units.Quote;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * The two checks of a text's length, against the code points counted with no shortcut, and how much of a text each
 * reads.
 */
class LengthCountTest {

    private static void holds(String text, int from, int to, int limit) {
        int codePoints = text.codePointCount(from, to);
        String of = "[" + from + ", " + to + ") of " + Quote.of(text) + ", " + codePoints + " code points, at " + limit;
        assertEquals(codePoints > limit, LengthLimit.isLongerThan(text, from, to, limit), of);
        assertEquals(codePoints < limit, LengthLimit.isShorterThan(text, from, to, limit), of);
    }

    @Test
    void everyTextAndRangeIsHeldToItsCodePoints() {
        char[] units = {'a', '7', '\u007F', '\u0080', '\u00E9', '\u07FF', '\u0800', '\u4E2D', '\uD7FF', '\uD83D',
            '\uDBFF', '\uDE00', '\uDC00', '\uE000', '\uFFFF'};
        Random random = new Random(3);
        for (int i = 0; i < 300_000; i++) {
            char[] text = new char[random.nextInt(24)];
            for (int k = 0; k < text.length; k++) {
                text[k] = units[random.nextInt(i % 3 == 0 ? 3 : units.length)];
            }
            int from = random.nextInt(text.length + 1);
            int to = from + random.nextInt(text.length - from + 1);
            String whole = new String(text);
            holds(whole, from, to, Math.max(0, whole.codePointCount(from, to) + random.nextInt(-2, 3)));
            holds(whole, from, to, random.nextInt(26));
        }
    }

    @Test
    void aPairIsOneCodePointAndEachHalfAloneOne() {
        String text = "\uD83D\uDE00";
        for (int limit = 0; limit < 4; limit++) {
            holds(text, 0, 2, limit);
            holds(text, 0, 1, limit);
            holds(text, 1, 2, limit);
            holds(text, 1, 1, limit);
        }
    }

    /** The units either side of the surrogates pair with none: two code points, as two lone surrogates are. */
    @Test
    void aNeighbourOfTheSurrogatesIsNoHalfOfAPair() {
        for (String text : new String[] {"\uD7FF\uDC00", "\uDBFF\uE000"}) {
            for (int limit = 0; limit < 4; limit++) {
                assertEquals(limit < 2, LengthLimit.isLongerThan(text, 0, 2, limit));
                assertEquals(limit > 2, LengthLimit.isShorterThan(text, 0, 2, limit));
            }
        }
    }

    /** Octets count one a character and one a maximal subpart of an ill-formed sequence: here 8 of 13, and 6 of 11. */
    @Test
    void octetsCountTheCharactersTheyDecodeTo() {
        byte[] octets = {'<', (byte) 0xF0, (byte) 0x9F, (byte) 0x98, (byte) 0x80, (byte) 0xC3, (byte) 0xA9,
            (byte) 0xED, (byte) 0xA0, (byte) 0xE2, (byte) 0x82, 'b', '>'};
        for (int limit = 0; limit < 14; limit++) {
            assertEquals(8 > limit, LengthLimit.isLongerThan(octets, 0, 13, limit));
            assertEquals(8 < limit, LengthLimit.isShorterThan(octets, 0, 13, limit));
            assertEquals(6 > limit, LengthLimit.isLongerThan(octets, 1, 12, limit));
            assertEquals(6 < limit, LengthLimit.isShorterThan(octets, 1, 12, limit));
        }
    }

    /** A repeated run of units, that counts how many were read. */
    private static final class Watched implements CharSequence {

        private final int length;
        private final String run;
        private int read;

        Watched(int length, String run) {
            this.length = length;
            this.run = run;
        }

        @Override
        public int length() {
            return length;
        }

        @Override
        public char charAt(int index) {
            read++;
            return run.charAt(index % run.length());
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            throw new AssertionError("a text was copied to count it");
        }
    }

    private static final String PAIR = "\uD83D\uDE00";

    private static void longer(boolean answer, int read, int length, String run, int max) {
        Watched text = new Watched(length, run);
        assertEquals(answer, LengthLimit.isLongerThan(text, 0, length, max));
        assertEquals(read, text.read);
    }

    private static void shorter(boolean answer, int read, int length, String run, int min) {
        Watched text = new Watched(length, run);
        assertEquals(answer, LengthLimit.isShorterThan(text, 0, length, min));
        assertEquals(read, text.read);
    }

    /** More than twice the limit in units are more code points, and the limit or fewer are no more: told unread. */
    @Test
    void noCharacterIsReadWhereTheUnitsTell() {
        longer(true, 0, Integer.MAX_VALUE, PAIR, 128);
        longer(true, 0, 257, PAIR, 128);
        longer(false, 0, 128, "a", 128);
        longer(false, 0, 0, "a", 0);
        shorter(false, 0, Integer.MAX_VALUE, "a", 128);
        shorter(false, 0, 256, PAIR, 128);
        shorter(true, 0, 127, "a", 128);
        shorter(false, 0, 0, "a", 0);
    }

    /**
     * Of 200 units at 128, 72 must be pairs for the text to be no longer, and 73 for it to be shorter. Pairs are read
     * until that many are found; units that pair with none, only until too few are left to hold the pairs wanted.
     */
    @Test
    void aTextIsReadNoFurtherThanTells() {
        longer(false, 144, 200, PAIR, 128);
        longer(true, 57, 200, "a", 128);
        shorter(true, 146, 200, PAIR, 128);
        shorter(false, 55, 200, "a", 128);
        assertTrue(LengthLimit.isLongerThan("\u00E9".repeat(129), 0, 129, 128));
        assertFalse(LengthLimit.isLongerThan("\u00E9".repeat(128), 0, 128, 128));
        assertFalse(LengthLimit.isLongerThan(PAIR.repeat(128), 0, 256, 128));
        assertTrue(LengthLimit.isLongerThan(PAIR.repeat(128) + "a", 0, 257, 128));
    }
}
