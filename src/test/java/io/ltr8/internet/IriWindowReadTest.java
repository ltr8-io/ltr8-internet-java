package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * A reference read through a window of each type answers what the public reads answer of the same range: the same
 * boundaries and text, or the same refusal at the same index. Each range starts inside its text, so an index that
 * forgot where the window starts would differ.
 */
class IriWindowReadTest {

    private static final IriReferenceParser<Object> URI = recording(Iri.uriParser());
    private static final IriReferenceParser<Object> IRI = recording(Iri.iriParser());
    /** Bounds a measured window settles by its count, and an unmeasured one by counting. */
    private static final IriReferenceParser<Object> BOUNDED = recording(Iri.iriParser().minLength(4).maxLength(20));

    private static final String[] PROBES = {" ", "%", "[", "]", ":", "@", "#", "?", "/", " ", "",
        "￿", "\uD800", "\uDC00", "😀", "󰀀", "é"};

    private static final String[] REFERENCES = {
        "https://example.com/a/b?q=1#top", "http://user:pw@[2001:db8::1]:8080/p?q#f", "http://[v7.abc:def]/",
        "http://[v7.]/", "http://[::1", "http://[::1]x/", "http://[1:2]/", "http://[::ffff:1.2.3.4]/",
        "ftp://192.168.0.1:21/file", "http://256.1.1.1/", "mailto:someone@example.com", "//host.example/path",
        "a:b:c", "./this:that", "this:that", "relative/path?x", "?q", "#f", "", "http://h/%41%zz", "http://h/%4",
        "http://h:8a/", "HTTP://EXAMPLE.COM:/", "http://h/a b", "http://h/<>", "s+.-1:x",
        "https://例え.jp/パス?q=値#節", "http://h/?", "http://h/?󰀀",
        "http://h/￾", "http://h/\uD800x", "http://h/\uDC00", "http://é@h/",
        "http://h/café/😀?q=ü#🎉",
    };

    /** Octets that are no UTF-8, each set into a reference at every index. */
    private static final int[][] ILL_FORMED = {{0x80}, {0xC0, 0x80}, {0xE0, 0x80, 0x80}, {0xED, 0xA0, 0x80},
        {0xF4, 0x90, 0x80, 0x80}, {0xE2, 0x82}, {0xF0, 0x9F, 0x98}, {0xFF}, {0xC3, 0x41}};

    private static IriReferenceParser<Object> recording(IriReferenceParser.Builder<Iri> builder) {
        return builder.<Object>reading((text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo, kind, portAt,
                pathFrom, queryAt, fragmentAt) -> Arrays.asList(Octets.string(Octets.source(text), from, to), from,
                        to, schemeEnd, userinfoEnd, hostFrom, hostTo, kind, portAt, pathFrom, queryAt, fragmentAt),
                IriRefusal.of((text, from, to, reason, index) -> reason + " at " + index,
                        (text, from, to, constraint, bound) -> constraint + " " + bound,
                        (text, from, to, constraint, schemeEnd) -> constraint + " " + schemeEnd)).build();
    }

    /** Every window of octets over {@code [from, to)} of {@code octets}: an array, a direct buffer, two others. */
    private static List<Input> octetWindows(byte[] octets, int from, int to) {
        ByteBuffer direct = ByteBuffer.allocateDirect(octets.length).put(octets).clear();
        ByteBuffer outer = ByteBuffer.allocate(octets.length + 5);
        outer.position(5);
        ByteBuffer slice = outer.slice().put(octets).clear();
        return List.of(Input.of(octets, from, to), Input.of(ByteBuffer.wrap(octets), from, to),
                Input.of(direct, from, to), Input.of(slice, from, to),
                Input.of(ByteBuffer.wrap(octets).asReadOnlyBuffer(), from, to),
                Measured.measured(Input.of(octets, from, to)), Measured.lexed(octets, from, to),
                Measured.ranged(Input.of(octets, from, to)));
    }

    /** Every window of characters over {@code [from, to)} of {@code text}, measured by a lexer and not. */
    private static List<Input> charWindows(String text, int from, int to) {
        return List.of(Input.of(text, from, to), Input.of(new StringBuilder(text), from, to),
                Measured.measured(Input.of(text, from, to)), Measured.measured(Input.of(new StringBuilder(text), from,
                        to)), Measured.lexed(text, from, to), Measured.lexed(new StringBuilder(text), from, to),
                Measured.ranged(Input.of(text, from, to)), Measured.ranged(Input.of(new StringBuilder(text), from, to)));
    }

    private static List<String> texts() {
        List<String> texts = new ArrayList<>();
        for (String reference : REFERENCES) {
            texts.add(reference);
            for (int at = 0; at <= reference.length(); at++) {
                texts.add(reference.substring(0, at));
                for (String probe : PROBES) {
                    texts.add(reference.substring(0, at) + probe + reference.substring(at));
                }
            }
        }
        return texts;
    }

