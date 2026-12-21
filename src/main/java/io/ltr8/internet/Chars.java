package io.ltr8.internet;

import io.ltr8.unicode.units.CodePoints;
import java.util.Objects;

/** A window of UTF-16 units over a {@link CharSequence}, a {@code String} read as one. */
final class Chars implements Input {

    private final CharSequence text;
    private int from;
    private int to;

    /** What a lexer measured through {@link #measure}, made at the first, so that a window never measured stays small. */
    private Meter meter;

    Chars(CharSequence text, int from, int to) {
        this.text = Objects.requireNonNull(text, "text");
        window(from, to);
    }

    /** This window re-aimed at {@code [from, to)} of the same text, knowing nothing of it. */
    Chars window(int from, int to) {
        Objects.checkFromToIndex(from, to, text.length());
        this.from = from;
        this.to = to;
        if (meter != null) {
            meter.reset(from);
        }
        return this;
    }

    /**
     * The unit at {@code index}, measured: a lexer that reads each unit of the window's range in turn through this,
     * from its start, leaves the window knowing the range's facts. An index out of turn voids what was measured until
     * the window is re-aimed.
     */
    int measure(int index) {
        char unit = Octets.at(text, index);
        meter().fold(index, unit);
        return unit;
    }

    /**
     * Every unit of the window's range measured in one pass, as {@link #measure} of each in turn would: for a
     * lexer that finds a value's end first. A run of ASCII is measured with nothing kept between units.
     */
    Chars measureRange() {
        Meter meter = meter();
        meter.reset(from);
        int i = from;
        long classes = 0;
        while (i < to) {
            char unit = Octets.at(text, i);
            if (unit >= 0x80) {
                break;
            }
            classes |= TextFacts.classOf(unit);
            i++;
        }
        // Within ASCII only the bound below 0x80 is asked of the greatest unit, so the run keeps no greatest.
        meter.most = i > from ? 0x7F : 0;
        meter.classes = classes;
        meter.count = i - from;
        meter.measured = i;
        for (; i < to; i++) {
            meter.fold(i, Octets.at(text, i));
        }
        return this;
    }

    private Meter meter() {
        if (meter == null) {
            meter = new Meter();
            meter.reset(from);
        }
        return meter;
    }

    /**
     * This window ended at {@code to}, within its range, from the same start: what was measured of {@code [from, to)}
     * is kept, so that a lexer that finds a value's end as it measures it may aim the window at the rest of its
     * text first. What was measured past {@code to} voids it.
     */
    Chars end(int to) {
        Objects.checkFromToIndex(from, to, this.to);
        if (meter != null && meter.measured > to) {
            meter.measured = -1;
        }
        this.to = to;
        return this;
    }

    private boolean known() {
        return meter != null && meter.measured == to;
    }

    @Override
    public long mayOccur(int from, int to) {
        return known() && this.from <= from && from <= to && to <= this.to ? meter.classes : TextFacts.ANY;
    }

    @Override
    public int codePoints() {
        return known() ? meter.count : -1;
    }

    @Override
    public int bound() {
        int most = known() ? meter.most : 0x10FFFF;
        return most < 0x80 ? 0x7F : most < 0x100 ? 0xFF : most < 0x300 ? 0x2FF : 0x10FFFF;
    }

    @Override
    public boolean isWellFormed() {
        return known() && !meter.lone && !meter.high;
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

    /** The facts of {@code [from, measured)}, which are the window's once {@code measured} is its end. */
    private static final class Meter {

        /** The next index folded in, or -1 where a measure out of turn voided them until the window is re-aimed. */
        int measured;
        int most;
        long classes;
        int count;
        /** Whether the last unit measured is a high surrogate, whose pair the next unit may close. */
        boolean high;
        boolean lone;

        void reset(int from) {
            measured = from;
            most = 0;
            classes = 0;
            count = 0;
            high = false;
            lone = false;
        }

        void fold(int index, char unit) {
            if (index != measured) {
                measured = -1;
                return;
            }
            measured++;
            most = Math.max(most, unit);
            classes |= TextFacts.classOf(unit);
            if (high && Character.isLowSurrogate(unit)) {
                // The pair was counted at its high surrogate.
                high = false;
                return;
            }
            lone |= high || Character.isLowSurrogate(unit);
            high = Character.isHighSurrogate(unit);
            count++;
        }
    }
}
