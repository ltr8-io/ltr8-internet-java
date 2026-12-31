package io.ltr8.internet;

import io.ltr8.internet.MacAddressSyntaxException.Reason;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Reads an EUI-48 or an EUI-64 address and writes it, under one width: from {@link #builder()}. Immutable, and as safe
 * to share between threads as the refusals it is built with; safe where it is given none.
 *
 * <p>A read takes a whole text, a range {@code [from, to)} of one, or a range of the octets of a {@code byte[]}, as
 * ASCII or UTF-8, and reads it as {@link MacAddress} does: pairs of hexadecimal digits, of either case, separated by
 * {@code -} or by {@code :}, one separator throughout. Each read is named for what it answers: {@link #readBytes}, the
 * octets; {@link #readLong}, the octets as a number, the first the most significant; {@link #readString}, the text as
 * given; and {@link #readValue(CharSequence, MacAddressValue)}, what the caller's value function makes of the number,
 * given at the read. A refused read throws what the format's {@link ReadRefusal} answers. {@code tryRead} and its
 * siblings answer empty in place of refusing, and {@link #isValid} a boolean; neither calls the refusal, and neither
 * makes an exception.
 *
 * <p>A write appends to a {@link StringBuilder} the text that a read of this format gives back as the same address:
 * RFC 9542 section 1.1's notation, two uppercase hexadecimal digits an octet separated by hyphens. An address has no
 * other spelling a write chooses; a read also takes lowercase digits and {@code :}, which only a write of a
 * {@code String} appends. A write of a {@code String} appends it as given, where a read of it would succeed, and
 * refuses it otherwise through the format's {@link WriteRefusal}; the sink is then as it was.
 *
 * <p>Text must not change during a call, and nothing retains it after the call returns.
 */
public final class EuiFormat {

    /** The width of the addresses a format reads and writes. */
    public enum Width {

        /** Six octets, 17 characters. */
        EUI_48(MacAddress.EUI48_OCTETS),

        /** Eight octets, 23 characters. */
        EUI_64(MacAddress.EUI64_OCTETS);

        final int octets;

        Width(int octets) {
            this.octets = octets;
        }

        /** The width in bits, 48 or 64. */
        public int bits() {
            return octets * 8;
        }
    }

    private static final MacAddressValue<Object> ADMITTED = address -> Boolean.TRUE;

    /** The format of EUI-48 addresses: no option set, and the library's refusals. */
    public static final EuiFormat STANDARD = builder().build();

    private final Width width;
    private final MacAddressValue<byte[]> bytes;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;
    /** {@link #readRefusal} as the read behind every form calls it, made once so that a read captures nothing. */
    private final MacAddressRefusal<Object> throwing;

    private EuiFormat(Builder builder) {
        this.width = builder.width;
        this.bytes = width == Width.EUI_48 ? MacAddress.EUI48 : MacAddress.EUI64;
        this.readRefusal = builder.readRefusal;
        this.writeRefusal = builder.writeRefusal;
        ReadRefusal refusal = readRefusal;
        this.throwing = (text, from, to, bits, reason, index) -> {
            throw refusal.syntax(text, from, to, this, reason, index);
        };
    }

    /** A builder of EUI-48 addresses and the library's refusals. */
    public static Builder builder() {
        return new Builder();
    }

    /** The width read and written: what was given, else {@link Width#EUI_48}. */
    public Width width() {
        return width;
    }

    /** As {@link #readBytes(CharSequence, int, int)}, of the whole of {@code text}. */
    public byte[] readBytes(CharSequence text) {
        return readBytes(text, 0, Formats.length(text));
    }

    /**
     * The octets of the address {@code [from, to)} of {@code text} names, the first the first pair of digits.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link MacAddressSyntaxException}, where the text is not an address of the format's width
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public byte[] readBytes(CharSequence text, int from, int to) {
        return read(text, from, to, bytes);
    }

    /**
     * As {@link #readBytes(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}, as ASCII or
     * UTF-8, read in place. The refusal is handed them as a {@link CharSequence} whose every character is the octet of
     * its value, and its index counts octets; every octet before it is ASCII, so it counts characters too.
     */
    public byte[] readBytes(byte[] text, int from, int to) {
        return read(text, from, to, bytes);
    }

    /** As {@link #readLong(CharSequence, int, int)}, of the whole of {@code text}. */
    public long readLong(CharSequence text) {
        return readLong(text, 0, Formats.length(text));
    }

    /**
     * The address {@code [from, to)} of {@code text} names as a number, its six or eight octets the first the most
     * significant, as {@code 00-00-5E-00-53-01} is {@code 0x00005E005301}.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public long readLong(CharSequence text, int from, int to) {
        return number(text, from, to);
    }

    /** As {@link #readLong(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public long readLong(byte[] text, int from, int to) {
        return number(text, from, to);
    }

    /** As {@link #readValue(CharSequence, int, int, MacAddressValue)}, of the whole of {@code text}. */
    public <T> T readValue(CharSequence text, MacAddressValue<T> value) {
        return readValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@code value} makes of the address {@code [from, to)} of {@code text} names, as a number. It is called once,
     * for a text admitted, and never for one refused; what it returns or throws is the read's. A value function may not
     * answer null: every read through it, {@code readValue} and {@code tryReadValue} alike, throws a
     * {@link NullPointerException} whose message is {@code the value function answered null}.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null
     */
    public <T> T readValue(CharSequence text, int from, int to, MacAddressValue<T> value) {
        return Formats.made(read(text, from, to, Formats.value(value)));
    }

    /** As {@link #readValue(CharSequence, int, int, MacAddressValue)}, of the octets {@code [from, to)}. */
    public <T> T readValue(byte[] text, int from, int to, MacAddressValue<T> value) {
        return Formats.made(read(text, from, to, Formats.value(value)));
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, Formats.length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as given, where {@link #readBytes(CharSequence, int, int)} would read
     * it, and refused as that read refuses it.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public String readString(CharSequence text, int from, int to) {
        read(text, from, to, ADMITTED);
        return Formats.string(text, from, to);
    }

    /** As {@link #readString(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public String readString(byte[] text, int from, int to) {
        read(text, from, to, ADMITTED);
        return Formats.string(text, from, to);
    }

    /** As {@link #tryReadBytes(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<byte[]> tryReadBytes(CharSequence text) {
        return tryReadBytes(text, 0, Formats.length(text));
    }

    /** What {@link #readBytes(CharSequence, int, int)} would answer, or empty; the refusal is not called. */
    public Optional<byte[]> tryReadBytes(CharSequence text, int from, int to) {
        return Formats.optional(quiet(text, from, to, bytes));
    }

    /** As {@link #tryReadBytes(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Optional<byte[]> tryReadBytes(byte[] text, int from, int to) {
        return Formats.optional(quiet(text, from, to, bytes));
    }

    /** As {@link #tryReadLong(CharSequence, int, int)}, of the whole of {@code text}. */
    public OptionalLong tryReadLong(CharSequence text) {
        return tryReadLong(text, 0, Formats.length(text));
    }

    /** What {@link #readLong(CharSequence, int, int)} would answer, or empty; the refusal is not called. */
    public OptionalLong tryReadLong(CharSequence text, int from, int to) {
        return isValid(text, from, to) ? OptionalLong.of(number(text, from, to)) : OptionalLong.empty();
    }

    /** As {@link #tryReadLong(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public OptionalLong tryReadLong(byte[] text, int from, int to) {
        return isValid(text, from, to) ? OptionalLong.of(number(text, from, to)) : OptionalLong.empty();
    }

    /** As {@link #tryReadValue(CharSequence, int, int, MacAddressValue)}, of the whole of {@code text}. */
    public <T> Optional<T> tryReadValue(CharSequence text, MacAddressValue<T> value) {
        return tryReadValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, MacAddressValue)} would answer, or empty where it would refuse the
     * text. A value function may not answer null: every read through it, {@code readValue} and {@code tryReadValue}
     * alike, throws a {@link NullPointerException} whose message is {@code the value function answered null}. The
     * refusal is not called.
     */
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, MacAddressValue<T> value) {
        return Formats.optionalMade(quiet(text, from, to, Formats.value(value)));
    }

    /** As {@link #tryReadValue(CharSequence, int, int, MacAddressValue)}, of the octets {@code [from, to)}. */
    public <T> Optional<T> tryReadValue(byte[] text, int from, int to, MacAddressValue<T> value) {
        return Formats.optionalMade(quiet(text, from, to, Formats.value(value)));
    }

    /** As {@link #tryReadString(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<String> tryReadString(CharSequence text) {
        return tryReadString(text, 0, Formats.length(text));
    }

    /** What {@link #readString(CharSequence, int, int)} would answer, or empty; the refusal is not called. */
    public Optional<String> tryReadString(CharSequence text, int from, int to) {
        return quiet(text, from, to, ADMITTED) == Formats.REFUSED ? Optional.empty()
                : Optional.of(Formats.string(text, from, to));
    }

    /** As {@link #tryReadString(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Optional<String> tryReadString(byte[] text, int from, int to) {
        return quiet(text, from, to, ADMITTED) == Formats.REFUSED ? Optional.empty()
                : Optional.of(Formats.string(text, from, to));
    }

    /** As {@link #isValid(CharSequence, int, int)}, of the whole of {@code text}. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, Formats.length(text));
    }

    /** Whether a read of {@code [from, to)} of {@code text} would succeed: no refusal is called, and no exception made. */
    public boolean isValid(CharSequence text, int from, int to) {
        return quiet(text, from, to, ADMITTED) != Formats.REFUSED;
    }

    /** As {@link #isValid(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public boolean isValid(byte[] text, int from, int to) {
        return quiet(text, from, to, ADMITTED) != Formats.REFUSED;
    }

    /**
     * Whether {@link #write(StringBuilder, byte[])} would write the address whose octets are {@code octets}: true
     * exactly where it has the format's width. It never throws, and answers false for null; it allocates nothing.
     */
    public boolean isWritable(byte[] octets) {
        return octets != null && octets.length == width.octets;
    }

    /**
     * Whether {@link #write(StringBuilder, long)} would write the address whose number is {@code address}: true exactly
     * where it has no bit set above the format's width. It never throws, and allocates nothing.
     */
    public boolean isWritable(long address) {
        return width == Width.EUI_64 || address >>> 48 == 0;
    }

    /**
     * Whether {@link #write(StringBuilder, String)} would write {@code text}: as {@link #isValid(CharSequence)}
     * answers, but false for null. It never throws, and calls neither refusal.
     */
    public boolean isWritable(CharSequence text) {
        return text != null && isValid(text);
    }

    /**
     * Appends the address whose octets are {@code octets}, the first the first pair of digits.
     *
     * @throws RuntimeException what {@link WriteRefusal#unwritable} answers, by default an
     *         {@link InternetTextException} for {@link InternetTextException.Reason#EUI_WIDTH}, where {@code octets} is
     *         not of the format's width, which the format has no text for
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, byte[] octets) {
        Formats.sink(sink);
        if (Objects.requireNonNull(octets, "octets").length != width.octets) {
            throw writeRefusal.unwritable(this, InternetTextException.Reason.EUI_WIDTH);
        }
        long address = 0;
        for (byte octet : octets) {
            address = address << 8 | octet & 0xFF;
        }
        append(sink, address);
    }

    /**
     * Appends the address whose number is {@code address}, as {@link MacAddressValue#of} is handed it, which
     * {@link #readLong} reads back to the same number.
     *
     * @throws RuntimeException what {@link WriteRefusal#unwritable} answers, where {@code address} has a bit set
     *         above the format's width, which the format has no text for
     * @throws NullPointerException if {@code sink} is null
     */
    public void write(StringBuilder sink, long address) {
        Formats.sink(sink);
        checkWidth(address);
        append(sink, address);
    }

    /**
     * Appends {@code text} to {@code sink} as given, where {@link #readString} reads it.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers where the read would refuse the text,
     *         with the reason and the index the read gives
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, String text) {
        Formats.sink(sink);
        Objects.requireNonNull(text, "text");
        long refused = MacAddress.scan(text, 0, text.length(), width.octets);
        if (refused != -1L) {
            throw writeRefusal.syntax(text, this, MacAddress.reason(refused), (int) refused);
        }
        sink.append(text);
    }

    /**
     * Writes the address whose number is {@code address} into {@code destination} from {@code offset}, in 17 or 23
     * ASCII octets, as {@link #write(StringBuilder, long)} appends it.
     *
     * @return the index after the last octet written
     * @throws RuntimeException what {@link WriteRefusal#unwritable} answers, where {@code address} has a bit set
     *         above the format's width
     * @throws IndexOutOfBoundsException if {@code destination} has too little room from {@code offset}, before anything
     *         is written
     * @throws NullPointerException if {@code destination} is null
     */
    public int write(byte[] destination, int offset, long address) {
        Objects.requireNonNull(destination, "destination");
        checkWidth(address);
        return MacAddress.write(address, width == Width.EUI_48 ? MacAddress.EUI48_OCTETS : MacAddress.EUI64_OCTETS,
                destination, offset);
    }

    private void checkWidth(long address) {
        if (width == Width.EUI_48 && address >>> 48 != 0) {
            throw writeRefusal.unwritable(this, InternetTextException.Reason.EUI_WIDTH);
        }
    }

    private void append(StringBuilder sink, long address) {
        for (int shift = (width.octets - 1) * 8; shift >= 0; shift -= 8) {
            if (shift != (width.octets - 1) * 8) {
                sink.append('-');
            }
            sink.append(MacAddress.hexDigit((int) (address >>> shift + 4) & 0xF))
                    .append(MacAddress.hexDigit((int) (address >>> shift) & 0xF));
        }
    }

    /**
     * The number of an address, read as {@link MacAddress#read} reads one, so that a read of a {@code long} boxes
     * nothing: an EUI-64 address may be any {@code long}, so no number is free to stand for a refusal.
     */
    private long number(Object text, int from, int to) {
        Octets.checkRange(text, from, to);
        if (to - from == MacAddressSyntaxException.length(width.octets)) {
            char separator = Octets.at(text, from + 2);
            int digits = separator == ':' || separator == '-' ? 0 : -1;
            long address = 0;
            for (int i = from; i < to && digits >= 0; i += 3) {
                if (i > from && Octets.at(text, i - 1) != separator) {
                    digits = -1;
                }
                int high = MacAddress.nibble(Octets.at(text, i));
                int low = MacAddress.nibble(Octets.at(text, i + 1));
                digits |= high | low;
                address = address << 8 | high << 4 | low;
            }
            if (digits >= 0) {
                return address;
            }
        }
        read(text, from, to, ADMITTED);
        throw new IllegalStateException("the read admitted an address the number refused");
    }

    @SuppressWarnings("unchecked")
    private <T> T read(Object text, int from, int to, MacAddressValue<T> value) {
        return (T) MacAddress.read(text, from, to, width.octets, (MacAddressValue<Object>) value, throwing);
    }

    @SuppressWarnings("unchecked")
    private Object quiet(Object text, int from, int to, MacAddressValue<?> value) {
        return MacAddress.read(text, from, to, width.octets, (MacAddressValue<Object>) value, Formats.QUIET);
    }

    /**
     * What a read of a {@link EuiFormat} throws in place of an address it refuses: the format is built with one,
     * and throws what it answers, so that the caller owns the refusal's type and its wording. It is given what the read
     * was, the sequence and the range, the format that refused, whose {@link #width()} the text is not of, and why it
     * refused, and answers the exception to throw, which must not be null. It is called only where a read refuses, and
     * never by a {@code tryRead} or {@link #isValid}. The sequence must not be retained past the call. A read hands it
     * the very sequence the read was given, the same reference, with the range, so that a caller may know its call by
     * it. A read of a {@code byte[]} hands a {@link CharSequence} view of the octets, one character for each octet,
     * made only for the refusal: one small object over the array, which copies none of it.
     */
    @FunctionalInterface
    public interface ReadRefusal {

        /**
         * The exception for {@code [from, to)} of {@code text}, which is not an address of the width of {@code format}.
         *
         * @param reason what was wrong, as {@link MacAddressSyntaxException#reason()} says it
         * @param index where, as {@link MacAddressSyntaxException#index()} says it: into {@code text}
         */
        RuntimeException syntax(CharSequence text, int from, int to, EuiFormat format, Reason reason, int index);

        /** The refusal a format reads with where it is given none: a {@link MacAddressSyntaxException}. */
        static ReadRefusal throwing() {
            return ThrowingFormatRefusals.MAC_READ;
        }
    }

    /**
     * What a write of a {@link EuiFormat} throws in place of a value it refuses: the format is built with one.
     * Each method is handed the format that refused and why, and {@link #syntax} the text, and answers the exception
     * to throw, which must not be null. It is called only where a write refuses; the sink is then as it was. No method
     * has a default, so that a refusal answers each kind itself.
     *
     * <p>A write of a {@code String} is refused by {@link #syntax}, handed the caller's own {@code String}. A write of
     * octets or of a number is refused only for an address of another width than the format's, which the format has
     * no text for: by {@link #unwritable}, handed nothing of the value.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, a {@code String} written, which the read of {@code format}, of its width,
         * refuses for {@code reason} at {@code index}, an index into {@code text}.
         */
        RuntimeException syntax(CharSequence text, EuiFormat format, Reason reason, int index);

        /**
         * The exception for octets or a number written that are no address of the width of {@code format}, which it
         * has no text for: {@code reason} is {@link InternetTextException.Reason#EUI_WIDTH}. Nothing of the value is
         * handed, since the format cannot spell it.
         */
        RuntimeException unwritable(EuiFormat format, InternetTextException.Reason reason);

        /**
         * The refusal a format writes with where it is given none: a {@link MacAddressSyntaxException}, or an
         * {@link InternetTextException} from {@link #unwritable}.
         */
        static WriteRefusal throwing() {
            return ThrowingFormatRefusals.MAC_WRITE;
        }
    }
    /** The width of a {@link EuiFormat} and its refusals, each the library's until given. */
    public static final class Builder {

        private Width width = Width.EUI_48;
        private ReadRefusal readRefusal = ReadRefusal.throwing();
        private WriteRefusal writeRefusal = WriteRefusal.throwing();

        private Builder() {
        }

        /** The width read and written: {@link Width#EUI_48} until given. */
        public Builder width(Width width) {
            this.width = Objects.requireNonNull(width, "width");
            return this;
        }

        /** What a read throws in place of an address it refuses: {@link ReadRefusal#throwing()} until given. */
        public Builder readRefusal(ReadRefusal refusal) {
            readRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /** What a write throws in place of a text it refuses: {@link WriteRefusal#throwing()} until given. */
        public Builder writeRefusal(WriteRefusal refusal) {
            writeRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        public EuiFormat build() {
            return new EuiFormat(this);
        }
    }
}
