package io.ltr8.internet;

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

    /** The message of a constraint exception for a text's length. No more of the text is copied than it quotes. */
    static String refusal(boolean tooShort, int limit, CharSequence text, int from, int to) {
        // A character quoted is four octets at most, and one past the bound is what the quotation's end tells of.
        int quoted = 4 * (Quoting.BOUND + 1);
        String start = Octets.source(text) instanceof byte[] octets
                ? Quoting.quote(Octets.string(octets, from, to - from > quoted ? from + quoted : to))
                : Quoting.quote(text, from, to);
        return start + (tooShort ? " is shorter than minLength, " : " is longer than maxLength, ") + limit
                + " UTF-8 bytes";
    }
}
