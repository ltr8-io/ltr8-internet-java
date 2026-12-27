package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.internet.MailboxConstraintException.Constraint;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * {@link MailboxFormat}: what it writes reads back to the same mailbox, each form of its read answers as the read of
 * the whole text does, and a mailbox its read refuses is not written.
 */
class MailboxFormatTest {

    private static final List<String> TEXTS = List.of("user@example.com", "User.Name+tag@Example.COM",
            "user@localhost", "user@a_b", "üser@example.com", "user@bücher.example", "a@b", "@example.com",
            "user@", "user", "a..b@example.com", "a@b@c", "\"quoted\"@example.com", "a".repeat(65) + "@b.example",
            "user@example.com.", "");
    private static final MailboxFormat WIDE = MailboxFormat.builder().allowDotAtomDomain(true)
            .allowInternationalized(true).minLength(4).maxLength(40).build();

    /**
     * Without {@code allowDotAtomDomain} the default maximum, 1,024 code points, is held by the sides' own bounds: the
     * longest mailbox the read admits is 318 code points, and a longer text is refused for the side too long, as
     * syntax, never for its length.
     */
    @Test
    void theStandardMaximumLengthIsHeldByTheSidesBounds() {
        assertEquals(1_024L, MailboxFormat.STANDARD.maxLength());
        String domain = "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(63) + "." + "e".repeat(61);
        String longest = "a".repeat(64) + "@" + domain;
        assertEquals(318, longest.length());
        assertEquals(longest, MailboxFormat.STANDARD.readMailbox(longest).toString());
        MailboxFormat wide = MailboxFormat.builder().allowInternationalized(true).build();
        assertEquals(1_024L, wide.maxLength());
        assertTrue(wide.isValid(longest));
        assertEquals(MailboxSyntaxException.Reason.LOCAL_PART_TOO_LONG, assertThrows(MailboxSyntaxException.class,
                () -> MailboxFormat.STANDARD.readMailbox("a" + longest)).reason());
        assertEquals(MailboxSyntaxException.Reason.DOMAIN_TOO_LONG, assertThrows(MailboxSyntaxException.class,
                () -> MailboxFormat.STANDARD.readMailbox(longest + "e")).reason());
        String past = "a".repeat(64) + "@" + "b".repeat(2_000);
        assertThrows(MailboxSyntaxException.class, () -> MailboxFormat.STANDARD.readMailbox(past),
                "a text past 1,024 code points is refused for its side");
        assertThrows(MailboxSyntaxException.class, () -> MailboxFormat.STANDARD.write(new StringBuilder(), past));
    }

    /**
     * The sides' bounds are of octets, a local part's 64 and a host name's 253 in its ASCII form, so a character beyond
     * US-ASCII only shortens the text in code points: an internationalized mailbox the read admits is within 318 code
     * points too, though its octets may be many more.
     */
    @Test
    void theSidesBoundsHoldAnInternationalizedMailboxWithin318CodePoints() {
        MailboxFormat wide = MailboxFormat.builder().allowInternationalized(true).build();
        String domain = "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(63) + "." + "e".repeat(61);
        String longest = "a".repeat(64) + "@" + domain;
        assertEquals(318, longest.codePointCount(0, longest.length()));
        assertEquals(longest, wide.readMailbox(longest).toString());
        MailboxSyntaxException rootDot = assertThrows(MailboxSyntaxException.class,
                () -> wide.readMailbox(longest + "."));
        assertEquals(MailboxSyntaxException.Reason.DOMAIN, rootDot.reason());
        assertEquals(318, rootDot.index());
        MailboxSyntaxException tooLong = assertThrows(MailboxSyntaxException.class,
                () -> wide.readMailbox(longest + "e"));
        assertEquals(MailboxSyntaxException.Reason.DOMAIN_TOO_LONG, tooLong.reason());
        assertEquals(-1, tooLong.index());

        String local = "\u00FC".repeat(32);
        assertEquals(64, local.getBytes(StandardCharsets.UTF_8).length);
        assertEquals(local + "@" + domain, wide.readMailbox(local + "@" + domain).toString());
        assertEquals(MailboxSyntaxException.Reason.LOCAL_PART_TOO_LONG, assertThrows(MailboxSyntaxException.class,
                () -> wide.readMailbox(local + "\u00FC@" + domain)).reason());

        String label = "\u00FC".repeat(57);
        assertEquals(63, HostNameFormat.STANDARD.readHostName(label).ascii().length());
        assertTrue(wide.isValid("a@" + label + ".example"));
        MailboxSyntaxException wideLabel = assertThrows(MailboxSyntaxException.class,
                () -> wide.readMailbox("a@" + label + "\u00FC.example"));
        assertEquals(MailboxSyntaxException.Reason.DOMAIN, wideLabel.reason());
        assertEquals(2, wideLabel.index());

        String uDomain = label + "." + label + "." + label + "." + "e".repeat(61);
        assertEquals(253, HostNameFormat.STANDARD.readHostName(uDomain).ascii().length());
        for (String admitted : List.of("a".repeat(64) + "@" + uDomain, local + "@" + uDomain)) {
            assertTrue(wide.isValid(admitted), admitted);
            int codePoints = admitted.codePointCount(0, admitted.length());
            assertTrue(codePoints < 318, codePoints + " code points");
            assertTrue(admitted.getBytes(StandardCharsets.UTF_8).length > 318, "its octets are past 318");
        }
        assertEquals(MailboxSyntaxException.Reason.DOMAIN_TOO_LONG, assertThrows(MailboxSyntaxException.class,
                () -> wide.readMailbox("a@" + uDomain + "e")).reason());
    }

