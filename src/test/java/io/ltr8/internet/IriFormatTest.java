package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.internet.IriConstraintException.Constraint;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * {@link IriFormat}: what it writes reads back to the same reference, each form of its read answers as the read of
 * the whole text does, and a reference its read refuses is not written.
 */
class IriFormatTest {

    private static final List<String> TEXTS = List.of("https://example.com/a?b#c", "HTTPS://Example.COM/%7e",
            "https://bücher.example/ä", "//example.com", "/a/b", "a:", "a:?", "", "#f", "http://[::1]:80/",
            "http://[::1/", "a b", "%zz", "mailto:user@example.com", "ftp://x", "https://x/" + "a".repeat(60));
    private static final IriFormat URI = IriFormat.builder().grammar(Iri.Grammar.URI).build();
    private static final IriFormat NARROW = IriFormat.builder().grammar(Iri.Grammar.URI).minLength(2).maxLength(40)
            .schemes(List.of("https", "mailto")).refuseRelative(true).refuseFragment(true).build();

    @Test
    void aWriteReadsBackToTheSameReference() {
        SplittableRandom random = new SplittableRandom(3987);
        List<String> schemes = List.of("https:", "HTTP:", "urn:", "", "mailto:");
        List<String> authorities = List.of("//example.com", "//User@Example.COM:8080", "//[2001:DB8::1]", "//bücher.de",
                "", "//192.0.2.1");
        List<String> paths = List.of("/", "/a/b", "/%7E/ä", "", "/a;b=c", "x/y");
        List<String> tails = List.of("", "?", "?q=1&r", "#", "#frag", "?a#b");
        for (int i = 0; i < 3_000; i++) {
            String scheme = schemes.get(random.nextInt(schemes.size()));
            String authority = authorities.get(random.nextInt(authorities.size()));
            String path = paths.get(random.nextInt(paths.size()));
            if (!authority.isEmpty() && !path.isEmpty() && path.charAt(0) != '/') {
                path = "/" + path;
            }
            if (scheme.isEmpty() && authority.isEmpty() && path.startsWith("x")) {
                path = "./" + path;
            }
            String text = scheme + authority + path + tails.get(random.nextInt(tails.size()));
            Iri iri = IriFormat.STANDARD.readIri(text);
            StringBuilder sink = new StringBuilder();
            IriFormat.STANDARD.write(sink, iri);
            assertEquals(text, sink.toString(), "a reference is written as it was read");
            assertEquals(iri, IriFormat.STANDARD.readIri(sink));
            byte[] octets = ("<" + text + ">").getBytes(StandardCharsets.UTF_8);
            assertEquals(iri, IriFormat.STANDARD.readIri(octets, 1, octets.length - 1));
            assertEquals(iri, IriFormat.STANDARD.readValue(text, Iri::of));
        }
    }

    @Test
    void eachReadFormAnswersAndRefusesAsTheReadOfTheWholeText() {
        for (String text : TEXTS) {
            for (IriFormat format : List.of(IriFormat.STANDARD, URI, NARROW)) {
                String expected = outcome(() -> format.readIri(text));
                boolean admitted = expected.startsWith("value");
                assertEquals(expected, outcome(() -> format.readIri(new StringBuilder(text))), text);
                String buffer = "<<" + text + ">";
                assertEquals(outcome(() -> format.readIri(text), 0),
                        outcome(() -> format.readIri(buffer, 2, buffer.length() - 1), 2), text);
                byte[] octets = buffer.getBytes(StandardCharsets.UTF_8);
                assertEquals(kind(expected), kind(outcome(() -> format.readIri(octets, 2, octets.length - 1))), text);
                assertEquals(admitted, format.isValid(text), text);
                assertEquals(admitted, format.isValid(buffer, 2, buffer.length() - 1), text);
                assertEquals(admitted, format.isValid(octets, 2, octets.length - 1), text);
                assertEquals(admitted ? Optional.of(format.readIri(text)) : Optional.empty(), format.tryReadIri(text),
                        text);
                assertEquals(admitted ? "value " + text : expected, outcome(() -> {
                    String string = format.readString(text);
                    assertSame(text, string, "a whole String is answered itself");
                    return string;
                }), text);
                StringBuilder sink = new StringBuilder("x");
                assertEquals(admitted ? "value null" : expected, outcome(() -> {
                    format.write(sink, text);
                    return null;
                }), text);
                assertEquals(admitted ? "x" + text : "x", sink.toString(), "a refused write appends nothing");
            }
        }
        assertEquals(Iri.Grammar.IRI, IriFormat.STANDARD.grammar());
        assertEquals(8_192L, IriFormat.STANDARD.maxLength());
        assertEquals(40L, NARROW.maxLength());
        assertEquals(Optional.of(List.of("https", "mailto")), NARROW.schemes());
        assertEquals(Optional.empty(), IriFormat.STANDARD.schemes());
        assertEquals(2L, NARROW.minLength());
        assertEquals(0L, IriFormat.STANDARD.minLength());
        assertEquals(false, IriFormat.STANDARD.refuseRelative());
        assertEquals(false, IriFormat.STANDARD.refuseFragment());
        assertEquals(true, NARROW.refuseRelative());
        assertEquals(true, NARROW.refuseFragment());
    }

    /** What a read of a range from {@code offset} came to, its index counted from the range's start, no message. */
    private static String outcome(Supplier<Object> read, int offset) {
        try {
            return "value " + read.get();
        } catch (IriSyntaxException e) {
            return "syntax " + e.reason() + " at " + (e.index() - offset);
        } catch (IriConstraintException e) {
            return "constraint " + e.constraint();
        }
    }

