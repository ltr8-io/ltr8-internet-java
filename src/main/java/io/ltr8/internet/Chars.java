package io.ltr8.internet;

import io.ltr8.unicode.units.CodePoints;
import java.util.Objects;

/**
 * A window of UTF-16 units over a {@link CharSequence}. Its static reads are over the sequence itself, a
 * {@code String} read as one, and are what the copy of a reader for a {@code String} or a sequence calls; its own
 * reads, the ones through {@link Input}, are those.
 */
final class Chars implements Input {

    private final CharSequence text;
    private int from;
    private int to;

    Chars(CharSequence text, int from, int to) {
        this.text = Objects.requireNonNull(text, "text");
        window(from, to);
    }

    /** This window re-aimed at {@code [from, to)} of the same text. */
    Chars window(int from, int to) {
        Objects.checkFromToIndex(from, to, text.length());
        this.from = from;
        this.to = to;
        return this;
    }

    @Override
    public int from() {
        return from;
    }

    @Override
    public int to() {
        return to;
    }

    @Override
    public int unit(int index) {
        return unit(text, index);
    }

    @Override
    public int codePointAt(int index) {
        return codePointAt(text, index, to);
    }

    @Override
    public int next(int index) {
        return next(text, index, to);
    }

    @Override
    public int indexOf(int c, int from, int to) {
        return text instanceof String string ? indexOf(string, c, from, to) : indexOf(text, c, from, to);
    }

    @Override
    public CharSequence text() {
        return text;
    }

    static int unit(String text, int index) {
        return text.charAt(index);
    }

    static int unit(CharSequence text, int index) {
        return Octets.at(text, index);
    }

    static int codePointAt(CharSequence text, int index, int to) {
        return CodePoints.at(text, index, to);
    }

    static int next(CharSequence text, int index, int to) {
        return CodePoints.next(text, index, to);
    }

    static int indexOf(String text, int c, int from, int to) {
        return text.indexOf(c, from, to);
    }

    static int indexOf(CharSequence text, int c, int from, int to) {
        for (int i = from; i < to; i++) {
            if (Octets.at(text, i) == c) {
                return i;
            }
        }
        return -1;
    }

    static Object text(CharSequence text) {
        return text;
    }
}
