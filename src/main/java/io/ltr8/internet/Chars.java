package io.ltr8.internet;

import io.ltr8.unicode.units.CodePoints;
import java.util.Objects;

/** A window of UTF-16 units over a {@link CharSequence}, a {@code String} read as one. */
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
        return Octets.at(text, index);
    }

    @Override
    public int codePointAt(int index) {
        return CodePoints.at(text, index, to);
    }

    @Override
    public int next(int index) {
        return CodePoints.next(text, index, to);
    }

    @Override
    public int indexOf(int c, int from, int to) {
        if (text instanceof String string) {
            return string.indexOf(c, from, to);
        }
        for (int i = from; i < to; i++) {
            if (Octets.at(text, i) == c) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public CharSequence text() {
        return text;
    }
}
