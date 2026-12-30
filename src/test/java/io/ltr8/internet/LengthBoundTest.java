package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.unicode.units.Quote;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * The bounds on a text's length: what is counted, that they come before every other refusal, that no more of a text is
 * read than tells, the options that set them, and that the README states them. The suite holds each format at its
 * bounds and past them; what no case states is here. A literal's characters beyond ASCII are escapes.
 */
class LengthBoundTest {

    /** The formats whose text has a bound, each read through its library format by the forms it has. */
    private enum Format {
        URI(8_192, 0, "a"), IRI(8_192, 0, "a"), TEMPLATE(8_192, 0, "a"), MAILBOX(1_024, 1, "a@b");

        final int bound;
        final int least;
        /** A text of the format, to be made longer at its end. */
        final String text;

        Format(int bound, int least, String text) {
            this.bound = bound;
            this.least = least;
            this.text = text;
        }

        /** A text of the format of {@code length} ASCII characters. */
        String of(int length) {
            return text + "a".repeat(length - text.length());
        }

        /** The reads of a format of the text, a null option left unset. */
        Reads reads(Integer min, Integer max) {
            return figures(min == null ? null : (long) min, max == null ? null : (long) max);
        }

        /** As {@link #reads}, of figures a builder takes as a {@code long}. */
        Reads figures(Long min, Long max) {
            return switch (this) {
                case URI -> reference(IriFormat.builder().grammar(Iri.Grammar.URI), min, max);
                case IRI -> reference(IriFormat.builder(), min, max);
                case TEMPLATE -> {
                    UriTemplateFormat.Builder builder = UriTemplateFormat.builder();
                    if (min != null) {
                        builder.minLength(min);
                    }
                    if (max != null) {
                        builder.maxLength(max);
                    }
                    UriTemplateFormat built = builder.build();
                    yield new Reads(built::readUriTemplate, built::tryReadUriTemplate, built::isValid, null);
                }
                case MAILBOX -> {
                    MailboxFormat.Builder builder = MailboxFormat.builder().allowDotAtomDomain(true)
                            .allowInternationalized(true);
                    if (min != null) {
                        builder.minLength(min);
                    }
                    if (max != null) {
                        builder.maxLength(max);
                    }
                    MailboxFormat built = builder.build();
                    yield new Reads(built::readMailbox, built::tryReadMailbox, built::isValid, built::readMailbox);
                }
            };
        }

        private static Reads reference(IriFormat.Builder builder, Long min, Long max) {
            if (min != null) {
                builder.minLength(min);
            }
            if (max != null) {
                builder.maxLength(max);
            }
            IriFormat built = builder.build();
            return new Reads(built::readIri, built::tryReadIri, built::isValid, built::readIri);
        }
    }

    private interface Read<T, V> {
        V of(T text, int from, int to);
    }

    /** A format's reads of a range, {@code octets} null where it has none. */
    private record Reads(Read<CharSequence, Object> read, Read<CharSequence, Optional<?>> tryRead,
            Read<CharSequence, Boolean> isValid, Read<byte[], Object> octets) {

        String answer(String text) {
            return LengthBoundTest.answer(() -> read.of(text, 0, text.length()));
        }

        boolean isValid(CharSequence text) {
            return isValid.of(text, 0, text.length());
        }
    }

    private static String answer(Supplier<Object> read) {
        try {
            return "read " + read.get();
        } catch (IriSyntaxException e) {
            return e.reason() + " " + e.index();
        } catch (UriTemplateSyntaxException e) {
            return e.reason() + " " + e.index();
        } catch (MailboxSyntaxException e) {
            return e.reason() + " " + e.index();
        } catch (IriConstraintException e) {
            return e.constraint().name();
        } catch (UriTemplateConstraintException e) {
            return e.constraint().name();
        } catch (MailboxConstraintException e) {
            return e.constraint().name();
        }
    }

