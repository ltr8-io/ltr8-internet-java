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
import java.util.OptionalInt;
import java.util.Random;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * The limits on a text's length: what is counted, that they come before every other refusal, that no more of a text is
 * read than tells, the options that set them, and that the README states them. The suite holds each format at its
 * limits and past them; what no case states is here. A literal's characters beyond ASCII are escapes.
 */
class LengthLimitTest {

    /** The formats whose text has a limit, each read through its parser by the forms it has. */
    private enum Format {
        URI(8_192, 0, "a"), IRI(8_192, 0, "a"), TEMPLATE(8_192, 0, "a"), MAILBOX(1_024, 1, "a@b");

        final int limit;
        final int least;
        /** A text of the format, to be made longer at its end. */
        final String text;

        Format(int limit, int least, String text) {
            this.limit = limit;
            this.least = least;
            this.text = text;
        }

        /** A text of the format of {@code length} ASCII characters. */
        String of(int length) {
            return text + "a".repeat(length - text.length());
        }

        /** A parser of the format, a null option left unset. */
        Parser parser(Integer min, Integer max) {
            return switch (this) {
                case URI -> reference(Iri.uriParser(), min, max);
                case IRI -> reference(Iri.iriParser(), min, max);
                case TEMPLATE -> {
                    UriTemplateParser.Builder builder = UriTemplate.parser();
                    if (min != null) {
                        builder.minLength(min);
                    }
                    if (max != null) {
                        builder.maxLength(max);
                    }
                    UriTemplateParser built = builder.build();
                    yield new Parser(built::parse, built::tryParse, built::isValid, null);
                }
                case MAILBOX -> {
                    MailboxParser.Builder builder = Mailbox.parser().allowDotAtomDomain(true)
                            .allowInternationalized(true);
                    if (min != null) {
                        builder.minLength(min);
                    }
                    if (max != null) {
                        builder.maxLength(max);
                    }
                    MailboxParser built = builder.build();
                    yield new Parser(built::parse, built::tryParse, built::isValid, (octets, from, to) ->
                            built.parse(octets, from, to, Mailbox.value(), MailboxRefusal.throwing()));
                }
            };
        }

        private static Parser reference(IriReferenceParser.Builder builder, Integer min, Integer max) {
            if (min != null) {
                builder.minLength(min);
            }
            if (max != null) {
                builder.maxLength(max);
            }
            IriReferenceParser built = builder.build();
            return new Parser(built::parse, built::tryParse, built::isValid, (octets, from, to) ->
                    built.parse(octets, from, to, Iri::of, IriRefusal.throwing(built.grammar())));
        }
    }

    private interface Read<T, V> {
        V of(T text, int from, int to);
    }

    /** A parser's reads of a range, {@code octets} null where it has none. */
    private record Parser(Read<CharSequence, Object> parse, Read<CharSequence, Optional<?>> tryParse,
            Read<CharSequence, Boolean> isValid, Read<byte[], Object> octets) {

        String answer(String text) {
            return LengthLimitTest.answer(() -> parse.of(text, 0, text.length()));
        }

        boolean isValid(CharSequence text) {
            return isValid.of(text, 0, text.length());
        }
    }

