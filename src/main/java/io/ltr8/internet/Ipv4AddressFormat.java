package io.ltr8.internet;

import io.ltr8.internet.InternetAddressConstraintException.Constraint;
import io.ltr8.internet.InternetAddressSyntaxException.Reason;
import java.net.Inet4Address;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads an IPv4 address and writes it, under one set of options: from {@link #builder()}. Immutable, and as safe to
 * share between threads as the refusals it is built with; safe where it is given none.
 *
 * <p>A read takes a whole text, a range {@code [from, to)} of one, or a range of the octets of a {@code byte[]}, as
 * ASCII or UTF-8. It reads RFC 3986's {@code IPv4address}, the dotted quad, as {@link InternetAddress} does, and then
 * judges the address against the networks it must lie within one of and those it must lie within none of, on its
 * bits, so that a refused address is never made. Each read is named for what it answers: {@link #readInet4Address},
 * the JDK's value; {@link #readString}, the text as given; and {@link #readValue(CharSequence, Inet4AddressValue)},
 * what the caller's value function makes of the address's bits, given at the read. A refused read throws what the
 * format's {@link ReadRefusal} answers. {@code tryRead} and its siblings answer empty in place of refusing, and
 * {@link #isValid} a boolean; neither calls the refusal, and neither makes an exception.
 *
 * <p>A write appends to a {@link StringBuilder} the text that a read of this format gives back as the same address:
 * the dotted quad, each octet in its fewest decimal digits, which is the one spelling an IPv4 address has. It refuses
 * an address the options refuse, through the format's {@link WriteRefusal}, and the sink is then as it was. A write of
 * a {@code String} appends it as given, where a read of it would succeed.
 *
 * <p>Text must not change during a call, and nothing retains it after the call returns.
 */
public final class Ipv4AddressFormat {

    private static final Inet4AddressValue<Object> ADMITTED = address -> Boolean.TRUE;

    /** The format of every IPv4 address: no option set, and the library's refusals. */
    public static final Ipv4AddressFormat STANDARD = builder().build();

    private final InternetAddressParser<CidrInet4Network> parser;
    private final Networks within;
    private final Networks excluding;
    private final Optional<List<CidrInet4Network>> withinGiven;
    private final Optional<List<CidrInet4Network>> excludingGiven;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;
    /** {@link #readRefusal} as the read behind every form calls it, made once so that a read captures nothing. */
    private final Inet4AddressRefusal<Object> throwing;
    /** {@link #writeRefusal}, as the judging of a {@code String} written calls it. */
    private final Inet4AddressRefusal<Object> writing;

    private Ipv4AddressFormat(Builder builder) {
        InternetAddressParser.Builder<CidrInet4Network> options =
                InternetAddress.ipv4Parser().excluding(builder.excluding != null ? builder.excluding : List.of());
        if (builder.within != null) {
            options.within(builder.within);
        }
        this.parser = options.build();
        this.withinGiven = Optional.ofNullable(builder.within);
        this.excludingGiven = Optional.ofNullable(builder.excluding).filter(networks -> !networks.isEmpty());
        this.within = new Networks(AddressFamily.IPV4, parser.within());
        this.excluding = new Networks(AddressFamily.IPV4, parser.excluding());
        this.readRefusal = builder.readRefusal;
        this.writeRefusal = builder.writeRefusal;
        ReadRefusal read = readRefusal;
        this.throwing = new Inet4AddressRefusal<>() {
            @Override
            public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
                throw read.syntax(text, from, to, Ipv4AddressFormat.this, reason, index);
            }

            @Override
            public Object constraint(CharSequence text, int from, int to, Constraint constraint, int address) {
                throw read.constraint(text, from, to, Ipv4AddressFormat.this, constraint);
            }
        };
        WriteRefusal write = writeRefusal;
        this.writing = new Inet4AddressRefusal<>() {
            @Override
            public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
                throw write.syntax(text, Ipv4AddressFormat.this, reason, index);
            }

            @Override
            public Object constraint(CharSequence text, int from, int to, Constraint constraint, int address) {
                throw write.constraint(text, Ipv4AddressFormat.this, constraint);
            }
        };
    }

    /** A builder of every IPv4 address, no option set, and the library's refusals. */
    public static Builder builder() {
        return new Builder();
    }

    /** The networks given for {@code within}, as given; empty where it was not given. */
    public Optional<List<CidrInet4Network>> within() {
        return withinGiven;
    }

    /**
     * The networks given for {@code excluding}, as given; empty where it was not given or was given empty, each of
     * which excludes none.
     */
    public Optional<List<CidrInet4Network>> excluding() {
        return excludingGiven;
    }

    /** As {@link #readInet4Address(CharSequence, int, int)}, of the whole of {@code text}. */
    public Inet4Address readInet4Address(CharSequence text) {
        return readInet4Address(text, 0, Formats.length(text));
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
    public Inet4Address readInet4Address(CharSequence text, int from, int to) {
        return parser.read(text, from, to, InternetAddressParser.NEW_INET4, throwing);
    }

    /**
     * As {@link #readInet4Address(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}, as ASCII
     * or UTF-8, read in place. The refusal is handed them as a {@link CharSequence} whose every character is the octet
     * of its value, and its index counts octets; every octet before it is ASCII, so it counts characters too.
     */
    public Inet4Address readInet4Address(byte[] text, int from, int to) {
        return parser.read(text, from, to, InternetAddressParser.NEW_INET4, throwing);
    }

    /** As {@link #readValue(CharSequence, int, int, Inet4AddressValue)}, of the whole of {@code text}. */
    public <T> T readValue(CharSequence text, Inet4AddressValue<T> value) {
        return readValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@code value} makes of the bits of the address {@code [from, to)} of {@code text} names, if the options
     * admit it. The options are judged before {@code value} is called, so it is called once for a text admitted and
     * never for one refused; what it returns or throws is the read's. A value function may not answer null: every read
     * through it, {@code readValue} and {@code tryReadValue} alike, throws a {@link NullPointerException} whose message
     * is {@code the value function answered null}.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null
     */
    public <T> T readValue(CharSequence text, int from, int to, Inet4AddressValue<T> value) {
        return Formats.made(parser.read(text, from, to, Formats.value(value), throwing));
    }

    /** As {@link #readValue(CharSequence, int, int, Inet4AddressValue)}, of the octets {@code [from, to)}. */
    public <T> T readValue(byte[] text, int from, int to, Inet4AddressValue<T> value) {
        return Formats.made(parser.read(text, from, to, Formats.value(value), throwing));
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, Formats.length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as given, where {@link #readInet4Address(CharSequence, int, int)}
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

    /** As {@link #tryReadInet4Address(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<Inet4Address> tryReadInet4Address(CharSequence text) {
        return tryReadInet4Address(text, 0, Formats.length(text));
    }

    /** What {@link #readInet4Address(CharSequence, int, int)} would answer, or empty; the refusal is not called. */
    public Optional<Inet4Address> tryReadInet4Address(CharSequence text, int from, int to) {
        return Formats.optional(parser.read(text, from, to, InternetAddressParser.NEW_INET4, Formats.QUIET));
    }

    /** As {@link #tryReadInet4Address(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Optional<Inet4Address> tryReadInet4Address(byte[] text, int from, int to) {
        return Formats.optional(parser.read(text, from, to, InternetAddressParser.NEW_INET4, Formats.QUIET));
    }

    /** As {@link #tryReadValue(CharSequence, int, int, Inet4AddressValue)}, of the whole of {@code text}. */
    public <T> Optional<T> tryReadValue(CharSequence text, Inet4AddressValue<T> value) {
        return tryReadValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, Inet4AddressValue)} would answer, or empty where it would refuse
     * the text. A value function may not answer null: every read through it, {@code readValue} and {@code tryReadValue}
     * alike, throws a {@link NullPointerException} whose message is {@code the value function answered null}. The
     * refusal is not called.
     */
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, Inet4AddressValue<T> value) {
        return Formats.optionalMade(parser.read(text, from, to, Formats.value(value), Formats.QUIET));
    }

    /** As {@link #tryReadValue(CharSequence, int, int, Inet4AddressValue)}, of the octets {@code [from, to)}. */
    public <T> Optional<T> tryReadValue(byte[] text, int from, int to, Inet4AddressValue<T> value) {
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
     * Whether {@link #write(StringBuilder, Inet4Address)} would write {@code address}: true exactly where every option
     * admits it. It never throws, and answers false for null; it calls neither refusal.
     */
    public boolean isWritable(Inet4Address address) {
        return address != null && judge(bits(address)) == null;
    }

    /**
     * Whether {@link #write(StringBuilder, int)} would write the address of the bits {@code address}, as
     * {@link Inet4AddressValue#of} is handed them: true exactly where every option admits it. It never throws, calls
     * neither refusal, and allocates nothing.
     */
    public boolean isWritable(int address) {
        return judge(address) == null;
    }

    /**
     * Whether {@link #write(StringBuilder, String)} would write {@code text}: as {@link #isValid(CharSequence)}
     * answers, but false for null. It never throws, and calls neither refusal.
     */
    public boolean isWritable(CharSequence text) {
        return text != null && isValid(text);
    }

    /**
     * Appends {@code address} as its dotted quad, which {@link #readInet4Address} reads back to an equal address.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default an
     *         {@link InternetAddressConstraintException}, for an address the options refuse
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, Inet4Address address) {
        Formats.sink(sink);
        int bits = bits(Objects.requireNonNull(address, "address"));
        refuse(bits);
        InternetAddress.writeIpv4(bits, (Object) sink, 0);
    }

    /**
     * Appends the address of the bits {@code address}, as {@link Inet4AddressValue#of} is handed them, which
     * {@link #readValue(CharSequence, Inet4AddressValue)} reads back to the same bits.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, as
     *         {@link #write(StringBuilder, Inet4Address)} refuses
     * @throws NullPointerException if {@code sink} is null
     */
    public void write(StringBuilder sink, int address) {
        Formats.sink(sink);
        refuse(address);
        InternetAddress.writeIpv4(address, (Object) sink, 0);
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
     * Writes the address of the bits {@code address} into {@code destination} from {@code offset}, in at most 15 ASCII
     * octets, as {@link #write(StringBuilder, int)} appends it.
     *
     * @return the index after the last octet written
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, for an address the options refuse
     * @throws IndexOutOfBoundsException if {@code destination} has too little room from {@code offset}, before anything
     *         is written
     * @throws NullPointerException if {@code destination} is null
     */
    public int write(byte[] destination, int offset, int address) {
        Objects.requireNonNull(destination, "destination");
        refuse(address);
        return InternetAddress.writeIpv4(address, destination, offset);
    }

    /**
     * Refuses the address of the bits {@code address} where an option refuses it: its spelling, the dotted quad, made
     * only now, is judged as a {@code String} written is, so that the write's refusal is handed what that write's is.
     */
    private void refuse(int address) {
        if (judge(address) != null) {
            StringBuilder spelling = new StringBuilder(15);
            InternetAddress.writeIpv4(address, (Object) spelling, 0);
            String text = spelling.toString();
            parser.read(text, 0, text.length(), ADMITTED, writing);
            throw Formats.admitted();
        }
    }

    private static int bits(Inet4Address address) {
        return (int) Networks.low(address.getAddress());
    }

    private Constraint judge(int address) {
        long low = address & 0xFFFFFFFFL;
        if (!within.isEmpty() && !within.anyContains(0, low)) {
            return Constraint.WITHIN;
        }
        return excluding.anyContains(0, low) ? Constraint.EXCLUDING : null;
    }

    /**
     * What a read of an {@link Ipv4AddressFormat} throws in place of an address it refuses: the format is built with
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
         * The exception for {@code [from, to)} of {@code text}, which is not an IPv4 address.
         *
         * @param reason what was wrong, as {@link InternetAddressSyntaxException#reason()} says it
         * @param index where, as {@link InternetAddressSyntaxException#index()} says it: into {@code text}
         */
        RuntimeException syntax(CharSequence text, int from, int to, Ipv4AddressFormat format, Reason reason,
                int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, an address, which breaks {@code constraint}, the first
         * option of {@code format} in judging order it breaks.
         */
        RuntimeException constraint(CharSequence text, int from, int to, Ipv4AddressFormat format,
                Constraint constraint);

        /**
         * The refusal a format reads with where it is given none: an {@link InternetAddressSyntaxException} or an
         * {@link InternetAddressConstraintException}, with what its method is given and nothing of the text.
         */
        static ReadRefusal throwing() {
            return ThrowingFormatRefusals.INET4_READ;
        }
    }

    /**
     * What a write of an {@link Ipv4AddressFormat} throws in place of a value it refuses: the format is built with
     * one, and throws what it answers, which must not be null. A write refuses where the format's read would refuse the
     * text it would write. Each method is handed the text of what the write was asked to write, then the format that
     * refused, then why it refused. It is called only where a write refuses, and the sink is then as it was. No method
     * has a default, so that a refusal answers each kind itself.
     *
     * <p>A write of a {@code String} hands the caller's own {@code String}. A write of an address or of its bits hands
     * the address's dotted quad, as the format writes it, made only for the refusal; every address has one, so it is
     * refused only for a constraint.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, a {@code String} written, which the format's read refuses for
         * {@code reason} at {@code index}, an index into {@code text}.
         */
        RuntimeException syntax(CharSequence text, Ipv4AddressFormat format, Reason reason, int index);

        /**
         * The exception for {@code text}, a {@code String} written or the spelling of an address written, which names
         * an address that breaks {@code constraint}.
         */
        RuntimeException constraint(CharSequence text, Ipv4AddressFormat format, Constraint constraint);

        /**
         * The refusal a format writes with where it is given none: an {@link InternetAddressSyntaxException} or an
         * {@link InternetAddressConstraintException}, holding nothing of the value.
         */
        static WriteRefusal throwing() {
            return ThrowingFormatRefusals.INET4_WRITE;
        }
    }

    /**
     * The options of an {@link Ipv4AddressFormat} and its refusals, each unset or the library's until given; an
     * option given twice is the second. A list is the set it holds: an empty {@code within} admits no address and is
     * refused, and an empty {@code excluding} excludes none, as unset does.
     */
    public static final class Builder {

        /** Null where unset. */
        private List<CidrInet4Network> within;
        /** Null where unset. */
        private List<CidrInet4Network> excluding;
        private ReadRefusal readRefusal = ReadRefusal.throwing();
        private WriteRefusal writeRefusal = WriteRefusal.throwing();

        private Builder() {
        }

        /** The networks an address must lie inside one of; unset, every address is admitted. */
        public Builder within(List<CidrInet4Network> networks) {
            within = List.copyOf(networks);
            return this;
        }

        /** The networks an address must lie inside none of. */
        public Builder excluding(List<CidrInet4Network> networks) {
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
        public Ipv4AddressFormat build() {
            return new Ipv4AddressFormat(this);
        }
    }
}
