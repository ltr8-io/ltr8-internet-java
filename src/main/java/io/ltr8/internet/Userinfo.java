package io.ltr8.internet;

import io.ltr8.unicode.units.CodePoints;
import io.ltr8.unicode.units.Quote;

/**
 * The quotation of a URI or IRI reference, which RFC 3986 §3.2.1 says should not show as clear text any data after
 * the first {@code ':'} of a userinfo. What is masked is found lexically, not by the grammar, so that a refusal shows
 * nothing of a part it did not get to read: after each {@code "//"}, the text up to the next {@code '/'}, {@code '?'}
 * or {@code '#'} is an authority, and where it holds an {@code '@'}, what lies between the first {@code ':'} before its
 * last {@code '@'} and that {@code '@'} is shown as {@code ***}, an empty part included.
 */
final class Userinfo {

    private static final String MASK = "***";

    /** The code points a quotation shows. */
    private static final int SHOWN = 40;

    private Userinfo() {
    }

    static String quote(CharSequence text, int from, int to) {
        Object source = Octets.source(text);
        return span(source, from, to) < 0 ? Octets.quote(text, from, to) : masked(source, from, to);
    }

    /** The quotation of {@code [from, to)} of a {@link CharSequence} or of octets, a refusal's source. */
    static String quote(Object source, int from, int to) {
        return span(source, from, to) < 0 ? Octets.quote(Octets.of(source), from, to) : masked(source, from, to);
    }

    /** Whether the unit at {@code index} is one {@link #quote} masks. */
    static boolean masks(Object source, int from, int to, int index) {
        for (long span = span(source, from, to); span >= 0 && (int) (span >>> 32) <= index;
                span = span(source, (int) span, to)) {
            if (index < (int) span) {
                return true;
            }
        }
        return false;
    }

    /** Builds no more of the text than the quotation shows, and one code point past it where the text goes on. */
    private static String masked(Object source, int from, int to) {
        StringBuilder masked = new StringBuilder();
        int i = from;
        for (long span = span(source, from, to); ; span = span(source, i, to)) {
            append(masked, source, i, span < 0 ? to : (int) (span >>> 32));
            if (span < 0 || CodePoints.isLongerThan(masked, SHOWN)) {
                return Quote.of(masked);
            }
            masked.append(MASK);
            i = (int) span;
        }
    }

    private static void append(StringBuilder masked, Object source, int from, int to) {
        // A code point is at most 2 units or 4 octets: so many past what is shown are at least one more code point.
        if (source instanceof byte[]) {
            masked.append(Octets.string(source, from, Math.min(to, from + 4 * (SHOWN + 1))));
        } else {
            masked.append((CharSequence) source, from, Math.min(to, from + 2 * (SHOWN + 1)));
        }
    }

    /**
     * The first masked part at or after {@code from}, its start in the high half and its end, the {@code '@'}, in the
     * low, or -1 where there is none.
     */
    private static long span(Object source, int from, int to) {
        for (int i = from; i < to - 1; ) {
            if (Octets.at(source, i) != '/' || Octets.at(source, i + 1) != '/') {
                i++;
                continue;
            }
            int end = i + 2;
            int at = -1;
            for (char c; end < to && (c = Octets.at(source, end)) != '/' && c != '?' && c != '#'; end++) {
                if (c == '@') {
                    at = end;
                }
            }
            for (int k = i + 2; k < at; k++) {
                if (Octets.at(source, k) == ':') {
                    return (long) (k + 1) << 32 | at;
                }
            }
            i = end;
        }
        return -1;
    }
}
