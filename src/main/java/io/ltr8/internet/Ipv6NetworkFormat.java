package io.ltr8.internet;

import io.ltr8.internet.CidrConstraintException.Constraint;
import io.ltr8.internet.CidrSyntaxException.Reason;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;

/**
 * Reads an IPv6 network and writes it, under one set of options: from {@link #builder()}. Immutable, and as safe to
 * share between threads as the refusals it is built with; safe where it is given none.
 *
 * <p>A read takes a whole text, a range {@code [from, to)} of one, or a range of the octets of a {@code byte[]}, as
 * ASCII or UTF-8. It reads RFC 4291 section 2.3's notation, an IPv6 address, a {@code /} and a prefix length of 0 to
 * 128, and then judges the network in the order {@link Constraint} declares: its host bits must be zero, always; its
 * prefix length must lie within {@code minPrefix} and {@code maxPrefix} where they are set; it must be a subnet of a
 * {@code within} network where that list is set; and it must overlap none of the {@code excluding} networks. Each read
 * is named for what it answers: {@link #readCidrInet6Network}, the library's value; {@link #readString}, the text as
 * given; and {@link #readValue(CharSequence, CidrInet6NetworkValue)}, what the caller's value function makes of the
 * address's halves and the prefix length, given at the read. A refused read throws what the format's {@link
 * ReadRefusal} answers. {@code tryRead} and its siblings answer empty in place of refusing, and {@link #isValid} a
 * boolean; neither calls the refusal, and neither makes an exception.
 *
 * <p>A write appends to a {@link StringBuilder} the text that a read of this format gives back as the same network:
 * the address in RFC 5952's text, as {@link Ipv6AddressFormat} writes it, {@code /} and the prefix length in its
 * fewest digits. A read also takes every other spelling of the address, which only a write of a {@code String} appends.
 * It refuses a network the options refuse, one of host bits set among them, through the format's {@link WriteRefusal},
 * and the sink is then as it was. A write of a {@code String} appends it as given, where a read of it would succeed.
 *
 * <p>Text must not change during a call, and nothing retains it after the call returns.
 */
public final class Ipv6NetworkFormat {

    private static final CidrInet6NetworkValue<Object> ADMITTED = (high, low, prefixLength) -> Boolean.TRUE;

    /** The format of every IPv6 network of zero host bits: no option set, and the library's refusals. */
    public static final Ipv6NetworkFormat STANDARD = builder().build();

    private final CidrNetworkParser<CidrInet6Network, CidrInet6Network> parser;
    private final Networks within;
    private final Networks excluding;
    private final OptionalLong minPrefix;
    private final OptionalLong maxPrefix;
    private final Optional<List<CidrInet6Network>> withinGiven;
    private final Optional<List<CidrInet6Network>> excludingGiven;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;
    /** {@link #readRefusal} as the read behind every form calls it, made once so that a read captures nothing. */
    private final CidrInet6NetworkRefusal<Object> throwing;
    /** {@link #writeRefusal}, as the judging of a {@code String} written calls it. */
    private final CidrInet6NetworkRefusal<Object> writing;

