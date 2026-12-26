/**
 * Native recognizers for the text forms of network identifiers, each to its RFC and none delegated to the JDK.
 *
 * <ul>
 *   <li>{@link io.ltr8.internet.Iri} -- RFC 3986 URI-references and RFC 3987 IRI-references, to the JDK's {@code
 *       java.net.URI} where it can hold one and from one the grammar admits, and {@link
 *       io.ltr8.internet.IriFormat}, which may require a scheme, admit only some schemes or refuse a fragment.</li>
 *   <li>{@link io.ltr8.internet.InternetAddress} -- RFC 3986's IPv4 and RFC 4291's IPv6 text forms, to the JDK's
 *       {@code Inet4Address} and {@code Inet6Address} and back, and {@link io.ltr8.internet.Inet4AddressFormat} and
 *       {@link io.ltr8.internet.Inet6AddressFormat}, which admit only the addresses within or outside the networks
 *       they are given.</li>
 *   <li>{@link io.ltr8.internet.CidrNetwork} -- CIDR networks, one type per family, with containment and the host-bits
 *       rule, and {@link io.ltr8.internet.CidrInet4NetworkFormat} and {@link io.ltr8.internet.CidrInet6NetworkFormat},
 *       which add prefix-length bounds and networks.</li>
 *   <li>{@link io.ltr8.internet.MacAddress} -- RFC 9542's EUI-48 and EUI-64 text forms, and
 *       {@link io.ltr8.internet.MacAddressFormat}, of one width.</li>
 *   <li>{@link io.ltr8.internet.HostName} -- a domain name in either label form, judged by IDNA2008, and
 *       {@link io.ltr8.internet.HostNameFormat}, which may refuse an internationalized one.</li>
 *   <li>{@link io.ltr8.internet.Idna} -- IDNA2008 over a label of a domain name: RFC 5892's derived property and
 *       contextual rules, RFC 5893's Bidi rule and RFC 3492's Punycode.</li>
 *   <li>{@link io.ltr8.internet.Host} -- a host name or an IPv4 or IPv6 address, RFC 3987's {@code ihost} with a DNS
 *       name, and {@link io.ltr8.internet.HostFormat}.</li>
 *   <li>{@link io.ltr8.internet.HostPort} -- a host and an optional port, RFC 3986's {@code host [":" port]} with
 *       the host a {@link io.ltr8.internet.Host}, and {@link io.ltr8.internet.HostPortFormat}, which may require a
 *       port or bound it.</li>
 *   <li>{@link io.ltr8.internet.Mailbox} -- RFC 5321's {@code Mailbox} with a {@code Dot-string} local part, its domain
 *       a {@link io.ltr8.internet.HostName} written in ASCII, and {@link io.ltr8.internet.MailboxFormat}, which may
 *       admit any {@code dot-atom-text} as the domain, as RFC 5322's {@code addr-spec} does, and RFC 6531's characters
 *       beyond US-ASCII.</li>
 *   <li>{@link io.ltr8.internet.UriTemplate} -- RFC 6570's URI Templates, read at every level and expanded, and
 *       {@link io.ltr8.internet.UriTemplateFormat}, which may refuse a template above a level.</li>
 * </ul>
 *
 * <p><b>Each type has a format, which reads it and writes it under one set of options</b>:
 * {@link io.ltr8.internet.MacAddressFormat}, {@link io.ltr8.internet.Inet4AddressFormat},
 * {@link io.ltr8.internet.Inet6AddressFormat}, {@link io.ltr8.internet.CidrInet4NetworkFormat},
 * {@link io.ltr8.internet.CidrInet6NetworkFormat}, {@link io.ltr8.internet.HostNameFormat},
 * {@link io.ltr8.internet.HostFormat}, {@link io.ltr8.internet.HostPortFormat}, {@link io.ltr8.internet.MailboxFormat},
 * {@link io.ltr8.internet.IriFormat} and {@link io.ltr8.internet.UriTemplateFormat}. A format is made by its builder,
 * and its {@code STANDARD} is the format of no option set. Its reads answer the library's value, a caller's value
 * function's, or the text as given, and refuse through the refusal it was built with; its writes append the text its
 * read gives back as the same value, and refuse where that read would refuse it.
 *
 * <p>Every one exists because the JDK's answer is a different grammar: {@code java.net.URI} implements RFC 2396
 * and cannot hold a host beyond US-ASCII, and {@code java.net.InetAddress}'s literal parsing admits leading zeros,
 * short forms and bare integers. JDK types are where values may be held, never what judges text.
 *
 * <h2>Refusals</h2>
 *
 * <p>Text that is not of a format is refused by an exception carrying a {@code reason()} code and an
 * {@code index()}, the same in every port of this library; a value of the format that lies outside a format's
 * options by a constraint exception, another type, naming the option. These are what a format's default refusal
 * throws. Each throwing read has forms that do not throw, {@code tryRead} and {@code isValid}, which build no
 * exception to answer. A type's two kinds share a sealed base, such as {@link io.ltr8.internet.HostParserException},
 * which a caller catches and switches over with no {@code default}; an EUI, refused by its syntax alone, has none.
 *
 * <p>A format throws what its refusals answer: its builder takes a {@code ReadRefusal} and a {@code WriteRefusal},
 * which answer the exception to throw from the reason and index, or the constraint, so that the caller owns its type
 * and its wording. A read's value function, given at the read, makes what the read returns from the text's range or
 * numbers. A format built without refusals throws the library's exceptions.
 *
 * <p>A refusal holds nothing of the text, and is safe to log: its message states the reason, the index and a length
 * or bound, and neither it, an accessor nor a cause holds a character of the text or a value read from it. A caller
 * that would show the text quotes it itself, with {@code io.ltr8.unicode.units.Quote}.
 *
 * <h2>URIs and IRIs</h2>
 *
 * <p>{@link io.ltr8.internet.IriFormat#readIri(CharSequence)} decides whether text is an RFC 3986 URI-reference or an
 * RFC 3987 IRI-reference and splits it into scheme, authority (userinfo, host, port), path, query and fragment, each
 * exactly as written.
 *
 * <p><b>The grammar is implemented here, not delegated.</b> {@code java.net.URI} implements RFC 2396 as amended by
 * RFC 2732, not RFC 3986: it refuses references RFC 3986 admits ({@code https://} with an empty host, {@code a:} with
 * an empty path, an IPvFuture literal) and admits one it refuses ({@code http://a:b/}, whose port is not digits), and
 * it cannot hold a host beyond US-ASCII at all. Wrapping it would make "is this a URI" a question about the JDK.
 *
 * <p><b>What is recognised is exactly RFC 3986 Appendix A's {@code URI-reference}</b>, and under {@link
 * io.ltr8.internet.Iri.Grammar#IRI} RFC 3987 §2.2's {@code IRI-reference}: the same productions with {@code
 * ucschar} admitted wherever {@code unreserved} is, and {@code iprivate} in the query. An IP literal stays US-ASCII
 * in both, as RFC 3987 leaves it. ABNF literals are case-insensitive, so the {@code v} of an IPvFuture literal may be
 * written {@code V}.
 *
 * <p><b>Nothing is rewritten.</b> No component is resolved against a base, normalised, case-folded or
 * percent-decoded; a component is the substring the text holds, and two references are equal exactly when their
 * texts are -- RFC 3986 §6.2.1's simple string comparison. A caller that wants a comparison ladder rung higher
 * builds it on the components. RFC 3987 §4's bidirectional-text rules are a SHOULD and are not checked.
 */
package io.ltr8.internet;
