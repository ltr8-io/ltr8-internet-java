package io.ltr8.internet;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Thrown when text is not a {@link HostPort}. {@link #reason()} and {@link #index()} say what was wrong and where, and
 * are the same in every port of this library; {@link #detail()} and the message are for reading, and may change.
 *
 * <p><b>The order a host and port is judged in</b>, which decides the reason where text breaks two rules: the
 * delimiters first -- a bracketed host's {@code ]} and what follows it, or a second {@code :} where the host is not
 * bracketed -- then the host, as {@link Host} judges it, or under {@code refuseIdn} as a {@link HostName} is judged
 * under that option; then, under {@code refuseNoPort}, the port's absence; then the port's characters, then its
 * value.
 *
 * <p>An index counts UTF-16 units into the sequence given, and from its start where a range of it was read; read
 * from octets, it counts octets.
 */
public final class HostPortSyntaxException extends HostPortParserException {

    /**
     * What was wrong with the text, with the index each reports. A minor version may add a reason; a caller that matches
     * every reason keeps a default arm. A new kind of refusal, a subtype {@link HostPortParserException} permits, is a
     * change a caller sees: it breaks a switch over the kinds with no {@code default}.
     */
    public enum Reason {

        /** The text begins {@code [} and holds no {@code ]} to close it; the index is the {@code [}. */
        UNCLOSED_IP_LITERAL,

        /** A character other than {@code :} follows a bracketed host's {@code ]}; the index is that character. */
        AFTER_IP_LITERAL,

        /**
         * The text does not begin {@code [} and holds a second {@code :}. A host holds a {@code :} only as an IPv6
         * address, which RFC 3986 §3.2.2 writes in brackets so that the port can be found after it; the index is the
         * second {@code :}.
         */
        UNBRACKETED_IPV6,

        /**
         * The host, the text before the port's {@code :} or the whole text where there is none, is not a host as
         * {@link Host} judges one, an empty host included, for other than its length; or, under {@code refuseIdn}, is
         * a name with an internationalized label, which the host's refusal names
         * {@link HostSyntaxException.Reason#INTERNATIONALIZED_LABEL}. The index is the one
         * {@link HostSyntaxException#index()} gives, and the {@linkplain #getCause() cause} is that exception.
         */
        HOST,

        /**
         * The host is a name of more than 253 octets as A-labels, which {@link Host} refuses as
         * {@link HostSyntaxException.Reason#NAME_TOO_LONG}; the {@linkplain #getCause() cause} is that exception,
         * and the index is -1, as a length names no position.
         */
        HOST_TOO_LONG,

        /**
         * Under {@code refuseNoPort}, the text has no {@code :} after the host, or nothing after it; the index is the
         * text's end, its length where the whole text was read.
         */
        MISSING_PORT,

        /** The port holds a character other than an ASCII digit; the index is the first. */
        PORT,

        /**
         * The port is digits above 65535 (RFC 6335 §6); the index is its first digit.
         */
        PORT_RANGE
    }

    private final Reason reason;
    private final int index;
    private final String detail;

    /** Each reason of a host's own refusal, as the argument a syntax refusal is handed, made once. */
    private static final List<Optional<HostSyntaxException.Reason>> HOSTS = Arrays.stream(
            HostSyntaxException.Reason.values()).map(Optional::of).toList();

    /** The host's reason handed with a reason that is not the host's. */
    static final Optional<HostSyntaxException.Reason> NO_HOST = Optional.empty();

    /** The host's reason handed with {@link Reason#HOST} and {@link Reason#HOST_TOO_LONG}: of the judged refusal. */
    static Optional<HostSyntaxException.Reason> host(long judged) {
        return HOSTS.get(HostName.reason(judged));
    }

    /**
     * What is wrong with {@code text} over {@code [from, to)}, which a read refused with {@code reason} at
     * {@code index} and the host's reason {@code host}, as {@link #detail()} words it: for a refusal function, which
     * is handed the three. A sequence a read of octets handed it is read as those octets. The host's reason tells the
     * reading: a host refused for {@link HostSyntaxException.Reason#INTERNATIONALIZED_LABEL} was read under
     * {@code refuseIdn}, and a text refused for {@link Reason#MISSING_PORT} under {@code refuseNoPort}; under neither
     * option is any other refusal moved.
     *
     * <p>Outside a refusal function the host's reason is the exception's cause's, {@code e.getCause() instanceof
     * HostSyntaxException cause ? Optional.of(cause.reason()) : Optional.empty()}. A caller that holds only the text,
     * the reason and the index of a {@link Reason#HOST} has no host's reason, and reads the text again to get it.
     *
     * @param host the host's reason, as a refusal is handed it: present for {@link Reason#HOST} and
     *        {@link Reason#HOST_TOO_LONG}, empty for every other reason
     * @throws IllegalArgumentException if no read refuses the text so
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text}, {@code reason} or {@code host} is null
     */
    public static String detail(CharSequence text, int from, int to, Reason reason, int index,
            Optional<HostSyntaxException.Reason> host) {
        Object source = Octets.source(text);
        check(source, from, to, reason, index, Objects.requireNonNull(host, "host"));
        return words(reason, index, hostCause(source, from, to, index, host));
    }

    /**
     * The exception a read throws for the refusal of {@code text} over {@code [from, to)}, of the host's reason. A
     * caller's refusal that hands on what it was handed is refused where it hands something else: a null
     * {@code host}, a host's reason with a reason that is not the host's or none with one that is, and a host's reason
     * the text is not refused for.
     */
    static HostPortSyntaxException of(CharSequence text, int from, int to, Reason reason, int index,
            Optional<HostSyntaxException.Reason> host) {
        if (Objects.requireNonNull(host, "host").isPresent() != (reason == Reason.HOST
                || reason == Reason.HOST_TOO_LONG)) {
            throw new IllegalArgumentException(host.isPresent() ? "a host's reason is handed with " + reason
                    : "no host's reason is handed with " + reason);
        }
        HostSyntaxException cause = hostCause(Octets.source(text), from, to, index, host);
        return new HostPortSyntaxException(reason, index, words(reason, index, cause), cause);
    }

    private static void check(Object source, int from, int to, Reason reason, int index,
            Optional<HostSyntaxException.Reason> host) {
        Octets.checkRange(source, from, to);
        Object[] refused = new Object[3];
        // Each option gives its reason alone, and adds it to the reading without it, moving no other.
        boolean refuseIdn = host.orElse(null) == HostSyntaxException.Reason.INTERNATIONALIZED_LABEL;
        boolean refuseNoPort = reason == Reason.MISSING_PORT;
        HostPortParser parser = refuseIdn ? refuseNoPort ? HostPortParser.REFUSE_BOTH : HostPortParser.REFUSE_IDN
                : refuseNoPort ? HostPortParser.REFUSE_NO_PORT : HostPortParser.ANY;
        parser.read(source, from, to, HostPortParser.ADMITTED, HostPortRefusal.<Boolean>of(
                (text, f, t, r, i, h) -> {
                    refused[0] = r;
                    refused[1] = i;
                    refused[2] = h;
                    return Boolean.FALSE;
                }, (text, f, t, constraint, port) -> {
                    throw new IllegalStateException("a parser with no option refused " + constraint);
                }));
        if (refused[0] != reason || !Integer.valueOf(index).equals(refused[1]) || !host.equals(refused[2])) {
            throw new IllegalArgumentException("the text is not refused as " + reason + " at index " + index
                    + " with the host's reason " + host.map(String::valueOf).orElse("absent"));
        }
    }

    /** The host's own refusal, for the host's reason: the host runs from the start to the delimiters' end. */
    private static HostSyntaxException hostCause(Object source, int from, int to, int index,
            Optional<HostSyntaxException.Reason> host) {
        if (host.isEmpty()) {
            return null;
        }
        int hostTo = HostPortParser.hostEnd(HostPortParser.delimiters(source, from, to));
        return HostSyntaxException.of(Octets.of(source), from, hostTo, host.get(), index);
    }

    private static String words(Reason reason, int index, HostSyntaxException cause) {
        return switch (reason) {
            case UNCLOSED_IP_LITERAL -> "has '[' at index " + index + " and no ']' to close it";
            case AFTER_IP_LITERAL -> "has a character at index " + index + " after the IPv6 address's ']', where only "
                    + "':' and a port may follow";
            case UNBRACKETED_IPV6 -> "has a second ':' at index " + index + ", and a host holds ':' only as an IPv6 "
                    + "address, written in brackets, as in \"[2001:db8::1]:443\"";
            case HOST, HOST_TOO_LONG -> cause.reason() == HostSyntaxException.Reason.EMPTY ? "has no host"
                    : "has a host that " + cause.detail() + (index < 0 ? "" : ", refused at index " + index);
            case MISSING_PORT -> "has no port at index " + index + ", and a port is required";
            case PORT -> "has a character at index " + index + " in the port, which is digits only";
            case PORT_RANGE -> "has a port at index " + index + " above 65535 (RFC 6335 §6)";
        };
    }

    private HostPortSyntaxException(Reason reason, int index, String detail, HostSyntaxException cause) {
        super("the text " + detail, cause);
        this.reason = reason;
        this.index = index;
        this.detail = detail;
    }

    /** Why the text was refused. */
    public Reason reason() {
        return reason;
    }

    /** The index, from 0, the {@link Reason} names, or -1 where it names none. */
    public int index() {
        return index;
    }

    /**
     * What is wrong, for a person, as a predicate on the text that holds nothing of it: {@code has a character at
     * index 13 in the port, which is digits only}. Where the host is refused it carries
     * {@link HostSyntaxException#detail()}. Its words may change; it is not the contract and not a format to parse.
     */
    public String detail() {
        return detail;
    }
}
