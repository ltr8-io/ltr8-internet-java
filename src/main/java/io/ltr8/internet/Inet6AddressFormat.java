package io.ltr8.internet;

import io.ltr8.internet.InternetAddressConstraintException.Constraint;
import io.ltr8.internet.InternetAddressSyntaxException.Reason;
import java.net.Inet6Address;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads an IPv6 address and writes it, under one set of options: from {@link #builder()}. Immutable, and as safe to
 * share between threads as the refusals it is built with; safe where it is given none.
 *
 * <p>A read takes a whole text, a range {@code [from, to)} of one, or a range of the octets of a {@code byte[]}, as
 * ASCII or UTF-8. It reads RFC 4291 section 2.2's text, with no zone identifier, as {@link InternetAddress} does, and
 * then judges the address against the networks it must lie within one of and those it must lie within none of, on its
 * bits, so that a refused address is never made. Each read is named for what it answers: {@link #readInet6Address},
 * the JDK's value; {@link #readString}, the text as given; and {@link #readValue(CharSequence, Inet6AddressValue)},
 * what the caller's value function makes of the address's two halves, given at the read. A refused read throws what the
 * format's {@link ReadRefusal} answers. {@code tryRead} and its siblings answer empty in place of refusing, and
 * {@link #isValid} a boolean; neither calls the refusal, and neither makes an exception.
 *
 * <p>A write appends to a {@link StringBuilder} the text that a read of this format gives back as the same address:
 * RFC 5952's, lowercase hexadecimal, no leading zero in a group, the leftmost longest run of two or more zero groups
 * as {@code ::}, and an IPv4-mapped address with its dotted tail. A read also takes uppercase digits, leading zeros,
 * other compressions or none, and a dotted tail on any address, which only a write of a {@code String} appends. It
 * refuses an address the options refuse, through the format's {@link WriteRefusal}, and the sink is then as it was. A
 * write of a {@code String} appends it as given, where a read of it would succeed.
 *
 * <p>Text must not change during a call, and nothing retains it after the call returns.
 */
public final class Inet6AddressFormat {

    private static final Inet6AddressValue<Object> ADMITTED = (high, low) -> Boolean.TRUE;

    /** The format of every IPv6 address: no option set, and the library's refusals. */
    public static final Inet6AddressFormat STANDARD = builder().build();

    private final InternetAddressParser<Inet6Address, CidrInet6Network, Inet6Address> parser;
    private final Networks within;
    private final Networks excluding;
    private final Optional<List<CidrInet6Network>> withinGiven;
    private final Optional<List<CidrInet6Network>> excludingGiven;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;
    /** {@link #readRefusal} as the read behind every form calls it, made once so that a read captures nothing. */
    private final Inet6AddressRefusal<Object> throwing;
    /** {@link #writeRefusal}, as the judging of a {@code String} written calls it. */
    private final Inet6AddressRefusal<Object> writing;

    private Inet6AddressFormat(Builder builder) {
        InternetAddressParser.Builder<Inet6Address, CidrInet6Network, Inet6Address> options =
                InternetAddress.ipv6Parser().excluding(builder.excluding != null ? builder.excluding : List.of());
        if (builder.within != null) {
            options.within(builder.within);
        }
        this.parser = options.build();
        this.withinGiven = Optional.ofNullable(builder.within);
        this.excludingGiven = Optional.ofNullable(builder.excluding);
        this.within = new Networks(AddressFamily.IPV6, parser.within());
        this.excluding = new Networks(AddressFamily.IPV6, parser.excluding());
        this.readRefusal = builder.readRefusal;
        this.writeRefusal = builder.writeRefusal;
        ReadRefusal read = readRefusal;
        this.throwing = new Inet6AddressRefusal<>() {
            @Override
            public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
                throw read.syntax(text, from, to, Inet6AddressFormat.this, reason, index);
            }

            @Override
            public Object constraint(CharSequence text, int from, int to, Constraint constraint, long high,
                    long low) {
                throw read.constraint(text, from, to, Inet6AddressFormat.this, constraint, high, low);
            }
        };
        WriteRefusal write = writeRefusal;
        this.writing = new Inet6AddressRefusal<>() {
            @Override
            public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
                throw write.syntax(text, Inet6AddressFormat.this, reason, index);
            }

            @Override
            public Object constraint(CharSequence text, int from, int to, Constraint constraint, long high,
                    long low) {
                throw write.constraint(text, Inet6AddressFormat.this, constraint);
            }
        };
    }

    /** A builder of every IPv6 address, no option set, and the library's refusals. */
    public static Builder builder() {
        return new Builder();
    }

    /** The networks given for {@code within}, as given; empty where it was not given. */
    public Optional<List<CidrInet6Network>> within() {
        return withinGiven;
    }

    /** The networks given for {@code excluding}, as given; empty where it was not given, which excludes none. */
    public Optional<List<CidrInet6Network>> excluding() {
        return excludingGiven;
    }

    /** As {@link #readInet6Address(CharSequence, int, int)}, of the whole of {@code text}. */
    public Inet6Address readInet6Address(CharSequence text) {
        return readInet6Address(text, 0, Formats.length(text));
    }

    /**
     * The address {@code [from, to)} of {@code text} names, if the options admit it.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default an
     *         {@link InternetAddressSyntaxException} or an {@link InternetAddressConstraintException}, where the text
     *         is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Inet6Address readInet6Address(CharSequence text, int from, int to) {
        return parser.read(text, from, to, InternetAddressParser.NEW_INET6, throwing);
    }

    /**
     * As {@link #readInet6Address(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}, as ASCII
     * or UTF-8, read in place. The refusal is handed them as a {@link CharSequence} whose every character is the octet
     * of its value, and its index counts octets; every octet before it is ASCII, so it counts characters too.
     */
    public Inet6Address readInet6Address(byte[] text, int from, int to) {
        return parser.read(text, from, to, InternetAddressParser.NEW_INET6, throwing);
    }

    /** As {@link #readValue(CharSequence, int, int, Inet6AddressValue)}, of the whole of {@code text}. */
    public <T> T readValue(CharSequence text, Inet6AddressValue<T> value) {
        return readValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@code value} makes of the halves of the address {@code [from, to)} of {@code text} names, if the options
     * admit it. The options are judged before {@code value} is called, so it is called once for a text admitted and
     * never for one refused; what it returns or throws is the read's, but for null, which the read refuses with a
     * {@link NullPointerException} naming the function.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null
     */
    public <T> T readValue(CharSequence text, int from, int to, Inet6AddressValue<T> value) {
        return Formats.answered(parser.read(text, from, to, Formats.value(value), throwing), "Inet6AddressValue");
    }

    /** As {@link #readValue(CharSequence, int, int, Inet6AddressValue)}, of the octets {@code [from, to)}. */
    public <T> T readValue(byte[] text, int from, int to, Inet6AddressValue<T> value) {
        return Formats.answered(parser.read(text, from, to, Formats.value(value), throwing), "Inet6AddressValue");
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, Formats.length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as given, where {@link #readInet6Address(CharSequence, int, int)}
     * would read it: judged by every option, and refused as that read refuses it.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public String readString(CharSequence text, int from, int to) {
        parser.read(text, from, to, ADMITTED, throwing);
        return Formats.string(text, from, to);
    }

    /** As {@link #readString(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public String readString(byte[] text, int from, int to) {
        parser.read(text, from, to, ADMITTED, throwing);
        return Formats.string(text, from, to);
    }

    public Optional<Inet6Address> tryReadInet6Address(CharSequence text) {
        return tryReadInet6Address(text, 0, Formats.length(text));
    }

    /** What {@link #readInet6Address(CharSequence, int, int)} would answer, or empty; the refusal is not called. */
    public Optional<Inet6Address> tryReadInet6Address(CharSequence text, int from, int to) {
        return Formats.optional(parser.read(text, from, to, InternetAddressParser.NEW_INET6, Formats.QUIET));
    }

    public <T> Optional<T> tryReadValue(CharSequence text, Inet6AddressValue<T> value) {
        return tryReadValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, Inet6AddressValue)} would answer, or empty where it would refuse
     * the text; a value function's null is a {@link NullPointerException} naming the function, as there. The refusal is
     * not called.
     */
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, Inet6AddressValue<T> value) {
        return Formats.optional(parser.read(text, from, to, Formats.value(value), Formats.QUIET), "Inet6AddressValue");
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
        return parser.read(text, from, to, ADMITTED, Formats.QUIET) != Formats.REFUSED;
    }

    /** As {@link #isValid(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public boolean isValid(byte[] text, int from, int to) {
        return parser.read(text, from, to, ADMITTED, Formats.QUIET) != Formats.REFUSED;
    }

    /**
     * Whether {@link #write(StringBuilder, Inet6Address)} would write {@code address}: true exactly where it has no
     * scope and every option admits it. It never throws, and answers false for null; it calls neither refusal.
     */
    public boolean isWritable(Inet6Address address) {
        if (address == null || address.getScopeId() != 0 || address.getScopedInterface() != null) {
            return false;
        }
        byte[] octets = address.getAddress();
        return judge(Networks.high(octets), Networks.low(octets)) == null;
    }

    /**
     * Whether {@link #write(StringBuilder, long, long)} would write the address of the halves {@code high} and
     * {@code low}, as {@link Inet6AddressValue#of} is handed them: true exactly where every option admits it. It never
     * throws, calls neither refusal, and allocates nothing.
     */
    public boolean isWritable(long high, long low) {
        return judge(high, low) == null;
    }

    /**
     * Appends {@code address} in RFC 5952's text, which {@link #readInet6Address} reads back to an equal address.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default an
     *         {@link InternetAddressConstraintException}, for an address the options refuse
     * @throws IllegalArgumentException if {@code address} has a scope, which the text has no place for and no read
     *         answers
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, Inet6Address address) {
        Formats.sink(sink);
        if (Objects.requireNonNull(address, "address").getScopeId() != 0 || address.getScopedInterface() != null) {
            throw new IllegalArgumentException("an IPv6 address with a scope has no text in RFC 4291's form");
        }
        byte[] octets = address.getAddress();
        long high = Networks.high(octets);
        long low = Networks.low(octets);
        Constraint broken = judge(high, low);
        if (broken != null) {
            throw writeRefusal.constraint(address, this, broken);
        }
        InternetAddress.writeIpv6(high, low, (Object) sink, 0);
    }

    /**
     * Appends the address of the halves {@code high} and {@code low}, as {@link Inet6AddressValue#of} is handed them,
     * which {@link #readValue(CharSequence, Inet6AddressValue)} reads back to the same halves.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, as
     *         {@link #write(StringBuilder, Inet6Address)} refuses
     * @throws NullPointerException if {@code sink} is null
     */
    public void write(StringBuilder sink, long high, long low) {
        Formats.sink(sink);
        Constraint broken = judge(high, low);
        if (broken != null) {
            throw writeRefusal.constraint(high, low, this, broken);
        }
        InternetAddress.writeIpv6(high, low, (Object) sink, 0);
    }

    /**
     * Appends {@code text} to {@code sink} as given, where {@link #readString} reads it.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers where the read would refuse the text,
     *         with the reason and the index, or the constraint, the read gives
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, String text) {
        Formats.sink(sink);
        parser.read(Objects.requireNonNull(text, "text"), 0, text.length(), ADMITTED, writing);
        sink.append(text);
    }

    /**
     * Writes the address of the halves {@code high} and {@code low} into {@code destination} from {@code offset}, in
     * at most 45 ASCII octets, as {@link #write(StringBuilder, long, long)} appends it.
     *
     * @return the index after the last octet written
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, for an address the options refuse
     * @throws IndexOutOfBoundsException if {@code destination} has too little room from {@code offset}, before anything
     *         is written
     * @throws NullPointerException if {@code destination} is null
     */
    public int write(byte[] destination, int offset, long high, long low) {
        Objects.requireNonNull(destination, "destination");
        Constraint broken = judge(high, low);
        if (broken != null) {
            throw writeRefusal.constraint(high, low, this, broken);
        }
        return InternetAddress.writeIpv6(high, low, destination, offset);
    }

    private Constraint judge(long high, long low) {
        if (!within.isEmpty() && !within.anyContains(high, low)) {
            return Constraint.WITHIN;
        }
        return excluding.anyContains(high, low) ? Constraint.EXCLUDING : null;
    }

    /**
     * What a read of an {@link Inet6AddressFormat} throws in place of an address it refuses: the format is built with
     * one, and throws what it answers, so that the caller owns the refusal's type and its wording. Each method is given
     * what the read was, the sequence and the range, the format that refused, and why it refused, and answers the
     * exception to throw, which must not be null. It is called only where a read refuses, and never by a
     * {@code tryRead} or {@link #isValid}. The sequence must not be retained past the call. No method has a default, so
     * that a refusal answers each kind itself.
     */
    public interface ReadRefusal {

        /**
         * The exception for {@code [from, to)} of {@code text}, which is not an IPv6 address.
         *
         * @param reason what was wrong, as {@link InternetAddressSyntaxException#reason()} says it
         * @param index where, as {@link InternetAddressSyntaxException#index()} says it: into {@code text}
         */
        RuntimeException syntax(CharSequence text, int from, int to, Inet6AddressFormat format, Reason reason,
                int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, the address of the halves {@code high} and {@code low},
         * which breaks {@code constraint}, the first option of {@code format} in judging order it breaks.
         */
        RuntimeException constraint(CharSequence text, int from, int to, Inet6AddressFormat format,
                Constraint constraint, long high, long low);

        /**
         * The refusal a format reads with where it is given none: an {@link InternetAddressSyntaxException} or an
         * {@link InternetAddressConstraintException}, with what its method is given and nothing of the text.
         */
        static ReadRefusal throwing() {
            return ThrowingFormatRefusals.INET6_READ;
        }
    }

    /**
     * What a write of an {@link Inet6AddressFormat} throws in place of a value it refuses: the format is built with
     * one, and throws what it answers, which must not be null. A write refuses where the format's read would refuse the
     * text it would write. Each method is handed what the write was asked to write, the address, its halves or the
     * text, then the format that refused, then why it refused. It is called only where a write refuses, and the sink is
     * then as it was. No method has a default, so that a refusal answers each kind itself.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, a {@code String} written, which the format's read refuses for
         * {@code reason} at {@code index}, an index into {@code text}.
         */
        RuntimeException syntax(CharSequence text, Inet6AddressFormat format, Reason reason, int index);

        /** The exception for {@code address}, a write of an address, which breaks {@code constraint}. */
        RuntimeException constraint(Inet6Address address, Inet6AddressFormat format, Constraint constraint);

        /**
         * The exception for the address of the halves {@code high} and {@code low}, a write of its halves or into
         * octets, which breaks {@code constraint}.
         */
        RuntimeException constraint(long high, long low, Inet6AddressFormat format, Constraint constraint);

        /** The exception for {@code text}, a {@code String} written that names an address, which breaks the constraint. */
        RuntimeException constraint(CharSequence text, Inet6AddressFormat format, Constraint constraint);

        /**
         * The refusal a format writes with where it is given none: an {@link InternetAddressSyntaxException} or an
         * {@link InternetAddressConstraintException}, holding nothing of the value.
         */
        static WriteRefusal throwing() {
            return ThrowingFormatRefusals.INET6_WRITE;
        }
    }

    /**
     * The options of an {@link Inet6AddressFormat} and its refusals, each unset or the library's until given; an
     * option given twice is the second. A list is the set it holds: an empty {@code within} admits no address and is
     * refused, and an empty {@code excluding} excludes none.
     */
    public static final class Builder {

        /** Null where unset. */
        private List<CidrInet6Network> within;
        /** Null where unset. */
        private List<CidrInet6Network> excluding;
        private ReadRefusal readRefusal = ReadRefusal.throwing();
        private WriteRefusal writeRefusal = WriteRefusal.throwing();

        private Builder() {
        }

        /** The networks an address must lie inside one of; unset, every address is admitted. */
        public Builder within(List<CidrInet6Network> networks) {
            within = List.copyOf(networks);
            return this;
        }

        /** The networks an address must lie inside none of. */
        public Builder excluding(List<CidrInet6Network> networks) {
            excluding = List.copyOf(networks);
            return this;
        }

        /** What a read throws in place of an address it refuses: {@link ReadRefusal#throwing()} until given. */
        public Builder readRefusal(ReadRefusal refusal) {
            readRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /** What a write throws in place of a value it refuses: {@link WriteRefusal#throwing()} until given. */
        public Builder writeRefusal(WriteRefusal refusal) {
            writeRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /**
         * The format of these options and refusals.
         *
         * @throws IllegalArgumentException naming the option, where {@code within} is empty or a list holds a network
         *         of the other family
         */
        public Inet6AddressFormat build() {
            return new Inet6AddressFormat(this);
        }
    }
}
