package io.ltr8.internet;

import io.ltr8.internet.HostSyntaxException.Reason;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads a host and writes it: a host name, an IPv4 address or an IPv6 address, bracketed or bare, as {@link Host}
 * names one. From {@link #builder()}; there is no option, so a format differs from {@link #STANDARD} only in its
 * refusals. Immutable, and as safe to share between threads as the refusals it is built with; safe where it is given
 * none.
 *
 * <p>A read takes a whole text, a range {@code [from, to)} of one, or a range of the octets of a {@code byte[]}, read
 * as UTF-8. Each read is named for what it answers: {@link #readHost}, the library's value; {@link #readString}, the
 * text as given; and {@link #readValue(CharSequence, HostValue)}, what the caller's value function makes of the name's
 * range and kind or of the address's bits, given at the read. A refused read throws what the format's
 * {@link ReadRefusal} answers. {@code tryRead} and its siblings answer empty in place of refusing, and
 * {@link #isValid} a boolean; neither calls the refusal, and neither makes an exception.
 *
 * <p>A host's value is its member's: a name compares by name, and an address by its family and octets, so that
 * {@code [::1]}, {@code ::1} and {@code 0:0:0:0:0:0:0:1} are one value, and {@code 127.0.0.1} and
 * {@code ::ffff:127.0.0.1} are two. A write appends {@link Host#text()}, the member's canonical text: a name's
 * U-label form, as {@link HostNameFormat} writes it, a dotted quad, or RFC 5952's text, as {@link Inet6AddressFormat}
 * writes it, never bracketed. A write of a {@code String} appends it as given, where a read of it would succeed, and
 * refuses it through the format's {@link WriteRefusal} where the read would refuse it; the sink is then as it was.
 *
 * <p>Text must not change during a call, and nothing retains it after the call returns but a host name built from it.
 */
public final class HostFormat {

    /** The format of every host, and the library's refusals. */
    public static final HostFormat STANDARD = builder().build();

    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;
    /** {@link #readRefusal} as the read behind every form calls it, made once so that a read captures nothing. */
    private final HostRefusal<Object> throwing;
    /** {@link #writeRefusal}, as the judging of a {@code String} written calls it. */
    private final HostRefusal<Object> writing;

    private HostFormat(Builder builder) {
        this.readRefusal = builder.readRefusal;
        this.writeRefusal = builder.writeRefusal;
        ReadRefusal read = readRefusal;
        this.throwing = (text, from, to, reason, index) -> {
            throw read.syntax(text, from, to, this, reason, index);
        };
        WriteRefusal write = writeRefusal;
        this.writing = (text, from, to, reason, index) -> {
            throw write.syntax(text, this, reason, index);
        };
    }

    /** A builder of every host, and the library's refusals. */
    public static Builder builder() {
        return new Builder();
    }

    /** As {@link #readHost(CharSequence, int, int)}, of the whole of {@code text}. */
    public Host readHost(CharSequence text) {
        return readHost(text, 0, Formats.length(text));
    }

    /**
     * The host {@code [from, to)} of {@code text} names.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a {@link HostSyntaxException},
     *         where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Host readHost(CharSequence text, int from, int to) {
        return HostGrammar.read(text, from, to, HostValues.HOST, throwing);
    }

    /**
     * As {@link #readHost(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}, read in place as
     * UTF-8. The refusal is handed the octets as a {@link CharSequence} whose every character is the octet of its
     * value, and its index counts octets.
     */
    public Host readHost(byte[] text, int from, int to) {
        return HostGrammar.read(text, from, to, HostValues.HOST, throwing);
    }

    /** As {@link #readValue(CharSequence, int, int, HostValue)}, of the whole of {@code text}. */
    public <T> T readValue(CharSequence text, HostValue<T> value) {
        return readValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@code value} makes of the host {@code [from, to)} of {@code text} names: one of its methods is called once
     * for a text admitted, and none for one refused; what it returns or throws is the read's, but for null, which the
     * read refuses with a {@link NullPointerException} naming the function.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null
     */
    public <T> T readValue(CharSequence text, int from, int to, HostValue<T> value) {
        return Formats.answered(HostGrammar.read(text, from, to, Formats.value(value), throwing), "HostValue");
    }

    /**
     * As {@link #readValue(CharSequence, int, int, HostValue)}, of the octets {@code [from, to)} of {@code text}; a
     * name's range counts octets.
     */
    public <T> T readValue(byte[] text, int from, int to, HostValue<T> value) {
        return Formats.answered(HostGrammar.read(text, from, to, Formats.value(value), throwing), "HostValue");
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, Formats.length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as given, where {@link #readHost(CharSequence, int, int)} would read
     * it, and refused as that read refuses it.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public String readString(CharSequence text, int from, int to) {
        HostGrammar.read(text, from, to, HostValues.ADMITTED, throwing);
        return Formats.string(text, from, to);
    }

    /** As {@link #readString(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}, as UTF-8. */
    public String readString(byte[] text, int from, int to) {
        HostGrammar.read(text, from, to, HostValues.ADMITTED, throwing);
        return Formats.string(text, from, to);
    }

    public Optional<Host> tryReadHost(CharSequence text) {
        return tryReadHost(text, 0, Formats.length(text));
    }

    /** What {@link #readHost(CharSequence, int, int)} would answer, or empty; the refusal is not called. */
    public Optional<Host> tryReadHost(CharSequence text, int from, int to) {
        return Formats.optional(HostGrammar.read(text, from, to, HostValues.HOST, Formats.QUIET));
    }

    public <T> Optional<T> tryReadValue(CharSequence text, HostValue<T> value) {
        return tryReadValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, HostValue)} would answer, or empty where it would refuse the text;
     * a value function's null is a {@link NullPointerException} naming the function, as there. The refusal is not
     * called.
     */
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, HostValue<T> value) {
        return Formats.optional(HostGrammar.read(text, from, to, Formats.value(value), Formats.QUIET), "HostValue");
    }

    public Optional<String> tryReadString(CharSequence text) {
        return tryReadString(text, 0, Formats.length(text));
    }

    /** What {@link #readString(CharSequence, int, int)} would answer, or empty; the refusal is not called. */
    public Optional<String> tryReadString(CharSequence text, int from, int to) {
        return isValid(text, from, to) ? Optional.of(Formats.string(text, from, to)) : Optional.empty();
    }

    public boolean isValid(CharSequence text) {
        return isValid(text, 0, Formats.length(text));
    }

    /** Whether a read of {@code [from, to)} of {@code text} would succeed: no refusal is called, and no exception made. */
    public boolean isValid(CharSequence text, int from, int to) {
        return HostGrammar.read(text, from, to, HostValues.ADMITTED, Formats.QUIET) != Formats.REFUSED;
    }

    /** As {@link #isValid(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}, as UTF-8. */
    public boolean isValid(byte[] text, int from, int to) {
        return HostGrammar.read(text, from, to, HostValues.ADMITTED, Formats.QUIET) != Formats.REFUSED;
    }

    /**
     * Whether {@link #write(StringBuilder, Host)} would write {@code host}: true for every host but an IPv6 address
     * with a scope, since the format has no option to refuse one; it is here so that every format of the family has the
     * check. It never throws, and answers false for null; it calls no refusal.
     */
    public boolean isWritable(Host host) {
        return switch (host) {
            case null -> false;
            case Host.Address(Inet6Address address) ->
                    address.getScopeId() == 0 && address.getScopedInterface() == null;
            default -> true;
        };
    }

    /**
     * Whether {@link #write(StringBuilder, int)} would write the IPv4 address of the bits {@code address}: always,
     * since the format has no option to refuse one. It never throws, calls no refusal, and allocates nothing.
     */
    public boolean isWritable(int address) {
        return true;
    }

    /**
     * Whether {@link #write(StringBuilder, long, long)} would write the IPv6 address of the halves {@code high} and
     * {@code low}: always, since the format has no option to refuse one. It never throws, calls no refusal, and
     * allocates nothing.
     */
    public boolean isWritable(long high, long low) {
        return true;
    }

    /**
     * Appends {@code host}'s canonical text, {@link Host#text()}, which {@link #readHost} reads back to an equal host.
     * Every host is written: the format has no option to refuse one.
     *
     * @throws IllegalArgumentException if {@code host} is an IPv6 address with a scope, which the text has no place
     *         for and no read answers
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, Host host) {
        Formats.sink(sink);
        switch (Objects.requireNonNull(host, "host")) {
            case HostName name -> sink.append(name.unicode());
            case Host.Address(Inet4Address address) ->
                    InternetAddress.writeIpv4((int) Networks.low(address.getAddress()), (Object) sink, 0);
            case Host.Address(Inet6Address address) -> {
                if (address.getScopeId() != 0 || address.getScopedInterface() != null) {
                    throw new IllegalArgumentException("an IPv6 address with a scope has no text in RFC 4291's form");
                }
                byte[] octets = address.getAddress();
                InternetAddress.writeIpv6(Networks.high(octets), Networks.low(octets), (Object) sink, 0);
            }
            case Host.Address other -> throw new IllegalStateException("an address of no family: " + other);
        }
    }

    /**
     * Appends the IPv4 address of the bits {@code address}, as {@link HostValue#ipv4} is handed them, as its dotted
     * quad.
     *
     * @throws NullPointerException if {@code sink} is null
     */
    public void write(StringBuilder sink, int address) {
        InternetAddress.writeIpv4(address, (Object) Formats.sink(sink), 0);
    }

    /**
     * Appends the IPv6 address of the halves {@code high} and {@code low}, as {@link HostValue#ipv6} is handed them,
     * in RFC 5952's text, unbracketed.
     *
     * @throws NullPointerException if {@code sink} is null
     */
    public void write(StringBuilder sink, long high, long low) {
        InternetAddress.writeIpv6(high, low, (Object) Formats.sink(sink), 0);
    }

    /**
     * Appends {@code text} to {@code sink} as given, where {@link #readString} reads it: a host name's parts are its
     * text, so this is a name's write by parts too, and the write of a bracketed address or a name's A-label form.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers where the read would refuse the text,
     *         with the reason and the index the read gives
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, String text) {
        Formats.sink(sink);
        HostGrammar.read(Objects.requireNonNull(text, "text"), 0, text.length(), HostValues.ADMITTED, writing);
        sink.append(text);
    }

    /**
     * What a read of a {@link HostFormat} throws in place of a host it refuses: the format is built with one, and
     * throws what it answers, so that the caller owns the refusal's type and its wording. It is given what the read
     * was, the sequence and the range, the format that refused, and why it refused, and answers the exception to throw,
     * which must not be null. It is called only where a read refuses, and never by a {@code tryRead} or
     * {@link #isValid}. The sequence must not be retained past the call.
     */
    @FunctionalInterface
    public interface ReadRefusal {

        /**
         * The exception for {@code [from, to)} of {@code text}, which is not a host.
         *
         * @param reason what was wrong, as {@link HostSyntaxException#reason()} says it
         * @param index where, as {@link HostSyntaxException#index()} says it: into {@code text}
         */
        RuntimeException syntax(CharSequence text, int from, int to, HostFormat format, Reason reason, int index);

        /**
         * The refusal a format reads with where it is given none: a {@link HostSyntaxException}, with what it is given
         * and nothing of the text.
         */
        static ReadRefusal throwing() {
            return ThrowingFormatRefusals.HOST_READ;
        }
    }

    /**
     * What a write of a {@link HostFormat} throws in place of a {@code String} it refuses, which the format's read
     * refuses: it is handed the text, the format that refused and why, and answers the exception to throw, which must
     * not be null; the sink is then as it was.
     */
    @FunctionalInterface
    public interface WriteRefusal {

        /** The exception for {@code text}, which the read refuses for {@code reason} at {@code index} into it. */
        RuntimeException syntax(CharSequence text, HostFormat format, Reason reason, int index);

        /** The refusal a format writes with where it is given none: a {@link HostSyntaxException}. */
        static WriteRefusal throwing() {
            return ThrowingFormatRefusals.HOST_WRITE;
        }
    }

    /** The refusals of a {@link HostFormat}, each the library's until given; one given twice is the second. */
    public static final class Builder {

        private ReadRefusal readRefusal = ReadRefusal.throwing();
        private WriteRefusal writeRefusal = WriteRefusal.throwing();

        private Builder() {
        }

        /** What a read throws in place of a host it refuses: {@link ReadRefusal#throwing()} until given. */
        public Builder readRefusal(ReadRefusal refusal) {
            readRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /** What a write throws in place of a {@code String} it refuses: {@link WriteRefusal#throwing()} until given. */
        public Builder writeRefusal(WriteRefusal refusal) {
            writeRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /** The format of these refusals. */
        public HostFormat build() {
            return new HostFormat(this);
        }
    }
}
