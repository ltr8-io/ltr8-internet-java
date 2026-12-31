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

    /**
     * The greatest {@code maxLength} an option may set over {@code defaultMaximum}: the one figure a format's
     * {@code maxLengthCeiling()} answers and {@link #check} holds a builder to, so that the two cannot part.
     */
    static long ceiling(int defaultMaximum) {
        return (long) MOST * defaultMaximum;
    }

    /** Refuses lengths that admit no text of the format, whose shortest is {@code least}, and one past the most. */
    static void check(long minLength, long maxLength, int least, int defaultMaximum) {
        if (minLength < 0) {
            throw new IllegalArgumentException("minLength is negative: " + minLength);
        }
        long ceiling = ceiling(defaultMaximum);
        if (maxLength < least || maxLength > ceiling) {
            throw new IllegalArgumentException("maxLength is " + maxLength + ", and is from " + least + " to "
                    + ceiling);
        }
        if (minLength > maxLength) {
            throw new IllegalArgumentException("minLength, " + minLength + ", is greater than maxLength, " + maxLength);
        }
    }

    /**
     * A bound as an {@code int}: itself where {@link #check} has admitted it, and otherwise the nearest {@code int},
     * for a builder that refuses it on another ground first.
     */
    static int narrow(long bound) {
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, bound));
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

    /**
     * The length in code points of {@code [from, to)} of {@code text}, as a refusal is handed it: of a sequence, its
     * code points; of the {@link Octets} a read of a {@code byte[]} hands, the code points of the octets as UTF-8,
     * each maximal subpart of an ill-formed sequence one. Counted only where a read or a write has refused the length,
     * so that the read itself never counts past the bound.
     */
    static long count(CharSequence text, int from, int to) {
        return Octets.source(text) instanceof byte[] octets ? CodePoints.length(octets, from, to)
                : CodePoints.length(text, from, to);
    }

    /** The message of a constraint exception for a text's length. */
    static String refusal(boolean tooShort, int bound) {
        return (tooShort ? "the text is shorter than minLength, " : "the text is longer than maxLength, ") + bound
                + " code points";
    }
}
