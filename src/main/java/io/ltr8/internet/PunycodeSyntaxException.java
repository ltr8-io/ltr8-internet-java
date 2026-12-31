package io.ltr8.internet;

/**
 * Thrown by {@link Idna#readPunycode} when a text is no Punycode (RFC 3492, with IDNA's parameters, §5).
 * {@link #reason()} and {@link #index()} say what was wrong and where, and are the same in every port of this
 * library; the message is for reading, and may change. It states the reason and the index, and nothing of the text,
 * so that a refusal is safe to log.
 *
 * <p>A text is read from the left, after its length ({@link PunycodeLimitException}): the basic code points before
 * the last {@code -}, then each integer's digits, each integer judged as it ends.
 */
public final class PunycodeSyntaxException extends PunycodeParserException {

    /**
     * What is wrong with the text, in the order it is judged. A minor version may add a reason; a caller that matches
     * every reason keeps a default arm. A new kind of refusal is a change a caller sees too (see
     * {@link PunycodeParserException}).
     */
    public enum Reason {

        /** A character beyond ASCII before the last {@code -}. The index is that character. */
        NOT_BASIC,

        /**
         * A character that is no base-36 digit after the last {@code -}, or anywhere in a text with none. The index is
         * that character.
         */
        DIGIT,

        /** The text ends inside an integer. The index is the text's length. */
        TRUNCATED,

        /**
         * An integer, or the code point it gives, passes 2^31 - 1, the library's choice of RFC 3492 §6.4's maxint.
         * The index is the integer's first digit.
         */
        OVERFLOW,

        /**
         * The code point an integer gives is beyond U+10FFFF or a surrogate, which no text holds. The index is the
         * integer's first digit.
         */
        CODE_POINT
    }

    private final Reason reason;
    private final int index;

    PunycodeSyntaxException(Reason reason, int index) {
        super("not Punycode: " + switch (reason) {
            case NOT_BASIC -> "a character beyond ASCII before the last delimiter";
            case DIGIT -> "a character that is no base-36 digit";
            case TRUNCATED -> "the text ends inside an integer";
            case OVERFLOW -> "an integer passes 2^31 - 1";
            case CODE_POINT -> "an integer gives no code point a text may hold";
        } + ", at index " + index);
        this.reason = reason;
        this.index = index;
    }

    /** Why the text was refused. */
    public Reason reason() {
        return reason;
    }

    /**
     * The index, from 0, the {@link Reason} names. Every character of the text before it is ASCII, so it is the same
     * counted in UTF-16 units or in code points.
     */
    public int index() {
        return index;
    }
}
