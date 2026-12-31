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
public final class Ipv6AddressFormat {

    private static final Inet6AddressValue<Object> ADMITTED = (high, low) -> Boolean.TRUE;

    /** The format of every IPv6 address: no option set, and the library's refusals. */
    public static final Ipv6AddressFormat STANDARD = builder().build();

    private final InternetAddressParser<CidrInet6Network> parser;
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

    private Ipv6AddressFormat(Builder builder) {
        InternetAddressParser.Builder<CidrInet6Network> options =
                InternetAddress.ipv6Parser().excluding(builder.excluding != null ? builder.excluding : List.of());
        if (builder.within != null) {
            options.within(builder.within);
        }
        this.parser = options.build();
        this.withinGiven = Optional.ofNullable(builder.within);
        this.excludingGiven = Optional.ofNullable(builder.excluding).filter(networks -> !networks.isEmpty());
        this.within = new Networks(AddressFamily.IPV6, parser.within());
        this.excluding = new Networks(AddressFamily.IPV6, parser.excluding());
        this.readRefusal = builder.readRefusal;
        this.writeRefusal = builder.writeRefusal;
        ReadRefusal read = readRefusal;
        this.throwing = new Inet6AddressRefusal<>() {
            @Override
            public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
                throw read.syntax(text, from, to, Ipv6AddressFormat.this, reason, index);
            }

            @Override
            public Object constraint(CharSequence text, int from, int to, Constraint constraint, long high,
                    long low) {
                throw read.constraint(text, from, to, Ipv6AddressFormat.this, constraint);
            }
        };
        WriteRefusal write = writeRefusal;
        this.writing = new Inet6AddressRefusal<>() {
            @Override
            public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
                throw write.syntax(text, Ipv6AddressFormat.this, reason, index);
            }

            @Override
            public Object constraint(CharSequence text, int from, int to, Constraint constraint, long high,
                    long low) {
                throw write.constraint(text, Ipv6AddressFormat.this, constraint);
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

    /**
     * The networks given for {@code excluding}, as given; empty where it was not given or was given empty, each of
     * which excludes none.
     */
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
     * never for one refused; what it returns or throws is the read's. A value function may not answer null: every read
     * through it, {@code readValue} and {@code tryReadValue} alike, throws a {@link NullPointerException} whose message
     * is {@code the value function answered null}.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null
     */
    public <T> T readValue(CharSequence text, int from, int to, Inet6AddressValue<T> value) {
        return Formats.made(parser.read(text, from, to, Formats.value(value), throwing));
    }

    /** As {@link #readValue(CharSequence, int, int, Inet6AddressValue)}, of the octets {@code [from, to)}. */
    public <T> T readValue(byte[] text, int from, int to, Inet6AddressValue<T> value) {
        return Formats.made(parser.read(text, from, to, Formats.value(value), throwing));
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

    /** As {@link #tryReadInet6Address(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<Inet6Address> tryReadInet6Address(CharSequence text) {
        return tryReadInet6Address(text, 0, Formats.length(text));
    }

    /** What {@link #readInet6Address(CharSequence, int, int)} would answer, or empty; the refusal is not called. */
    public Optional<Inet6Address> tryReadInet6Address(CharSequence text, int from, int to) {
        return Formats.optional(parser.read(text, from, to, InternetAddressParser.NEW_INET6, Formats.QUIET));
    }

    /** As {@link #tryReadInet6Address(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Optional<Inet6Address> tryReadInet6Address(byte[] text, int from, int to) {
        return Formats.optional(parser.read(text, from, to, InternetAddressParser.NEW_INET6, Formats.QUIET));
    }

    /** As {@link #tryReadValue(CharSequence, int, int, Inet6AddressValue)}, of the whole of {@code text}. */
    public <T> Optional<T> tryReadValue(CharSequence text, Inet6AddressValue<T> value) {
        return tryReadValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, Inet6AddressValue)} would answer, or empty where it would refuse
     * the text. A value function may not answer null: every read through it, {@code readValue} and {@code tryReadValue}
     * alike, throws a {@link NullPointerException} whose message is {@code the value function answered null}. The
     * refusal is not called.
     */
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, Inet6AddressValue<T> value) {
        return Formats.optionalMade(parser.read(text, from, to, Formats.value(value), Formats.QUIET));
    }

