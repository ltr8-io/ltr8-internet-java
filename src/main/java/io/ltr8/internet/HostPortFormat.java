package io.ltr8.internet;

import io.ltr8.internet.HostPortConstraintException.Constraint;
import io.ltr8.internet.HostPortSyntaxException.Reason;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Reads a host and an optional port and writes them, under one set of options: from {@link #builder()}. Immutable, and
 * as safe to share between threads as the refusals it is built with; safe where it is given none.
 *
 * <p>A read takes a whole text, a range {@code [from, to)} of one, or a range of the octets of a {@code byte[]}, read
 * as UTF-8. It reads RFC 3986's {@code host [":" port]} as {@link HostPort} does: a host name, a dotted quad or a
 * bracketed IPv6 address, and a port of ASCII digits from 0 to 65535, leading zeros included, an empty port being no
 * port. It then judges the value in the order {@link Constraint} declares: {@code allowIdn} and {@code allowNoPort},
 * true until set, and {@code minPort} and {@code maxPort} where they are set. Each read is named for what it answers:
 * {@link #readHostPort}, the library's value; {@link #readString}, the text as given; and
 * {@link #readValue(CharSequence, HostPortValue)}, what the caller's value function makes of the host's range and kind
 * or bits and of the port, given at the read. A refused read throws what the format's {@link ReadRefusal} answers.
 * {@code tryRead} and its siblings answer empty in place of refusing, and {@link #isValid} a boolean; neither calls the
 * refusal, and neither makes an exception.
 *
 * <p>The value is the host, as {@link Host} equates hosts, and the port's number, so that {@code bücher.example:080}
 * and {@code XN--BCHER-KVA.example:80} are one value, and {@code example.com:} is {@code example.com}. A write appends
 * {@link HostPort#text()}, the canonical text: the host's, as {@link HostFormat} writes it but with an IPv6 address
 * bracketed, then {@code :} and the port in its fewest digits where there is one. It refuses a value the options refuse
 * through the format's {@link WriteRefusal}, and the sink is then as it was; and a host that is an IPv6 address with a
 * scope, whose {@code text()} drops the scope, through {@link WriteRefusal#unwritable}. A write of a {@code String}
 * appends it as given, where a read of it would succeed.
 *
 * <p>Text must not change during a call, and nothing retains it after the call returns but a host name built from it.
 */
public final class HostPortFormat {

    /** The format of every host and port: no option set, and the library's refusals. */
    public static final HostPortFormat STANDARD = builder().build();

    private final HostPortParser parser;
    private final boolean allowIdn;
    private final boolean allowNoPort;
    /** -1 where unset. */
    private final int minPort;
    /** -1 where unset. */
    private final int maxPort;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;
    /** {@link #readRefusal} as the read behind every form calls it, made once so that a read captures nothing. */
    private final HostPortRefusal<Object> throwing;
    /** {@link #writeRefusal}, as the judging of a {@code String} written calls it. */
    private final HostPortRefusal<Object> writing;

    private HostPortFormat(Builder builder) {
        HostPortParser.Builder options = HostPort.parser().allowIdn(builder.allowIdn)
                .allowNoPort(builder.allowNoPort);
        builder.minPort.ifPresent(options::minPort);
        builder.maxPort.ifPresent(options::maxPort);
        this.parser = options.build();
        this.allowIdn = builder.allowIdn;
        this.allowNoPort = builder.allowNoPort;
        this.minPort = builder.minPort.orElse(-1);
        this.maxPort = builder.maxPort.orElse(-1);
        this.readRefusal = builder.readRefusal;
        this.writeRefusal = builder.writeRefusal;
        ReadRefusal read = readRefusal;
        this.throwing = new HostPortRefusal<>() {
            @Override
            public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
                throw read.syntax(text, from, to, HostPortFormat.this, reason, index);
            }

            @Override
            public Object constraint(CharSequence text, int from, int to, Constraint constraint, int port) {
                HostPortFormat format = HostPortFormat.this;
                throw switch (constraint) {
                    case MIN_PORT -> read.bound(text, from, to, format, constraint, port, minPort);
                    case MAX_PORT -> read.bound(text, from, to, format, constraint, port, maxPort);
                    default -> read.constraint(text, from, to, format, constraint);
                };
            }
        };
        WriteRefusal write = writeRefusal;
        this.writing = new HostPortRefusal<>() {
            @Override
            public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
                throw write.syntax(text, HostPortFormat.this, reason, index);
            }

            @Override
            public Object constraint(CharSequence text, int from, int to, Constraint constraint, int port) {
                HostPortFormat format = HostPortFormat.this;
                throw switch (constraint) {
                    case MIN_PORT -> write.bound(text, format, constraint, port, minPort);
                    case MAX_PORT -> write.bound(text, format, constraint, port, maxPort);
                    default -> write.constraint(text, format, constraint);
                };
            }
        };
    }

    /** A builder of every host and port, no option set, and the library's refusals. */
    public static Builder builder() {
        return new Builder();
    }

    public boolean allowIdn() {
        return parser.allowIdn();
    }

    public boolean allowNoPort() {
        return parser.allowNoPort();
    }

    public OptionalInt minPort() {
        return parser.minPort();
    }

    public OptionalInt maxPort() {
        return parser.maxPort();
    }

    /** As {@link #readHostPort(CharSequence, int, int)}, of the whole of {@code text}. */
    public HostPort readHostPort(CharSequence text) {
        return readHostPort(text, 0, Formats.length(text));
    }

    /**
     * The host and port {@code [from, to)} of {@code text} names, if the options admit them.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link HostPortSyntaxException} or a {@link HostPortConstraintException}, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public HostPort readHostPort(CharSequence text, int from, int to) {
        return parser.read(text, from, to, HostPort.NEW, throwing);
    }

    /**
     * As {@link #readHostPort(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}, read in place
     * as UTF-8. The refusal is handed the octets as a {@link CharSequence} whose every character is the octet of its
     * value, and its index counts octets.
     */
    public HostPort readHostPort(byte[] text, int from, int to) {
        return parser.read(text, from, to, HostPort.NEW, throwing);
    }

    /** As {@link #readValue(CharSequence, int, int, HostPortValue)}, of the whole of {@code text}. */
    public <T> T readValue(CharSequence text, HostPortValue<T> value) {
        return readValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@code value} makes of the host and port {@code [from, to)} of {@code text} names, if the options admit
     * them, the port being -1 where there is none. The options are judged before {@code value} is called, so one of its
     * methods is called once for a text admitted and none for one refused; what it returns or throws is the read's, but
     * for null, which the read refuses with a {@link NullPointerException} naming the function.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null
     */
    public <T> T readValue(CharSequence text, int from, int to, HostPortValue<T> value) {
        return Formats.answered(parser.read(text, from, to, Formats.value(value), throwing), "HostPortValue");
    }

    /**
     * As {@link #readValue(CharSequence, int, int, HostPortValue)}, of the octets {@code [from, to)} of {@code text};
     * a name's range counts octets.
     */
    public <T> T readValue(byte[] text, int from, int to, HostPortValue<T> value) {
        return Formats.answered(parser.read(text, from, to, Formats.value(value), throwing), "HostPortValue");
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, Formats.length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as given, where {@link #readHostPort(CharSequence, int, int)} would
     * read it: judged by every option, and refused as that read refuses it.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public String readString(CharSequence text, int from, int to) {
        parser.read(text, from, to, HostPortParser.ADMITTED, throwing);
        return Formats.string(text, from, to);
    }

    /** As {@link #readString(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}, as UTF-8. */
    public String readString(byte[] text, int from, int to) {
        parser.read(text, from, to, HostPortParser.ADMITTED, throwing);
        return Formats.string(text, from, to);
    }

    public Optional<HostPort> tryReadHostPort(CharSequence text) {
        return tryReadHostPort(text, 0, Formats.length(text));
    }

    /** What {@link #readHostPort(CharSequence, int, int)} would answer, or empty; the refusal is not called. */
    public Optional<HostPort> tryReadHostPort(CharSequence text, int from, int to) {
        return Formats.optional(parser.read(text, from, to, HostPort.NEW, Formats.QUIET));
    }

    /** As {@link #tryReadHostPort(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Optional<HostPort> tryReadHostPort(byte[] text, int from, int to) {
        return Formats.optional(parser.read(text, from, to, HostPort.NEW, Formats.QUIET));
    }

    public <T> Optional<T> tryReadValue(CharSequence text, HostPortValue<T> value) {
        return tryReadValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, HostPortValue)} would answer, or empty where it would refuse the
     * text; a value function's null is a {@link NullPointerException} naming the function, as there. The refusal is not
     * called.
     */
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, HostPortValue<T> value) {
        return Formats.optional(parser.read(text, from, to, Formats.value(value), Formats.QUIET), "HostPortValue");
    }

    /** As {@link #tryReadValue(CharSequence, int, int, HostPortValue)}, of the octets {@code [from, to)} of {@code text}. */
    public <T> Optional<T> tryReadValue(byte[] text, int from, int to, HostPortValue<T> value) {
        return Formats.optional(parser.read(text, from, to, Formats.value(value), Formats.QUIET), "HostPortValue");
    }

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

    public boolean isValid(CharSequence text) {
        return isValid(text, 0, Formats.length(text));
    }

    /** Whether a read of {@code [from, to)} of {@code text} would succeed: no refusal is called, and no exception made. */
    public boolean isValid(CharSequence text, int from, int to) {
        return parser.read(text, from, to, HostPortParser.ADMITTED, Formats.QUIET) != Formats.REFUSED;
    }

    /** As {@link #isValid(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}, as UTF-8. */
    public boolean isValid(byte[] text, int from, int to) {
        return parser.read(text, from, to, HostPortParser.ADMITTED, Formats.QUIET) != Formats.REFUSED;
    }

    /**
     * Whether {@link #write(StringBuilder, HostPort)} would write {@code hostPort}: true exactly where its host is no
     * IPv6 address with a scope and every option admits it. It never throws, and answers false for null; it calls
     * neither refusal.
     */
    public boolean isWritable(HostPort hostPort) {
        if (hostPort == null || hostPort.host() instanceof Host.Address(Inet6Address address)
                && InternetAddress.isScoped(address)) {
            return false;
        }
        return judge(hostPort.host() instanceof HostName name && name.isIdn(), hostPort.port().orElse(-1)) == null;
    }

    /**
     * Whether {@link #write(StringBuilder, int, int)} would write the IPv4 address of the bits {@code address} and
     * {@code port}, as {@link HostPortValue#ipv4} is handed them: true exactly where the port is -1 to 65535 and every
     * option admits it. It never throws, calls neither refusal, and allocates nothing.
     */
    public boolean isWritable(int address, int port) {
        return port >= -1 && port <= HostPortParser.MAX && judge(false, port) == null;
    }

    /**
     * Whether {@link #write(StringBuilder, long, long, int)} would write the IPv6 address of the halves {@code high}
     * and {@code low} and {@code port}, as {@link HostPortValue#ipv6} is handed them: true exactly where the port is -1
     * to 65535 and every option admits it. It never throws, calls neither refusal, and allocates nothing.
     */
    public boolean isWritable(long high, long low, int port) {
        return port >= -1 && port <= HostPortParser.MAX && judge(false, port) == null;
    }

    /**
     * Whether {@link #write(StringBuilder, String)} would write {@code text}: as {@link #isValid(CharSequence)}
     * answers, but false for null. It never throws, and calls neither refusal.
     */
    public boolean isWritable(CharSequence text) {
        return text != null && isValid(text);
    }

    /**
     * Appends {@code hostPort}'s canonical text, {@link HostPort#text()}, which {@link #readHostPort} reads back to an
     * equal value. A host that is an IPv6 address with a scope is refused, though its {@code text()} answers the
     * address without the scope, which reads back to another value.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link HostPortConstraintException}, for a value the options refuse; or what
     *         {@link WriteRefusal#unwritable} answers, by default an {@link InternetTextException} for
     *         {@link InternetTextException.Reason#SCOPED_ADDRESS}, where the host is an IPv6 address with a scope,
     *         which the text has no place for and no read answers
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, HostPort hostPort) {
        Formats.sink(sink);
        Host host = Objects.requireNonNull(hostPort, "hostPort").host();
        if (host instanceof Host.Address(Inet6Address address) && InternetAddress.isScoped(address)) {
            throw writeRefusal.unwritable(this, InternetTextException.Reason.SCOPED_ADDRESS);
        }
        int port = hostPort.port().orElse(-1);
        if (judge(host instanceof HostName name && name.isIdn(), port) != null) {
            refused(hostPort.text());
        }
        switch (host) {
            case HostName name -> {
                sink.append(name.unicode());
                port(sink, port);
            }
            case Host.Address(Inet4Address address) -> {
                InternetAddress.writeIpv4((int) Networks.low(address.getAddress()), (Object) sink, 0);
                port(sink, port);
            }
            case Host.Address(Inet6Address address) -> {
                byte[] octets = address.getAddress();
                ipv6(sink, Networks.high(octets), Networks.low(octets), port);
            }
            case Host.Address other -> throw new IllegalStateException("an address of no family");
        }
    }

    /**
     * Appends the IPv4 address of the bits {@code address} and {@code port}, as {@link HostPortValue#ipv4} is handed
     * them, -1 being no port.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, for a value the options refuse; or what
     *         {@link WriteRefusal#unwritable} answers, by default an {@link InternetTextException} for
     *         {@link InternetTextException.Reason#PORT}, where {@code port} is outside -1 to 65535, which no read hands
     *         a value function
     * @throws NullPointerException if {@code sink} is null
     */
    public void write(StringBuilder sink, int address, int port) {
        Formats.sink(sink);
        checkPort(port);
        if (judge(false, port) != null) {
            StringBuilder spelling = new StringBuilder(21);
            InternetAddress.writeIpv4(address, (Object) spelling, 0);
            port(spelling, port);
            refused(spelling.toString());
        }
        InternetAddress.writeIpv4(address, (Object) sink, 0);
        port(sink, port);
    }

    /**
     * Appends the IPv6 address of the halves {@code high} and {@code low}, bracketed, and {@code port}, as
     * {@link HostPortValue#ipv6} is handed them, -1 being no port.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, for a value the options refuse; or what
     *         {@link WriteRefusal#unwritable} answers, where {@code port} is outside -1 to 65535, as
     *         {@link #write(StringBuilder, int, int)} refuses it
     * @throws NullPointerException if {@code sink} is null
     */
    public void write(StringBuilder sink, long high, long low, int port) {
        Formats.sink(sink);
        checkPort(port);
        if (judge(false, port) != null) {
            StringBuilder spelling = new StringBuilder(47);
            ipv6(spelling, high, low, port);
            refused(spelling.toString());
        }
        ipv6(sink, high, low, port);
    }

    /**
     * Appends {@code text} to {@code sink} as given, where {@link #readString} reads it: a host name's parts are its
     * text, so this is a name's write by parts too.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers where the read would refuse the text,
     *         with the reason and the index, or the constraint, the read gives
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, String text) {
        Formats.sink(sink);
        parser.read(Objects.requireNonNull(text, "text"), 0, text.length(), HostPortParser.ADMITTED, writing);
        sink.append(text);
    }

    /** Refuses a port outside -1 to 65535, which has no text, by {@link WriteRefusal#unwritable}. */
    private void checkPort(int port) {
        if (port < -1 || port > HostPortParser.MAX) {
            throw writeRefusal.unwritable(this, InternetTextException.Reason.PORT);
        }
    }

    /**
     * Throws what the format's {@link WriteRefusal} answers for {@code spelling}, the text a write of a value an option
     * refuses would have appended, judged as a {@code String} written is, so that the refusal is handed what that
     * write's is.
     */
    private void refused(String spelling) {
        parser.read(spelling, 0, spelling.length(), HostPortParser.ADMITTED, writing);
        throw Formats.admitted();
    }

    /** The first option a value of the kind and port breaks, as the read judges it, or null. */
    private Constraint judge(boolean idn, int port) {
        if (idn && !allowIdn) {
            return Constraint.ALLOW_IDN;
        }
        if (port < 0) {
            return allowNoPort ? null : Constraint.ALLOW_NO_PORT;
        }
        if (minPort >= 0 && port < minPort) {
            return Constraint.MIN_PORT;
        }
        return maxPort >= 0 && port > maxPort ? Constraint.MAX_PORT : null;
    }

    private static void ipv6(StringBuilder sink, long high, long low, int port) {
        sink.append('[');
        InternetAddress.writeIpv6(high, low, (Object) sink, 0);
        sink.append(']');
        port(sink, port);
    }

    private static void port(StringBuilder sink, int port) {
        if (port >= 0) {
            sink.append(':').append(port);
        }
    }

    /**
     * What a read of a {@link HostPortFormat} throws in place of a value it refuses: the format is built with one, and
     * throws what it answers, so that the caller owns the refusal's type and its wording. Each method is given what the
     * read was, the sequence and the range, the format that refused, and why it refused, and answers the exception to
     * throw, which must not be null. It is called only where a read refuses, and never by a {@code tryRead} or {@link
     * #isValid}. The sequence must not be retained past the call. A read hands it the very sequence the read was given,
     * the same reference, with the range, so that a caller may know its call by it. A read of a {@code byte[]} hands a
     * {@link CharSequence} view of the octets, one character for each octet, made only for the refusal: one small
     * object over the array, which copies none of it. No method has a default, so that a refusal answers each kind
     * itself.
     */
    public interface ReadRefusal {

        /**
         * The exception for {@code [from, to)} of {@code text}, which is not a host and port.
         *
         * @param reason what was wrong, as {@link HostPortSyntaxException#reason()} says it
         * @param index where, as {@link HostPortSyntaxException#index()} says it: into {@code text}
         */
        RuntimeException syntax(CharSequence text, int from, int to, HostPortFormat format, Reason reason, int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, a host and port, which breaks {@code constraint}:
         * {@link Constraint#ALLOW_IDN} or {@link Constraint#ALLOW_NO_PORT}. {@link Constraint#MIN_PORT} and
         * {@link Constraint#MAX_PORT}, which have a figure, arrive by {@link #bound} instead.
         */
        RuntimeException constraint(CharSequence text, int from, int to, HostPortFormat format, Constraint constraint);

        /**
         * The exception for {@code [from, to)} of {@code text}, a host and port whose port, {@code port}, breaks
         * {@code bound}: the {@code minPort} of {@code format} where {@code constraint} is {@link Constraint#MIN_PORT},
         * its {@code maxPort} where it is {@link Constraint#MAX_PORT}. A port is a value, of 0 to 65535, so both are
         * {@code int}s.
         */
        RuntimeException bound(CharSequence text, int from, int to, HostPortFormat format, Constraint constraint,
                int port, int bound);

        /**
         * The refusal a format reads with where it is given none: a {@link HostPortSyntaxException} or a
         * {@link HostPortConstraintException}, with what its method is given and nothing of the text.
         */
        static ReadRefusal throwing() {
            return ThrowingFormatRefusals.HOST_PORT_READ;
        }
    }

    /**
     * What a write of a {@link HostPortFormat} throws in place of a value it refuses: the format is built with one, and
     * throws what it answers, which must not be null. A write refuses where the format's read would refuse the text it
     * would write. Each method is handed the text of what the write was asked to write, where there is one, then the
     * format that refused, then why it refused, and a bound's figures. It is called only where a write refuses, and
     * the sink is then as it was. No method has a default, so that a refusal answers each kind itself.
     *
     * <p>A write of a {@code String} hands the caller's own {@code String}. A write of a value or of its parts that an
     * option refuses hands the text the write would have appended, made only for the refusal: the host's canonical
     * text, an IPv6 address bracketed, then {@code :} and the port in its fewest digits where there is one. A value
     * the text cannot hold is refused by {@link #unwritable}, handed nothing of it: a host that is an IPv6 address
     * with a scope, and a port outside -1 to 65535, which a write by parts may be given.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, a {@code String} written, which the format's read refuses for
         * {@code reason} at {@code index}, an index into {@code text}.
         */
        RuntimeException syntax(CharSequence text, HostPortFormat format, Reason reason, int index);

        /**
         * The exception for {@code text}, a {@code String} written or the text of a value written, which breaks
         * {@code constraint}, as {@link ReadRefusal#constraint} is handed it.
         */
        RuntimeException constraint(CharSequence text, HostPortFormat format, Constraint constraint);

        /**
         * The exception for {@code text}, a host and port whose port breaks {@code bound}, as {@link ReadRefusal#bound}
         * is handed it.
         */
        RuntimeException bound(CharSequence text, HostPortFormat format, Constraint constraint, int port, int bound);

        /**
         * The exception for a value written that the text cannot hold: {@code reason} is
         * {@link InternetTextException.Reason#SCOPED_ADDRESS} for a host that is an IPv6 address with a scope, and
         * {@link InternetTextException.Reason#PORT} for a port outside -1 to 65535. Nothing of the value is handed,
         * since the format cannot spell it.
         */
        RuntimeException unwritable(HostPortFormat format, InternetTextException.Reason reason);

        /**
         * The refusal a format writes with where it is given none: a {@link HostPortSyntaxException}, a
         * {@link HostPortConstraintException} or an {@link InternetTextException}, holding nothing of the value.
         */
        static WriteRefusal throwing() {
            return ThrowingFormatRefusals.HOST_PORT_WRITE;
        }
    }

    /**
     * The options of a {@link HostPortFormat} and its refusals, each at its default until given; an option given twice
     * is the second.
     */
    public static final class Builder {

        private boolean allowIdn = true;
        private boolean allowNoPort = true;
        private OptionalInt minPort = OptionalInt.empty();
        private OptionalInt maxPort = OptionalInt.empty();
        private ReadRefusal readRefusal = ReadRefusal.throwing();
        private WriteRefusal writeRefusal = WriteRefusal.throwing();

        private Builder() {
        }

        /** Whether the host may be a name with an internationalized label; true, the default, admits one. */
        public Builder allowIdn(boolean allow) {
            allowIdn = allow;
            return this;
        }

        /** Whether the port may be absent or empty; true, the default, admits that. */
        public Builder allowNoPort(boolean allow) {
            allowNoPort = allow;
            return this;
        }

        /** The lowest port admitted. */
        public Builder minPort(int port) {
            minPort = OptionalInt.of(port);
            return this;
        }

        /** The highest port admitted. */
        public Builder maxPort(int port) {
            maxPort = OptionalInt.of(port);
            return this;
        }

        /** What a read throws in place of a value it refuses: {@link ReadRefusal#throwing()} until given. */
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
         * @throws IllegalArgumentException naming the option, where a port bound is outside 0 to 65535 or the lower is
         *         above the upper
         */
        public HostPortFormat build() {
            return new HostPortFormat(this);
        }
    }
}
