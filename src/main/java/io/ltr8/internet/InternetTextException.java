package io.ltr8.internet;

/**
 * Thrown by a write of {@link EuiFormat}, {@link Ipv6AddressFormat}, {@link Ipv4NetworkFormat},
 * {@link Ipv6NetworkFormat}, {@link HostFormat} and {@link HostPortFormat}, through its write refusal's
 * {@code unwritable} by default, and by {@link Idna#writePunycode}, when the form has no text for the value: the value
 * is a Java one, parts a write is handed, or a text, which hold what the form cannot spell, and it is refused rather
 * than written as text a read would refuse or read to another value. {@link #reason()} says what is wrong with the
 * value, and is the same in every format that can meet it. The message says it too, and holds nothing of the value; it
 * is for reading, and may change.
 *
 * <p>Refusals are not meant to be serialized; no serialized form is kept between versions.
 */
public final class InternetTextException extends IllegalArgumentException {

    /**
     * What is wrong with the value, in the order a value is judged. A minor version may add a reason; a caller that
     * matches every reason keeps a default arm.
     */
    public enum Reason {

        /**
         * An IPv6 address with a scope id or a scoped interface, which RFC 4291's text has no place for: refused by
         * {@link Ipv6AddressFormat}, {@link HostFormat} and {@link HostPortFormat} alike.
         */
        SCOPED_ADDRESS,

        /**
         * An EUI of other than the format's width: octets of another length than its, or a number with a bit set above
         * 48 bits in an EUI-48 format.
         */
        EUI_WIDTH,

        /** A prefix length outside 0 to the family's width, 32 for IPv4 and 128 for IPv6. */
        PREFIX_LENGTH,

        /** A port outside 0 to 65535 that is not -1, which a write by parts is handed for no port. */
        PORT,

        /**
         * A text holding a lone surrogate, refused by {@link Idna#writePunycode}: its Punycode decodes to the
         * surrogate, which {@link Idna#readPunycode} refuses, and a write gives no text its own read refuses.
         */
        CODE_POINT
    }

    private final Reason reason;

    InternetTextException(Reason reason) {
        super("the value has no text of the form: " + switch (reason) {
            case SCOPED_ADDRESS -> "it is an IPv6 address with a scope, which RFC 4291's text has no place for";
            case EUI_WIDTH -> "it is an EUI of another width than the format's";
            case PREFIX_LENGTH -> "its prefix length is outside 0 to the width of its family's address";
            case PORT -> "its port is outside 0 to 65535, and not -1, which is no port";
            case CODE_POINT -> "it holds a lone surrogate, which a read of Punycode refuses";
        });
        this.reason = reason;
    }

    /** What is wrong with the value. */
    public Reason reason() {
        return reason;
    }
}
