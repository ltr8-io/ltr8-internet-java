package io.ltr8.internet;

import java.util.Objects;

/**
 * Thrown when text is not a URI-reference (RFC 3986) or an IRI-reference (RFC 3987) under the grammar asked for.
 * {@link #reason()} and {@link #index()} say what was wrong and where, and are the same in every port of this
 * library; {@link #detail()} and the message are for reading, and may change.
 *
 * <p><b>The order a reference is judged in</b>, which decides the reason where text breaks two rules: under the URI
 * grammar, {@code NON_ASCII} before anything else; then, under {@code refuseRelative}, {@code MISSING_SCHEME}; then the
 * components from the left, each wholly before the next -- the authority (userinfo, host, port), the path, the query,
 * the fragment, which under {@code refuseFragment} is {@code FRAGMENT} before its characters are judged. The
 * delimiters are found first and each component's characters judged over its span, so a refusal in one component is
 * reported whatever follows it.
 *
 * <p>An index counts UTF-16 units into the sequence given, and from its start where a range of it was read; read
 * from octets, it counts octets.
 */
public final class IriSyntaxException extends IriReferenceParserException {

    /**
     * What was wrong with the text, with the index each reports. A minor version may add a reason; a caller that matches
     * every reason keeps a default arm. A new kind of refusal, a subtype {@link IriReferenceParserException} permits, is a
     * change a caller sees: it breaks a switch over the kinds with no {@code default}.
     */
    public enum Reason {

        /**
         * Under the URI grammar, a character beyond US-ASCII, which RFC 3986 §2 admits nowhere; judged before any
         * other reason, the index is the first such character.
         */
        NON_ASCII,

        /**
         * An ASCII character the component it stands in may not hold, a {@code %} apart; the index is that
         * character.
         */
        CHARACTER,

        /** A {@code %} not followed by two hexadecimal digits in its component; the index is the {@code %}. */
        PERCENT_ENCODING,

        /**
         * Under the IRI grammar, a private-use character ({@code iprivate}) outside the query, which RFC 3987 §2.2
         * admits only there; the index is that character.
         */
        PRIVATE_USE,

        /**
         * Under the IRI grammar, a character beyond US-ASCII that is neither {@code ucschar} nor {@code iprivate} --
         * a noncharacter, a surrogate standing alone, a control; the index is that character.
         */
        NOT_UCSCHAR,

        /** A {@code [} opening an IP literal with no {@code ]} in the authority; the index is the {@code [}. */
        UNCLOSED_IP_LITERAL,

        /** A character other than {@code :} after an IP literal's {@code ]}; the index is that character. */
        AFTER_IP_LITERAL,

        /**
         * An IP literal that is not RFC 4291 §2.2's IPv6 address and does not begin {@code v}; the index is the
         * literal's first character, after the {@code [}.
         */
        IPV6_ADDRESS,

        /**
         * An IP literal beginning {@code v} or {@code V} that is not RFC 3986 §3.2.2's {@code IPvFuture}; the index is
         * the literal's first character, after the {@code [}.
         */
        IP_FUTURE,

        /** A port holding other than digits; the index is the first character that is not one. */
        PORT,

        /**
         * A reference with neither scheme nor authority whose first path segment holds a {@code :}, which RFC 3986
         * §4.2 refuses so that it cannot read as a scheme; the index is the {@code :}.
         */
        COLON_IN_FIRST_SEGMENT,

        /**
         * Under {@code refuseRelative}, the reference has no scheme; the index is the text's start, 0 where the whole
         * text was read, as an absence has no place of its own.
         */
        MISSING_SCHEME,

        /**
         * Under {@code refuseFragment}, the reference has a fragment, an empty one included; the index is the first
         * {@code #}.
         */
        FRAGMENT
    }

    private final Reason reason;
    private final int index;
    private final String detail;

    /**
     * What is wrong with {@code text} over {@code [from, to)}, which a read under {@code grammar} refused with
     * {@code reason} at {@code index}, as {@link #detail()} words it: for a refusal function, which is handed the
     * reason and the index alone. A sequence a read of octets handed it is read as those octets.
     *
     * @throws IllegalArgumentException if a read under the grammar does not refuse the text so
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if an argument is null
     */
    public static String detail(CharSequence text, int from, int to, Iri.Grammar grammar, Reason reason, int index) {
        return IriGrammar.detail(Octets.source(text), from, to, Objects.requireNonNull(grammar, "grammar"),
                Objects.requireNonNull(reason, "reason"), index);
    }

    /** The exception a read under {@code grammar} throws for the refusal of {@code text} over {@code [from, to)}. */
    static IriSyntaxException of(CharSequence text, int from, int to, Iri.Grammar grammar, Reason reason, int index) {
        return new IriSyntaxException(reason, index,
                IriGrammar.detail(Octets.source(text), from, to, grammar, reason, index));
    }

    private IriSyntaxException(Reason reason, int index, String detail) {
        super("the text " + detail);
        this.reason = reason;
        this.index = index;
        this.detail = detail;
    }

    /** Why the text was refused. */
    public Reason reason() {
        return reason;
    }

    /** The index, from 0, the {@link Reason} names. */
    public int index() {
        return index;
    }

    /**
     * What is wrong, for a person, as a predicate on the text that holds nothing of it, so a caller can lead with its
     * own subject: {@code has a character at index 8 that a URI may not hold in the host}. Its words may change; it
     * is not the contract and not a format to parse.
     */
    public String detail() {
        return detail;
    }
}