    @Test
    void everyWindowAnswersWhatThePublicReadsAnswerOfTheSameRange() {
        int read = 0;
        for (String text : texts()) {
            String padded = "~~~" + text + "~~";
            int from = 3;
            int to = from + text.length();
            for (IriReferenceParser<Object> parser : List.of(URI, IRI, BOUNDED)) {
                Object expected = parser.parse(padded, from, to);
                assertEquals(expected, parser.parse(new StringBuilder(padded), from, to), text);
                for (Input window : charWindows(padded, from, to)) {
                    read += agree(expected, parser, window, text);
                }
                if (StandardCharsets.UTF_8.newEncoder().canEncode(padded)) {
                    byte[] octets = padded.getBytes(StandardCharsets.UTF_8);
                    Object ofOctets = parser.parse(octets, from, octets.length - 2);
                    for (Input window : octetWindows(octets, from, octets.length - 2)) {
                        read += agree(ofOctets, parser, window, text);
                    }
                }
            }
        }
        assertTrue(read > 50_000, "read " + read);
    }

    @Test
    void octetsThatAreNoUtf8AreReadAlikeThroughEveryWindow() {
        byte[] reference = "http://h/ab?cd#ef".getBytes(StandardCharsets.US_ASCII);
        for (int[] illFormed : ILL_FORMED) {
            for (int at = 7; at <= reference.length; at++) {
                byte[] octets = new byte[2 + reference.length + illFormed.length + 1];
                octets[0] = 'z';
                octets[1] = 'z';
                System.arraycopy(reference, 0, octets, 2, at);
                for (int i = 0; i < illFormed.length; i++) {
                    octets[2 + at + i] = (byte) illFormed[i];
                }
                System.arraycopy(reference, at, octets, 2 + at + illFormed.length, reference.length - at);
                octets[octets.length - 1] = (byte) 0xE2;
                String label = Arrays.toString(illFormed) + " at " + at;
                for (IriReferenceParser<Object> parser : List.of(URI, IRI, BOUNDED)) {
                    Object expected = parser.parse(octets, 2, octets.length - 1);
                    assertTrue(expected instanceof String, label);
                    for (Input window : octetWindows(octets, 2, octets.length - 1)) {
                        agree(expected, parser, window, label);
                    }
                }
                for (Input window : octetWindows(octets, 2, octets.length - 1)) {
                    assertThrowsAlike(() -> IriReferenceParser.IRI_REFERENCE.parse(octets, 2, octets.length - 1),
                            () -> IriReferenceParser.IRI_REFERENCE.parse(window), label);
                }
            }
        }
    }

    /** The default parser's value, or its exception's reason, index and detail, which it words by reading again. */
    @Test
    void theDefaultParserBuildsAndRefusesAlikeThroughEveryWindow() {
        for (String text : REFERENCES) {
            String padded = "~~~" + text + "~~";
            int to = 3 + text.length();
            for (IriReferenceParser<Iri> parser : List.of(IriReferenceParser.URI_REFERENCE,
                    IriReferenceParser.IRI_REFERENCE)) {
                for (Input window : charWindows(padded, 3, to)) {
                    assertThrowsAlike(() -> parser.parse(padded, 3, to), () -> parser.parse(window), text);
                }
                if (StandardCharsets.UTF_8.newEncoder().canEncode(padded)) {
                    byte[] octets = padded.getBytes(StandardCharsets.UTF_8);
                    for (Input window : octetWindows(octets, 3, octets.length - 2)) {
                        assertThrowsAlike(() -> parser.parse(octets, 3, octets.length - 2), () -> parser.parse(window),
                                text);
                    }
                }
            }
        }
    }

    @Test
    void isValidIsWhatAParseAdmits() {
        for (String text : REFERENCES) {
            for (IriReferenceParser<Iri> parser : List.of(IriReferenceParser.URI_REFERENCE,
                    IriReferenceParser.IRI_REFERENCE)) {
                for (Input window : charWindows(text, 0, text.length())) {
                    assertEquals(parser.isValid(text), parser.isValid(window), text);
                }
            }
        }
    }

    private static int agree(Object expected, IriReferenceParser<Object> parser, Input window, String text) {
        String label = window.getClass().getSimpleName() + " " + text;
        assertEquals(expected, parser.parse(window), label);
        return 1;
    }

    private static void assertThrowsAlike(Supplier<Iri> expected, Supplier<Iri> actual, String label) {
        Object want;
        Object got;
        try {
            want = expected.get();
        } catch (IriSyntaxException e) {
            want = List.of(e.reason(), e.index(), e.detail());
        }
        try {
            got = actual.get();
        } catch (IriSyntaxException e) {
            got = List.of(e.reason(), e.index(), e.detail());
        }
        assertEquals(want, got, label);
    }
}
