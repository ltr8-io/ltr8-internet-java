package io.ltr8.internet;

import io.ltr8.unicode.units.Utf8;

/**
 * The limits on the length of a text, in UTF-8 bytes, of the formats whose standard sets none: what each is by default,
 * the most an option may set, what a builder refuses and how a refusal is worded.
 */
final class LengthLimit {

    static final int REFERENCE = 8_192;
    static final int TEMPLATE = 8_192;
    static final int MAILBOX = 1_024;

    /** An option may set a greatest length of this many times the default, and no more. */
    private static final int MOST = 8;

    private LengthLimit() {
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

    /** Whether {@code [from, to)} of {@code text}, a {@link CharSequence} or octets, is more than {@code max} octets. */
    static boolean isLongerThan(Object text, int from, int to, int max) {
        return text instanceof byte[] ? to - from > max : Utf8.isLongerThan((CharSequence) text, from, to, max);
    }

    /** Whether {@code [from, to)} of {@code text}, a {@link CharSequence} or octets, is fewer than {@code min} octets. */
    static boolean isShorterThan(Object text, int from, int to, int min) {
        return text instanceof byte[] ? to - from < min : Utf8.isShorterThan((CharSequence) text, from, to, min);
    }

    /** The message of a constraint exception for a text's length. No more of the text is copied than it quotes. */
    static String refusal(boolean tooShort, int limit, CharSequence text, int from, int to) {
        return Octets.quote(text, from, to) + (tooShort ? " is shorter than minLength, " : " is longer than maxLength, ")
                + limit + " UTF-8 bytes";
    }
}
