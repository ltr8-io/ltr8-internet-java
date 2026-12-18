package io.ltr8.internet;

import io.ltr8.internet.IriSyntaxException.Reason;

/**
 * RFC 3986 Appendix A's {@code URI-reference}, and RFC 3987 §2.2's {@code IRI-reference} under the IRI grammar,
 * recognised in one left-to-right pass over a range of a {@link CharSequence} or of octets read as UTF-8.
 *
 * <p>The grammar needs no backtracking once the delimiters are found, because RFC 3986 chose them so: a scheme is
 * the leading run of scheme characters exactly when a {@code :} ends it ({@code path-noscheme} forbids a {@code :}
 * in a relative reference's first segment, §4.2), an authority is what follows a leading {@code //} up to the first
 * {@code /}, {@code ?} or {@code #}, userinfo is what precedes its first {@code @} (userinfo holds none), a
 * registered name's port follows its first {@code :} (a registered name holds none), and the query and fragment begin
 * at the first {@code ?} and {@code #}. What is left is each component's own character set, checked over its span,
 * and the two host forms with structure, IPv6 and IPv4, which are {@link InternetAddress}'s grammars: an IP
 * literal and an address are one production wherever they appear.
 *
 * <p>The read keeps each component's boundaries as it finds them and hands them to the value function, so nothing is
 * built for a reference the caller does not build. A refusal is its reason and index; the component a
 * {@link Reason#CHARACTER} refusal stands in is recovered by reading the text again, given {@link #WORDS}, which only
 * a refusal worded for a person does. The delimiters are ASCII, which no octet of a UTF-8 sequence beyond ASCII is,
 * so octets are read as the text they encode with every index counting octets.
 *
 * <p>The pass is {@link IriScan}, written once. A read chooses the copy of it that reads the text's type, once per
 * reference, so that no loop of it reads more than one type; {@link #readPerRead} reads every type through the one
 * written over the {@link Input} interface, and is kept to be measured against.
 */
final class IriGrammar {

    /** The refusal that asks a read for its refusal packed with the component, boxed, and null for a reference. */
    static final Object WORDS = new Object();

    static final String SUB_DELIMS = "!$&'()*+,;=";

    private static final String[] COMPONENTS = {"the userinfo", "the host", "the path", "the query", "the fragment"};
    static final int USERINFO = 0;
    static final int HOST = 1;
    static final int PATH = 2;
    static final int QUERY = 3;
    static final int FRAGMENT = 4;

    /**
     * The ASCII each component admits as itself -- unreserved, a sub-delimiter, or one of the component's own -- as
     * the bits of two words, characters 0 to 63 and 64 to 127, so the scan tests a character once.
     */
    static final long[] ADMITTED_LOW = new long[5];
    static final long[] ADMITTED_HIGH = new long[5];

    static {
        String[] own = {":", "", ":@/", ":@/?", ":@/?"};
        for (int component = 0; component < own.length; component++) {
            for (char c = 0; c < 0x80; c++) {
                if (isUnreserved(c) || SUB_DELIMS.indexOf(c) >= 0 || own[component].indexOf(c) >= 0) {
                    if (c < 64) {
                        ADMITTED_LOW[component] |= 1L << c;
                    } else {
                        ADMITTED_HIGH[component] |= 1L << c;
                    }
                }
            }
        }
    }

    /** Read once: {@code values()} copies the array on every call. */
    static final Reason[] REASONS = Reason.values();
    static final Iri.Host.Kind[] KINDS = Iri.Host.Kind.values();

    static final long ACCEPTED = -1L;