    @Test
    void aWriteReadsBackToTheSameMailbox() {
        SplittableRandom random = new SplittableRandom(5321);
        String atext = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!#$%&'*+-/=?^_`{|}~";
        for (int i = 0; i < 3_000; i++) {
            StringBuilder text = new StringBuilder();
            int atoms = 1 + random.nextInt(3);
            for (int a = 0; a < atoms; a++) {
                if (a > 0) {
                    text.append('.');
                }
                for (int k = 1 + random.nextInt(8); k > 0; k--) {
                    text.append(atext.charAt(random.nextInt(atext.length())));
                }
            }
            text.append('@').append(random.nextBoolean() ? "Example.COM" : "h" + i + ".example");
            Mailbox mailbox = MailboxFormat.STANDARD.readMailbox(text);
            StringBuilder sink = new StringBuilder();
            MailboxFormat.STANDARD.write(sink, mailbox);
            assertEquals(text.toString(), sink.toString(), "a mailbox is written as it was read");
            assertEquals(mailbox, MailboxFormat.STANDARD.readMailbox(sink));
            byte[] octets = ("<" + sink + ">").getBytes(StandardCharsets.UTF_8);
            assertEquals(mailbox, MailboxFormat.STANDARD.readMailbox(octets, 1, octets.length - 1));
            assertEquals(mailbox.localPart().length(), (int) MailboxFormat.STANDARD.readValue(sink,
                    (t, from, to, at) -> at - from));
        }
    }

