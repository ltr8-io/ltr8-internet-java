package io.ltr8.internet;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * A window of UTF-8 octets over a {@link ByteBuffer} that is not read as an array: a direct one, a read-only one, or a
 * slice of an array, each read where it is through its absolute {@code get}, its position and limit left as they
 * were. Its static reads are over the window itself, which a copy of a reader for a buffer carries, since the port's
 * readers of an {@code Object} and a caller's function take the octets as its {@link View}.
 */
final class Utf8Buffer implements Input {

    private final ByteBuffer buffer;
    private final View view;
    private int from;
    private int to;

    Utf8Buffer(ByteBuffer buffer, int from, int to) {
        this.buffer = Objects.requireNonNull(buffer, "buffer");
        this.view = new View(buffer);
        window(from, to);
    }

    /** This window re-aimed at {@code [from, to)} of the same buffer, within its limit. */
    Utf8Buffer window(int from, int to) {
        Objects.checkFromToIndex(from, to, buffer.limit());
        this.from = from;
        this.to = to;
        return this;
    }

    ByteBuffer buffer() {
        return buffer;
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
        return unit(this, index);
    }

    @Override
    public int codePointAt(int index) {
        return codePointAt(this, index, to);
    }

    @Override
    public int next(int index) {
        return next(this, index, to);
    }

    @Override
    public int indexOf(int c, int from, int to) {
        return indexOf(this, c, from, to);
    }

    @Override
    public View text() {
        return view;
    }

    static int unit(Utf8Buffer window, int index) {
        return window.buffer.get(index) & 0xFF;
    }

    /** As {@link Utf8Array#codePointAt} reads an array. */
    static int codePointAt(Utf8Buffer window, int index, int to) {
        ByteBuffer octets = window.buffer;
        int lead = octets.get(index) & 0xFF;
        if (lead < 0x80) {
            return lead;
        }
        int count = Utf8Array.continuations(lead);
        if (count < 0 || index + count >= to) {
            return -1;
        }
        int second = octets.get(index + 1) & 0xFF;
        if (second < Utf8Array.secondLeast(lead) || second > Utf8Array.secondMost(lead)) {
            return -1;
        }
        int value = (lead & 0x3F >> count) << 6 | second & 0x3F;
        for (int k = 2; k <= count; k++) {
            int octet = octets.get(index + k) & 0xFF;
            if ((octet & 0xC0) != 0x80) {
                return -1;
            }
            value = value << 6 | octet & 0x3F;
        }
        return value;
    }

    static int next(Utf8Buffer window, int index, int to) {
        return index + 1 + Math.max(0, Utf8Array.continuations(window.buffer.get(index) & 0xFF));
    }

    static int indexOf(Utf8Buffer window, int c, int from, int to) {
        ByteBuffer octets = window.buffer;
        for (int i = from; i < to; i++) {
            if (octets.get(i) == c) {
                return i;
            }
        }
        return -1;
    }

    static Object text(Utf8Buffer window) {
        return window.view;
    }

    /**
     * A buffer's octets as text, each the character of its value, an index into it an absolute index into the buffer:
     * what {@link Octets} is of an array. {@link Octets#string} reads it as UTF-8.
     */
    static final class View implements CharSequence {

        private final ByteBuffer buffer;

        View(ByteBuffer buffer) {
            this.buffer = buffer;
        }

        /** A window over {@code [from, to)} of the octets this is a view of. */
        Utf8Buffer window(int from, int to) {
            return new Utf8Buffer(buffer, from, to);
        }

        /** The octets over {@code [from, to)} read as UTF-8, as {@link Octets#string} reads an array's. */
        String string(int from, int to) {
            byte[] octets = new byte[to - from];
            buffer.get(from, octets);
            return Octets.string(octets, 0, octets.length);
        }

        @Override
        public int length() {
            return buffer.limit();
        }

        @Override
        public char charAt(int index) {
            return (char) (buffer.get(index) & 0xFF);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            Objects.checkFromToIndex(start, end, buffer.limit());
            byte[] octets = new byte[end - start];
            buffer.get(start, octets);
            return new String(octets, StandardCharsets.ISO_8859_1);
        }

        @Override
        public String toString() {
            return subSequence(0, buffer.limit()).toString();
        }
    }
}