    static final AddressGrammar.Ipv6Reading IPV6 = new AddressGrammar.Ipv6Reading() {
        @Override
        @SuppressWarnings("unchecked")
        public <T> T admit(Object text, int from, int to, long high, long low, int prefixLength, Object value,
                Object refusal) {
            return (T) Boolean.TRUE;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T refuse(Object text, int from, int to, int prefixLength, Object value, Object refusal) {
            return (T) Boolean.FALSE;
        }
    };

    private IriGrammar() {
    }

    /**
     * The read behind every form: what {@code value} makes of the reference {@code text} is over {@code [from, to)}
     * under {@code parser}'s grammar, if its options admit it, and otherwise what {@code refusal} answers -- an
     * {@link Answer}'s answer, or a call of an {@link IriRefusal} -- read by the copy of {@link IriScan} for the type
     * of {@code text}. The caller has judged the range to be within the text, and the length where it judges one: this
     * bounds none.
     */
    static <T> T read(Object text, int from, int to, IriReferenceParser<?> parser, Object value, Object refusal) {
        if (text instanceof String string) {
            return IriScanString.read(string, from, to, parser, value, refusal);
        }
        return text instanceof byte[] octets ? IriScanOctets.read(octets, from, to, parser, value, refusal)
                : IriScanSequence.read((CharSequence) text, from, to, parser, value, refusal);
    }

    /** {@link #read(Object, int, int, IriReferenceParser, Object, Object)} of a window, over its range. */
    static <T> T read(Input input, IriReferenceParser<?> parser, Object value, Object refusal) {
        int from = input.from();
        int to = input.to();
        return switch (input) {
            case Chars chars -> read(chars.text(), from, to, parser, value, refusal);
            case Utf8Array octets -> IriScanOctets.read(octets.text(), from, to, parser, value, refusal);
            case Utf8Buffer buffer -> IriScanBuffer.read(buffer, from, to, parser, value, refusal);
        };
    }

    /** {@link #read(Input, IriReferenceParser, Object, Object)}, every unit read through the window's interface. */
    static <T> T readPerRead(Input input, IriReferenceParser<?> parser, Object value, Object refusal) {
        return IriScan.read(input, input.from(), input.to(), parser, value, refusal);
    }

    /** A refusal: the component a {@link Reason#CHARACTER} stands in above the reason above the index. */
    static long refusal(Reason reason, int index, int component) {
        return (long) component << 40 | (long) reason.ordinal() << 32 | index & 0xFFFFFFFFL;
    }

    static int reason(long refusal) {
        return (int) (refusal >>> 32) & 0xFF;
    }

    static int index(long refusal) {
        return (int) refusal;
    }

    /** RFC 3987 §2.2's {@code ucschar}: the BMP's letters and marks, then each supplementary plane but the last two. */
    static boolean isUcschar(int c) {
        if (c >= 0xA0 && c <= 0xD7FF || c >= 0xF900 && c <= 0xFDCF || c >= 0xFDF0 && c <= 0xFFEF) {
            return true;
        }
        int plane = c >>> 16;
        return plane >= 1 && plane <= 14 && (c & 0xFFFF) <= 0xFFFD && (plane != 14 || c >= 0xE1000);
    }

    /** RFC 3987 §2.2's {@code iprivate}: the private-use area and planes 15 and 16. */
    static boolean isIprivate(int c) {
        return c >= 0xE000 && c <= 0xF8FF || c >= 0xF0000 && (c & 0xFFFF) <= 0xFFFD;
    }

    static boolean isUnreserved(int c) {
        return isAlpha(c) || isDigit(c) || c == '-' || c == '.' || c == '_' || c == '~';
    }

    static boolean isSchemeChar(int c) {
        return isAlpha(c) || isDigit(c) || c == '+' || c == '-' || c == '.';
    }

    static boolean isAlpha(int c) {
        return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z';
    }

    static boolean isDigit(int c) {
        return c >= '0' && c <= '9';
    }

    static boolean isHex(int c) {
        return isDigit(c) || c >= 'a' && c <= 'f' || c >= 'A' && c <= 'F';
    }

    /**
     * What is wrong with {@code text} over {@code [from, to)}, which {@code grammar} refuses with {@code reason} at
     * {@code index}: the sentence {@link IriSyntaxException#detail()} holds.
     *
     * @throws IllegalArgumentException if the grammar does not refuse the text so
     */
    static String detail(Object text, int from, int to, Iri.Grammar grammar, Reason reason, int index) {
        Octets.checkRange(text, from, to);
        IriReferenceParser<?> parser = grammar == Iri.Grammar.IRI ? IriReferenceParser.IRI_REFERENCE
                : IriReferenceParser.URI_REFERENCE;
        Object refused = text instanceof Utf8Buffer.View view ? read(view.window(from, to), parser, null, WORDS)
                : read(text, from, to, parser, null, WORDS);
        if (!(refused instanceof Long packed) || REASONS[reason(packed)] != reason || index(packed) != index) {
            throw new IllegalArgumentException("the text is not refused as " + reason + " at index " + index
                    + " under the " + grammar + " grammar");
        }
        int i = index;
        String reference = grammar == Iri.Grammar.IRI ? "an IRI" : "a URI";
        return switch (reason) {
            case NON_ASCII -> "has a character beyond US-ASCII at index " + i + ", which a URI may not hold (RFC 3986 "
                    + "§2)";
            case CHARACTER -> "has a character at index " + i + " that " + reference + " may not hold in "
                    + COMPONENTS[(int) (packed >>> 40)];
            case PERCENT_ENCODING -> "has a '%' at index " + i + " not followed by two hex digits";
            case PRIVATE_USE -> "has a private-use character at index " + i + ", which RFC 3987 admits only in the "
                    + "query";
            case NOT_UCSCHAR -> "has a character at index " + i + " that RFC 3987 admits nowhere in an IRI";
            case UNCLOSED_IP_LITERAL -> "has an IP literal opened at index " + i + " and never closed";
            case AFTER_IP_LITERAL -> "has a character at index " + i + " after an IP literal, where only a port may "
                    + "follow";
            case IPV6_ADDRESS -> "has an IP literal at index " + i + " that is not an IPv6 address (RFC 3986 §3.2.2)";
            case IP_FUTURE -> "has an IP literal at index " + i + " that is not an IPvFuture literal (RFC 3986 "
                    + "§3.2.2)";
            case PORT -> "has a character at index " + i + " in the port, which is digits only";
            case COLON_IN_FIRST_SEGMENT -> "has ':' at index " + i + " in its first segment, which a relative "
                    + "reference may not hold (RFC 3986 §4.2) and a scheme may not precede";
        };
    }
}
