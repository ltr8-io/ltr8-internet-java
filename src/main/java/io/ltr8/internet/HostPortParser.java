package io.ltr8.internet;

import io.ltr8.internet.HostPortConstraintException.Constraint;
import io.ltr8.internet.HostPortSyntaxException.Reason;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Reads a {@link HostPort} and judges it against the options: the engine of {@link HostPortFormat}, from
 * {@link HostPort#parser()}. Immutable, and safe to share between threads.
 *
 * <p>{@code refuseIdn} and {@code refuseNoPort} narrow what is read, each refused as syntax in its place:
 * {@code refuseIdn} as the host's own refusal, {@link Reason#HOST} at the first internationalized label, and
 * {@code refuseNoPort} after the host and before the port's characters, {@link Reason#MISSING_PORT} at the text's end.
 * The port's bounds, where set, are judged once the text is read, in the order {@link Constraint} declares.
 *
 * <p>{@link #read} is handed the value function and the refusal of each call: the format's read passes its own, and its
 * {@code tryRead} and {@code isValid} pass an {@link Answer}, which builds no refusal. A value refused is never built.
 *
 * <p>Text is any {@link CharSequence}, read as {@link HostFormat} reads a host, as a range {@code [from, to)}, or a
 * range of octets in a {@code byte[]}, read as UTF-8, an index or a range a function is handed counting octets. It
 * must not change during a call, and only a value built from it may hold it after the call returns.
 */
final class HostPortParser {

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

    private static final Reason[] REASONS = Reason.values();

    // After every static their construction reads, which is null until its own declaration has run.
    /** The parser of every host and port: no option set. */
    public static final HostPortParser ANY = HostPort.parser().build();

    /** The parsers of each of the options that narrow the read, which a refusal is worded by reading again with. */
    static final HostPortParser REFUSE_IDN = HostPort.parser().refuseIdn(true).build();
    static final HostPortParser REFUSE_NO_PORT = HostPort.parser().refuseNoPort(true).build();
    static final HostPortParser REFUSE_BOTH = HostPort.parser().refuseIdn(true).refuseNoPort(true).build();

    private final boolean refuseIdn;
    private final boolean refuseNoPort;
    /** -1 where unset. */
    private final int minPort;
    /** -1 where unset. */
    private final int maxPort;
    private final AddressGrammar.Ipv6Reading reading = new Reading();

    private HostPortParser(Builder builder) {
        this.refuseIdn = builder.refuseIdn;
        this.refuseNoPort = builder.refuseNoPort;
        this.minPort = builder.minPort.orElse(-1);
        this.maxPort = builder.maxPort.orElse(-1);
    }

    public boolean refuseIdn() {
        return refuseIdn;
    }

    public boolean refuseNoPort() {
        return refuseNoPort;
    }

    public OptionalInt minPort() {
        return minPort < 0 ? OptionalInt.empty() : OptionalInt.of(minPort);
    }

    public OptionalInt maxPort() {
        return maxPort < 0 ? OptionalInt.empty() : OptionalInt.of(maxPort);
    }

    /**
     * The read behind every form of the format, of a {@link CharSequence} or a {@code byte[]}. A quiet read passes
     * an {@link Answer}, which builds no refusal, so that it catches nothing; {@link HostPort#NEW} is built from the
     * judgement without judging the host again.
     *
     * <p>A bracketed host is read by {@link AddressGrammar#admitIpv6}, which hands its numbers on with the port's
     * {@code :} in place of a prefix length; any other host is judged by {@link HostGrammar#judge}.
     */
    @SuppressWarnings("unchecked")
    <R> R read(Object text, int from, int to, Object value, Object refusal) {
        Octets.checkRange(text, from, to);
        long delimiters = delimiters(text, from, to);
        if (delimiters < 0) {
            return syntax(text, from, to, refusal, REASONS[(int) (delimiters >>> 32) & 0x7FFFFFFF], (int) delimiters,
                    HostPortSyntaxException.NO_HOST);
        }
        int hostTo = hostEnd(delimiters);
        int colon = (int) delimiters;
        if (hostTo > from && Octets.at(text, from) == '[') {
            return AddressGrammar.admitIpv6(text, from + 1, hostTo - 1, to, colon, reading, value, refusal);
        }
        long host = HostGrammar.judge(text, from, hostTo, refuseIdn);
        if (host >= 0) {
            Reason reason = HostName.REASONS[HostName.reason(host)] == HostSyntaxException.Reason.NAME_TOO_LONG
                    ? Reason.HOST_TOO_LONG : Reason.HOST;
            return syntax(text, from, to, refusal, reason, HostName.index(host), HostPortSyntaxException.host(host));
        }
        return withPort(text, from, to, hostTo, colon, host, 0, 0, value, refusal);
    }

    /**
     * The host judged, the port's absence where {@code refuseNoPort} refuses it, the port's text after {@code colon}
     * judged, then the port's bounds, then the value: {@code host} is {@link HostGrammar#judge}'s answer, and
     * {@code high} and {@code low} an IPv6 address's numbers.
     */
    @SuppressWarnings("unchecked")
    private <R> R withPort(Object text, int from, int to, int hostTo, int colon, long host, long high, long low,
            Object value, Object refusal) {
        int port = -1;
        if (refuseNoPort && (colon < 0 || colon + 1 == to)) {
            return syntax(text, from, to, refusal, Reason.MISSING_PORT, to, HostPortSyntaxException.NO_HOST);
        }
        if (colon >= 0 && colon + 1 < to) {
            port = 0;
            for (int i = colon + 1; i < to; i++) {
                char c = Octets.at(text, i);
                if (c < '0' || c > '9') {
                    return syntax(text, from, to, refusal, Reason.PORT, i, HostPortSyntaxException.NO_HOST);
                }
                port = Math.min(port * 10 + c - '0', MAX + 1);
            }
            if (port > MAX) {
                return syntax(text, from, to, refusal, Reason.PORT_RANGE, colon + 1,
                        HostPortSyntaxException.NO_HOST);
            }
        }
        Constraint broken = judge(port);
        if (broken != null) {
            return refusal instanceof Answer<?> answer ? (R) answer.answer()
                    : ((HostPortRefusal<R>) refusal).constraint(Octets.of(text), from, to, broken, port);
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
    private static <T> T syntax(Object text, int from, int to, Object refusal, Reason reason, int index,
            Optional<HostSyntaxException.Reason> host) {
        return refusal instanceof Answer<?> answer ? (T) answer.answer()
                : ((HostPortRefusal<T>) refusal).syntax(Octets.of(text), from, to, reason, index, host);
    }

    /** Judged on the port, -1 for none, which every bound admits, so that a value the options refuse is never built. */
    private Constraint judge(int port) {
        if (port < 0) {
            return null;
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
                // A quiet read answers with neither, so the host is not judged for them.
                return syntax(text, from - 1, to, refusal, Reason.HOST, -1, HostPortSyntaxException.NO_HOST);
            }
            long host = HostGrammar.judge(text, from - 1, colon < 0 ? to : colon, refuseIdn);
            if (host < 0) {
                throw new IllegalStateException("the read refused an IPv6 host its judgement admits");
            }
            return syntax(text, from - 1, to, refusal, Reason.HOST, HostName.index(host),
                    HostPortSyntaxException.host(host));
        }
    }

    /** The options of a {@link HostPortParser}, each at its default until given; an option given twice is the second. */
    public static final class Builder {

        private boolean refuseIdn;
        private boolean refuseNoPort;
        private OptionalInt minPort = OptionalInt.empty();
        private OptionalInt maxPort = OptionalInt.empty();

        Builder() {
        }

        /**
         * Whether a host name holding an internationalized label, written as a U-label or an A-label alike, is
         * refused, for {@link Reason#HOST}; false by default.
         */
        public Builder refuseIdn(boolean refuse) {
            refuseIdn = refuse;
            return this;
        }

        /**
         * Whether a text with no port or an empty one ({@code example.com}, {@code example.com:}) is refused, for
         * {@link Reason#MISSING_PORT}; false by default.
         */
        public Builder refuseNoPort(boolean refuse) {
            refuseNoPort = refuse;
            return this;
        }

        /** The lowest port admitted, where there is one. */
        public Builder minPort(int port) {
            minPort = OptionalInt.of(port);
            return this;
        }

        /** The highest port admitted, where there is one. */
        public Builder maxPort(int port) {
            maxPort = OptionalInt.of(port);
            return this;
        }

        /**
         * The parser of these options.
         *
         * @throws IllegalArgumentException naming the option, where a port bound is outside 0 to 65535 or
         *         {@code minPort} is above {@code maxPort}
         */
        public HostPortParser build() {
            checkBound("minPort", minPort);
            checkBound("maxPort", maxPort);
            if (minPort.isPresent() && maxPort.isPresent() && minPort.getAsInt() > maxPort.getAsInt()) {
                throw new IllegalArgumentException("minPort " + minPort.getAsInt() + " is above maxPort "
                        + maxPort.getAsInt());
            }
            return new HostPortParser(this);
        }

        private static void checkBound(String option, OptionalInt bound) {
            if (bound.isPresent() && (bound.getAsInt() < 0 || bound.getAsInt() > MAX)) {
                throw new IllegalArgumentException(option + " " + bound.getAsInt() + " is outside 0-65535, the ports "
                        + "RFC 6335 §6 defines");
            }
        }
    }
}
