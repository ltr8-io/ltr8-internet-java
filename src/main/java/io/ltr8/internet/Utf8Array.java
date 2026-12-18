package io.ltr8.internet;

import java.util.Objects;

/**
 * A window of UTF-8 octets over a {@code byte[]}, or over a buffer's array where that is the buffer from its first
 * element. Its static reads are over the array itself, and are what the copy of a reader for octets calls; its own
 * reads, the ones through {@link Input}, are those. The decoding here is the port's one of octets in an array:
 * {@link Octets#codePoint} is it.
 */
final class Utf8Array implements Input {

    private final byte[] octets;
    /** The end a window may reach: the array's length, or a buffer's limit. */
    private final int limit;
    private int from;
    private int to;

    Utf8Array(byte[] octets, int limit, int from, int to) {
        Objects.checkFromToIndex(0, limit, octets.length);
        this.octets = octets;
        this.limit = limit;
        window(from, to);
    }

    /** This window re-aimed at {@code [from, to)} of the same octets. */
    Utf8Array window(int from, int to) {
        Objects.checkFromToIndex(from, to, limit);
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
        return unit(octets, index);
    }

    @Override
    public int codePointAt(int index) {
        return codePointAt(octets, index, to);
    }

    @Override
    public int next(int index) {
        return next(octets, index, to);
    }

    @Override
    public int indexOf(int c, int from, int to) {
        return indexOf(octets, c, from, to);
    }

    @Override
    public byte[] text() {
        return octets;
    }

    static int unit(byte[] octets, int index) {
        return octets[index] & 0xFF;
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

    static int next(byte[] octets, int index, int to) {
        return index + 1 + Math.max(0, continuations(octets[index] & 0xFF));
    }

    static int indexOf(byte[] octets, int c, int from, int to) {
        for (int i = from; i < to; i++) {
            if (octets[i] == c) {
                return i;
            }
        }
        return -1;
    }

    static Object text(byte[] octets) {
        return octets;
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
}
