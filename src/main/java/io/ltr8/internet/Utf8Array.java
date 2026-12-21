package io.ltr8.internet;

import java.util.Objects;

/**
 * A window of UTF-8 octets over a {@code byte[]}, or over a buffer's array where that is the buffer from its first
 * element. The decoding here is the port's one of octets in an array: {@link Octets#codePoint} is it.
 */
final class Utf8Array implements Input {

    private final byte[] octets;
    /** The end a window may reach: the array's length, or a buffer's limit. */
    private final int limit;
    private int from;
    private int to;

    /** What a lexer measured through {@link #measure}, made at the first, so that a window never measured stays small. */
    private Meter meter;

    Utf8Array(byte[] octets, int limit, int from, int to) {
        Objects.checkFromToIndex(0, limit, octets.length);
        this.octets = octets;
        this.limit = limit;
        window(from, to);
    }

    /** This window re-aimed at {@code [from, to)} of the same octets, knowing nothing of them. */
    Utf8Array window(int from, int to) {
        Objects.checkFromToIndex(from, to, limit);
        this.from = from;
        this.to = to;
        if (meter != null) {
            meter.reset(from);
        }
        return this;
    }

    /**
     * The octet at {@code index}, measured: a lexer that reads each octet of the window's range in turn through this,
     * from its start, leaves the window knowing the range's facts. An index out of turn voids what was measured until
     * the window is re-aimed.
     */
    int measure(int index) {
        int octet = octets[index] & 0xFF;
        meter().fold(index, octet);
        return octet;
    }

    /**
     * Every octet of the window's range measured in one pass, as {@link #measure} of each in turn would: for a
     * lexer that finds a value's end first. A run of ASCII is measured with nothing kept between units.
     */
    Utf8Array measureRange() {
        Meter meter = meter();
        meter.reset(from);
        int i = from;
        long classes = 0;
        while (i < to) {
            int octet = octets[i] & 0xFF;
            if (octet >= 0x80) {
                break;
            }
            classes |= TextFacts.classOf(octet);
            i++;
        }
        // Within ASCII only the bound below 0x80 is asked of the greatest unit, so the run keeps no greatest.
        meter.most = i > from ? 0x7F : 0;
        meter.classes = classes;
        meter.count = i - from;
        meter.measured = i;
        for (; i < to; i++) {
            meter.fold(i, octets[i] & 0xFF);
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
     * octets first. What was measured past {@code to} voids it.
     */
    Utf8Array end(int to) {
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
        int most = isWellFormed() ? meter.most : 0x10FFFF;
        return most < 0x80 ? 0x7F : most <= 0xC3 ? 0xFF : most <= 0xCB ? 0x2FF : 0x10FFFF;
    }

    @Override
    public boolean isWellFormed() {
        return known() && !meter.illFormed && meter.pending == 0;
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
        return octets[index] & 0xFF;
    }

    @Override
    public int codePointAt(int index) {
        return codePointAt(octets, index, to);
    }

    @Override
    public int next(int index) {
        return index + 1 + Math.max(0, continuations(octets[index] & 0xFF));
    }

    @Override
    public int indexOf(int c, int from, int to) {
        for (int i = from; i < to; i++) {
            if (octets[i] == c) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public byte[] text() {
        return octets;
    }

    /**
     * The code point of the well-formed UTF-8 sequence (RFC 3629 §4) at {@code index}, within {@code to}, or -1 where
     * the octets there are none.
     */
    static int codePointAt(byte[] octets, int index, int to) {
        int lead = octets[index] & 0xFF;
        if (lead < 0x80) {
            return lead;
        }
        int count = continuations(lead);
        if (count < 0 || index + count >= to) {
            return -1;
        }
        int second = octets[index + 1] & 0xFF;
        if (second < secondLeast(lead) || second > secondMost(lead)) {
            return -1;
        }
        int value = (lead & 0x3F >> count) << 6 | second & 0x3F;
        for (int k = 2; k <= count; k++) {
            int octet = octets[index + k] & 0xFF;
            if ((octet & 0xC0) != 0x80) {
                return -1;
            }
            value = value << 6 | octet & 0x3F;
        }
        return value;
    }

    /** The continuation octets {@code lead} begins a sequence of: 0 of ASCII, 1 to 3, or -1 where it leads none. */
    static int continuations(int lead) {
        return lead < 0x80 ? 0 : lead < 0xC2 ? -1 : lead < 0xE0 ? 1 : lead < 0xF0 ? 2 : lead < 0xF5 ? 3 : -1;
    }

    /**
     * The least second octet after {@code lead}: above 0x80 where a lower one would be an overlong form (after E0)
     * or would not reach U+10000 (after F0).
     */
    static int secondLeast(int lead) {
        return lead == 0xE0 ? 0xA0 : lead == 0xF0 ? 0x90 : 0x80;
    }

    /** The greatest second octet after {@code lead}: below 0xBF where a higher one is a surrogate or past U+10FFFF. */
    static int secondMost(int lead) {
        return lead == 0xED ? 0x9F : lead == 0xF4 ? 0x8F : 0xBF;
    }

    /** The facts of {@code [from, measured)}, which are the window's once {@code measured} is its end. */
    private static final class Meter {

        /** The next index folded in, or -1 where a measure out of turn voided them until the window is re-aimed. */
        int measured;
        int most;
        long classes;
        int count;
        /** The continuation octets the sequence being measured still needs, and the range the next must fall in. */
        int pending;
        int least;
        int greatest;
        boolean illFormed;

        void reset(int from) {
            measured = from;
            most = 0;
            classes = 0;
            count = 0;
            pending = 0;
            illFormed = false;
        }

        void fold(int index, int octet) {
            if (index != measured) {
                measured = -1;
                return;
            }
            measured++;
            most = Math.max(most, octet);
            classes |= TextFacts.classOf(octet);
            if (pending > 0) {
                if (octet >= least && octet <= greatest) {
                    pending--;
                    least = 0x80;
                    greatest = 0xBF;
                    return;
                }
                // The sequence is cut: its maximal subpart was counted at its lead, and this octet starts afresh.
                illFormed = true;
                pending = 0;
            }
            count++;
            if (octet >= 0x80) {
                int continuations = continuations(octet);
                if (continuations < 0) {
                    illFormed = true;
                } else {
                    pending = continuations;
                    least = secondLeast(octet);
                    greatest = secondMost(octet);
                }
            }
        }
    }
}