    /** Texts of every width of character, of the format and not, under lengths about their own. */
    @Test
    void everyTextIsHeldToItsCodePoints() {
        String[] pieces = {"a", "b", ".", "/", "%41", "%", "{x}", "\u00E9", "\u07FF", "\u0800", "\u20AC", "\uFFFF",
            "\uD83D\uDE00", "\uD83D", "\uDE00"};
        Random random = new Random(12);
        int[] answers = new int[4];
        for (int i = 0; i < 40_000; i++) {
            Format format = Format.values()[i % 4];
            StringBuilder written = new StringBuilder(format.text);
            for (int n = random.nextInt(12); n > 0; n--) {
                written.append(pieces[random.nextInt(i % 8 < 4 ? 3 : pieces.length)]);
            }
            String text = written.toString();
            int length = text.codePointCount(0, text.length());
            int max = length + random.nextInt(-Math.min(3, length - 1), 4);
            int min = Math.clamp(length + random.nextInt(-3, 4), 0, max);
            Reads reads = format.reads(min, max);
            String expected = length < min ? "MIN_LENGTH" : length > max ? "MAX_LENGTH"
                    : format.reads(null, null).answer(text);
            answers[expected.startsWith("MIN") ? 0 : expected.startsWith("MAX") ? 1 : expected.startsWith("read") ? 2 : 3]++;
            String of = format + " " + Quote.of(text) + ", " + length + " code points, min " + min + ", max " + max;
            assertEquals(expected, reads.answer(text), of);
            // beside each end, the other half of a pair the text may begin or end with half of
            String buffer = "\uD83D" + text + "\uDE00";
            assertEquals(expected.startsWith("read"), reads.tryRead().of(buffer, 1, 1 + text.length()).isPresent(), of);
            assertEquals(expected.startsWith("read"), reads.isValid().of(buffer, 1, 1 + text.length()), of);
            if (reads.octets() != null && text.codePoints().noneMatch(c -> c >= 0xD800 && c < 0xE000)) {
                byte[] octets = ("\u20AC" + text + "\u20AC").getBytes(StandardCharsets.UTF_8);
                String answer = answer(() -> reads.octets().of(octets, 3, octets.length - 3));
                // an index of a syntax refusal counts octets there
                assertEquals(expected.replaceAll(" [0-9]+$", ""), answer.replaceAll(" [0-9]+$", ""), of);
            }
        }
        for (int answer : answers) {
            assertTrue(answer > 2_000, java.util.Arrays.toString(answers));
        }
    }

    /** One character repeated, that counts how much of it was read. */
    private static final class Watched implements CharSequence {

        private final int length;
        private final char repeated;
        private long read;

        Watched(int length, char repeated) {
            this.length = length;
            this.repeated = repeated;
        }

        @Override
        public int length() {
            return length;
        }

        @Override
        public char charAt(int index) {
            read++;
            return repeated;
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            throw new AssertionError("a text past the bound was copied");
        }
    }

    @Test
    void noCharacterIsReadOfATextOfMoreThanTheBound() {
        for (Format format : Format.values()) {
            Reads reads = format.reads(null, null);
            for (int length : new int[] {2 * format.bound + 1, 1 << 20, Integer.MAX_VALUE}) {
                for (char repeated : new char[] {'a', '\u0000', '\uD800'}) {
                    Watched text = new Watched(length, repeated);
                    assertFalse(reads.isValid(text));
                    assertTrue(reads.tryRead().of(text, 0, length).isEmpty());
                    assertEquals(0, text.read);
                }
            }
        }
        Watched text = new Watched(16_385, 'a');
        for (Iri.Grammar grammar : Iri.Grammar.values()) {
            IriFormat standard = IriFormat.builder().grammar(grammar).build();
            assertFalse(standard.isValid(text));
            assertTrue(standard.tryReadIri(text).isEmpty());
        }
        assertFalse(UriTemplateFormat.STANDARD.isValid(text));
        assertTrue(UriTemplateFormat.STANDARD.tryReadUriTemplate(text).isEmpty());
        assertEquals(0, text.read);
    }

    /**
     * A bound of n reads at most 2n units: of 2n, n must be pairs, and a first unit that pairs with none tells. Of n + 1,
     * one must be, and units that pair with none are read until too few are left to hold it.
     */
    @Test
    void aTextIsCountedNoFurtherThanTheBound() {
        for (Format format : Format.values()) {
            Reads reads = format.reads(null, null);
            Watched twice = new Watched(2 * format.bound, '\uD800');
            assertFalse(reads.isValid(twice));
            assertEquals(2, twice.read);
            Watched past = new Watched(format.bound + 1, 'a');
            assertFalse(reads.isValid(past));
            assertEquals(format.bound, past.read);
        }
    }

