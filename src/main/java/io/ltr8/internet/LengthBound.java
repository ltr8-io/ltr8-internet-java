package io.ltr8.internet;

import io.ltr8.unicode.units.CodePoints;

/**
 * The bounds on the length of a text, in code points, of the formats whose standard sets none: what each is by default,
 * the most an option may set, what a builder refuses and how a refusal is worded. Octets count one code point a
 * character and one a maximal subpart of an ill-formed sequence; a bound of n reads at most 4n of them, or 2n UTF-16
 * units of a text.
 */
final class LengthBound {

    static final int REFERENCE = 8_192;
    static final int TEMPLATE = 8_192;
    static final int MAILBOX = 1_024;

    /** An option may set a greatest length of this many times the default, and no more. */
    private static final int MOST = 8;

    private LengthBound() {
    }

    /** Refuses lengths that admit no text of the format, whose shortest is {@code least}, and one past the most. */
    static void check(int minLength, int maxLength, int least, int defaultMaximum) {
        if (minLength < 0) {
            throw new IllegalArgumentException("minLength is negative: " + minLength);
        }
        if (maxLength < least || maxLength > MOST * defaultMaximum) {
            throw new IllegalArgumentException("maxLength is " + maxLength + ", and is from " + least + " to "
                    + MOST * defaultMaximum);
        }
        if (minLength > maxLength) {
            throw new IllegalArgumentException("minLength, " + minLength + ", is greater than maxLength, " + maxLength);
        }
    }

    /** Whether {@code [from, to)} of {@code text}, a {@link CharSequence} or octets, is more than {@code max}. */
    static boolean isLongerThan(Object text, int from, int to, int max) {
        return text instanceof byte[] octets
                ? CodePoints.isLongerThan(octets, from, to, max)
                : CodePoints.isLongerThan((CharSequence) text, from, to, max);
    }

    /** Whether {@code [from, to)} of {@code text}, a {@link CharSequence} or octets, is fewer than {@code min}. */
    static boolean isShorterThan(Object text, int from, int to, int min) {
        return text instanceof byte[] octets
                ? CodePoints.isShorterThan(octets, from, to, min)
                : CodePoints.isShorterThan((CharSequence) text, from, to, min);
    }

    /** Whether the range of the window {@code input} is more than {@code max}: its count, where it was measured. */
    static boolean isLongerThan(Input input, int max) {
        int counted = input.codePoints();
        if (counted >= 0) {
            return counted > max;
        }
        return switch (input) {
            case Chars chars -> CodePoints.isLongerThan(chars.text(), chars.from(), chars.to(), max);
            case Utf8Array octets -> CodePoints.isLongerThan(octets.text(), octets.from(), octets.to(), max);
            case Utf8Buffer buffer -> CodePoints.isLongerThan(buffer.buffer(), buffer.from(), buffer.to(), max);
        };
    }

    /** Whether the range of the window {@code input} is fewer than {@code min}: its count, where it was measured. */
    static boolean isShorterThan(Input input, int min) {
        int counted = input.codePoints();
        if (counted >= 0) {
            return counted < min;
        }
        return switch (input) {
            case Chars chars -> CodePoints.isShorterThan(chars.text(), chars.from(), chars.to(), min);
            case Utf8Array octets -> CodePoints.isShorterThan(octets.text(), octets.from(), octets.to(), min);
            case Utf8Buffer buffer -> CodePoints.isShorterThan(buffer.buffer(), buffer.from(), buffer.to(), min);
        };
    }

    /** The message of a constraint exception for a text's length. */
    static String refusal(boolean tooShort, int bound) {
        return (tooShort ? "the text is shorter than minLength, " : "the text is longer than maxLength, ") + bound
                + " code points";
    }
}