    /** As {@link #tryReadValue(CharSequence, int, int, Inet6AddressValue)}, of the octets {@code [from, to)}. */
    public <T> Optional<T> tryReadValue(byte[] text, int from, int to, Inet6AddressValue<T> value) {
        return Formats.optionalMade(parser.read(text, from, to, Formats.value(value), Formats.QUIET));
    }

    /** As {@link #tryReadString(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<String> tryReadString(CharSequence text) {
        return tryReadString(text, 0, Formats.length(text));
    }

    /** What {@link #readString(CharSequence, int, int)} would answer, or empty; the refusal is not called. */
    public Optional<String> tryReadString(CharSequence text, int from, int to) {
        return isValid(text, from, to) ? Optional.of(Formats.string(text, from, to)) : Optional.empty();
    }

    /** As {@link #tryReadString(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Optional<String> tryReadString(byte[] text, int from, int to) {
        return isValid(text, from, to) ? Optional.of(Formats.string(text, from, to)) : Optional.empty();
    }

    /** As {@link #isValid(CharSequence, int, int)}, of the whole of {@code text}. */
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
        if (address == null || InternetAddress.isScoped(address)) {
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
     * Whether {@link #write(StringBuilder, String)} would write {@code text}: as {@link #isValid(CharSequence)}
     * answers, but false for null. It never throws, and calls neither refusal.
     */
    public boolean isWritable(CharSequence text) {
        return text != null && isValid(text);
    }

    /**
     * Appends {@code address} in RFC 5952's text, which {@link #readInet6Address} reads back to an equal address.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default an
     *         {@link InternetAddressConstraintException}, for an address the options refuse; or what
     *         {@link WriteRefusal#unwritable} answers, by default an {@link InternetTextException} for
     *         {@link InternetTextException.Reason#SCOPED_ADDRESS}, for an address with a scope, which the text has no
     *         place for and no read answers
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, Inet6Address address) {
        Formats.sink(sink);
        if (InternetAddress.isScoped(Objects.requireNonNull(address, "address"))) {
            throw writeRefusal.unwritable(this, InternetTextException.Reason.SCOPED_ADDRESS);
        }
        byte[] octets = address.getAddress();
        long high = Networks.high(octets);
        long low = Networks.low(octets);
        refuse(high, low);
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
        refuse(high, low);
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
        refuse(high, low);
        return InternetAddress.writeIpv6(high, low, destination, offset);
    }

    /** Refuses the address of the halves {@code high} and {@code low} where an option refuses it, by its spelling. */
    private void refuse(long high, long low) {
        if (judge(high, low) != null) {
            StringBuilder spelling = new StringBuilder(39);
            InternetAddress.writeIpv6(high, low, (Object) spelling, 0);
            refused(spelling.toString());
        }
    }

    /**
     * Throws what the format's {@link WriteRefusal} answers for {@code spelling}, the spelling of a value it refuses,
     * judged as a {@code String} written is, so that the refusal is handed what that write's is.
     */
    private void refused(String spelling) {
        parser.read(spelling, 0, spelling.length(), ADMITTED, writing);
        throw Formats.admitted();
    }

    private Constraint judge(long high, long low) {
        if (!within.isEmpty() && !within.anyContains(high, low)) {
            return Constraint.WITHIN;
        }
        return excluding.anyContains(high, low) ? Constraint.EXCLUDING : null;
    }

    /**
     * What a read of an {@link Ipv6AddressFormat} throws in place of an address it refuses: the format is built with
     * one, and throws what it answers, so that the caller owns the refusal's type and its wording. Each method is given
     * what the read was, the sequence and the range, the format that refused, and why it refused, and answers the
     * exception to throw, which must not be null. It is called only where a read refuses, and never by a {@code
     * tryRead} or {@link #isValid}. The sequence must not be retained past the call. A read hands it the very sequence
     * the read was given, the same reference, with the range, so that a caller may know its call by it. A read of a
     * {@code byte[]} hands a {@link CharSequence} view of the octets, one character for each octet, made only for the
     * refusal: one small object over the array, which copies none of it. No method has a default, so that a refusal
     * answers each kind itself.
     */
    public interface ReadRefusal {

        /**
         * The exception for {@code [from, to)} of {@code text}, which is not an IPv6 address.
         *
         * @param reason what was wrong, as {@link InternetAddressSyntaxException#reason()} says it
         * @param index where, as {@link InternetAddressSyntaxException#index()} says it: into {@code text}
         */
        RuntimeException syntax(CharSequence text, int from, int to, Ipv6AddressFormat format, Reason reason,
                int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, an address, which breaks {@code constraint}, the first
         * option of {@code format} in judging order it breaks.
         */
        RuntimeException constraint(CharSequence text, int from, int to, Ipv6AddressFormat format,
                Constraint constraint);

        /**
         * The refusal a format reads with where it is given none: an {@link InternetAddressSyntaxException} or an
         * {@link InternetAddressConstraintException}, with what its method is given and nothing of the text.
         */
        static ReadRefusal throwing() {
            return ThrowingFormatRefusals.INET6_READ;
        }
    }

    /**
     * What a write of an {@link Ipv6AddressFormat} throws in place of a value it refuses: the format is built with
     * one, and throws what it answers, which must not be null. A write refuses where the format's read would refuse the
     * text it would write. Each method is handed the text of what the write was asked to write, then the format that
     * refused, then why it refused. It is called only where a write refuses, and the sink is then as it was. No method
     * has a default, so that a refusal answers each kind itself.
     *
     * <p>A write of a {@code String} hands the caller's own {@code String}. A write of an address or of its halves
     * that an option refuses hands the text the write would have appended: RFC 5952's text, made only for the refusal.
     * An {@link Inet6Address} with a scope, which RFC 4291's text has no place for, is refused by {@link #unwritable},
     * handed nothing of the address.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, a {@code String} written, which the format's read refuses for
         * {@code reason} at {@code index}, an index into {@code text}.
         */
        RuntimeException syntax(CharSequence text, Ipv6AddressFormat format, Reason reason, int index);

        /**
         * The exception for {@code text}, a {@code String} written or the spelling of an address written, which names
         * an address that breaks {@code constraint}.
         */
        RuntimeException constraint(CharSequence text, Ipv6AddressFormat format, Constraint constraint);

        /**
         * The exception for an {@link Inet6Address} written that has a scope, which the text has no place for:
         * {@code reason} is {@link InternetTextException.Reason#SCOPED_ADDRESS}. Nothing of the address is handed,
         * since the format cannot spell it.
         */
        RuntimeException unwritable(Ipv6AddressFormat format, InternetTextException.Reason reason);

        /**
         * The refusal a format writes with where it is given none: an {@link InternetAddressSyntaxException}, an
         * {@link InternetAddressConstraintException} or an {@link InternetTextException}, holding nothing of the value.
         */
        static WriteRefusal throwing() {
            return ThrowingFormatRefusals.INET6_WRITE;
        }
    }

    /**
     * The options of an {@link Ipv6AddressFormat} and its refusals, each unset or the library's until given; an
     * option given twice is the second. A list is the set it holds: an empty {@code within} admits no address and is
     * refused, and an empty {@code excluding} excludes none, as unset does.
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
        public Ipv6AddressFormat build() {
            return new Ipv6AddressFormat(this);
        }
    }
}
