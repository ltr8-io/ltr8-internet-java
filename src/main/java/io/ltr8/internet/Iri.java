package io.ltr8.internet;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Optional;

/**
 * A URI-reference (RFC 3986 §4.1) or IRI-reference (RFC 3987 §2.2), held as the text it was written as and split into
 * its components, each the substring the text holds. Every instance a read returns is a reference the grammar it was
 * read under admits; the canonical constructor, which a record cannot hide, checks only that no component is null,
 * so a value from elsewhere is judged by reading its text.
 *
 * <p>Two values are equal exactly when their texts are: the components are a function of the text, and the
 * comparison RFC 3986 §6.2.1 calls simple string comparison is the one every rule built on this needs. A
 * component is absent when the text has no delimiter for it, and present but empty when it has the delimiter and
 * nothing after it -- {@code a:?} has an empty query and {@code a:} none, which RFC 3986 §5.3 says are different.
 *
 * <p>{@link IriFormat} reads a reference under one grammar and writes it: {@link IriFormat#STANDARD} reads an
 * IRI-reference, and {@link IriFormat.Builder#grammar} sets {@link Grammar#URI} for a URI-reference. Text to read is
 * any {@link CharSequence}, read in place, a range of one, or a range of octets. It must not change during a call,
 * and only the value, which holds the text as a {@code String}, outlives the call: a whole {@code String} is held as
 * itself.
 *
 * @param text      the reference as written
 * @param scheme    the scheme, without its {@code :}
 * @param authority the authority, present exactly when the text has {@code //} where the hierarchical part begins
 * @param path      the path, which every reference has and which may be empty
 * @param query     the query, without its {@code ?}
 * @param fragment  the fragment, without its {@code #}
 */