    /** An outcome without its index or message: an index into octets counts other units than one into chars. */
    private static String kind(String outcome) {
        int at = outcome.indexOf(" at ");
        return outcome.startsWith("syntax ") ? outcome.substring(0, at) : outcome;
    }

    static String outcome(Supplier<Object> read) {
        try {
            return "value " + read.get();
        } catch (IriSyntaxException e) {
            return "syntax " + e.reason() + " at " + e.index() + ": " + e.getMessage();
        } catch (IriConstraintException e) {
            return "constraint " + e.constraint() + ": " + e.getMessage();
        }
    }

    /** A reference read under another grammar or wider options is refused where this format's read refuses it. */
    @Test
    void aWriteOfAReferenceTheReadRefusesAppendsNothing() {
        StringBuilder sink = new StringBuilder("kept");
        Iri international = IriFormat.STANDARD.readIri("https://bücher.example/");
        assertEquals(IriSyntaxException.Reason.NON_ASCII, assertThrows(IriSyntaxException.class,
                () -> URI.write(sink, international)).reason());
        assertEquals(IriSyntaxException.Reason.MISSING_SCHEME, assertThrows(IriSyntaxException.class,
                () -> NARROW.write(sink, URI.readIri("/a"))).reason());
        assertEquals(Constraint.SCHEMES, assertThrows(IriConstraintException.class,
                () -> NARROW.write(sink, "ftp://x")).constraint());
        IriSyntaxException fragment = assertThrows(IriSyntaxException.class, () -> NARROW.write(sink, "ftp://x#f"));
        assertEquals(IriSyntaxException.Reason.FRAGMENT, fragment.reason(), "a syntax refusal before schemes");
        assertEquals(7, fragment.index());
        assertEquals(Constraint.MAX_LENGTH, assertThrows(IriConstraintException.class,
                () -> NARROW.write(sink, "https://x/" + "a".repeat(40))).constraint());
        assertEquals("kept", sink.toString());
        assertFalse(NARROW.isWritable(URI.readIri("ftp://x")));
        assertTrue(NARROW.isWritable(URI.readIri("HTTPS://x")), "a scheme is folded");
        assertFalse(URI.isWritable(international), "a reference read under another grammar");
        assertTrue(IriFormat.STANDARD.isWritable(international));
        assertFalse(NARROW.isWritable(URI.readIri("https://x/" + "a".repeat(40))), "a longer text");
        assertFalse(NARROW.isWritable((Iri) null));
        assertFalse(NARROW.isWritable((CharSequence) null));
        assertTrue(NARROW.isWritable("https://x"));
        assertFalse(NARROW.isWritable("ftp://x"));
    }

    @Test
    void aFormatThrowsWhatItsRefusalsAnswerAndItsQuietReadsCallNone() {
        RuntimeException answered = new RuntimeException();
        int[] schemeEnd = {-2};
        long[] bound = {-2};
        List<Object> formats = new ArrayList<>();
        IriFormat format = IriFormat.builder().schemes(List.of("http")).maxLength(20)
                .readRefusal(new IriFormat.ReadRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, int from, int to, IriFormat format,
                            IriSyntaxException.Reason reason, int index) {
                        formats.add(format);
                        return answered;
                    }

                    @Override
                    public RuntimeException length(CharSequence text, int from, int to, IriFormat format,
                            Constraint constraint, long count, long figure) {
                        assertEquals(22L, count, "the count is the text's code points");
                        bound[0] = figure;
                        formats.add(format);
                        return answered;
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, int from, int to, IriFormat format,
                            Constraint constraint, int end) {
                        schemeEnd[0] = end;
                        formats.add(format);
                        return answered;
                    }
                })
                .writeRefusal(new IriFormat.WriteRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, IriFormat format,
                            IriSyntaxException.Reason reason, int index) {
                        formats.add(format);
                        return answered;
                    }

                    @Override
                    public RuntimeException length(IriFormat format, Constraint constraint, long count,
                            long figure) {
                        formats.add(format);
                        return answered;
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, IriFormat format, Constraint constraint,
                            int end) {
                        formats.add(format);
                        return answered;
                    }
                }).build();
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.readIri("/a")));
        assertEquals(-1, schemeEnd[0]);
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.readIri("a b")));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.readIri("http:" + "b".repeat(17))));
        assertEquals(20L, bound[0]);
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(), "/a")));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(), "a b")));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(),
                "http:" + "b".repeat(17))));
        assertEquals(6, formats.size());
        for (Object handed : formats) {
            assertSame(format, handed, "each refusal is handed the format that refused");
        }
        assertFalse(format.isValid("/a"));
        assertEquals(Optional.empty(), format.tryReadValue("/a", (text, from, to, se, ue, hf, ht, kind, pa, pf, qa,
                fa) -> {
            throw new AssertionError("a value made of a reference refused");
        }));
        assertEquals(Optional.of("http:"), format.tryReadString("http:"));
        assertThrows(IllegalArgumentException.class, () -> IriFormat.builder().schemes(List.of()).build());
        assertThrows(IllegalArgumentException.class, () -> IriFormat.builder().maxLength(65_537).build());
        assertEquals("minLength is negative: -4294967296", assertThrows(IllegalArgumentException.class,
                () -> IriFormat.builder().minLength(-(1L << 32)).build()).getMessage(),
                "a long beyond an int is refused, not cut to one");
    }
}
