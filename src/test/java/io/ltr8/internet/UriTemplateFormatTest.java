package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.internet.UriTemplateConstraintException.Constraint;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * {@link UriTemplateFormat}: what it writes reads back to the same template, each form of its read answers as the read
 * of the whole text does, and a template its read refuses is not written.
 */
class UriTemplateFormatTest {

    private static final List<String> TEXTS = List.of("https://example.com/{id}", "{+path}/x", "{#frag}",
            "{.dom*}", "{/a,b}", "{;x}", "{?q,r}", "{&s:3}", "{x", "x}", "{}", "{=}", "{a b}", "", "plain",
            "{%41}", "{" + "v".repeat(40) + "}");
    private static final UriTemplateFormat LEVEL2 = UriTemplateFormat.builder().minLength(1).maxLength(30)
            .maxLevel(2).build();

    @Test
    void aWriteReadsBackToTheSameTemplate() {
        SplittableRandom random = new SplittableRandom(6570);
        List<String> expressions = List.of("{x}", "{+y}", "{#z}", "{.a,b}", "{/p*}", "{;m}", "{?q,r}", "{&s:3}",
                "%2F", "lit", "/", "é");
        for (int i = 0; i < 3_000; i++) {
            StringBuilder text = new StringBuilder();
            for (int k = random.nextInt(5); k >= 0; k--) {
                text.append(expressions.get(random.nextInt(expressions.size())));
            }
            UriTemplate template = UriTemplateFormat.STANDARD.readUriTemplate(text);
            StringBuilder sink = new StringBuilder();
            UriTemplateFormat.STANDARD.write(sink, template);
            assertEquals(text.toString(), sink.toString(), "a template is written as it was read");
            assertEquals(template, UriTemplateFormat.STANDARD.readUriTemplate(sink));
            assertEquals(template.level(), (int) UriTemplateFormat.STANDARD.readValue(sink,
                    (t, from, to, level) -> level));
            assertEquals(template.expand(Map.of()), UriTemplateFormat.STANDARD.readUriTemplate(sink).expand(Map.of()));
        }
    }

    @Test
    void eachReadFormAnswersAndRefusesAsTheReadOfTheWholeText() {
        for (String text : TEXTS) {
            for (UriTemplateFormat format : List.of(UriTemplateFormat.STANDARD, LEVEL2)) {
                String expected = outcome(() -> format.readUriTemplate(text));
                boolean admitted = expected.startsWith("value");
                assertEquals(expected, outcome(() -> format.readUriTemplate(new StringBuilder(text))), text);
                String padded = "[" + text + "]";
                assertEquals(outcome(() -> format.readUriTemplate(text), 0),
                        outcome(() -> format.readUriTemplate(padded, 1, padded.length() - 1), 1), text);
                assertEquals(admitted, format.isValid(text), text);
                assertEquals(admitted, format.isValid(padded, 1, padded.length() - 1), text);
                assertEquals(admitted ? Optional.of(format.readUriTemplate(text)) : Optional.empty(),
                        format.tryReadUriTemplate(text), text);
                assertEquals(admitted ? "value " + text : expected, outcome(() -> format.readString(text)), text);
                StringBuilder sink = new StringBuilder();
                assertEquals(admitted ? "value null" : expected, outcome(() -> {
                    format.write(sink, text);
                    return null;
                }), text);
                assertEquals(admitted ? text : "", sink.toString());
            }
        }
        assertEquals(4, UriTemplateFormat.STANDARD.maxLevel());
        assertEquals(8_192L, UriTemplateFormat.STANDARD.maxLength());
        assertEquals(0L, UriTemplateFormat.STANDARD.minLength());
        assertEquals(1L, LEVEL2.minLength());
        assertEquals(30L, LEVEL2.maxLength());
    }

    /** What a read of a range from {@code offset} came to, its index counted from the range's start, no message. */
    private static String outcome(Supplier<Object> read, int offset) {
        try {
            return "value " + read.get();
        } catch (UriTemplateSyntaxException e) {
            return "syntax " + e.reason() + " at " + (e.index() - offset);
        } catch (UriTemplateConstraintException e) {
            return "constraint " + e.constraint();
        }
    }

    static String outcome(Supplier<Object> read) {
        try {
            return "value " + read.get();
        } catch (UriTemplateSyntaxException e) {
            return "syntax " + e.reason() + " at " + e.index() + ": " + e.getMessage();
        } catch (UriTemplateConstraintException e) {
            return "constraint " + e.constraint() + ": " + e.getMessage();
        }
    }

