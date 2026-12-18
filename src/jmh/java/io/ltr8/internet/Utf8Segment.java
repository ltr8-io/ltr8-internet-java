package io.ltr8.internet;

import io.ltr8.unicode.units.CodePoints;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteBuffer;
import java.util.Objects;

/**
 * A window of UTF-8 octets over a {@link MemorySegment}, from an array or from an arena, read where it is: a
 * benchmark's answer to whether one loop over a segment could stand for the loops over an array and a buffer. It is
 * not one of {@link Input}'s windows, which Java 21 has no segment for, so it is read by the copy of the scan the
 * build writes for it alone, {@code IriScanSegment}. What the port's readers of an {@code Object} and the building of a
 * value read is the segment as a buffer, through {@link Utf8Buffer.View}: an IP literal and a value's components.
 */
final class Utf8Segment {

    private final MemorySegment segment;
    /** The segment as a buffer, made once: a length is counted over it, and the view reads it. */
    private final ByteBuffer buffer;
    private final Utf8Buffer.View view;
    private int from;
    private int to;

    Utf8Segment(MemorySegment segment, int from, int to) {
        this.segment = Objects.requireNonNull(segment, "segment");
        this.buffer = segment.asByteBuffer();
        this.view = new Utf8Buffer.View(buffer);
        window(from, to);
    }

    Utf8Segment window(int from, int to) {
        Objects.checkFromToIndex(from, to, segment.byteSize());
        this.from = from;
        this.to = to;
        return this;
    }

    /** What {@link IriReferenceParser#isValid(Input)} or {@code parse} answers of an {@link Input} window. */
    <T> T read(IriReferenceParser<?> parser, Object value, Object refusal) {
        if (CodePoints.isLongerThan(buffer, from, to, parser.maxLength())
                || CodePoints.isShorterThan(buffer, from, to, parser.minLength())) {
            throw new IllegalArgumentException("a benchmark's text is within the parser's lengths");
        }
        return IriScanSegment.read(this, from, to, parser, value, refusal);
    }

    static int unit(Utf8Segment window, int index) {
        return window.segment.get(ValueLayout.JAVA_BYTE, index) & 0xFF;
    }

    /** As {@link Utf8Array#codePointAt} reads an array. */
    static int codePointAt(Utf8Segment window, int index, int to) {
        MemorySegment octets = window.segment;
        int lead = octets.get(ValueLayout.JAVA_BYTE, index) & 0xFF;
        if (lead < 0x80) {
            return lead;
        }
        int count = Utf8Array.continuations(lead);
        if (count < 0 || index + count >= to) {
            return -1;
        }
        int second = octets.get(ValueLayout.JAVA_BYTE, index + 1) & 0xFF;
        if (second < Utf8Array.secondLeast(lead) || second > Utf8Array.secondMost(lead)) {
            return -1;
        }
        int value = (lead & 0x3F >> count) << 6 | second & 0x3F;
        for (int k = 2; k <= count; k++) {
            int octet = octets.get(ValueLayout.JAVA_BYTE, index + k) & 0xFF;
            if ((octet & 0xC0) != 0x80) {
                return -1;
            }
            value = value << 6 | octet & 0x3F;
        }
        return value;
    }

    static int next(Utf8Segment window, int index, int to) {
        return index + 1 + Math.max(0, Utf8Array.continuations(unit(window, index)));
    }

    static int indexOf(Utf8Segment window, int c, int from, int to) {
        MemorySegment octets = window.segment;
        for (int i = from; i < to; i++) {
            if (octets.get(ValueLayout.JAVA_BYTE, i) == c) {
                return i;
            }
        }
        return -1;
    }

    static Object text(Utf8Segment window) {
        return window.view;
    }
}
