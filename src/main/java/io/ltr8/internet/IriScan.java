package io.ltr8.internet;

import static io.ltr8.internet.IriGrammar.ACCEPTED;
import static io.ltr8.internet.IriGrammar.ADMITTED_HIGH;
import static io.ltr8.internet.IriGrammar.ADMITTED_LOW;
import static io.ltr8.internet.IriGrammar.FRAGMENT;
import static io.ltr8.internet.IriGrammar.HOST;
import static io.ltr8.internet.IriGrammar.IPV6;
import static io.ltr8.internet.IriGrammar.KINDS;
import static io.ltr8.internet.IriGrammar.PATH;
import static io.ltr8.internet.IriGrammar.QUERY;
import static io.ltr8.internet.IriGrammar.REASONS;
import static io.ltr8.internet.IriGrammar.SUB_DELIMS;
import static io.ltr8.internet.IriGrammar.USERINFO;
import static io.ltr8.internet.IriGrammar.WORDS;
import static io.ltr8.internet.IriGrammar.index;
import static io.ltr8.internet.IriGrammar.isAlpha;
import static io.ltr8.internet.IriGrammar.isDigit;
import static io.ltr8.internet.IriGrammar.isHex;
import static io.ltr8.internet.IriGrammar.isIprivate;
import static io.ltr8.internet.IriGrammar.isSchemeChar;
import static io.ltr8.internet.IriGrammar.isUcschar;
import static io.ltr8.internet.IriGrammar.isUnreserved;
import static io.ltr8.internet.IriGrammar.reason;
import static io.ltr8.internet.IriGrammar.refusal;

import io.ltr8.internet.IriConstraintException.Constraint;
import io.ltr8.internet.IriSyntaxException.Reason;

/**
 * {@link IriGrammar}'s one pass over a reference, written once. As written it reads a window through the window's
 * interface, a call at every unit that the JIT resolves by the receiver types the call has seen. It is also the
 * template of the copies that read one type each, {@code IriScanString}, {@code IriScanSequence},
 * {@code IriScanOctets} and {@code IriScanBuffer}, which the build's {@code generateIriScans} writes from this file
 * by naming that type where this names the interface: so the interface's name stands here only as the type of
 * {@code text} and before a read, and nowhere else.
 *
 * <p>Every read is a static call on the reader of the type, with the text its first argument: {@code unit} below 0x80
 * is ASCII, read with no decoding, and a unit from 0x80 is decoded by {@code codePointAt} and stepped past by
 * {@code next}, both within {@code end}, the end of the text read. Indices are the text's own, so a refusal's index is
 * into it.
 */
final class IriScan {

    private IriScan() {
    }

