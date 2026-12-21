package io.ltr8.internet;

/**
 * The facts of one token as a lexer fixture hands them over when it collects them itself, and the forms of collecting
 * them. No part of the library: a window takes no fact it did not read, so the forms that collect outside it hand
 * their facts to this holder instead, with the same few stores the window would make.
 *
 * <ul>
 *   <li>{@link #MEASURE}: each octet of the token read again through {@link Utf8Array#measure}, as it is consumed.
 *   <li>{@link #RANGE}: the token found first, then measured by the window in one call, {@link Utf8Array#measureRange}.
 *   <li>{@link #LOCAL}: folded into the scan's own local variables from the code point it holds, and set here once.
 *   <li>{@link #KEPT}: folded into an {@link Accumulator} the lexer keeps, and taken from it here once.
 *   <li>{@link #FRESH}: folded into an {@link Accumulator} made for each token, and taken from it here once.
 * </ul>
 */
final class LexFacts {

    static final int NONE = 0;
    static final int MEASURE = 1;
    static final int RANGE = 2;
    static final int LOCAL = 3;
    static final int KEPT = 4;
    static final int FRESH = 5;

    long classes;
    int count;
    int bound;
    boolean known;

    /** The form an arm such as {@code string.local} or {@code unquoted.range.skip} names for {@code kind}. */
    static int form(String arm, String kind) {
        String[] parts = arm.split("\\.");
        if (!parts[0].equals(kind) || parts.length < 2) {
            return NONE;
        }
        return switch (parts[1]) {
            case "measure" -> MEASURE;
            case "range" -> RANGE;
            case "local" -> LOCAL;
            case "kept" -> KEPT;
            case "fresh" -> FRESH;
            default -> throw new IllegalArgumentException(arm);
        };
    }

    void set(long classes, int count, int most) {
        this.classes = classes;
        this.count = count;
        this.bound = bound(most);
        this.known = true;
    }

    void take(Accumulator accumulator) {
        set(accumulator.classes, accumulator.count, accumulator.most);
    }

    void unknown() {
        known = false;
    }

    /** The bound of a greatest code point, as {@link Utf8Array#bound} answers it. */
    static int bound(int most) {
        return most < 0x80 ? 0x7F : most < 0x100 ? 0xFF : most < 0x300 ? 0x2FF : 0x10FFFF;
    }

    /** What the lexer folds a token's code points into, where it is a type of its own. */
    static final class Accumulator {

        long classes;
        int count;
        int most;

        Accumulator reset() {
            classes = 0;
            count = 0;
            most = 0;
            return this;
        }

        void fold(int codePoint) {
            classes |= TextFacts.classOf(codePoint);
            count++;
            most = Math.max(most, codePoint);
        }
    }
}
