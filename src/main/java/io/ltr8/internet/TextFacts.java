package io.ltr8.internet;

/**
 * The classes of character a window's range may hold, as one {@code long}, and what a reader asks of it. A window
 * measures them as a lexer reads its units through {@link Utf8Array#measure} or {@link Chars#measure}, and answers
 * them by {@link Input#mayOccur}; nothing else makes a word a window answers, and no window takes one.
 *
 * <p>Each bit says that a class <em>may</em> occur. Only a clear bit says anything: no character of the class is in
 * the range, and so in no part of it, which is what lets a reader of a component trust it. A word with every bit
 * set, {@link #ANY}, is a window's where nothing was measured. The classes are each of the 32 ASCII punctuation
 * characters on its own (U+0021-002F, 003A-0040, 005B-0060, 007B-007E), a digit, an upper-case letter, a lower-case
 * letter, a space or a tab, any other control or DEL, and a unit past ASCII: from 0x80, of UTF-16 or of UTF-8.
 *
 * <p>The other facts a window measures speak only of its own range, and so take none: {@link Input#codePoints},
 * {@link Input#bound} and {@link Input#isWellFormed}. A part of the range may cut a character, which over UTF-8 makes
 * it ill-formed, so neither a count nor a bound below U+10FFFF holds for a part. The ASCII bound does, and is the
 * class {@link #NON_ASCII} for that reason.
 */
final class TextFacts {

    /** Every class may occur: nothing is known. */
    static final long ANY = -1L;

    static final long DIGIT = 1L << 32;
    static final long UPPER = 1L << 33;
    static final long LOWER = 1L << 34;
    static final long SPACE = 1L << 35;
    static final long CONTROL = 1L << 36;
    /** A unit at or past 0x80: clear, the range is ASCII. */
    static final long NON_ASCII = 1L << 37;

    /** The class of each ASCII character. */
    private static final long[] CLASSES = new long[128];

    static {
        int punctuation = 0;
        for (int c = 0; c < 128; c++) {
            if (c >= '0' && c <= '9') {
                CLASSES[c] = DIGIT;
            } else if (c >= 'A' && c <= 'Z') {
                CLASSES[c] = UPPER;
            } else if (c >= 'a' && c <= 'z') {
                CLASSES[c] = LOWER;
            } else if (c == ' ' || c == '\t') {
                CLASSES[c] = SPACE;
            } else if (c < 0x20 || c == 0x7F) {
                CLASSES[c] = CONTROL;
            } else {
                CLASSES[c] = 1L << punctuation++;
            }
        }
    }

    private TextFacts() {
    }

    /** The class of the unit {@code unit}: of an ASCII character its own, and of any other {@link #NON_ASCII}. */
    static long classOf(int unit) {
        return unit < 0x80 ? CLASSES[unit] : NON_ASCII;
    }

    /** Whether the class of the ASCII character {@code c} may occur where {@code word} was measured. */
    static boolean mayOccur(long word, int c) {
        return (word & CLASSES[c]) != 0;
    }

    /** Whether {@code word} says its range is ASCII. */
    static boolean isAscii(long word) {
        return (word & NON_ASCII) == 0;
    }
}
