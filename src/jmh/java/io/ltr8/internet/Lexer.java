package io.ltr8.internet;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * A stand-in for an engine's lexer, and no part of the library: values in one buffer of UTF-8 octets, each ended by a
 * space, which no reference holds. It finds each value's end and aims one kept window at it. Its measuring form reads
 * each octet of the value through the window's measuring read on the way; the other measuring form finds the end and
 * then has the window measure the value in one call.
 */
final class Lexer {

    static final byte END = ' ';

    final byte[] buffer;
    final Utf8Array window;
    /** The values the buffer holds. */
    final int values;

    /** A buffer of {@code values} repeated in turn until it holds at least {@code least} octets. */
    Lexer(List<String> values, int least) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int count = 0;
        while (out.size() < least) {
            for (String value : values) {
                out.writeBytes(value.getBytes(StandardCharsets.UTF_8));
                out.write(END);
                count++;
            }
        }
        this.buffer = out.toByteArray();
        this.window = Input.of(buffer, 0, buffer.length);
        this.values = count;
    }

    /** The window aimed at the value from {@code start}, found by reading for its end: the index after the end. */
    int plain(int start) {
        int i = start;
        while (i < buffer.length && buffer[i] != END) {
            i++;
        }
        window.window(start, i);
        return i + 1;
    }

    /** {@link #plain}, and then the value measured in one call. */
    int measuringAfter(int start) {
        int i = start;
        while (i < buffer.length && buffer[i] != END) {
            i++;
        }
        window.window(start, i).measureRange();
        return i + 1;
    }

    /** {@link #plain}, measuring each octet of the value through the window as it reads for the end. */
    int measuring(int start) {
        window.window(start, buffer.length);
        int i = start;
        while (i < buffer.length && buffer[i] != END) {
            window.measure(i);
            i++;
        }
        window.end(i);
        return i + 1;
    }
}