    @Test
    void aRefusalStatesTheBoundInForce() {
        for (Format format : Format.values()) {
            Reads reads = format.reads(5, 7);
            String long8 = format.of(8);
            assertEquals("the text is longer than maxLength, 7 code points",
                    message(() -> reads.read().of(long8, 0, 8)));
            String short3 = format.of(3);
            assertEquals("the text is shorter than minLength, 5 code points",
                    message(() -> reads.read().of("xx" + short3 + "xx", 2, 5)));
            if (reads.octets() != null) {
                byte[] octets = ("xx" + long8 + "\u00E9").getBytes(StandardCharsets.UTF_8);
                assertEquals("the text is longer than maxLength, 7 code points",
                        message(() -> reads.octets().of(octets, 2, 12)));
                assertEquals("the text is shorter than minLength, 5 code points",
                        message(() -> reads.octets().of(octets, 2, 5)));
            }
            String past = "\u20AC".repeat(format.bound + 1);
            String stated = "the text is longer than maxLength, " + format.bound + " code points";
            Reads unset = format.reads(null, null);
            assertEquals(stated, message(() -> unset.read().of(past, 0, past.length())));
            if (unset.octets() != null) {
                byte[] octets = past.getBytes(StandardCharsets.UTF_8);
                assertEquals(stated, message(() -> unset.octets().of(octets, 0, octets.length)));
            }
        }
    }

    private static String message(Supplier<Object> read) {
        return assertThrows(IllegalArgumentException.class, read::get).getMessage();
    }

    @Test
    void lengthsThatAdmitNothingOrPastTheGreatestAreRefused() {
        for (Format format : Format.values()) {
            int most = 8 * format.bound;
            String range = ", and is from " + format.least + " to " + most;
            assertEquals("minLength is negative: -1", refused(format, -1, null));
            assertEquals("maxLength is " + (format.least - 1) + range, refused(format, null, format.least - 1));
            assertEquals("maxLength is " + (most + 1) + range, refused(format, null, most + 1));
            assertEquals("minLength, " + (format.bound + 1) + ", is greater than maxLength, " + format.bound,
                    refused(format, format.bound + 1, null));
            assertEquals("minLength, 3, is greater than maxLength, 2", refused(format, 3, 2));
            Reads exact = format.reads(most, most);
            assertTrue(exact.isValid(format.of(most)));
            assertEquals("MIN_LENGTH", exact.answer(format.of(most - 1)));
            assertEquals("MAX_LENGTH", exact.answer(format.of(most + 1)));
        }
    }

    private static String refused(Format format, Integer min, Integer max) {
        return assertThrows(IllegalArgumentException.class, () -> format.reads(min, max)).getMessage();
    }

    @Test
    void aMaximumOfNoneTakesTheEmptyTextAlone() {
        for (Format format : List.of(Format.URI, Format.IRI, Format.TEMPLATE)) {
            Reads none = format.reads(null, 0);
            assertTrue(none.isValid(""));
            assertTrue(none.isValid().of("a", 1, 1));
            assertEquals("MAX_LENGTH", none.answer("a"));
        }
    }

    /** Each side of the {@code @} has a bound of its own there, and neither option is one a format takes and ignores. */
    @Test
    void aMailboxOfAHostNameHasNoLengthOption() {
        for (boolean internationalized : new boolean[] {false, true}) {
            for (MailboxFormat.Builder builder : List.of(MailboxFormat.builder().minLength(0),
                    MailboxFormat.builder().minLength(0).maxLength(1_024))) {
                builder.allowInternationalized(internationalized);
                String message = "minLength is set without allowDotAtomDomain, where each side of the '@' has its own "
                        + "bound";
                assertEquals(message, assertThrows(IllegalArgumentException.class, builder::build).getMessage());
                assertEquals(message, assertThrows(IllegalArgumentException.class,
                        builder.allowDotAtomDomain(false)::build).getMessage());
                builder.allowDotAtomDomain(true).build();
            }
        }
        assertEquals("maxLength is set without allowDotAtomDomain, where each side of the '@' has its own bound",
                assertThrows(IllegalArgumentException.class, MailboxFormat.builder().maxLength(1_024)::build)
                        .getMessage());
        assertEquals(0, MailboxFormat.STANDARD.minLength());
        assertEquals(1_024, MailboxFormat.STANDARD.maxLength());
        // 64 octets, 253 and the @, and beyond ASCII more, though never near the other form's bound by its own rule
        String longest = "a".repeat(64) + "@" + ("b".repeat(63) + ".").repeat(3) + "b".repeat(61);
        assertTrue(MailboxFormat.STANDARD.isValid(longest));
        assertEquals("LOCAL_PART_TOO_LONG -1", answer(() -> MailboxFormat.STANDARD.readMailbox("a".repeat(2_000) + "@b")));
    }