    @Test
    void aWriteOfATemplateTheReadRefusesAppendsNothing() {
        StringBuilder sink = new StringBuilder("kept");
        UriTemplate level4 = UriTemplateFormat.STANDARD.readUriTemplate("{?q}");
        UriTemplateConstraintException refused = assertThrows(UriTemplateConstraintException.class,
                () -> LEVEL2.write(sink, level4));
        assertEquals(Constraint.MAX_LEVEL, refused.constraint());
        assertEquals("the template is a Level 3 template, above the maximum, 2", refused.getMessage(),
                "the message names the format's maximum");
        assertEquals(outcome(() -> LEVEL2.readUriTemplate("{?q}")), outcome(() -> {
            throw refused;
        }), "a write refuses as the read does");
        assertEquals(Constraint.MIN_LENGTH, assertThrows(UriTemplateConstraintException.class,
                () -> LEVEL2.write(sink, "")).constraint());
        assertEquals(UriTemplateSyntaxException.Reason.UNCLOSED_EXPRESSION, assertThrows(
                UriTemplateSyntaxException.class, () -> UriTemplateFormat.STANDARD.write(sink, "{x")).reason());
        assertEquals("kept", sink.toString());
        assertFalse(LEVEL2.isWritable(level4));
        assertTrue(UriTemplateFormat.STANDARD.isWritable(level4));
        assertTrue(LEVEL2.isWritable(UriTemplateFormat.STANDARD.readUriTemplate("{x}")));
        assertFalse(UriTemplateFormat.builder().maxLength(3).build().isWritable(
                UriTemplateFormat.STANDARD.readUriTemplate("{xy}")), "a longer text than the format's maximum");
        assertFalse(LEVEL2.isWritable((UriTemplate) null));
        assertFalse(LEVEL2.isWritable((CharSequence) null));
        assertTrue(LEVEL2.isWritable("{x}"));
        assertFalse(LEVEL2.isWritable("{/x}"));
    }

    @Test
    void aFormatThrowsWhatItsRefusalsAnswerAndItsQuietReadsCallNone() {
        RuntimeException answered = new RuntimeException();
        long[] level = new long[2];
        List<Object> formats = new ArrayList<>();
        UriTemplateFormat format = UriTemplateFormat.builder().maxLevel(1).maxLength(10)
                .readRefusal(new UriTemplateFormat.ReadRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, int from, int to, UriTemplateFormat format,
                            UriTemplateSyntaxException.Reason reason, int index) {
                        formats.add(format);
                        return answered;
                    }

                    @Override
                    public RuntimeException length(CharSequence text, int from, int to, UriTemplateFormat format,
                            Constraint constraint, long count, long bound) {
                        assertEquals(12L, count, "the count is the text's code points");
                        level[1] = bound;
                        formats.add(format);
                        return answered;
                    }

                    @Override
                    public RuntimeException bound(CharSequence text, int from, int to, UriTemplateFormat format,
                            Constraint constraint, long found, long bound) {
                        assertEquals(1L, bound, "the bound is the format's maximum level");
                        level[0] = found;
                        formats.add(format);
                        return answered;
                    }
                })
                .writeRefusal(new UriTemplateFormat.WriteRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, UriTemplateFormat format,
                            UriTemplateSyntaxException.Reason reason, int index) {
                        formats.add(format);
                        return answered;
                    }

                    @Override
                    public RuntimeException length(UriTemplateFormat format, Constraint constraint, long count,
                            long bound) {
                        formats.add(format);
                        return answered;
                    }

                    @Override
                    public RuntimeException bound(CharSequence text, UriTemplateFormat format,
                            Constraint constraint, long found, long bound) {
                        formats.add(format);
                        return answered;
                    }
                }).build();
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.readUriTemplate("{+x}")));
        assertEquals(2L, level[0]);
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.readUriTemplate("{x")));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.readUriTemplate("{abcdefghij}")));
        assertEquals(10L, level[1]);
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(), "{+x}")));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(), "{x")));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(),
                "{abcdefghij}")));
        assertEquals(6, formats.size());
        for (Object handed : formats) {
            assertSame(format, handed, "each refusal is handed the format that refused");
        }
        assertFalse(format.isValid("{+x}"));
        assertEquals(Optional.empty(), format.tryReadValue("{+x}", (text, from, to, found) -> {
            throw new AssertionError("a value made of a template refused");
        }));
        assertEquals(Optional.of("{x}"), format.tryReadString("{x}"));
        assertThrows(IllegalArgumentException.class, () -> UriTemplateFormat.builder().maxLevel(5).build());
        assertThrows(IllegalArgumentException.class, () -> UriTemplateFormat.builder().minLength(3).maxLength(2)
                .build());
        assertEquals("maxLength is 4294967296, and is from 0 to 65536", assertThrows(IllegalArgumentException.class,
                () -> UriTemplateFormat.builder().maxLength(1L << 32).build()).getMessage(),
                "a long beyond an int is refused, not cut to one");
    }
}
