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
 * through the format's {@link WriteRefusal}, and the sink is then as it was. A write of a {@code String} appends it as
 * given, where a read of it would succeed.
 *
 * <p>Text must not change during a call, and nothing retains it after the call returns but a host name built from it.
 */
public final class HostPortFormat {

    /** The format of every host and port: no option set, and the library's refusals. */
    public static final HostPortFormat STANDARD = builder().build();

    private final HostPortParser<HostPort> parser;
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
        HostPortParser.Builder<HostPort> options = HostPort.parser().allowIdn(builder.allowIdn)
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
            public Object constraint(CharSequence text, int from, int to, Constraint constraint) {
                throw read.constraint(text, from, to, HostPortFormat.this, constraint);
            }
        };
        WriteRefusal write = writeRefusal;
        this.writing = new HostPortRefusal<>() {
            @Override
            public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
                throw write.syntax(text, HostPortFormat.this, reason, index);
            }

            @Override
            public Object constraint(CharSequence text, int from, int to, Constraint constraint) {
                throw write.constraint(text, HostPortFormat.this, constraint);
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
                && (address.getScopeId() != 0 || address.getScopedInterface() != null)) {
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
     * Appends {@code hostPort}'s canonical text, {@link HostPort#text()}, which {@link #readHostPort} reads back to an
     * equal value.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link HostPortConstraintException}, for a value the options refuse
     * @throws IllegalArgumentException if the host is an IPv6 address with a scope, which the text has no place for
     *         and no read answers
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, HostPort hostPort) {
        Formats.sink(sink);
        refuse(Objects.requireNonNull(hostPort, "hostPort"));
        int port = hostPort.port().orElse(-1);
        switch (hostPort.host()) {
            case HostName name -> {
                sink.append(name.unicode());
                port(sink, port);
            }
            case Host.Address(Inet4Address address) -> {
                InternetAddress.writeIpv4((int) Networks.low(address.getAddress()), (Object) sink, 0);
                port(sink, port);
            }
            case Host.Address(Inet6Address address) -> {
                if (address.getScopeId() != 0 || address.getScopedInterface() != null) {
                    throw new IllegalArgumentException("an IPv6 address with a scope has no text in RFC 4291's form");
                }
                byte[] octets = address.getAddress();
                ipv6(sink, Networks.high(octets), Networks.low(octets), port);
            }
            case Host.Address other -> throw new IllegalStateException("an address of no family: " + other);
        }
    }

    /**
     * Appends the IPv4 address of the bits {@code address} and {@code port}, as {@link HostPortValue#ipv4} is handed
     * them, -1 being no port.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, for a value the options refuse
     * @throws IllegalArgumentException if {@code port} is outside -1 to 65535, which no read hands a value function
     * @throws NullPointerException if {@code sink} is null
     */
    public void write(StringBuilder sink, int address, int port) {
        Formats.sink(sink);
        refuse(address, port);
        InternetAddress.writeIpv4(address, (Object) sink, 0);
        port(sink, port);
    }

    /**
     * Appends the IPv6 address of the halves {@code high} and {@code low}, bracketed, and {@code port}, as
     * {@link HostPortValue#ipv6} is handed them, -1 being no port.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, for a value the options refuse
     * @throws IllegalArgumentException if {@code port} is outside -1 to 65535, which no read hands a value function
     * @throws NullPointerException if {@code sink} is null
     */
    public void write(StringBuilder sink, long high, long low, int port) {
        Formats.sink(sink);
        refuse(high, low, port);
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

    private void refuse(HostPort hostPort) {
        Constraint broken = judge(hostPort.host() instanceof HostName name && name.isIdn(), hostPort.port().orElse(-1));
        if (broken != null) {
            throw writeRefusal.constraint(hostPort, this, broken);
        }
    }

    private void refuse(int address, int port) {
        Constraint broken = judge(false, checkPort(port));
        if (broken != null) {
            throw writeRefusal.constraint((long) address, port, this, broken);
        }
    }

    private void refuse(long high, long low, int port) {
        Constraint broken = judge(false, checkPort(port));
        if (broken != null) {
            throw writeRefusal.constraint(high, low, port, this, broken);
        }
    }

    private static int checkPort(int port) {
        if (port < -1 || port > HostPortParser.MAX) {
            throw new IllegalArgumentException("port " + port + " is outside -1-65535");
        }
        return port;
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
     * throw, which must not be null. It is called only where a read refuses, and never by a {@code tryRead} or
     * {@link #isValid}. The sequence must not be retained past the call. No method has a default, so that a refusal
     * answers each kind itself.
     */
    public interface ReadRefusal {

        /**
         * The exception for {@code [from, to)} of {@code text}, which is not a host and port.
         *
         * @param reason what was wrong, as {@link HostPortSyntaxException#reason()} says it
         * @param index where, as {@link HostPortSyntaxException#index()} says it: into {@code text}
         */
        RuntimeException syntax(CharSequence text, int from, int to, HostPortFormat format, Reason reason, int index);

        /** The exception for {@code [from, to)} of {@code text}, a host and port, which breaks {@code constraint}. */
        RuntimeException constraint(CharSequence text, int from, int to, HostPortFormat format, Constraint constraint);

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
     * would write. Each method is handed what the write was asked to write, the value, its parts or the text, then the
     * format that refused, then why it refused. Nothing is boxed or copied to hand it over: an address's bits and a
     * port are an int's, widened to {@code long}. It is called only where a write refuses, and the sink is then as it
     * was. No method has a default, so that a refusal answers each kind itself.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, a {@code String} written, which the format's read refuses for
         * {@code reason} at {@code index}, an index into {@code text}.
         */
        RuntimeException syntax(CharSequence text, HostPortFormat format, Reason reason, int index);

        /** The exception for a {@code String} written that names a value, which breaks {@code constraint}. */
        RuntimeException constraint(CharSequence text, HostPortFormat format, Constraint constraint);

        /** The exception for {@code hostPort}, a write of a value, which breaks {@code constraint}. */
        RuntimeException constraint(HostPort hostPort, HostPortFormat format, Constraint constraint);

        /**
         * The exception for the IPv4 address of the bits {@code address} and {@code port}, -1 where there is none, a
         * write of its parts, which breaks {@code constraint}; each is an {@code int}'s, widened.
         */
        RuntimeException constraint(long address, long port, HostPortFormat format, Constraint constraint);

        /**
         * The exception for the IPv6 address of the halves {@code high} and {@code low} and {@code port}, -1 where
         * there is none, a write of its parts, which breaks {@code constraint}; the port is an {@code int}'s, widened.
         */
        RuntimeException constraint(long high, long low, long port, HostPortFormat format, Constraint constraint);

        /**
         * The refusal a format writes with where it is given none: a {@link HostPortSyntaxException} or a
         * {@link HostPortConstraintException}, holding nothing of the value.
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
