package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.internet.UriTemplateConstraintException.Constraint;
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
        assertEquals(8_192, UriTemplateFormat.STANDARD.maxLength());
        assertEquals(1, LEVEL2.minLength());
        assertEquals(30, LEVEL2.maxLength());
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
        assertEquals(Optional.of(Constraint.MAX_LEVEL), LEVEL2.violation(level4));
        assertEquals(Optional.empty(), UriTemplateFormat.STANDARD.violation(level4));
    }

    @Test
    void aFormatThrowsWhatItsRefusalsAnswerAndItsQuietReadsCallNone() {
        RuntimeException answered = new RuntimeException();
        int[] level = new int[1];
        UriTemplateFormat format = UriTemplateFormat.builder().maxLevel(1)
                .readRefusal(new UriTemplateFormat.ReadRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, int from, int to,
                            UriTemplateSyntaxException.Reason reason, int index) {
                        return answered;
                    }

                    @Override
                    public RuntimeException length(CharSequence text, int from, int to, Constraint constraint,
                            int bound) {
                        return answered;
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint,
                            int found) {
                        level[0] = found;
                        return answered;
                    }
                })
                .writeRefusal(new UriTemplateFormat.WriteRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, UriTemplateSyntaxException.Reason reason,
                            int index) {
                        return answered;
                    }

                    @Override
                    public RuntimeException length(CharSequence text, Constraint constraint, int bound) {
                        return answered;
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, Constraint constraint, int found) {
                        return answered;
                    }
                }).build();
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.readUriTemplate("{+x}")));
        assertEquals(2, level[0]);
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.readUriTemplate("{x")));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(), "{+x}")));
        assertFalse(format.isValid("{+x}"));
        assertEquals(Optional.empty(), format.tryReadValue("{+x}", (text, from, to, found) -> {
            throw new AssertionError("a value made of a template refused");
        }));
        assertEquals(Optional.of("{x}"), format.tryReadString("{x}"));
        assertThrows(IllegalArgumentException.class, () -> UriTemplateFormat.builder().maxLevel(5).build());
        assertThrows(IllegalArgumentException.class, () -> UriTemplateFormat.builder().minLength(3).maxLength(2)
                .build());
    }
}