    /** {@link IriGrammar#read}, over {@code [from, to)} of {@code text}. */
    @SuppressWarnings("unchecked")
    static <T> T read(Input text, int from, int to, IriReferenceParser<?> parser, Object value, Object refusal) {
        boolean iri = parser.grammar() == Iri.Grammar.IRI;
        int fragmentAt = Input.indexOf(text, '#', from, to);
        int afterQuery = fragmentAt < 0 ? to : fragmentAt;
        int queryAt = Input.indexOf(text, '?', from, afterQuery);
        int hierEnd = queryAt >= 0 ? queryAt : afterQuery;

        int schemeEnd = schemeEnd(text, from, hierEnd);
        int at = schemeEnd < 0 ? from : schemeEnd + 1;

        int userinfoEnd = -1;
        int hostFrom = -1;
        int hostTo = -1;
        int portAt = -1;
        Iri.Host.Kind kind = null;
        if (at + 2 <= to && Input.unit(text, at) == '/' && Input.unit(text, at + 1) == '/') {
            int authorityFrom = at + 2;
            int authorityEnd = Input.indexOf(text, '/', authorityFrom, hierEnd);
            if (authorityEnd < 0) {
                authorityEnd = hierEnd;
            }
            int hostStart = authorityFrom;
            int atSign = Input.indexOf(text, '@', authorityFrom, authorityEnd);
            if (atSign >= 0) {
                long refused = characters(text, authorityFrom, atSign, to, iri, USERINFO);
                if (refused != ACCEPTED) {
                    return refuse(text, from, to, iri, refusal, refused);
                }
                userinfoEnd = atSign;
                hostStart = atSign + 1;
            }
            int hostEnd;
            if (hostStart < authorityEnd && Input.unit(text, hostStart) == '[') {
                int close = Input.indexOf(text, ']', hostStart, authorityEnd);
                if (close < 0) {
                    return refuse(text, from, to, iri, refusal, refusal(Reason.UNCLOSED_IP_LITERAL, hostStart, 0));
                }
                long literal = ipLiteral(text, hostStart + 1, close);
                if (literal >= 0) {
                    return refuse(text, from, to, iri, refusal, literal);
                }
                kind = KINDS[(int) -literal - 1];
                hostFrom = hostStart + 1;
                hostTo = close;
                hostEnd = close + 1;
                if (hostEnd < authorityEnd && Input.unit(text, hostEnd) != ':') {
                    return refuse(text, from, to, iri, refusal, refusal(Reason.AFTER_IP_LITERAL, hostEnd, 0));
                }
            } else {
                int colon = Input.indexOf(text, ':', hostStart, authorityEnd);
                hostEnd = colon >= 0 ? colon : authorityEnd;
                if (AddressGrammar.admitIpv4(Input.text(text), hostStart, hostEnd) >= 0) {
                    kind = Iri.Host.Kind.IPV4;
                } else {
                    long refused = characters(text, hostStart, hostEnd, to, iri, HOST);
                    if (refused != ACCEPTED) {
                        return refuse(text, from, to, iri, refusal, refused);
                    }
                    kind = Iri.Host.Kind.REG_NAME;
                }
                hostFrom = hostStart;
                hostTo = hostEnd;
            }
            if (hostEnd < authorityEnd) {
                portAt = hostEnd;
                for (int i = hostEnd + 1; i < authorityEnd; i++) {
                    if (!isDigit(Input.unit(text, i))) {
                        return refuse(text, from, to, iri, refusal, refusal(Reason.PORT, i, 0));
                    }
                }
            }
            at = authorityEnd;
        }
        int pathFrom = at;
        if (schemeEnd < 0 && hostFrom < 0) {
            int firstSegmentEnd = Input.indexOf(text, '/', pathFrom, hierEnd);
            int colon = Input.indexOf(text, ':', pathFrom, firstSegmentEnd < 0 ? hierEnd : firstSegmentEnd);
            if (colon >= 0) {
                return refuse(text, from, to, iri, refusal, refusal(Reason.COLON_IN_FIRST_SEGMENT, colon, 0));
            }
        }
        long refused = characters(text, pathFrom, hierEnd, to, iri, PATH);
        if (refused == ACCEPTED && queryAt >= 0) {
            refused = characters(text, queryAt + 1, afterQuery, to, iri, QUERY);
        }
        if (refused == ACCEPTED && fragmentAt >= 0) {
            refused = characters(text, fragmentAt + 1, to, to, iri, FRAGMENT);
        }
        if (refused != ACCEPTED) {
            return refuse(text, from, to, iri, refusal, refused);
        }
        if (refusal == WORDS) {
            return null;
        }
        Constraint broken = parser.judge(Input.text(text), from, schemeEnd, fragmentAt >= 0);
        if (broken != null) {
            return refusal instanceof Answer<?> answer ? (T) answer.answer()
                    : ((IriRefusal<T>) refusal).constraint(Octets.of(Input.text(text)), from, to, broken, schemeEnd);
        }
        return value == Iri.NEW
                ? (T) Iri.build(Input.text(text), from, to, schemeEnd, userinfoEnd, hostFrom, hostTo, kind, portAt,
                        pathFrom, queryAt, fragmentAt)
                : ((IriValue<T>) value).of(Octets.of(Input.text(text)), from, to, schemeEnd, userinfoEnd, hostFrom,
                        hostTo, kind, portAt, pathFrom, queryAt, fragmentAt);
    }