    /** Each bound is the one in force: what was given, else the default, 0 for a minimum. */
    @Test
    void aFormatGivesTheLengthsItHolds() {
        MailboxFormat any = MailboxFormat.builder().allowDotAtomDomain(true).build();
        assertEquals(0, any.minLength());
        assertEquals(1_024, any.maxLength());
        MailboxFormat set = MailboxFormat.builder().maxLength(20).allowDotAtomDomain(true).minLength(6).build();
        assertEquals(6, set.minLength());
        assertEquals(20, set.maxLength());
        assertEquals(3, MailboxFormat.builder().allowDotAtomDomain(true).minLength(3).build().minLength());
        for (IriFormat unset : List.of(IriFormat.builder().grammar(Iri.Grammar.URI).build(), IriFormat.STANDARD)) {
            assertEquals(0, unset.minLength());
            assertEquals(8_192, unset.maxLength());
        }
        IriFormat.Builder builder = IriFormat.builder().grammar(Iri.Grammar.URI).minLength(6).maxLength(20);
        IriFormat reference = builder.build();
        builder.minLength(7).maxLength(21).build();
        assertEquals(6, reference.minLength());
        assertEquals(20, reference.maxLength());
        assertEquals(0, UriTemplateFormat.STANDARD.minLength());
        assertEquals(8_192, UriTemplateFormat.STANDARD.maxLength());
        UriTemplateFormat template = UriTemplateFormat.builder().minLength(6).maxLength(20).build();
        assertEquals(6, template.minLength());
        assertEquals(20, template.maxLength());
    }

    /** A length is a {@code long}, and one beyond an {@code int} is refused as one just past the range is. */
    @Test
    void aFigureBeyondAnIntIsRefusedAsAnyOutOfRange() {
        long past = Integer.MAX_VALUE + 1L;
        for (Format format : Format.values()) {
            String range = ", and is from " + format.least + " to " + 8 * format.bound;
            assertEquals("maxLength is " + past + range, refusedFigures(format, null, past));
            assertEquals("maxLength is " + Long.MAX_VALUE + range, refusedFigures(format, null, Long.MAX_VALUE));
            assertEquals("maxLength is " + Long.MIN_VALUE + range, refusedFigures(format, null, Long.MIN_VALUE));
            assertEquals("minLength is negative: " + Long.MIN_VALUE, refusedFigures(format, Long.MIN_VALUE, null));
            assertEquals("minLength, " + past + ", is greater than maxLength, " + format.bound,
                    refusedFigures(format, past, null));
            Reads most = format.figures(8L * format.bound, 8L * format.bound);
            assertTrue(most.isValid(format.of(8 * format.bound)));
        }
        assertEquals("maxLength is set without allowDotAtomDomain, where each side of the '@' has its own bound",
                assertThrows(IllegalArgumentException.class, MailboxFormat.builder().maxLength(past)::build)
                        .getMessage());
    }

    private static String refusedFigures(Format format, Long min, Long max) {
        return assertThrows(IllegalArgumentException.class, () -> format.figures(min, max)).getMessage();
    }