public record Iri(String text, Optional<String> scheme, Optional<Authority> authority, String path,
                      Optional<String> query, Optional<String> fragment) {

    /** Which RFC's grammar a reference is read under. */
    public enum Grammar {
        /** RFC 3986's {@code URI-reference}: US-ASCII throughout. */
        URI,
        /**
         * RFC 3987's {@code IRI-reference}: {@code ucschar} wherever {@code unreserved} stands, {@code iprivate} in
         * the query.
         */
        IRI
    }

    private static final String HEX_DIGITS = "0123456789ABCDEF";

    /** The value function of {@link IriFormat#readIri(CharSequence)}, which a read builds directly. */
    static final IriValue<Iri> NEW = Iri::of;

    public Iri {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(scheme, "scheme");
        Objects.requireNonNull(authority, "authority");
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(query, "query");
        Objects.requireNonNull(fragment, "fragment");
    }

    /**
     * The reference {@code text} is over {@code [from, to)}, split at the boundaries {@link IriValue#of} receives:
     * the value function a caller gives {@link IriFormat#readValue(CharSequence, IriValue)} to build an {@code Iri}.
     * Like the canonical constructor it trusts what it is given, so the boundaries must be ones a read found.
     *
     * @throws IndexOutOfBoundsException if a component's range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static Iri of(CharSequence text, int from, int to, int schemeEnd, int userinfoEnd, int hostFrom,
            int hostTo, Host.Kind hostKind, int portAt, int pathFrom, int queryAt, int fragmentAt) {
        return build(Octets.source(Objects.requireNonNull(text, "text")), from, to, schemeEnd, userinfoEnd, hostFrom,
                hostTo, hostKind, portAt, pathFrom, queryAt, fragmentAt);
    }

    static Iri build(Object text, int from, int to, int schemeEnd, int userinfoEnd, int hostFrom, int hostTo,
            Host.Kind hostKind, int portAt, int pathFrom, int queryAt, int fragmentAt) {
        int pathEnd = queryAt >= 0 ? queryAt : fragmentAt >= 0 ? fragmentAt : to;
        Optional<Authority> authority = Optional.empty();
        if (hostFrom >= 0) {
            int authorityFrom = (schemeEnd >= 0 ? schemeEnd + 1 : from) + 2;
            authority = Optional.of(new Authority(
                    userinfoEnd >= 0 ? Optional.of(Octets.string(text, authorityFrom, userinfoEnd)) : Optional.empty(),
                    new Host(hostKind, Octets.string(text, hostFrom, hostTo)),
                    portAt >= 0 ? Optional.of(Octets.string(text, portAt + 1, pathFrom)) : Optional.empty()));
        }
        return new Iri(Octets.string(text, from, to),
                schemeEnd >= 0 ? Optional.of(Octets.string(text, from, schemeEnd)) : Optional.empty(), authority,
                Octets.string(text, pathFrom, pathEnd),
                queryAt >= 0 ? Optional.of(Octets.string(text, queryAt + 1, fragmentAt >= 0 ? fragmentAt : to))
                        : Optional.empty(),
                fragmentAt >= 0 ? Optional.of(Octets.string(text, fragmentAt + 1, to)) : Optional.empty());
    }

    /** A builder of the engine of an {@link IriFormat} of URI-references (RFC 3986). */
    static IriReferenceParser.Builder uriParser() {
        return new IriReferenceParser.Builder(Grammar.URI);
    }

    /** A builder of the engine of an {@link IriFormat} of IRI-references (RFC 3987). */
    static IriReferenceParser.Builder iriParser() {
        return new IriReferenceParser.Builder(Grammar.IRI);
    }

    /** Whether this is a relative reference (RFC 3986 §4.2): one with no scheme. */
    public boolean isRelative() {
        return scheme.isEmpty();
    }

    /**
     * This reference as a {@code java.net.URI}, for an API that takes one. {@code URI} implements RFC 2396, which
     * cannot hold some references RFC 3986 admits ({@code https://}, {@code a:}, an IPvFuture literal), and refuses
     * the characters {@link Character#isSpaceChar} names, a few of which are {@code ucschar} (U+00A0, U+2000 to
     * U+200A, U+2028, U+3000 and their kin): those are percent-encoded as UTF-8, and the {@code URI}'s
     * {@link URI#toString()} is otherwise this text. A reference read under {@link Grammar#URI} is US-ASCII, so its
     * text is given to {@code URI} unchanged.
     *
     * <p>It judges nothing of this reference, which a format admitted when it read it, and takes no format: no
     * {@code maxLength} applies. An {@code Iri} longer than a format's {@code maxLength} exists only where a format of
     * a larger maximum read it, and its {@code URI} does not come back through the narrower format by
     * {@link #fromJavaUri(URI, IriFormat)}, which refuses it as that format refuses any text of its length.
     *
     * @throws JavaUriConversionException if {@code java.net.URI} cannot hold this reference
     */
    public URI toJavaUri() {
        try {
            return new URI(javaUriText(text));
        } catch (URISyntaxException e) {
            throw new JavaUriConversionException(e);
        }
    }

    /**
     * {@link #toJavaUri()}, empty where {@code java.net.URI} cannot hold this reference. {@code java.net.URI} judges
     * that alone and answers only by throwing, so this catches its {@code URISyntaxException}, though it builds no
     * exception of its own.
     */
    public Optional<URI> tryToJavaUri() {
        try {
            return Optional.of(new URI(javaUriText(text)));
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
    }

    /**
     * The reference {@code uri} holds, as {@code format} reads it: {@code format}'s {@link IriFormat#readIri} of
     * {@code uri}'s {@link URI#toString()}, so that the format's grammar, its options and its refusals apply, as to any
     * text it reads. Where it admits the text, the {@code Iri}'s {@link #toJavaUri()} is a {@code URI} equal to
     * {@code uri}, but in one case.
     *
     * <p>That case is a {@code URI} with no scheme whose path's first segment holds a colon, as
     * {@link URI#relativize} gives ({@code http://h/} relativizing {@code http://h/a:b} is {@code a:b}): its text
     * read as written is a reference of the scheme {@code a}, another reference. RFC 3986 §4.2 writes a relative-path
     * reference whose first segment holds a colon with {@code ./} before it, and so it is read: the {@code Iri} is
     * {@code ./a:b}, the relative reference {@code uri} was, and its {@code toJavaUri()} is the {@code URI}
     * {@code ./a:b}, which {@code URI.equals} holds apart from {@code uri}. By RFC 3986 §5.2 the two resolve to one
     * target against every base, since the {@code ./} is removed there as a dot segment. {@link URI#resolve} agrees
     * against every hierarchical base with a scheme ({@code http://h/x/}, {@code file:/p}), but not against an opaque
     * base ({@code urn:x}), against which it answers each reference unchanged, nor against some relative ones
     * ({@code a}, the empty {@code URI}).
     *
     * <p>It is a read of that text, and bounded as one: a text longer than the format's {@link IriFormat#maxLength()}
     * is refused, as {@link IriFormat#readIri} refuses it. The {@code ./} added is part of the text read. It counts
     * toward {@code maxLength}, so that such a {@code URI} of 8,191 code points is refused under
     * {@link IriFormat#STANDARD}, whose maximum is 8,192. A refusal's index, and the text a caller's
     * {@link IriFormat.ReadRefusal} is handed, are of the text with it: {@code é:x} under {@link Grammar#URI} is
     * refused as {@code NON_ASCII} at 2, the index in {@code ./é:x}. So a {@code URI} from the {@code toJavaUri()} of
     * an {@code Iri} that a format of a larger maximum read is refused by a format of a smaller one.
     *
     * <p>{@code URI.equals} holds a character beyond US-ASCII and its escaped octets apart, so the percent-encoding
     * {@link URI#toASCIIString()} gives reads back to another {@code URI}: one holding such a character has no text
     * under {@link Grammar#URI}, and is refused there. For the same reason an escaped octet stays escaped, and is not
     * escaped again. RFC 2396, which {@code URI} implements, admits what RFC 3986 does not: a host's zone identifier
     * ({@code http://[fe80::1%eth0]/}), a port that is not digits ({@code http://a:b/}) and a bracket in the query,
     * which every format refuses.
     *
     * @throws RuntimeException what {@code format}'s {@link IriFormat.ReadRefusal} answers, by default an
     *         {@link IriSyntaxException} or an {@link IriConstraintException}, where the format refuses the text
     * @throws NullPointerException if {@code uri} or {@code format} is null
     */
    public static Iri fromJavaUri(URI uri, IriFormat format) {
        Objects.requireNonNull(format, "format");
        return format.readIri(referenceText(Objects.requireNonNull(uri, "uri")));
    }

    /**
     * {@link #fromJavaUri(URI, IriFormat)}, empty where {@code format} refuses the text {@code uri} holds, one longer
     * than its {@link IriFormat#maxLength()} among them; the refusal is not called.
     *
     * @throws NullPointerException if {@code uri} or {@code format} is null
     */
    public static Optional<Iri> tryFromJavaUri(URI uri, IriFormat format) {
        Objects.requireNonNull(format, "format");
        return format.tryReadIri(referenceText(Objects.requireNonNull(uri, "uri")));
    }

    /**
     * {@code uri}'s text as a reference: as written, but with {@code ./} before a path with no scheme whose first
     * segment holds a colon, which {@code URI} holds as a relative path and its text would name as a scheme.
     */
    private static String referenceText(URI uri) {
        String text = uri.toString();
        if (uri.getScheme() == null) {
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (c == ':') {
                    return "./" + text;
                }
                if (c == '/' || c == '?' || c == '#') {
                    break;
                }
            }
        }
        return text;
    }

    private static String javaUriText(String text) {
        StringBuilder out = null;
        int copied = 0;
        int i = 0;
        while (i < text.length()) {
            int c = text.codePointAt(i);
            int next = i + Character.charCount(c);
            if (c > 0x7F && Character.isSpaceChar(c)) {
                if (out == null) {
                    out = new StringBuilder(text.length() + 16);
                }
                out.append(text, copied, i);
                for (byte b : Character.toString(c).getBytes(StandardCharsets.UTF_8)) {
                    out.append('%').append(HEX_DIGITS.charAt((b >> 4) & 0xF)).append(HEX_DIGITS.charAt(b & 0xF));
                }
                copied = next;
            }
            i = next;
        }
        return out == null ? text : out.append(text, copied, text.length()).toString();
    }

    /**
     * Whether {@code codePoint} is RFC 3987 §2.2's {@code ucschar}: a character beyond US-ASCII an IRI may hold as
     * itself outside its query.
     */
    public static boolean isUcschar(int codePoint) {
        return IriGrammar.isUcschar(codePoint);
    }

    /** The text as written. */
    @Override
    public String toString() {
        return text;
    }

    /** Equal exactly when the texts are, the components being a function of the text. */
    @Override
    public boolean equals(Object other) {
        return other instanceof Iri iri && text.equals(iri.text);
    }

    @Override
    public int hashCode() {
        return text.hashCode();
    }

    /**
     * RFC 3986 §3.2's authority, each part as written.
     *
     * @param userinfo the userinfo, without its {@code @}
     * @param host     the host, which may be an empty registered name
     * @param port     the port, without its {@code :}; present and empty for {@code http://a:/}, which RFC 3986
     *                 admits
     */
    public record Authority(Optional<String> userinfo, Host host, Optional<String> port) {

        public Authority {
            Objects.requireNonNull(userinfo, "userinfo");
            Objects.requireNonNull(host, "host");
            Objects.requireNonNull(port, "port");
        }
    }

    /**
     * RFC 3986 §3.2.2's host. A registered name is judged as {@code reg-name} is, and not as a host name, so
     * {@code a_b.example} is one though {@link HostFormat} refuses it; {@link HostNameFormat} judges {@link #text()}
     * as a host name where a caller needs one.
     *
     * @param kind which of the four forms it is
     * @param text the host as written, an IP literal without its brackets
     */
    public record Host(Kind kind, String text) {

        /** The forms of §3.2.2, tried in its order: an IP literal, then IPv4, then a registered name. */
        public enum Kind {
            /** A registered name -- RFC 3987's {@code ireg-name} under the IRI grammar. */
            REG_NAME,
            /** A dotted-decimal IPv4 address. */
            IPV4,
            /** An IPv6 address in brackets. */
            IPV6,
            /** An IPvFuture literal in brackets. */
            IP_FUTURE
        }

        public Host {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(text, "text");
        }
    }
}
