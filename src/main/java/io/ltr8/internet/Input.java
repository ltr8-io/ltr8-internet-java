package io.ltr8.internet;

import java.nio.ByteBuffer;

/**
 * A window: the range {@code [from, to)} of a text that a reader reads in place, of UTF-16 units ({@link Chars}) or of
 * UTF-8 octets ({@link Utf8Array}, {@link Utf8Buffer}). An index is in the window's own unit and absolute in what it
 * is a window of, so a refusal's index is into the caller's text. A caller that keeps a window and re-aims it at each
 * value reads with no allocation for its input.
 *
 * <p>Every window answers the same reads. {@link #unit} is the raw unit; below 0x80 it is the same ASCII character in
 * either encoding and never part of a longer sequence, so a reader takes ASCII by it with no decoding.
 * {@link #codePointAt} decodes the character at an index, and {@link #next} steps past it.
 */
sealed interface Input permits Chars, Utf8Array, Utf8Buffer {

    int from();

    int to();

    /** The unit at {@code index}: 0 to 0xFFFF of UTF-16, 0 to 0xFF of UTF-8. */
    int unit(int index);

    /**
     * The code point that starts at {@code index}, read within the window. Of UTF-16 a surrogate pair is joined and a
     * surrogate that pairs with none is itself. Of UTF-8 one to four octets are decoded, and an ill-formed sequence,
     * or one the window's end cuts, is negative: no overlong form, encoded surrogate or value beyond U+10FFFF.
     */
    int codePointAt(int index);

    /**
     * The index after the code point at {@code index}. Of UTF-8 it goes by the lead octet alone, so it is the
     * index after the sequence only where {@link #codePointAt} of {@code index} is not negative; after an octet that
     * leads no sequence it is the next octet.
     */
    int next(int index);

    /** The first index of the ASCII character {@code c} in {@code [from, to)}, or -1. */
    int indexOf(int c, int from, int to);

    /**
     * The text as the port's readers of an {@code Object} take it, and as {@link Octets#of} hands it to a caller's
     * function: a {@link CharSequence}, a {@code byte[]}, or a {@link Utf8Buffer.View} of a buffer.
     */
    Object text();

    /**
     * The {@link TextFacts} classes that may occur in {@code [from, to)}, a part of this window's range: the word the
     * window measured of its range, which holds for every part of it, or {@link TextFacts#ANY} where it measured none
     * or the part is not within its range. A window knows what a lexer measured through it of exactly its range, and
     * forgets it when it is re-aimed.
     */
    default long mayOccur(int from, int to) {
        return TextFacts.ANY;
    }

    /** The code points of this window's range, each maximal subpart of an ill-formed sequence one, or -1: unknown. */
    default int codePoints() {
        return -1;
    }

    /**
     * The greatest code point this window's range may hold: 0x7F, 0xFF or 0x2FF where it was measured below U+0080,
     * U+0100 or U+0300, and well-formed; otherwise 0x10FFFF.
     */
    default int bound() {
        return 0x10FFFF;
    }

    /** Whether this window's range was measured and holds no ill-formed sequence and no lone surrogate. */
    default boolean isWellFormed() {
        return false;
    }

    /** A window over the whole of {@code text}. */
    static Chars of(CharSequence text) {
        return new Chars(text, 0, text.length());
    }

    static Chars of(CharSequence text, int from, int to) {
        return new Chars(text, from, to);
    }

    static Utf8Array of(byte[] octets, int from, int to) {
        return new Utf8Array(octets, octets.length, from, to);
    }

    /**
     * A window over the octets of {@code buffer} at absolute indices {@code [from, to)}, within its limit and read in
     * place: a buffer with an array from its first element is read as that array, and any other, a direct one
     * among them, through its own absolute {@code get}.
     */
    static Input of(ByteBuffer buffer, int from, int to) {
        return buffer.hasArray() && buffer.arrayOffset() == 0
                ? new Utf8Array(buffer.array(), buffer.limit(), from, to)
                : new Utf8Buffer(buffer, from, to);
    }

    /**
     * A window over {@code [from, to)} of text as the port's readers of an {@code Object} take it: a sequence, octets
     * in an array, or a buffer's {@link Utf8Buffer.View}.
     */
    static Input of(Object text, int from, int to) {
        if (text instanceof byte[] octets) {
            return of(octets, from, to);
        }
        return text instanceof Utf8Buffer.View view ? view.window(from, to) : of((CharSequence) text, from, to);
    }
}