    /** The caller's own refusal is told of a length in both forms of text. */
    @Test
    void aRefusalIsToldOfALength() {
        IriFormat.ReadRefusal reference = new IriFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, IriFormat format,
                    IriSyntaxException.Reason reason, int index) {
                return new Told(reason + " " + index);
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, IriFormat format,
                    IriConstraintException.Constraint constraint, long count, long bound) {
                return new Told(text + " " + from + " " + to + " " + constraint + " " + bound);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, IriFormat format,
                    IriConstraintException.Constraint constraint, int schemeEnd) {
                return new Told(constraint.name());
            }
        };
        MailboxFormat.ReadRefusal mailbox = new MailboxFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, MailboxFormat format,
                    MailboxSyntaxException.Reason reason, int index) {
                return new Told(reason + " " + index);
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, MailboxFormat format,
                    MailboxConstraintException.Constraint constraint, long count, long bound) {
                return new Told(text + " " + from + " " + to + " " + constraint + " " + bound);
            }
        };
        UriTemplateFormat.ReadRefusal template = new UriTemplateFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence t, int from, int to, UriTemplateFormat format,
                    UriTemplateSyntaxException.Reason reason, int index) {
                return new Told(reason + " " + index);
            }

            @Override
            public RuntimeException length(CharSequence t, int from, int to, UriTemplateFormat format,
                    UriTemplateConstraintException.Constraint constraint, long count, long bound) {
                return new Told(t + " " + from + " " + to + " " + constraint + " " + bound);
            }

            @Override
            public RuntimeException bound(CharSequence t, int from, int to, UriTemplateFormat format,
                    UriTemplateConstraintException.Constraint constraint, long level, long bound) {
                return new Told(constraint.name());
            }
        };
        IriValue<String> read = (text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo, kind, portAt, pathFrom,
                queryAt, fragmentAt) -> "read";
        String text = "<abc@defg>";
        byte[] octets = text.getBytes(StandardCharsets.US_ASCII);
        String tooLong = text + " 1 9 MAX_LENGTH 7";
        String tooShort = text + " 1 4 MIN_LENGTH 5";
        IriFormat references = IriFormat.builder().minLength(5).maxLength(7).readRefusal(reference).build();
        assertEquals(tooLong, told(() -> references.readValue(text, 1, 9, read)));
        assertEquals(tooShort, told(() -> references.readValue(text, 1, 4, read)));
        assertEquals(tooLong, told(() -> references.readValue(octets, 1, 9, read)));
        assertEquals(tooShort, told(() -> references.readValue(octets, 1, 4, read)));
        assertEquals("read", references.readValue(text, 1, 8, read));
        MailboxFormat mailboxes = MailboxFormat.builder().allowDotAtomDomain(true).minLength(5).maxLength(7)
                .readRefusal(mailbox).build();
        MailboxValue<String> readMailbox = (t, from, to, at) -> "read";
        assertEquals(tooLong, told(() -> mailboxes.readValue(text, 1, 9, readMailbox)));
        assertEquals(tooShort, told(() -> mailboxes.readValue(text, 1, 4, readMailbox)));
        assertEquals(tooLong, told(() -> mailboxes.readValue(octets, 1, 9, readMailbox)));
        assertEquals(tooShort, told(() -> mailboxes.readValue(octets, 1, 4, readMailbox)));
        assertEquals("read", mailboxes.readValue(octets, 1, 8, readMailbox));
        UriTemplateFormat templates = UriTemplateFormat.builder().minLength(5).maxLength(7).readRefusal(template)
                .build();
        UriTemplateValue<String> readTemplate = (t, from, to, level) -> "read";
        assertEquals(tooLong, told(() -> templates.readValue(text, 1, 9, readTemplate)));
        assertEquals(tooShort, told(() -> templates.readValue(text, 1, 4, readTemplate)));
        assertEquals("read", templates.readValue("<abc@def>", 1, 8, readTemplate));
    }

    /** What a caller's refusal answered, as the exception a read throws. */
    private static final class Told extends RuntimeException {

        Told(String told) {
            super(told, null, false, false);
        }
    }

    private static String told(Supplier<Object> read) {
        return assertThrows(Told.class, read::get).getMessage();
    }

    /**
     * A value made, and one written, has no bound; neither has the exception of a longer text some format took.
     */
    @Test
    void whatIsNoTextReadHasNoBound() {
        String name = "a".repeat(20_000);
        UriTemplate template = UriTemplateFormat.STANDARD.readUriTemplate("https://example.com/{x}#{x}");
        Map<String, UriTemplate.Value> variables = Map.of("x", UriTemplate.Value.of(name));
        String expanded = template.expand(variables);
        assertEquals(40_021, expanded.length());
        IriFormat standard = IriFormat.builder().grammar(Iri.Grammar.URI).build();
        assertEquals("MAX_LENGTH", answer(() -> template.expand(variables, standard)));
        IriFormat longer = IriFormat.builder().grammar(Iri.Grammar.URI).maxLength(65_536).build();
        Iri iri = template.expand(variables, longer);
        assertEquals(expanded, iri.text());
        URI uri = iri.toJavaUri();
        assertEquals(iri, Iri.fromJavaUri(uri, longer));
        assertEquals(Optional.of(iri), Iri.tryFromJavaUri(uri, IriFormat.builder().maxLength(65_536).build()));
        assertEquals("MAX_LENGTH", answer(() -> Iri.fromJavaUri(uri, standard)),
                "a URI's text is read through the format, and its bound with it");
        assertEquals(Optional.empty(), Iri.tryFromJavaUri(uri, standard));

        IriFormat whole = IriFormat.builder().grammar(Iri.Grammar.URI).maxLength(65_536).refuseFragment(true).build();
        IriSyntaxException refused = assertThrows(IriSyntaxException.class, () -> whole.readIri(expanded));
        assertEquals(IriSyntaxException.Reason.FRAGMENT, refused.reason());
        assertEquals(expanded.indexOf('#'), refused.index());
        assertEquals("CHARACTER 40021", answer(() -> longer.readIri(expanded + "^")));
        // A write is judged as the format's read: the standard format refuses the text's length.
        assertTrue(longer.isWritable(iri));
        assertFalse(standard.isWritable(iri));

        String mailbox = name + "@" + name;
        assertEquals(mailbox, Mailbox.value().of(mailbox, 0, mailbox.length(), 20_000).toString());
    }

    @Test
    void theReadmeStatesTheBounds() throws IOException {
        List<String[]> rows = Files.readString(Path.of("README.md")).lines()
                .dropWhile(line -> !line.startsWith("| What is read | Default `maxLength` | From, to |")).skip(2)
                .takeWhile(line -> line.startsWith("|")).map(row -> row.split("\\|")).toList();
        assertEquals(3, rows.size());
        List<List<Format>> formats = List.of(List.of(Format.URI, Format.IRI), List.of(Format.TEMPLATE),
                List.of(Format.MAILBOX));
        for (int i = 0; i < 3; i++) {
            String[] row = rows.get(i);
            assertTrue(row[1].contains(List.of("reference", "URI Template", "mailbox").get(i)), row[1]);
            String[] range = row[3].split(",? to ");
            for (Format format : formats.get(i)) {
                int bound = number(row[2]);
                Reads unset = format.reads(null, null);
                assertTrue(unset.isValid(format.of(bound)));
                assertEquals("MAX_LENGTH", unset.answer(format.of(bound + 1)));
                int least = number(range[0]);
                int most = number(range[1]);
                format.reads(null, least);
                refused(format, null, least - 1);
                assertTrue(format.reads(null, most).isValid(format.of(most)));
                refused(format, null, most + 1);
            }
        }
    }

    private static int number(String cell) {
        int number = Integer.parseInt(cell.strip().replace(",", ""));
        assertEquals(cell.strip(), String.format(Locale.ROOT, "%,d", number));
        return number;
    }

    @Test
    void theReadmesExampleDoesWhatItSays() throws IOException {
        String readme = Files.readString(Path.of("README.md"));
        assertTrue(readme.contains(
                "IriFormat longer = IriFormat.builder().grammar(Iri.Grammar.URI).maxLength(20_000).build();"));
        assertTrue(readme.contains("Iri search = longer.readIri(\"https://example.com/?q=\" + \"a\".repeat(10_000)); "));
        assertTrue(readme.contains("// 10,023 code points, which IriFormat.STANDARD refuses"));
        String text = "https://example.com/?q=" + "a".repeat(10_000);
        assertEquals(10_023, text.length());
        assertEquals(text, IriFormat.builder().grammar(Iri.Grammar.URI).maxLength(20_000).build().readIri(text).text());
        assertEquals("MAX_LENGTH", answer(() -> IriFormat.STANDARD.readIri(text)));
        assertTrue(readme.contains("MailboxFormat.builder().allowDotAtomDomain(true).maxLength(4_096).build()"));
        assertTrue(MailboxFormat.builder().allowDotAtomDomain(true).maxLength(4_096).build()
                .isValid(Format.MAILBOX.of(4_096)));
    }
}
