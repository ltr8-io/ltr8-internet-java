package io.ltr8.internet;

import io.ltr8.internet.HostPortConstraintException.Constraint;
import io.ltr8.internet.HostPortSyntaxException.Reason;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Reads a {@link HostPort}, judges it against the options, and answers with the value function and the refusal it
 * was built with: from {@link HostPort#parser()}. Immutable, and safe to share between threads where those two
 * functions are.
 *
 * <p>The options are judged in the order {@link Constraint} declares, after the text is read: whether the host name
 * may be internationalized, whether the port may be absent, and the port's bounds where it is present.
 *
 * <p>The caller decides what a parse builds, once, on the builder: {@link Builder#reading} takes the function that
 * makes the value from the host's range or numbers and the port, and the one that answers a refusal, and a parser
 * built without it makes the value with {@link HostPort#value()} and refuses with {@link HostPortRefusal#throwing()}.
 * {@code parse} answers through the two; {@code tryParse} makes its value with the value function and answers a
 * refusal itself; {@code isValid} and {@link #violation} consult neither: they state what the options admit. A value
 * the options refuse is never built.
 *
 * <p>Text is any {@link CharSequence}, read as {@link Host} reads it, taken whole or as a range {@code [from, to)}, or
 * a range of octets in a {@code byte[]}, read as UTF-8. It must not change during a call, and only a value built from
 * it may hold it after the call returns.
 *
 * @param <T> the value a parse returns
 */
public final class HostPortParser<T> {

    /** The highest port, RFC 6335 §6's. */
    static final int MAX = 65535;

    static final HostPortValue<Boolean> ADMITTED = new HostPortValue<>() {
        @Override
        public Boolean name(CharSequence text, int from, int to, boolean idn, int port) {
            return Boolean.TRUE;
        }

        @Override
        public Boolean ipv4(int address, int port) {
            return Boolean.TRUE;
        }

        @Override
        public Boolean ipv6(long high, long low, int port) {
            return Boolean.TRUE;
        }
    };

    private static final HostPortValue<Optional<HostPort>> PRESENT = new HostPortValue<>() {
        @Override
        public Optional<HostPort> name(CharSequence text, int from, int to, boolean idn, int port) {
            return Optional.of(HostPort.build(HostName.build(Octets.source(text), from, to, idn), port));
        }

        @Override
        public Optional<HostPort> ipv4(int address, int port) {
            return Optional.of(HostPort.NEW.ipv4(address, port));
        }

        @Override
        public Optional<HostPort> ipv6(long high, long low, int port) {
            return Optional.of(HostPort.NEW.ipv6(high, low, port));
        }
    };

    private static final Reason[] REASONS = Reason.values();

    // After every static their construction reads, which is null until its own declaration has run.
    /** The parser of every host and port: no option set, and the value and refusal {@link HostPort#parse} has. */
    public static final HostPortParser<HostPort> ANY = HostPort.parser().build();

    private final boolean allowIdn;
    private final boolean allowNoPort;
    /** -1 where unset. */
    private final int minPort;
    /** -1 where unset. */
    private final int maxPort;
    private final AddressGrammar.Ipv6Reading reading = new Reading();
    private final HostPortValue<T> value;
    private final HostPortRefusal<T> refusal;
    /** {@code value} under {@code tryParse}, made once here so that a call captures nothing. */
    private final HostPortValue<Optional<T>> present;

    @SuppressWarnings("unchecked") // HostPort.NEW is a HostPortValue<HostPort>, so T is HostPort
    private HostPortParser(Builder<T> builder) {
        this.allowIdn = builder.allowIdn;
        this.allowNoPort = builder.allowNoPort;
        this.minPort = builder.minPort.orElse(-1);
        this.maxPort = builder.maxPort.orElse(-1);
        HostPortValue<T> value = builder.value;
        this.value = value;
        this.refusal = builder.refusal;
        this.present = value == HostPort.NEW ? (HostPortValue<Optional<T>>) (Object) PRESENT : new HostPortValue<>() {
            @Override
            public Optional<T> name(CharSequence text, int from, int to, boolean idn, int port) {
                return Optional.ofNullable(value.name(text, from, to, idn, port));
            }

            @Override
            public Optional<T> ipv4(int address, int port) {
                return Optional.ofNullable(value.ipv4(address, port));
            }

            @Override
            public Optional<T> ipv6(long high, long low, int port) {
                return Optional.ofNullable(value.ipv6(high, low, port));
            }
        };
    }

    /**
     * What the value function makes of the host and port {@code text} names, if the options admit it, and otherwise
     * what the refusal answers. The options are judged before the value function is called, and whatever either
     * function returns or throws, null included, is the parse's. With the builder's defaults it is the host and port,
     * and a refusal throws.
     *
     * @throws HostPortSyntaxException with the default refusal, if the text is not a host and port
     * @throws HostPortConstraintException with the default refusal, if it is one and an option refuses it
     * @throws NullPointerException if {@code text} is null
     */
    public T parse(CharSequence text) {
        return parse(text, 0, AddressGrammar.length(text));
    }

    /**
     * {@link #parse(CharSequence)} of the text {@code text} holds over {@code [from, to)}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public T parse(CharSequence text, int from, int to) {
        return read(text, from, to, value, refusal);
    }

    /**
     * {@link #parse(CharSequence)} of the octets of {@code text} over {@code [from, to)}, read in place as UTF-8, as
     * {@link HostNameParser#parse(byte[], int, int)} reads a host name. An index or a range a function is handed
     * counts octets into {@code text}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public T parse(byte[] text, int from, int to) {
        return read(text, from, to, value, refusal);
    }

    /**
     * What the value function makes of the host and port {@code text} names, or empty where it is not one or an option
     * refuses it. The parser's refusal is never called: a refusal is answered empty. A value function that returns
     * null is answered empty too.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<T> tryParse(CharSequence text) {
        return tryParse(text, 0, AddressGrammar.length(text));
    }

    /**
     * {@link #tryParse(CharSequence)} of the text {@code text} holds over {@code [from, to)}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<T> tryParse(CharSequence text, int from, int to) {
        return read(text, from, to, present, Answer.empty());
    }

    /**
     * Whether {@code text} is a host and port the options admit; neither the value function nor the refusal is
     * called.
     */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, AddressGrammar.length(text));
    }

    /** {@link #isValid(CharSequence)} of the text {@code text} holds over {@code [from, to)}. */
    public boolean isValid(CharSequence text, int from, int to) {
        return read(text, from, to, ADMITTED, Answer.REFUSED);
    }

    /** The first option {@code hostPort} breaks, or empty where every one admits it. */
    public Optional<Constraint> violation(HostPort hostPort) {
        Objects.requireNonNull(hostPort, "hostPort");
        boolean idn = hostPort.host() instanceof HostName name && name.isIdn();
        return Optional.ofNullable(judge(idn, hostPort.port().orElse(-1)));
    }

    public boolean allowIdn() {
        return allowIdn;
    }

    public boolean allowNoPort() {
        return allowNoPort;
    }

    public OptionalInt minPort() {
        return minPort < 0 ? OptionalInt.empty() : OptionalInt.of(minPort);
    }

    public OptionalInt maxPort() {
        return maxPort < 0 ? OptionalInt.empty() : OptionalInt.of(maxPort);
    }

    /**
     * The read behind every form, of a {@link CharSequence} or a {@code byte[]}. {@code tryParse} and
     * {@code isValid} pass an {@link Answer}, which builds no refusal, so that they catch nothing;
     * {@link HostPort#NEW} is built from the judgement without judging the host again.
     *
     * <p>A bracketed host is read by {@link AddressGrammar#admitIpv6}, which hands its numbers on with the port's
     * {@code :} in place of a prefix length; any other host is judged by {@link HostGrammar#judge}.
     */
    @SuppressWarnings("unchecked")
    <R> R read(Object text, int from, int to, Object value, Object refusal) {
        Octets.checkRange(text, from, to);
        long delimiters = delimiters(text, from, to);
        if (delimiters < 0) {
            return syntax(text, from, to, refusal, REASONS[(int) (delimiters >>> 32) & 0x7FFFFFFF], (int) delimiters);
        }
        int hostTo = hostEnd(delimiters);
        int colon = (int) delimiters;
        if (hostTo > from && Octets.at(text, from) == '[') {
            return AddressGrammar.admitIpv6(text, from + 1, hostTo - 1, to, colon, reading, value, refusal);
        }
        long host = HostGrammar.judge(text, from, hostTo);
        if (host >= 0) {
            Reason reason = HostName.REASONS[HostName.reason(host)] == HostSyntaxException.Reason.NAME_TOO_LONG
                    ? Reason.HOST_TOO_LONG : Reason.HOST;
            return syntax(text, from, to, refusal, reason, HostName.index(host));
        }
        return withPort(text, from, to, hostTo, colon, host, 0, 0, value, refusal);
    }

    /**
     * The host judged, the port's text after {@code colon} judged, then the options, then the value: {@code host}
     * is {@link HostGrammar#judge}'s answer, and {@code high} and {@code low} an IPv6 address's numbers.
     */
    @SuppressWarnings("unchecked")
    private <R> R withPort(Object text, int from, int to, int hostTo, int colon, long host, long high, long low,
            Object value, Object refusal) {
        int port = -1;
        if (colon >= 0 && colon + 1 < to) {
            port = 0;
            for (int i = colon + 1; i < to; i++) {
                char c = Octets.at(text, i);
                if (c < '0' || c > '9') {
                    return syntax(text, from, to, refusal, Reason.PORT, i);
                }
                port = Math.min(port * 10 + c - '0', MAX + 1);
            }
            if (port > MAX) {
                return syntax(text, from, to, refusal, Reason.PORT_RANGE, colon + 1);
            }
        }
        Constraint broken = judge(host == HostName.IDN, port);
        if (broken != null) {
            return refusal instanceof Answer<?> answer ? (R) answer.answer()
                    : ((HostPortRefusal<R>) refusal).constraint(Octets.of(text), from, to, broken);
        }
        if (host == HostGrammar.IPV6_ADDRESS) {
            return ((HostPortValue<R>) value).ipv6(high, low, port);
        }
        if (HostGrammar.isIpv4(host)) {
            return ((HostPortValue<R>) value).ipv4((int) host, port);
        }
        boolean idn = host == HostName.IDN;
        return value == HostPort.NEW ? (R) HostPort.build(HostName.build(text, from, hostTo, idn), port)
                : ((HostPortValue<R>) value).name(Octets.of(text), from, hostTo, idn, port);
    }

    @SuppressWarnings("unchecked")
    private static <T> T syntax(Object text, int from, int to, Object refusal, Reason reason, int index) {
        return refusal instanceof Answer<?> answer ? (T) answer.answer()
                : ((HostPortRefusal<T>) refusal).syntax(Octets.of(text), from, to, reason, index);
    }

    /** Judged on the host's kind and the port, -1 for none, so that a value the options refuse is never built. */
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

    /**
     * Where the host ends and the port's {@code :} stands, found before either is judged: the host's end above the
     * {@code :}'s index, -1 where there is none, or a {@link Reason} and its index with the sign bit set. A host
     * beginning {@code [} runs to the first {@code ]}; any other runs to the first {@code :}, and a second one is
     * refused, since no host but a bracketed IPv6 address holds one.
     */
    static long delimiters(Object text, int from, int to) {
        int hostTo;
        int colon;
        if (to > from && Octets.at(text, from) == '[') {
            int close = HostName.indexOf(text, ']', from, to);
            if (close < 0) {
                return refusal(Reason.UNCLOSED_IP_LITERAL, from);
            }
            hostTo = close + 1;
            if (hostTo < to && Octets.at(text, hostTo) != ':') {
                return refusal(Reason.AFTER_IP_LITERAL, hostTo);
            }
            colon = hostTo < to ? hostTo : -1;
        } else {
            colon = HostName.indexOf(text, ':', from, to);
            int second = colon < 0 ? -1 : HostName.indexOf(text, ':', colon + 1, to);
            if (second >= 0) {
                return refusal(Reason.UNBRACKETED_IPV6, second);
            }
            hostTo = colon < 0 ? to : colon;
        }
        return (long) hostTo << 32 | colon & 0xFFFFFFFFL;
    }

    static int hostEnd(long delimiters) {
        return (int) (delimiters >>> 32);
    }

    private static long refusal(Reason reason, int index) {
        return Long.MIN_VALUE | (long) reason.ordinal() << 32 | index & 0xFFFFFFFFL;
    }

    /**
     * Where {@link AddressGrammar#admitIpv6} hands a bracketed host: its prefix length stands for the port's
     * {@code :}, -1 where there is none, the address beginning after the {@code [}.
     */
    private final class Reading implements AddressGrammar.Ipv6Reading {

        @Override
        public <R> R admit(Object text, int from, int to, long high, long low, int colon, Object value,
                Object refusal) {
            return withPort(text, from - 1, to, colon < 0 ? to : colon, colon, HostGrammar.IPV6_ADDRESS, high, low,
                    value, refusal);
        }

        @Override
        public <R> R refuse(Object text, int from, int to, int colon, Object value, Object refusal) {
            if (refusal instanceof Answer<?>) {
                return syntax(text, from - 1, to, refusal, Reason.HOST, -1);
            }
            long host = HostGrammar.judge(text, from - 1, colon < 0 ? to : colon);
            if (host < 0) {
                throw new IllegalStateException("the read refused an IPv6 host its judgement admits");
            }
            return syntax(text, from - 1, to, refusal, Reason.HOST, HostName.index(host));
        }
    }

    /**
     * The options of a {@link HostPortParser}, and the value function and refusal it answers with, each at its default
     * until given; an option given twice is the second.
     *
     * @param <T> the value a parse of the parser built returns
     */
    public static final class Builder<T> {

        private boolean allowIdn = true;
        private boolean allowNoPort = true;
        private OptionalInt minPort = OptionalInt.empty();
        private OptionalInt maxPort = OptionalInt.empty();
        private final HostPortValue<T> value;
        private final HostPortRefusal<T> refusal;

        Builder(HostPortValue<T> value, HostPortRefusal<T> refusal) {
            this.value = value;
            this.refusal = refusal;
        }

        /**
         * A builder of these options whose parser makes a value with {@code value} and answers a refusal with
         * {@code refusal}, in place of {@link HostPort#value()} and {@link HostPortRefusal#throwing()}. This builder is
         * left as it was, so that no reference to it holds a parser of another value than its type says.
         *
         * @throws NullPointerException if an argument is null
         */
        public <U> Builder<U> reading(HostPortValue<U> value, HostPortRefusal<U> refusal) {
            Builder<U> reading = new Builder<>(Objects.requireNonNull(value, "value"),
                    Objects.requireNonNull(refusal, "refusal"));
            reading.allowIdn = allowIdn;
            reading.allowNoPort = allowNoPort;
            reading.minPort = minPort;
            reading.maxPort = maxPort;
            return reading;
        }

        /**
         * Whether a host name may hold an internationalized label, written as a U-label or an A-label alike; true,
         * the default, admits one.
         */
        public Builder<T> allowIdn(boolean allow) {
            allowIdn = allow;
            return this;
        }

        /** Whether the port may be absent or empty ({@code example.com}, {@code example.com:}); true by default. */
        public Builder<T> allowNoPort(boolean allow) {
            allowNoPort = allow;
            return this;
        }

        /** The lowest port admitted, where there is one. */
        public Builder<T> minPort(int port) {
            minPort = OptionalInt.of(port);
            return this;
        }

        /** The highest port admitted, where there is one. */
        public Builder<T> maxPort(int port) {
            maxPort = OptionalInt.of(port);
            return this;
        }

        /**
         * The parser of these options.
         *
         * @throws IllegalArgumentException naming the option, where a port bound is outside 0 to 65535 or
         *         {@code minPort} is above {@code maxPort}
         */
        public HostPortParser<T> build() {
            checkBound("minPort", minPort);
            checkBound("maxPort", maxPort);
            if (minPort.isPresent() && maxPort.isPresent() && minPort.getAsInt() > maxPort.getAsInt()) {
                throw new IllegalArgumentException("minPort " + minPort.getAsInt() + " is above maxPort "
                        + maxPort.getAsInt());
            }
            return new HostPortParser<>(this);
        }

        private static void checkBound(String option, OptionalInt bound) {
            if (bound.isPresent() && (bound.getAsInt() < 0 || bound.getAsInt() > MAX)) {
                throw new IllegalArgumentException(option + " " + bound.getAsInt() + " is outside 0-65535, the ports "
                        + "RFC 6335 §6 defines");
            }
        }
    }
}
