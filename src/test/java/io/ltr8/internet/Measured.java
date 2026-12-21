package io.ltr8.internet;

/** Windows as a lexer leaves them: every unit of the range read in turn through the window's measuring read. */
final class Measured {

    private Measured() {
    }

    /** {@code window}, of a type that measures, with every unit of its range measured; any other unchanged. */
    static Input measured(Input window) {
        switch (window) {
            case Utf8Array octets -> {
                for (int i = octets.from(); i < octets.to(); i++) {
                    octets.measure(i);
                }
            }
            case Chars chars -> {
                for (int i = chars.from(); i < chars.to(); i++) {
                    chars.measure(i);
                }
            }
            case Utf8Buffer buffer -> {
            }
        }
        return window;
    }

    /** {@code window}, of a type that measures, measured in one call over its range; any other unchanged. */
    static Input ranged(Input window) {
        switch (window) {
            case Utf8Array octets -> octets.measureRange();
            case Chars chars -> chars.measureRange();
            case Utf8Buffer buffer -> {
            }
        }
        return window;
    }

    /** A window of octets measured as a lexer that finds the end as it goes: aimed at the rest, then ended. */
    static Utf8Array lexed(byte[] octets, int from, int to) {
        Utf8Array window = Input.of(octets, 0, octets.length).window(from, octets.length);
        for (int i = from; i < to; i++) {
            window.measure(i);
        }
        return window.end(to);
    }

    /** A window of characters measured as {@link #lexed(byte[], int, int)} measures octets. */
    static Chars lexed(CharSequence text, int from, int to) {
        Chars window = Input.of(text).window(from, text.length());
        for (int i = from; i < to; i++) {
            window.measure(i);
        }
        return window.end(to);
    }
}
