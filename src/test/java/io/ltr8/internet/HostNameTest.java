package io.ltr8.internet;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A host name in either label form, one value per name. A literal's characters beyond ASCII are escapes. */
class HostNameTest {

    /** {@code bücher.example}. */
    private static final String BUCHER = "b\u00FCcher.example";

    private static String refused(String text) {
        return assertThrows(HostSyntaxException.class, () -> HostName.parse(text)).getMessage();
    }

    @Test
    void anLdhNameIsItselfLowercased() {
        HostName name = HostName.parse("Api.Example.COM");
        assertEquals("api.example.com", name.unicode());
        assertEquals("api.example.com", name.ascii());
        assertFalse(name.isIdn());
        assertEquals(HostName.parse("api.example.com"), name);
    }

    @Test
    void aULabelAndItsALabelAreOneName() {
        HostName unicode = HostName.parse(BUCHER);
        HostName ascii = HostName.parse("xn--bcher-kva.example");
        assertEquals(unicode, ascii);
        assertEquals(unicode.hashCode(), ascii.hashCode());
        assertEquals(BUCHER, ascii.unicode());
        assertEquals("xn--bcher-kva.example", unicode.ascii());
        assertTrue(unicode.isIdn() && ascii.isIdn());
        assertEquals(BUCHER, ascii.toString());
    }

    @Test
    void anALabelFoldsAsciiCase() {
        assertEquals(BUCHER, HostName.parse("XN--BCHER-KVA.Example").unicode());
    }

    /** {@code ตัวอย่าง.ไทย}, IANA's Thai test name. */
    @Test
    void aThaiName() {
        HostName thai = HostName.parse("\u0E15\u0E31\u0E27\u0E2D\u0E22\u0E48\u0E32\u0E07.\u0E44\u0E17\u0E22");
        assertTrue(thai.ascii().startsWith("xn--"));
        assertEquals(thai, HostName.parse(thai.ascii()));
    }

    @Test
    void anArabicNameMeetsTheBidiRule() {
        assertTrue(HostName.parse("\u0645\u062B\u0627\u0644.example").isIdn());
        assertTrue(refused("1abc.\u0645\u062B\u0627\u0644").contains("Bidi rule"));
    }

    @Test
    void uppercaseBeyondAsciiIsRefusedWithItsFix() {
        String message = refused("B\u00DCCHER.example");
        assertTrue(message.contains("an uppercase character"), message);
        assertTrue(message.contains("write it in lowercase"), message);
    }

    @Test
    void aFullwidthSpellingIsRefused() {
        String message = refused("\uFF45xample.com");
        assertTrue(message.contains("a character IDNA2008 does not permit"), message);
    }

    /**
     * U+20BB7, two {@code char}s and four octets, before the fault: an index counts its own text's units. U+104A0, a
     * digit, is read whole too.
     */
    @Test
    void aRefusalAfterACharacterBeyondTheBmpIsIndexedInTheTextsOwnUnits() {
        refusedAt("\uD842\uDFB7\u00DC.example", HostSyntaxException.Reason.CHARACTER_NOT_PERMITTED, 2, 4);
        refusedAt("\uD842\uDFB7a-.example", HostSyntaxException.Reason.LABEL_HYPHEN, 3, 5);
        refusedAt("\uD842\uDFB7.a_b", HostSyntaxException.Reason.LABEL_CHARACTER, 4, 6);
        refusedAt("a\uD83D\uDE00.example", HostSyntaxException.Reason.CHARACTER_NOT_PERMITTED, 1, 1);
        refusedAt("\uD842\uDFB7\uD842.example", HostSyntaxException.Reason.CHARACTER_NOT_PERMITTED, 2, -1);
        refusedAt("a.\uD802\uDC00a", HostSyntaxException.Reason.BIDI_RULE, 2, 2);
        refusedAt("\uD842\uDFB7.\uD801\uDCA0a", HostSyntaxException.Reason.LAST_LABEL_DIGIT, 3, 5);
    }

    /** {@code octetIndex} is -1 for a text holding a lone surrogate, which no octets encode. */
    private static void refusedAt(String text, HostSyntaxException.Reason reason, int index, int octetIndex) {
        HostNameRefusal<Object> refusal = SyntaxRefusals.hostName((read, from, to, why, at) -> List.of(why, at));
        assertEquals(List.of(reason, index), HostNameParser.ANY.parse(text, (read, from, to, idn) -> "read", refusal));
        if (octetIndex >= 0) {
            byte[] octets = text.getBytes(StandardCharsets.UTF_8);
            assertEquals(List.of(reason, octetIndex), HostNameParser.ANY.parse(octets, 0, octets.length,
                    (read, from, to, idn) -> "read", refusal));
        }
    }

    @Test
    void theValueFunctionCalledDirectlyJudgesItsRange() {
        assertEquals("a.example", HostName.value().of("<A.example>", 1, 10, false).ascii());
        assertEquals(BUCHER, HostName.value().of(BUCHER, 0, BUCHER.length(), true).unicode());
        assertThrows(IllegalArgumentException.class, () -> HostName.value().of("a b", 0, 3, false));
        assertThrows(IllegalArgumentException.class, () -> HostName.value().of("a.example", 0, 9, true));
        assertThrows(IllegalArgumentException.class, () -> HostName.value().of(BUCHER, 0, BUCHER.length(), false));
    }

    @Test
    void aDecomposedULabelIsRefused() {
        String message = refused("bu\u0308cher.example");
        assertTrue(message.contains("Normalization Form C"), message);
    }

    @Test
    void theBoundaries() {
        assertTrue(refused("example.com.").contains("write it without the dot"));
        assertTrue(refused("b%C3%BCcher.example").contains("percent-encoded"));
        assertTrue(refused("192.0.2.1").contains("IPv4 address"));
        assertTrue(refused("_dmarc.example.com").contains("other than a letter, a digit and a hyphen"));
        assertTrue(refused("example-.com").contains("hyphen"));
        assertTrue(refused("ab--cd.example").contains("reserved for A-labels"));
        assertTrue(refused("a..b").contains("empty label"));
        assertTrue(refused("").contains("empty"));
    }

    @Test
    void lengthsAreCountedInTheALabelForm() {
        assertTrue(refused("a".repeat(64) + ".example").contains("at most 63"));
        HostName.parse("a".repeat(63) + ".example");
        String long1 = ("a".repeat(63) + ".").repeat(3) + "a".repeat(61);
        assertEquals(253, HostName.parse(long1).ascii().length());
        assertTrue(refused(long1 + "a").contains("at most 253"));
    }

    @Test
    void aFakeALabelIsRefused() {
        assertTrue(refused("xn--abc.example").contains("not an A-label")
                || refused("xn--abc.example").contains("U-label"));
        assertTrue(refused("xn--example-.example").contains("not an A-label"));
    }

    @Test
    void contextualCharactersFollowTheirRules() {
        HostName.parse("\u0915\u094D\u200D\u0937.example");
        assertTrue(refused("a\u200Db.example").contains("contextual rule"));
    }

    @Test
    void aDigitMayLeadAnyLabelButTheLast() {
        assertEquals("3com.example", HostName.parse("3com.example").unicode());
        assertEquals("localhost", HostName.parse("localhost").unicode());
        assertNotEquals(HostName.parse("a.example"), HostName.parse("b.example"));
    }
}