    @Test
    void eachReadFormAnswersAndRefusesAsTheReadOfTheWholeText() {
        for (String text : TEXTS) {
            for (MailboxFormat format : List.of(MailboxFormat.STANDARD, WIDE)) {
                String expected = outcome(() -> format.readMailbox(text));
                boolean admitted = expected.startsWith("value");
                assertEquals(expected, outcome(() -> format.readMailbox(new StringBuilder(text))), text);
                String buffer = "<<" + text + ">";
                assertEquals(outcome(() -> format.readMailbox(text), 0),
                        outcome(() -> format.readMailbox(buffer, 2, buffer.length() - 1), 2), text);
                byte[] octets = buffer.getBytes(StandardCharsets.UTF_8);
                assertEquals(kind(expected), kind(outcome(() -> format.readMailbox(octets, 2, octets.length - 1))),
                        text);
                assertEquals(admitted, format.isValid(text), text);
                assertEquals(admitted, format.isValid(buffer, 2, buffer.length() - 1), text);
                assertEquals(admitted, format.isValid(octets, 2, octets.length - 1), text);
                assertEquals(admitted ? Optional.of(format.readMailbox(text)) : Optional.empty(),
                        format.tryReadMailbox(text), text);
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
        assertEquals(true, WIDE.allowDotAtomDomain());
        assertEquals(true, WIDE.allowInternationalized());
        assertEquals(4L, WIDE.minLength());
        assertEquals(40L, WIDE.maxLength());
        assertEquals(0L, MailboxFormat.STANDARD.minLength());
        assertEquals(1_024L, MailboxFormat.STANDARD.maxLength());
    }

    /** What a read of a range from {@code offset} came to, its index counted from the range's start, no message. */
    private static String outcome(Supplier<Object> read, int offset) {
        try {
            return "value " + read.get();
        } catch (MailboxSyntaxException e) {
            return "syntax " + e.reason() + " at " + (e.index() < 0 ? e.index() : e.index() - offset);
        } catch (MailboxConstraintException e) {
            return "constraint " + e.constraint() + " " + e.bound();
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
        } catch (MailboxSyntaxException e) {
            return "syntax " + e.reason() + " at " + e.index() + ": " + e.getMessage();
        } catch (MailboxConstraintException e) {
            return "constraint " + e.constraint() + " " + e.bound() + ": " + e.getMessage();
        }
    }

    /** A mailbox read under wider options is refused by a format whose read refuses its text. */
    @Test
    void aWriteOfAMailboxTheReadRefusesAppendsNothing() {
        StringBuilder sink = new StringBuilder("kept");
        Mailbox dotAtom = WIDE.readMailbox("user@a_b");
        Mailbox internationalized = WIDE.readMailbox("üser@example.com");
        assertEquals(MailboxSyntaxException.Reason.DOMAIN, assertThrows(MailboxSyntaxException.class,
                () -> MailboxFormat.STANDARD.write(sink, dotAtom)).reason());
        assertEquals(MailboxSyntaxException.Reason.CHARACTER, assertThrows(MailboxSyntaxException.class,
                () -> MailboxFormat.STANDARD.write(sink, internationalized)).reason());
        assertEquals(Constraint.MAX_LENGTH, assertThrows(MailboxConstraintException.class,
                () -> WIDE.write(sink, "a".repeat(30) + "@" + "b".repeat(10))).constraint());
        assertEquals(Constraint.MIN_LENGTH, assertThrows(MailboxConstraintException.class,
                () -> WIDE.write(sink, MailboxFormat.STANDARD.readMailbox("a@b"))).constraint());
        assertEquals("kept", sink.toString());
        assertFalse(MailboxFormat.STANDARD.isWritable(dotAtom), "a mailbox read under allowDotAtomDomain");
        assertFalse(MailboxFormat.STANDARD.isWritable(internationalized));
        assertTrue(WIDE.isWritable(dotAtom));
        assertFalse(WIDE.isWritable(MailboxFormat.STANDARD.readMailbox("a@b")), "shorter than the minimum");
        assertTrue(MailboxFormat.STANDARD.isWritable(MailboxFormat.STANDARD.readMailbox("a@b")));
        assertFalse(MailboxFormat.STANDARD.isWritable((Mailbox) null));
        assertFalse(MailboxFormat.STANDARD.isWritable((CharSequence) null));
        assertTrue(MailboxFormat.STANDARD.isWritable("a@b"));
        assertFalse(MailboxFormat.STANDARD.isWritable("a@"));
    }

    @Test
    void aFormatThrowsWhatItsRefusalsAnswerAndItsQuietReadsCallNone() {
        RuntimeException answered = new RuntimeException();
        long[] bound = new long[1];
        List<Object> formats = new ArrayList<>();
        MailboxFormat format = MailboxFormat.builder().allowDotAtomDomain(true).maxLength(10)
                .readRefusal(new MailboxFormat.ReadRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, int from, int to, MailboxFormat format,
                            MailboxSyntaxException.Reason reason, int index) {
                        formats.add(format);
                        return answered;
                    }

                    @Override
                    public RuntimeException length(CharSequence text, int from, int to, MailboxFormat format,
                            Constraint constraint, long count, long most) {
                        assertEquals(16L, count, "the count is the text's code points");
                        bound[0] = most;
                        formats.add(format);
                        return answered;
                    }
                })
                .writeRefusal(new MailboxFormat.WriteRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, MailboxFormat format,
                            MailboxSyntaxException.Reason reason, int index) {
                        formats.add(format);
                        return answered;
                    }

                    @Override
                    public RuntimeException length(MailboxFormat format, Constraint constraint, long count,
                            long most) {
                        formats.add(format);
                        return answered;
                    }
                }).build();
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.readMailbox("user@example.com")));
        assertEquals(10L, bound[0]);
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.readMailbox("@b")));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(), "@b")));
        assertSame(answered, assertThrows(RuntimeException.class,
                () -> format.write(new StringBuilder(), "user@example.com")));
        assertEquals(4, formats.size());
        for (Object handed : formats) {
            assertSame(format, handed, "each refusal is handed the format that refused");
        }
        assertFalse(format.isValid("user@example.com"));
        assertEquals(Optional.empty(), format.tryReadValue("@b", (text, from, to, at) -> {
            throw new AssertionError("a value made of a mailbox refused");
        }));
        assertEquals(Optional.of("u@b"), format.tryReadString("u@b"));
        assertThrows(IllegalArgumentException.class, () -> MailboxFormat.builder().maxLength(10).build());
        assertEquals("maxLength is 4294967296, and is from 1 to 8192", assertThrows(IllegalArgumentException.class,
                () -> MailboxFormat.builder().allowDotAtomDomain(true).maxLength(1L << 32).build()).getMessage(),
                "a long beyond an int is refused, not cut to one");
        assertTrue(assertThrows(IllegalArgumentException.class, () -> MailboxFormat.builder().maxLength(1L << 32)
                .build()).getMessage().contains("allowDotAtomDomain"), "the option it needs is named first");
    }
}