    private Ipv6NetworkFormat(Builder builder) {
        CidrNetworkParser.Builder<CidrInet6Network, CidrInet6Network> options = CidrInet6Network.parser()
                .excluding(builder.excluding != null ? builder.excluding : List.of());
        CidrNetworkParser.checkPrefixBound(AddressFamily.IPV6, "minPrefix", builder.minPrefix);
        CidrNetworkParser.checkPrefixBound(AddressFamily.IPV6, "maxPrefix", builder.maxPrefix);
        builder.minPrefix.ifPresent(bound -> options.minPrefix((int) bound));
        builder.maxPrefix.ifPresent(bound -> options.maxPrefix((int) bound));
        if (builder.within != null) {
            options.within(builder.within);
        }
        this.parser = options.build();
        this.minPrefix = builder.minPrefix;
        this.maxPrefix = builder.maxPrefix;
        this.withinGiven = Optional.ofNullable(builder.within);
        this.excludingGiven = Optional.ofNullable(builder.excluding).filter(networks -> !networks.isEmpty());
        this.within = new Networks(AddressFamily.IPV6, parser.within());
        this.excluding = new Networks(AddressFamily.IPV6, parser.excluding());
        this.readRefusal = builder.readRefusal;
        this.writeRefusal = builder.writeRefusal;
        ReadRefusal read = readRefusal;
        this.throwing = new CidrInet6NetworkRefusal<>() {
            @Override
            public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
                throw read.syntax(text, from, to, Ipv6NetworkFormat.this, reason, index);
            }

            @Override
            public Object constraint(CharSequence text, int from, int to, Constraint constraint, long high, long low,
                    int prefixLength) {
                Ipv6NetworkFormat format = Ipv6NetworkFormat.this;
                throw switch (constraint) {
                    case MIN_PREFIX -> read.bound(text, from, to, format, constraint, prefixLength,
                            minPrefix.getAsLong());
                    case MAX_PREFIX -> read.bound(text, from, to, format, constraint, prefixLength,
                            maxPrefix.getAsLong());
                    case ZERO_HOST_BITS -> read.hostBits(text, from, to, format, prefixLength);
                    default -> read.constraint(text, from, to, format, constraint);
                };
            }
        };
        WriteRefusal write = writeRefusal;
        this.writing = new CidrInet6NetworkRefusal<>() {
            @Override
            public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
                throw write.syntax(text, Ipv6NetworkFormat.this, reason, index);
            }

