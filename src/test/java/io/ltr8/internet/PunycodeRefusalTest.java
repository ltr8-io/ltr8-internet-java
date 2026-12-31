package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * {@link Idna#readPunycode} and {@link Idna#writePunycode}: why and where, the limit with its figure as data, the
 * write's order, and that each throws exactly where its quiet form, {@link Idna#decodePunycode} or
 * {@link Idna#encodePunycode}, answers empty.
 */
class PunycodeRefusalTest {

    private static final String SUPPLEMENTARY = "\uD83D\uDE00";

    private static PunycodeSyntaxException syntax(String text) {
        return assertThrows(PunycodeSyntaxException.class, () -> Idna.readPunycode(text), text);
    }

    private static PunycodeLimitException readLimit(String text) {
        return assertThrows(PunycodeLimitException.class, () -> Idna.readPunycode(text), text);
    }

    private static PunycodeLimitException writeLimit(String text) {
        return assertThrows(PunycodeLimitException.class, () -> Idna.writePunycode(text), text);
    }

    private static void refused(String text, PunycodeSyntaxException.Reason reason, int index) {
        PunycodeSyntaxException e = syntax(text);
        assertEquals(reason, e.reason(), text);
        assertEquals(index, e.index(), text);
        assertTrue(Idna.decodePunycode(text).isEmpty(), text);
    }

    @Test
    void aReadSaysWhyAndWhere() {
        assertEquals("b\u00FCcher", Idna.readPunycode("bcher-kva"));
        assertEquals("", Idna.readPunycode(""));
        refused("b\u00FCcher-kva", PunycodeSyntaxException.Reason.NOT_BASIC, 1);
        refused("ab" + SUPPLEMENTARY + "-a", PunycodeSyntaxException.Reason.NOT_BASIC, 2);
        refused("bcher-kv!", PunycodeSyntaxException.Reason.DIGIT, 8);
        refused("-", PunycodeSyntaxException.Reason.DIGIT, 0);
        refused("abc-" + SUPPLEMENTARY, PunycodeSyntaxException.Reason.DIGIT, 4);
        refused("a-\uD800", PunycodeSyntaxException.Reason.DIGIT, 2);
        refused("bcher-kv", PunycodeSyntaxException.Reason.TRUNCATED, 8);
        refused("a-z", PunycodeSyntaxException.Reason.TRUNCATED, 3);
        refused("99999999999", PunycodeSyntaxException.Reason.OVERFLOW, 0);
        refused("a-kva99999999999", PunycodeSyntaxException.Reason.OVERFLOW, 5);
        refused("ib9b", PunycodeSyntaxException.Reason.CODE_POINT, 0);
        refused("a-99999a", PunycodeSyntaxException.Reason.CODE_POINT, 2);
        refused("a-9999999", PunycodeSyntaxException.Reason.TRUNCATED, 9);
    }

    /** A read past 256 code points is refused before any of it is read, as a limit with its figure, at 0. */
    @Test
    void aReadPastTheLimitIsTheLimitAt0WithTheFigure() {
        for (String text : List.of("a".repeat(257), "a".repeat(256) + "\u00E9", "\u00E9".repeat(257),
                SUPPLEMENTARY.repeat(257), "\uD800".repeat(257), "!".repeat(300))) {
            PunycodeLimitException e = readLimit(text);
            assertEquals(PunycodeLimitException.Limit.TOO_LONG, e.limit());
            assertEquals(256, e.bound());
            assertEquals(0, e.index());
            assertTrue(Idna.decodePunycode(text).isEmpty());
        }
        // 256 code points, in the BMP and beyond, are read: refused for what they hold, or not at all.
        assertEquals("a".repeat(255), Idna.readPunycode("a".repeat(255) + "-"));
        assertEquals(PunycodeSyntaxException.Reason.NOT_BASIC, syntax("\u00E9".repeat(255) + "-").reason());
        assertEquals(PunycodeSyntaxException.Reason.NOT_BASIC, syntax(SUPPLEMENTARY.repeat(255) + "-").reason());
        assertEquals(PunycodeSyntaxException.Reason.DIGIT, syntax(SUPPLEMENTARY.repeat(256)).reason());
        assertInstanceOf(PunycodeParserException.class, readLimit("a".repeat(257)));
    }

    /**
     * A write refuses in the hub's order, naming no index: more than 256 code points of text, the limit; then a lone
     * surrogate, the library's refusal of a text it cannot write; then Punycode of more than 256, the limit again.
     */
    @Test
    void aWriteRefusesInTheHubsOrderWithNoIndex() {
        String surrogate = "\uD800";
        for (String text : List.of("a".repeat(257), "\u00E9".repeat(257), SUPPLEMENTARY.repeat(257),
                "\u00E9".repeat(256) + surrogate, surrogate + "a".repeat(256), "a".repeat(255) + "\u00E9")) {
            PunycodeLimitException e = writeLimit(text);
            assertEquals(PunycodeLimitException.Limit.TOO_LONG, e.limit());
            assertEquals(256, e.bound());
            assertEquals(-1, e.index());
            assertTrue(Idna.encodePunycode(text).isEmpty());
        }
        StringBuilder spread = new StringBuilder();
        for (int i = 0; i < 100; i++) {
            spread.appendCodePoint(0x4E00 + 37 * i);
        }
        String wide = spread.toString();
        assertEquals(-1, writeLimit(wide + "\u4E00").index());
        for (String text : List.of(surrogate, "a\uDFFF", wide + surrogate, surrogate + wide,
                "a".repeat(255) + surrogate)) {
            InternetTextException e = assertThrows(InternetTextException.class, () -> Idna.writePunycode(text));
            assertEquals(InternetTextException.Reason.CODE_POINT, e.reason());
            assertTrue(Idna.encodePunycode(text).isEmpty());
        }
        // Exactly 256 code points of text, and Punycode of exactly 256, are written.
        String full = "a".repeat(252) + "\u0080";
        assertEquals(256, Idna.writePunycode(full).length());
        assertEquals(Idna.encodePunycode(full), Optional.of(Idna.writePunycode(full)));
        assertEquals(256, Idna.writePunycode("a".repeat(255)).length());
        assertEquals(SUPPLEMENTARY, Idna.readPunycode(Idna.writePunycode(SUPPLEMENTARY)));
        assertThrows(NullPointerException.class, () -> Idna.writePunycode(null));
        assertThrows(NullPointerException.class, () -> Idna.readPunycode(null));
    }

    /** No refusal holds anything of the text: its message names the reason, the place and the figure alone. */
    @Test
    void aRefusalHoldsNothingOfTheText() {
        String marker = "zqxj";
        for (Runnable refused : List.<Runnable>of(() -> Idna.readPunycode(marker + "-!"),
                () -> Idna.readPunycode(marker + "\u00E9-a"), () -> Idna.readPunycode(marker.repeat(65)),
                () -> Idna.writePunycode(marker.repeat(65)), () -> Idna.writePunycode(marker + "\uD800"),
                () -> Idna.writePunycode(marker + "a".repeat(251) + "\u00E9"))) {
            RuntimeException e = assertThrows(RuntimeException.class, refused::run);
            assertFalse(e.getMessage().contains(marker), e.getMessage());
            assertNull(e.getCause());
            assertTrue(e instanceof PunycodeParserException || e instanceof InternetTextException, e.toString());
        }
    }

    /**
     * Over a few hundred thousand texts, of the digits, the delimiter, ASCII, a character beyond it and a surrogate, at
     * lengths about the limit: each form that throws throws exactly where its quiet form is empty, and answers the
     * same text where it is not.
     */
    @Test
    void theFormsThatThrowThrowExactlyWhereTheQuietFormsAreEmpty() {
        Random random = new Random(79);
        String[] pieces = {"a", "b", "z", "0", "9", "-", "!", "\u00E9", "\u4E00", SUPPLEMENTARY, "\uD800", "k", "v"};
        int reads = 0;
        int writes = 0;
        for (int n = 0; n < 300_000; n++) {
            int length = random.nextInt(8) == 0 ? 250 + random.nextInt(12) : random.nextInt(12);
            StringBuilder text = new StringBuilder();
            int mix = 1 + random.nextInt(pieces.length);
            for (int i = 0; i < length; i++) {
                text.append(pieces[random.nextInt(mix)]);
            }
            String t = text.toString();
            Optional<String> read;
            try {
                read = Optional.of(Idna.readPunycode(t));
                reads++;
            } catch (PunycodeParserException e) {
                read = Optional.empty();
            }
            assertEquals(Idna.decodePunycode(t), read, t);
            Optional<String> written;
            try {
                written = Optional.of(Idna.writePunycode(t));
                writes++;
            } catch (PunycodeLimitException | InternetTextException e) {
                written = Optional.empty();
            }
            assertEquals(Idna.encodePunycode(t), written, t);
        }
        assertTrue(reads > 10_000 && writes > 10_000, reads + " read, " + writes + " written");
    }
}