    private static String answer(Supplier<Object> parse) {
        try {
            return "read " + parse.get();
        } catch (IriSyntaxException e) {
            return e.reason() + " " + e.index();
        } catch (UriTemplateSyntaxException e) {
            return e.reason() + " " + e.index();
        } catch (MailboxSyntaxException e) {
            return e.reason() + " " + e.index();
        } catch (IriConstraintException e) {
            assertTrue(e.iri().isEmpty());
            return e.constraint().name();
        } catch (UriTemplateConstraintException e) {
            assertTrue(e.template().isEmpty());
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
            Parser parser = format.parser(min, max);
            String expected = length < min ? "MIN_LENGTH" : length > max ? "MAX_LENGTH"
                    : format.parser(null, null).answer(text);
            answers[expected.startsWith("MIN") ? 0 : expected.startsWith("MAX") ? 1 : expected.startsWith("read") ? 2 : 3]++;
            String of = format + " " + Quote.of(text) + ", " + length + " code points, min " + min + ", max " + max;
            assertEquals(expected, parser.answer(text), of);
            // beside each end, the other half of a pair the text may begin or end with half of
            String buffer = "\uD83D" + text + "\uDE00";
            assertEquals(expected.startsWith("read"), parser.tryParse().of(buffer, 1, 1 + text.length()).isPresent(), of);
            assertEquals(expected.startsWith("read"), parser.isValid().of(buffer, 1, 1 + text.length()), of);
            if (parser.octets() != null && text.codePoints().noneMatch(c -> c >= 0xD800 && c < 0xE000)) {
                byte[] octets = ("\u20AC" + text + "\u20AC").getBytes(StandardCharsets.UTF_8);
                String answer = answer(() -> parser.octets().of(octets, 3, octets.length - 3));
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
            throw new AssertionError("a text past the limit was copied");
        }
    }

    @Test
    void noCharacterIsReadOfATextOfMoreThanTheLimit() {
        for (Format format : Format.values()) {
            Parser parser = format.parser(null, null);
            for (int length : new int[] {2 * format.limit + 1, 1 << 20, Integer.MAX_VALUE}) {
                for (char repeated : new char[] {'a', '\u0000', '\uD800'}) {
                    Watched text = new Watched(length, repeated);
                    assertFalse(parser.isValid(text));
                    assertTrue(parser.tryParse().of(text, 0, length).isEmpty());
                    assertEquals(0, text.read);
                }
            }
        }
        Watched text = new Watched(16_385, 'a');
        for (Iri.Grammar grammar : Iri.Grammar.values()) {
            assertFalse(Iri.isValid(text, grammar));
            assertTrue(Iri.tryParse(text, grammar).isEmpty());
        }
        assertFalse(UriTemplate.isValid(text));
        assertTrue(UriTemplate.tryParse(text).isEmpty());
        assertEquals(0, text.read);
    }

    /**
     * A limit of n reads at most 2n units: of 2n, n must be pairs, and a first unit that pairs with none tells. Of n + 1,
     * one must be, and units that pair with none are read until too few are left to hold it.
     */
    @Test
    void aTextIsCountedNoFurtherThanTheLimit() {
        for (Format format : Format.values()) {
            Parser parser = format.parser(null, null);
            Watched twice = new Watched(2 * format.limit, '\uD800');
            assertFalse(parser.isValid(twice));
            assertEquals(2, twice.read);
            Watched past = new Watched(format.limit + 1, 'a');
            assertFalse(parser.isValid(past));
            assertEquals(format.limit, past.read);
        }
    }

    @Test
    void aRefusalStatesTheLimitInForceAndQuotesTheRange() {
        for (Format format : Format.values()) {
            Parser parser = format.parser(5, 7);
            String long8 = format.of(8);
            assertEquals("\"" + long8 + "\" is longer than maxLength, 7 code points",
                    message(() -> parser.parse().of(long8, 0, 8)));
            String short3 = format.of(3);
            assertEquals("\"" + short3 + "\" is shorter than minLength, 5 code points",
                    message(() -> parser.parse().of("xx" + short3 + "xx", 2, 5)));
            if (parser.octets() != null) {
                byte[] octets = ("xx" + long8 + "\u00E9").getBytes(StandardCharsets.UTF_8);
                assertEquals("\"" + long8 + "\u00E9\" is longer than maxLength, 7 code points",
                        message(() -> parser.octets().of(octets, 2, 12)));
                assertEquals("\"" + short3 + "\" is shorter than minLength, 5 code points",
                        message(() -> parser.octets().of(octets, 2, 5)));
            }
            String past = "\u20AC".repeat(format.limit + 1);
            String quoted = "\"" + "\u20AC".repeat(40) + "...\" is longer than maxLength, " + format.limit
                    + " code points";
            Parser unset = format.parser(null, null);
            assertEquals(quoted, message(() -> unset.parse().of(past, 0, past.length())));
            if (unset.octets() != null) {
                byte[] octets = past.getBytes(StandardCharsets.UTF_8);
                assertEquals(quoted, message(() -> unset.octets().of(octets, 0, octets.length)));
            }
        }
    }

    /** Forty characters of four octets are quoted whole, with none of the octets about them. */
    @Test
    void aQuotationOfOctetsIsOfWholeCharacters() {
        byte[] octets = "\uD83D\uDE00".repeat(300).getBytes(StandardCharsets.UTF_8);
        assertEquals("\"" + "\uD83D\uDE00".repeat(40) + "...\" is longer than maxLength, 299 code points",
                message(() -> Format.MAILBOX.parser(null, 299).octets().of(octets, 0, 1_200)));
        Parser none = Format.IRI.parser(null, 4);
        assertEquals("\"" + "\uD83D\uDE00".repeat(40) + "\" is longer than maxLength, 4 code points",
                message(() -> none.octets().of(octets, 0, 160)));
        assertEquals("\"" + "\uD83D\uDE00".repeat(40) + "...\" is longer than maxLength, 4 code points",
                message(() -> none.octets().of(octets, 0, 164)));
    }

    private static String message(Supplier<Object> parse) {
        return assertThrows(IllegalArgumentException.class, parse::get).getMessage();
    }

    @Test
    void lengthsThatAdmitNothingOrPastTheGreatestAreRefused() {
        for (Format format : Format.values()) {
            int most = 8 * format.limit;
            String range = ", and is from " + format.least + " to " + most;
            assertEquals("minLength is negative: -1", refused(format, -1, null));
            assertEquals("maxLength is " + (format.least - 1) + range, refused(format, null, format.least - 1));
            assertEquals("maxLength is " + (most + 1) + range, refused(format, null, most + 1));
            assertEquals("minLength, " + (format.limit + 1) + ", is greater than maxLength, " + format.limit,
                    refused(format, format.limit + 1, null));
            assertEquals("minLength, 3, is greater than maxLength, 2", refused(format, 3, 2));
            Parser exact = format.parser(most, most);
            assertTrue(exact.isValid(format.of(most)));
            assertEquals("MIN_LENGTH", exact.answer(format.of(most - 1)));
            assertEquals("MAX_LENGTH", exact.answer(format.of(most + 1)));
        }
    }

    private static String refused(Format format, Integer min, Integer max) {
        return assertThrows(IllegalArgumentException.class, () -> format.parser(min, max)).getMessage();
    }

    @Test
    void aMaximumOfNoneTakesTheEmptyTextAlone() {
        for (Format format : List.of(Format.URI, Format.IRI, Format.TEMPLATE)) {
            Parser none = format.parser(null, 0);
            assertTrue(none.isValid(""));
            assertTrue(none.isValid().of("a", 1, 1));
            assertEquals("MAX_LENGTH", none.answer("a"));
        }
    }

    /** Each side of the {@code @} has a limit of its own there, and neither option is one a parser takes and ignores. */
    @Test
    void aMailboxOfAHostNameHasNoLengthOption() {
        for (boolean internationalized : new boolean[] {false, true}) {
            for (MailboxParser.Builder builder : List.of(Mailbox.parser().minLength(0),
                    Mailbox.parser().minLength(0).maxLength(1_024))) {
                builder.allowInternationalized(internationalized);
                String message = "minLength is set without allowDotAtomDomain, where each side of the '@' has its own "
                        + "limit";
                assertEquals(message, assertThrows(IllegalArgumentException.class, builder::build).getMessage());
                assertEquals(message, assertThrows(IllegalArgumentException.class,
                        builder.allowDotAtomDomain(false)::build).getMessage());
                builder.allowDotAtomDomain(true).build();
            }
        }
        assertEquals("maxLength is set without allowDotAtomDomain, where each side of the '@' has its own limit",
                assertThrows(IllegalArgumentException.class, Mailbox.parser().maxLength(1_024)::build).getMessage());
        assertEquals(OptionalInt.empty(), MailboxParser.SMTP.minLength());
        assertEquals(OptionalInt.empty(), MailboxParser.SMTP.maxLength());
        // 64 octets, 253 and the @, and beyond ASCII more, though never near the other form's limit by its own rule
        String longest = "a".repeat(64) + "@" + ("b".repeat(63) + ".").repeat(3) + "b".repeat(61);
        assertTrue(Mailbox.isValid(longest));
        assertEquals("LOCAL_PART_TOO_LONG -1", answer(() -> Mailbox.parse("a".repeat(2_000) + "@b")));
    }

    @Test
    void aParserGivesTheLengthsItHolds() {
        MailboxParser any = Mailbox.parser().allowDotAtomDomain(true).build();
        assertEquals(List.of(0, 1_024), List.of(any.minLength().orElseThrow(), any.maxLength().orElseThrow()));
        MailboxParser set = Mailbox.parser().maxLength(20).allowDotAtomDomain(true).minLength(6).build();
        assertEquals(List.of(6, 20), List.of(set.minLength().orElseThrow(), set.maxLength().orElseThrow()));
        for (IriReferenceParser unset : List.of(IriReferenceParser.URI_REFERENCE, IriReferenceParser.IRI_REFERENCE)) {
            assertEquals(List.of(0, 8_192), List.of(unset.minLength(), unset.maxLength()));
        }
        IriReferenceParser.Builder builder = Iri.uriParser().minLength(6).maxLength(20);
        IriReferenceParser reference = builder.build();
        builder.minLength(7).maxLength(21).build();
        assertEquals(List.of(6, 20), List.of(reference.minLength(), reference.maxLength()));
        assertEquals(List.of(0, 8_192), List.of(UriTemplateParser.ANY.minLength(), UriTemplateParser.ANY.maxLength()));
        UriTemplateParser template = UriTemplate.parser().minLength(6).maxLength(20).build();
        assertEquals(List.of(6, 20), List.of(template.minLength(), template.maxLength()));
    }

    /** The caller's own refusal is told of a length in both forms of text, and one that is a lambda throws. */
    @Test
    void aRefusalIsToldOfALength() {
        IriRefusal<String> reference = new IriRefusal<>() {
            @Override
            public String syntax(CharSequence text, int from, int to, IriSyntaxException.Reason reason, int index) {
                return reason + " " + index;
            }

            @Override
            public String length(CharSequence text, int from, int to, IriConstraintException.Constraint constraint,
                    int limit) {
                return text + " " + from + " " + to + " " + constraint + " " + limit;
            }
        };
        MailboxRefusal<String> mailbox = new MailboxRefusal<>() {
            @Override
            public String syntax(CharSequence text, int from, int to, MailboxSyntaxException.Reason reason, int index) {
                return reason + " " + index;
            }

            @Override
            public String length(CharSequence text, int from, int to, MailboxConstraintException.Constraint constraint,
                    int limit) {
                return text + " " + from + " " + to + " " + constraint + " " + limit;
            }
        };
        IriValue<String> read = (text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo, kind, portAt, pathFrom,
                queryAt, fragmentAt) -> "read";
        String text = "<abc@defg>";
        byte[] octets = text.getBytes(StandardCharsets.US_ASCII);
        String tooLong = text + " 1 9 MAX_LENGTH 7";
        String tooShort = text + " 1 4 MIN_LENGTH 5";
        IriReferenceParser references = Iri.iriParser().minLength(5).maxLength(7).build();
        assertEquals(tooLong, references.parse(text, 1, 9, read, reference));
        assertEquals(tooShort, references.parse(text, 1, 4, read, reference));
        assertEquals(tooLong, references.parse(octets, 1, 9, read, reference));
        assertEquals(tooShort, references.parse(octets, 1, 4, read, reference));
        IriReader<String> reader = references.reader(read, reference);
        assertEquals(tooLong, reader.read(text, 1, 9));
        assertEquals(tooShort, reader.read(octets, 1, 4));
        assertEquals("read", reader.read(text, 1, 8));
        MailboxParser mailboxes = Mailbox.parser().allowDotAtomDomain(true).minLength(5).maxLength(7).build();
        MailboxValue<String> mail = (t, from, to, at) -> "read";
        assertEquals(tooLong, mailboxes.parse(text, 1, 9, mail, mailbox));
        assertEquals(tooShort, mailboxes.parse(text, 1, 4, mail, mailbox));
        assertEquals(tooLong, mailboxes.parse(octets, 1, 9, mail, mailbox));
        assertEquals(tooShort, mailboxes.parse(octets, 1, 4, mail, mailbox));
        assertEquals(tooShort, mailboxes.reader(mail, mailbox).read(text, 1, 4));
        assertEquals("read", mailboxes.reader(mail, mailbox).read(octets, 1, 8));

        assertEquals("MAX_LENGTH", answer(() -> references.parse(text, 1, 9, read, (t, from, to, reason, index) -> "")));
        assertEquals("MIN_LENGTH", answer(() -> mailboxes.parse(octets, 1, 4, mail,
                (t, from, to, reason, index) -> "")));
    }

    /**
     * A value made, and one written, has no limit; neither has the exception of a longer text some parser took, which is
     * worded and whose reference is made by reading it again.
     */
    @Test
    void whatIsNoTextReadHasNoLimit() {
        String name = "a".repeat(20_000);
        UriTemplate template = UriTemplate.parse("https://example.com/{x}#{x}");
        Map<String, UriTemplate.Value> variables = Map.of("x", UriTemplate.Value.of(name));
        String expanded = template.expand(variables);
        assertEquals(40_021, expanded.length());
        assertEquals("MAX_LENGTH", answer(() -> template.expand(variables, IriReferenceParser.URI_REFERENCE)));
        IriReferenceParser longer = Iri.uriParser().maxLength(65_536).build();
        Iri iri = template.expand(variables, longer);
        assertEquals(expanded, iri.text());
        URI uri = iri.toJavaUri();
        assertEquals(iri, Iri.fromJavaUri(uri, Iri.Grammar.URI));
        assertEquals(Optional.of(iri), Iri.tryFromJavaUri(uri, Iri.Grammar.IRI));

        IriReferenceParser whole = Iri.uriParser().maxLength(65_536).allowFragment(false).build();
        IriConstraintException refused = assertThrows(IriConstraintException.class, () -> whole.parse(expanded));
        assertEquals(IriConstraintException.Constraint.ALLOW_FRAGMENT, refused.constraint());
        assertEquals(Optional.of(iri), refused.iri());
        assertEquals("CHARACTER 40021", answer(() -> longer.parse(expanded + "^")));
        assertEquals(Optional.empty(), longer.violation(iri));
        assertEquals(Optional.empty(), IriReferenceParser.URI_REFERENCE.violation(iri));

        String mailbox = name + "@" + name;
        assertEquals(mailbox, Mailbox.value().of(mailbox, 0, mailbox.length(), 20_000).toString());
    }

    @Test
    void theReadmeStatesTheLimits() throws IOException {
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
                int limit = number(row[2]);
                Parser unset = format.parser(null, null);
                assertTrue(unset.isValid(format.of(limit)));
                assertEquals("MAX_LENGTH", unset.answer(format.of(limit + 1)));
                int least = number(range[0]);
                int most = number(range[1]);
                format.parser(null, least);
                refused(format, null, least - 1);
                assertTrue(format.parser(null, most).isValid(format.of(most)));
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
        assertTrue(readme.contains("IriReferenceParser longer = Iri.uriParser().maxLength(20_000).build();"));
        assertTrue(readme.contains("Iri search = longer.parse(\"https://example.com/?q=\" + \"a\".repeat(10_000)); "));
        assertTrue(readme.contains("// 10,023 code points, which Iri.parse refuses"));
        String text = "https://example.com/?q=" + "a".repeat(10_000);
        assertEquals(10_023, text.length());
        assertEquals(text, Iri.uriParser().maxLength(20_000).build().parse(text).text());
        assertEquals("MAX_LENGTH", answer(() -> Iri.parse(text, Iri.Grammar.URI)));
        assertTrue(readme.contains("Mailbox.parser().allowDotAtomDomain(true).maxLength(4_096).build()"));
        assertTrue(Mailbox.parser().allowDotAtomDomain(true).maxLength(4_096).build().isValid(Format.MAILBOX.of(4_096)));
    }
}
