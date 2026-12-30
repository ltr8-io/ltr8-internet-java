package io.ltr8.internet;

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

    /**
     * What is wrong with {@code text} over {@code [from, to)}, which a read of a format without {@code refuseIdn}
     * refused with {@code reason} at {@code index}, as {@link #detail()} words it: for a refusal function, which is
     * handed the reason and the index alone. A sequence a read of octets handed it is read as those octets. Given a
     * refusal of a format with {@code refuseIdn}, it throws an {@link IllegalArgumentException} where the read without
     * the option admits the text or refuses it elsewhere, and words a cause that is not the format's where it refuses
     * the text at the same index for another cause; such a refusal is worded by
     * {@link #detail(CharSequence, int, int, boolean, Reason, int)}.
     *
     * @throws IllegalArgumentException if such a read does not refuse the text so
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code reason} is null
     */
    public static String detail(CharSequence text, int from, int to, Reason reason, int index) {
        return detail(text, from, to, false, reason, index);
    }

    /**
     * What is wrong with {@code text} over {@code [from, to)}, which a read of a format whose {@code refuseIdn} is
     * {@code refuseIdn} refused with {@code reason} at {@code index}, as {@link #detail()} words it. The option is
     * given since a host is refused for {@link Reason#HOST} with it and without it, at one index for two causes.
     *
     * @throws IllegalArgumentException if such a read does not refuse the text so
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code reason} is null
     */
    public static String detail(CharSequence text, int from, int to, boolean refuseIdn, Reason reason, int index) {
        Object source = Octets.source(text);
        check(source, from, to, refuseIdn, reason, index);
        return words(reason, index, hostCause(source, from, to, refuseIdn, reason, index));
    }

    /**
     * The exception a read throws for the refusal of {@code text} over {@code [from, to)}, by a format whose
     * {@code refuseIdn} is {@code refuseIdn}.
     */
    static HostPortSyntaxException of(CharSequence text, int from, int to, boolean refuseIdn, Reason reason,
            int index) {
        Object source = Octets.source(text);
        HostSyntaxException cause = hostCause(source, from, to, refuseIdn, reason, index);
        return new HostPortSyntaxException(reason, index, words(reason, index, cause), cause);
    }

    private static void check(Object source, int from, int to, boolean refuseIdn, Reason reason, int index) {
        Octets.checkRange(source, from, to);
        Object[] refused = new Object[2];
        // refuseNoPort gives its reason alone, and adds it to the reading without it, moving no other.
        HostPortParser parser = refuseIdn ? reason == Reason.MISSING_PORT ? HostPortParser.REFUSE_BOTH
                : HostPortParser.REFUSE_IDN : reason == Reason.MISSING_PORT ? HostPortParser.REFUSE_NO_PORT
                : HostPortParser.ANY;
        parser.read(source, from, to, HostPortParser.ADMITTED, HostPortRefusal.<Boolean>of(
                (text, f, t, r, i) -> {
                    refused[0] = r;
                    refused[1] = i;
                    return Boolean.FALSE;
                }, (text, f, t, constraint, port) -> {
                    throw new IllegalStateException("a parser with no option refused " + constraint);
                }));
        if (refused[0] != reason || !Integer.valueOf(index).equals(refused[1])) {
            throw new IllegalArgumentException("the text is not refused as " + reason + " at index " + index);
        }
    }

    /**
     * The host's own refusal, for a reason of the host, judged with the format's {@code refuseIdn}: the host runs from
     * the start to the delimiters' end.
     */
    private static HostSyntaxException hostCause(Object source, int from, int to, boolean refuseIdn, Reason reason,
            int index) {
        if (reason != Reason.HOST && reason != Reason.HOST_TOO_LONG) {
            return null;
        }
        int hostTo = HostPortParser.hostEnd(HostPortParser.delimiters(source, from, to));
        long judged = HostGrammar.judge(source, from, hostTo, refuseIdn);
        return HostSyntaxException.of(Octets.of(source), from, hostTo, HostName.REASONS[HostName.reason(judged)],
                index);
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
