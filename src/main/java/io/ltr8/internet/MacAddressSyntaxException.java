package io.ltr8.internet;

/**
 * Thrown when text is not the EUI-48 or EUI-64 text form {@link MacAddress} reads. {@link #reason()} and
 * {@link #index()} say what was wrong and where, and are the same in every port of this library; the message is for
 * reading, and may change.
 *
 * <p>Each character up to the form's length, 17 for EUI-48 and 23 for EUI-64, is judged from the left before the
 * length, so a refusal is the first character out of place, or the length where every one up to the form's length is
 * as the form requires.
 */
public final class MacAddressSyntaxException extends IllegalArgumentException {

    /**
     * What was wrong with the text. A minor version may add a reason; a caller that matches every
     * reason keeps a default arm.
     */
    public enum Reason {

        /**
         * A character other than {@code 0}-{@code 9}, {@code a}-{@code f} or {@code A}-{@code F} where a hexadecimal
         * digit belongs; a digit of any other script is refused as this. The index is that character.
         */
        DIGIT,

        /**
         * Where a separator belongs, every third character of the text: as the 3rd a character other than {@code :}
         * or {@code -}, and after it a character other than the 3rd. The index is that character.
         */
        SEPARATOR,

        /**
         * Every character up to the form's length is as the form requires, and there are fewer or more; the index is
         * the text's end where it is shorter, and the character after the form's length where it is longer. A write
         * refuses octets or a number of another width for it too, with the index -1.
         */
        LENGTH
    }

    private final Reason reason;
    private final int index;

    MacAddressSyntaxException(Reason reason, int index, int octets) {
        super("not an EUI-" + octets * 8 + " address: " + switch (reason) {
            case DIGIT -> "expected a hexadecimal digit";
            case SEPARATOR -> "expected the separator";
            case LENGTH -> "expected " + length(octets) + " characters";
        } + " at index " + index);
        this.reason = reason;
        this.index = index;
    }

    /** For a write's {@code unwritable}: no text was written, so the index is -1. */
    private MacAddressSyntaxException(Reason reason, int octets, String detail) {
        super("not an EUI-" + octets * 8 + " address: " + detail);
        this.reason = reason;
        this.index = -1;
    }

    /**
     * What a write throws by default for octets or a number of another width than {@code octets}, which the format
     * has no text for: {@code reason} and the index -1, since no text was written.
     */
    static MacAddressSyntaxException unwritable(Reason reason, int octets) {
        return new MacAddressSyntaxException(reason, octets, "the address written is of another width, and has no "
                + "text in this one");
    }

    static int length(int octets) {
        return octets * 3 - 1;
    }

    /** Why the text was refused. */
    public Reason reason() {
        return reason;
    }

    /**
     * The index, from 0, the {@link Reason} names. The text is the range read, and the index counts from the start of
     * the sequence given, so a ranged read's index is into the caller's own buffer and the text's end is the range's.
     * Every character of the text before the index is ASCII, so its offset into the text is the same counted in
     * UTF-16 units, code points or UTF-8 octets.
     *
     * <p>It is -1 where a write refused a value that its form has no text for, through the write refusal's
     * {@code unwritable}: no text was written, so there is nothing to index.
     */
    public int index() {
        return index;
    }
}