    @SuppressWarnings("unchecked")
    private static <T> T refuse(Input text, int from, int to, boolean iri, Object refusal, long refused) {
        if (!iri) {
            // RFC 3986 §2: a URI is US-ASCII throughout, so one character beyond it is said first, wherever it is.
            // Every check of the scan refuses one, so a reference the scan admits needs no pass looking for it.
            for (int i = from; i < to; i++) {
                if (Input.unit(text, i) > 0x7F) {
                    refused = refusal(Reason.NON_ASCII, i, 0);
                    break;
                }
            }
        }
        if (refusal == WORDS) {
            return (T) Long.valueOf(refused);
        }
        return refusal instanceof Answer<?> answer ? (T) answer.answer() : ((IriRefusal<T>) refusal).syntax(
                Octets.of(Input.text(text)), from, to, REASONS[reason(refused)], index(refused));
    }

    /**
     * The index of the {@code :} ending a scheme, or {@code -1} where the text has none: {@code ALPHA *( ALPHA /
     * DIGIT / "+" / "-" / "." )} and then {@code :}, before anything that ends the hierarchical part.
     */
    private static int schemeEnd(Input text, int from, int limit) {
        if (limit == from || !isAlpha(Input.unit(text, from))) {
            return -1;
        }
        int i = from + 1;
        while (i < limit && isSchemeChar(Input.unit(text, i))) {
            i++;
        }
        return i < limit && Input.unit(text, i) == ':' ? i : -1;
    }

    /**
     * {@code IPv6address / IPvFuture} between the brackets, which stay US-ASCII under either grammar: the refusal,
     * or the {@link Iri.Host.Kind} read, as its ordinal plus one negated.
     */
    private static long ipLiteral(Input text, int from, int to) {
        if (from < to && (Input.unit(text, from) | 0x20) == 'v') {
            int dot = Input.indexOf(text, '.', from, to);
            boolean version = dot > from + 1;
            for (int i = from + 1; version && i < dot; i++) {
                version = isHex(Input.unit(text, i));
            }
            boolean tail = version && dot + 1 < to;
            for (int i = dot + 1; tail && i < to; i++) {
                int c = Input.unit(text, i);
                tail = isUnreserved(c) || SUB_DELIMS.indexOf(c) >= 0 || c == ':';
            }
            return tail ? -Iri.Host.Kind.IP_FUTURE.ordinal() - 1L : refusal(Reason.IP_FUTURE, from, 0);
        }
        return AddressGrammar.<Boolean>admitIpv6(Input.text(text), from, to, to, -1, IPV6, null, null)
                ? -Iri.Host.Kind.IPV6.ordinal() - 1L : refusal(Reason.IPV6_ADDRESS, from, 0);
    }

    /**
     * Every character of {@code [from, to)} is unreserved, a sub-delimiter, one of the {@code component}'s own, or a
     * whole {@code pct-encoded} triplet -- with {@code ucschar} beside unreserved under the IRI grammar, and
     * {@code iprivate} in the query: {@link IriGrammar#ACCEPTED}, or the refusal. Under the URI grammar a character
     * beyond ASCII is refused, which {@link #refuse} words. Octets that are not well-formed UTF-8 are no
     * {@code ucschar}. A character is decoded within {@code end}, the text's: a component ends at an ASCII delimiter
     * or there, and a delimiter is no part of a sequence, so the component's end would decode it alike.
     */
    private static long characters(Input text, int from, int to, int end, boolean iri, int component) {
        long low = ADMITTED_LOW[component];
        long high = ADMITTED_HIGH[component];
        for (int i = from; i < to; ) {
            int c = Input.unit(text, i);
            if (c == '%') {
                if (i + 2 >= to || !isHex(Input.unit(text, i + 1)) || !isHex(Input.unit(text, i + 2))) {
                    return refusal(Reason.PERCENT_ENCODING, i, 0);
                }
                i += 3;
                continue;
            }
            if (c < 0x80) {
                if (((c < 64 ? low : high) >>> c & 1L) == 0) {
                    return refusal(Reason.CHARACTER, i, component);
                }
                i++;
                continue;
            }
            if (!iri) {
                return refusal(Reason.NON_ASCII, i, 0);
            }
            int codePoint = Input.codePointAt(text, i, end);
            if (!isUcschar(codePoint) && !(component == QUERY && isIprivate(codePoint))) {
                return refusal(isIprivate(codePoint) ? Reason.PRIVATE_USE : Reason.NOT_UCSCHAR, i, 0);
            }
            i = Input.next(text, i, end);
        }
        return ACCEPTED;
    }
}