            @Override
            public Object constraint(CharSequence text, int from, int to, Constraint constraint, long high, long low,
                    int prefixLength) {
                Ipv6NetworkFormat format = Ipv6NetworkFormat.this;
                throw switch (constraint) {
                    case MIN_PREFIX -> write.bound(text, format, constraint, prefixLength, minPrefix.getAsLong());
                    case MAX_PREFIX -> write.bound(text, format, constraint, prefixLength, maxPrefix.getAsLong());
                    case ZERO_HOST_BITS -> write.hostBits(text, format, prefixLength);
                    default -> write.constraint(text, format, constraint);
                };
            }
        };
    }

    /** A builder of every IPv6 network of zero host bits, no option set, and the library's refusals. */
    public static Builder builder() {
        return new Builder();
    }

    /** The shortest prefix length admitted, as given; empty where it was not given. */
    public OptionalLong minPrefix() {
        return minPrefix;
    }

    /** The longest prefix length admitted, as given; empty where it was not given. */
    public OptionalLong maxPrefix() {
        return maxPrefix;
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

    /** As {@link #readCidrInet6Network(CharSequence, int, int)}, of the whole of {@code text}. */
    public CidrInet6Network readCidrInet6Network(CharSequence text) {
        return readCidrInet6Network(text, 0, Formats.length(text));
    }

    /**
     * The network {@code [from, to)} of {@code text} names, if the options admit it.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a {@link CidrSyntaxException}
     *         or a {@link CidrConstraintException}, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public CidrInet6Network readCidrInet6Network(CharSequence text, int from, int to) {
        return parser.read(text, from, to, CidrNetworkParser.NEW_CIDR6, throwing);
    }

    /**
     * As {@link #readCidrInet6Network(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}, as
     * ASCII or UTF-8, read in place. The refusal is handed them as a {@link CharSequence} whose every character is the
     * octet of its value, and its index counts octets; every octet before it is ASCII, so it counts characters too.
     */
    public CidrInet6Network readCidrInet6Network(byte[] text, int from, int to) {
        return parser.read(text, from, to, CidrNetworkParser.NEW_CIDR6, throwing);
    }

    /** As {@link #readValue(CharSequence, int, int, CidrInet6NetworkValue)}, of the whole of {@code text}. */
    public <T> T readValue(CharSequence text, CidrInet6NetworkValue<T> value) {
        return readValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@code value} makes of the address's halves and the prefix length of the network {@code [from, to)} of
     * {@code text} names, if the options admit it. The options are judged before {@code value} is called, so it is
     * called once for a text admitted and never for one refused; what it returns or throws is the read's. A value
     * function may not answer null: every read through it, {@code readValue} and {@code tryReadValue} alike, throws a
     * {@link NullPointerException} whose message is {@code the value function answered null}.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null
     */
    public <T> T readValue(CharSequence text, int from, int to, CidrInet6NetworkValue<T> value) {
        return Formats.made(parser.read(text, from, to, Formats.value(value), throwing));
    }

    /** As {@link #readValue(CharSequence, int, int, CidrInet6NetworkValue)}, of the octets {@code [from, to)}. */
    public <T> T readValue(byte[] text, int from, int to, CidrInet6NetworkValue<T> value) {
        return Formats.made(parser.read(text, from, to, Formats.value(value), throwing));
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, Formats.length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as given, where {@link #readCidrInet6Network(CharSequence, int,
     * int)} would read it: judged by every option, and refused as that read refuses it.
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

    /** As {@link #tryReadCidrInet6Network(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<CidrInet6Network> tryReadCidrInet6Network(CharSequence text) {
        return tryReadCidrInet6Network(text, 0, Formats.length(text));
    }

    /** What {@link #readCidrInet6Network(CharSequence, int, int)} would answer, or empty; the refusal is not called. */
    public Optional<CidrInet6Network> tryReadCidrInet6Network(CharSequence text, int from, int to) {
        return Formats.optional(parser.read(text, from, to, CidrNetworkParser.NEW_CIDR6, Formats.QUIET));
    }

    /** As {@link #tryReadCidrInet6Network(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Optional<CidrInet6Network> tryReadCidrInet6Network(byte[] text, int from, int to) {
        return Formats.optional(parser.read(text, from, to, CidrNetworkParser.NEW_CIDR6, Formats.QUIET));
    }

    /** As {@link #tryReadValue(CharSequence, int, int, CidrInet6NetworkValue)}, of the whole of {@code text}. */
    public <T> Optional<T> tryReadValue(CharSequence text, CidrInet6NetworkValue<T> value) {
        return tryReadValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, CidrInet6NetworkValue)} would answer, or empty where it would
     * refuse the text. A value function may not answer null: every read through it, {@code readValue} and
     * {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}. The refusal is not called.
     */
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, CidrInet6NetworkValue<T> value) {
        return Formats.optionalMade(parser.read(text, from, to, Formats.value(value), Formats.QUIET));
    }

    /** As {@link #tryReadValue(CharSequence, int, int, CidrInet6NetworkValue)}, of the octets {@code [from, to)}. */
    public <T> Optional<T> tryReadValue(byte[] text, int from, int to, CidrInet6NetworkValue<T> value) {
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
     * Whether {@link #write(StringBuilder, CidrInet6Network)} would write {@code network}: true exactly where every
     * option admits it. It never throws, and answers false for null; it calls neither refusal.
     */
    public boolean isWritable(CidrInet6Network network) {
        if (network == null) {
            return false;
        }
        byte[] prefix = network.prefix();
        return judge(Networks.high(prefix), Networks.low(prefix), network.prefixLength()) == null;
    }

    /**
     * Whether {@link #write(StringBuilder, long, long, int)} would write the network of the halves {@code high} and
     * {@code low} and of {@code prefixLength}, as {@link CidrInet6NetworkValue#of} is handed them: true exactly where
     * the prefix length is 0 to 128 and every option admits the network. It never throws, calls neither refusal, and
     * allocates nothing.
     */
    public boolean isWritable(long high, long low, int prefixLength) {
        return prefixLength >= 0 && prefixLength <= CidrInet6Network.FAMILY_BITS
                && judge(high, low, prefixLength) == null;
    }

    /**
     * Whether {@link #write(StringBuilder, String)} would write {@code text}: as {@link #isValid(CharSequence)}
     * answers, but false for null. It never throws, and calls neither refusal.
     */
    public boolean isWritable(CharSequence text) {
        return text != null && isValid(text);
    }

    /**
     * Appends {@code network} as its address, {@code /} and its prefix length, which {@link #readCidrInet6Network}
     * reads back to an equal network.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link CidrConstraintException}, for a network the options refuse, of host bits set among them
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, CidrInet6Network network) {
        Formats.sink(sink);
        byte[] prefix = Objects.requireNonNull(network, "network").prefix();
        long high = Networks.high(prefix);
        long low = Networks.low(prefix);
        refuse(high, low, network.prefixLength());
        InternetAddress.writePrefixLength(network.prefixLength(), sink, InternetAddress.writeIpv6(high, low,
                (Object) sink, 0));
    }

    /**
     * Appends the network of the halves {@code high} and {@code low} and of {@code prefixLength}, as
     * {@link CidrInet6NetworkValue#of} is handed them, which {@link #readValue(CharSequence, CidrInet6NetworkValue)}
     * reads back to the same three.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, as
     *         {@link #write(StringBuilder, CidrInet6Network)} refuses; or what {@link WriteRefusal#unwritable}
     *         answers, by default an {@link InternetTextException} for
     *         {@link InternetTextException.Reason#PREFIX_LENGTH}, where {@code prefixLength} is outside 0 to 128,
     *         which no read hands a value function
     * @throws NullPointerException if {@code sink} is null
     */
    public void write(StringBuilder sink, long high, long low, int prefixLength) {
        Formats.sink(sink);
        refuse(high, low, prefixLength);
        InternetAddress.writePrefixLength(prefixLength, sink, InternetAddress.writeIpv6(high, low, (Object) sink, 0));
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
     * Writes the network of the halves {@code high} and {@code low} and of {@code prefixLength} into
     * {@code destination} from {@code offset}, in at most 49 ASCII octets, as
     * {@link #write(StringBuilder, long, long, int)} appends it.
     *
     * @return the index after the last octet written
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, for a network the options refuse or a
     *         prefix length outside 0 to 128
     * @throws IndexOutOfBoundsException if {@code destination} has too little room from {@code offset}, before anything
     *         is written
     * @throws NullPointerException if {@code destination} is null
     */
    public int write(byte[] destination, int offset, long high, long low, int prefixLength) {
        Objects.requireNonNull(destination, "destination");
        refuse(high, low, prefixLength);
        return CidrInet6Network.writeText(high, low, prefixLength, destination, offset);
    }

    /**
     * Refuses the network of the halves {@code high} and {@code low} and of {@code prefixLength} where it has no text,
     * by {@link WriteRefusal#unwritable}, or where an option refuses it: then the text the write would have appended,
     * made only now, is judged as a {@code String} written is, so that the write's refusal is handed what that write's
     * is.
     */
    private void refuse(long high, long low, int prefixLength) {
        if (prefixLength < 0 || prefixLength > CidrInet6Network.FAMILY_BITS) {
            throw writeRefusal.unwritable(this, InternetTextException.Reason.PREFIX_LENGTH);
        }
        if (judge(high, low, prefixLength) != null) {
            StringBuilder spelling = new StringBuilder(43);
            InternetAddress.writePrefixLength(prefixLength, spelling, InternetAddress.writeIpv6(high, low,
                    (Object) spelling, 0));
            String text = spelling.toString();
            parser.read(text, 0, text.length(), ADMITTED, writing);
            throw Formats.admitted();
        }
    }

    private Constraint judge(long high, long low, int prefixLength) {
        if (Networks.hasHostBits(high, low, prefixLength, CidrInet6Network.FAMILY_BITS)) {
            return Constraint.ZERO_HOST_BITS;
        }
        OptionalInt min = parser.minPrefix();
        OptionalInt max = parser.maxPrefix();
        if (min.isPresent() && prefixLength < min.getAsInt()) {
            return Constraint.MIN_PREFIX;
        }
        if (max.isPresent() && prefixLength > max.getAsInt()) {
            return Constraint.MAX_PREFIX;
        }
        if (!within.isEmpty() && !within.anyContains(high, low, prefixLength)) {
            return Constraint.WITHIN;
        }
        return excluding.anyOverlaps(high, low, prefixLength) ? Constraint.EXCLUDING : null;
    }

    /**
     * What a read of a {@link Ipv6NetworkFormat} throws in place of a network it refuses: the format is built with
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
         * The exception for {@code [from, to)} of {@code text}, which is not an IPv6 network. For
         * {@link Reason#ADDRESS} it is handed no reason of the address's own: the library's exception carries that
         * as its cause, an {@link InternetAddressSyntaxException}, and a caller's refusal that would know it reads the
         * text before the {@code /} again.
         *
         * @param reason what was wrong, as {@link CidrSyntaxException#reason()} says it
         * @param index where, as {@link CidrSyntaxException#index()} says it: into {@code text}
         */
        RuntimeException syntax(CharSequence text, int from, int to, Ipv6NetworkFormat format, Reason reason,
                int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, a network, which breaks {@code constraint}, the first
         * in judging order it breaks: {@link Constraint#WITHIN} or {@link Constraint#EXCLUDING}, which have no figure.
         * {@link Constraint#ZERO_HOST_BITS} arrives by {@link #hostBits}, with the prefix length, and never here;
         * {@link Constraint#MIN_PREFIX} and {@link Constraint#MAX_PREFIX}, which have a figure and a bound, arrive by
         * {@link #bound}.
         */
        RuntimeException constraint(CharSequence text, int from, int to, Ipv6NetworkFormat format,
                Constraint constraint);

        /**
         * The exception for {@code [from, to)} of {@code text}, a network with a bit set past its prefix, which
         * breaks {@link Constraint#ZERO_HOST_BITS}, the first in judging order it breaks: {@code prefixLength} is the
         * text's prefix length, past which a bit is set. Host bits break no bound, so no bound is handed.
         */
        RuntimeException hostBits(CharSequence text, int from, int to, Ipv6NetworkFormat format, long prefixLength);

        /**
         * The exception for {@code [from, to)} of {@code text}, a network whose prefix length, {@code prefixLength},
         * breaks {@code bound}: the {@code minPrefix} of {@code format} where {@code constraint} is
         * {@link Constraint#MIN_PREFIX}, its {@code maxPrefix} where it is {@link Constraint#MAX_PREFIX}.
         */
        RuntimeException bound(CharSequence text, int from, int to, Ipv6NetworkFormat format,
                Constraint constraint, long prefixLength, long bound);

        /**
         * The refusal a format reads with where it is given none: a {@link CidrSyntaxException} or a
         * {@link CidrConstraintException}, with what its method is given and nothing of the text.
         */
        static ReadRefusal throwing() {
            return ThrowingFormatRefusals.CIDR6_READ;
        }
    }

    /**
     * What a write of a {@link Ipv6NetworkFormat} throws in place of a value it refuses: the format is built with
     * one, and throws what it answers, which must not be null. A write refuses where the format's read would refuse the
     * text it would write. Each method is handed the text of what the write was asked to write, where there is one,
     * then the format that refused, then why it refused, and a bound's figures. It is called only where a write
     * refuses, and the sink is then as it was. No method has a default, so that a refusal answers each kind itself.
     *
     * <p>A write of a {@code String} hands the caller's own {@code String}. A write of a network or of its parts that
     * an option refuses hands the text the write would have appended, made only for the refusal: the address in RFC
     * 5952's text, {@code /} and the prefix length in its fewest digits. A prefix length outside 0 to 128, which a
     * write by parts may be given and no read answers, has no text, and is refused by {@link #unwritable}, handed
     * nothing of the value.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, a {@code String} written, which the format's read refuses for
         * {@code reason} at {@code index}, an index into {@code text}.
         */
        RuntimeException syntax(CharSequence text, Ipv6NetworkFormat format, Reason reason, int index);

        /**
         * The exception for {@code text}, a {@code String} written or the text of a network written, which breaks
         * {@code constraint}, as {@link ReadRefusal#constraint} is handed it: {@link Constraint#ZERO_HOST_BITS} arrives
         * by {@link #hostBits}, and never here.
         */
        RuntimeException constraint(CharSequence text, Ipv6NetworkFormat format, Constraint constraint);

        /**
         * The exception for {@code text}, a {@code String} written or the text of a network written, which has a bit
         * set past its prefix length, {@code prefixLength}, as {@link ReadRefusal#hostBits} is handed it.
         */
        RuntimeException hostBits(CharSequence text, Ipv6NetworkFormat format, long prefixLength);

        /**
         * The exception for {@code text}, a network whose prefix length breaks {@code bound}, as
         * {@link ReadRefusal#bound} is handed it.
         */
        RuntimeException bound(CharSequence text, Ipv6NetworkFormat format, Constraint constraint,
                long prefixLength, long bound);

        /**
         * The exception for a write by parts of a prefix length outside 0 to 128, which has no text:
         * {@code reason} is {@link InternetTextException.Reason#PREFIX_LENGTH}. Nothing of the value is handed, since
         * the format cannot spell it.
         */
        RuntimeException unwritable(Ipv6NetworkFormat format, InternetTextException.Reason reason);

        /**
         * The refusal a format writes with where it is given none: a {@link CidrSyntaxException}, a
         * {@link CidrConstraintException} or an {@link InternetTextException}, holding nothing of the value.
         */
        static WriteRefusal throwing() {
            return ThrowingFormatRefusals.CIDR6_WRITE;
        }
    }

    /**
     * The options of a {@link Ipv6NetworkFormat} and its refusals, each unset or the library's until given; an
     * option given twice is the second. A list is the set it holds: an empty {@code within} admits no network and is
     * refused, and an empty {@code excluding} excludes none, as unset does.
     */
    public static final class Builder {

        private OptionalLong minPrefix = OptionalLong.empty();
        private OptionalLong maxPrefix = OptionalLong.empty();
        /** Null where unset. */
        private List<CidrInet6Network> within;
        /** Null where unset. */
        private List<CidrInet6Network> excluding;
        private ReadRefusal readRefusal = ReadRefusal.throwing();
        private WriteRefusal writeRefusal = WriteRefusal.throwing();

        private Builder() {
        }

        /** The shortest prefix length admitted, in bits. */
        public Builder minPrefix(long prefixLength) {
            minPrefix = OptionalLong.of(prefixLength);
            return this;
        }

        /** The longest prefix length admitted, in bits. */
        public Builder maxPrefix(long prefixLength) {
            maxPrefix = OptionalLong.of(prefixLength);
            return this;
        }

        /** The networks a network must be a subnet of one of; unset, every network is admitted. */
        public Builder within(List<CidrInet6Network> networks) {
            within = List.copyOf(networks);
            return this;
        }

        /** The networks a network must overlap none of. */
        public Builder excluding(List<CidrInet6Network> networks) {
            excluding = List.copyOf(networks);
            return this;
        }

        /** What a read throws in place of a network it refuses: {@link ReadRefusal#throwing()} until given. */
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
         * @throws IllegalArgumentException naming the option, where a prefix bound is outside 0 to 128 or the lower is
         *         above the upper, {@code within} is empty, or a list holds a network of the other family
         */
        public Ipv6NetworkFormat build() {
            return new Ipv6NetworkFormat(this);
        }
    }
}
