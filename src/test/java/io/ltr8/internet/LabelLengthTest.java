package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.internet.HostSyntaxException.Reason;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * A host name's label whose size alone puts it past 63 octets is refused for that before any other check of it: more
 * than 63 characters, or more than 59 where one is beyond ASCII. A literal's characters beyond ASCII are escapes.
 */
class LabelLengthTest {

    private static String refusal(String text) {
        HostSyntaxException thrown = assertThrows(HostSyntaxException.class,
                () -> HostNameFormat.STANDARD.readHostName(text));
        String refused = thrown.reason() + " " + thrown.index();
        assertFalse(HostNameFormat.STANDARD.isValid(text));
        assertTrue(HostNameFormat.STANDARD.tryReadHostName(text).isEmpty());
        if (!text.contains("\uD83D") || text.contains("\uDE00")) {
            byte[] octets = text.getBytes(StandardCharsets.UTF_8);
            HostSyntaxException ofOctets = assertThrows(HostSyntaxException.class,
                    () -> HostNameFormat.STANDARD.readHostName(octets, 0, octets.length));
            assertEquals(refused, ofOctets.reason() + " "
                    + new String(octets, 0, ofOctets.index(), StandardCharsets.UTF_8).length());
        }
        return refused;
    }

    /** Each label breaks another rule too, which is the reason at one character fewer. */
    @Test
    void aLabelTooLongByItsSizeIsRefusedForItFirst() {
        String[][] labels = {{"_", "LABEL_CHARACTER 2"}, {"-", "LABEL_HYPHEN 2"}, {"ab--", "RESERVED_HYPHENS 4"},
            {"xn--!", "NOT_AN_A_LABEL 2"}};
        for (String[] label : labels) {
            String rest = "a".repeat(63 - label[0].length());
            assertEquals(label[1], refusal("x." + label[0] + rest + ".example"));
            assertEquals("LABEL_TOO_LONG 2", refusal("x." + label[0] + rest + "a.example"));
        }
        String[][] beyond = {{"u\u0308", "NOT_NFC 2"}, {"\u00FC---", "RESERVED_HYPHENS 4"}, {"-\u00FC", "LABEL_HYPHEN 2"},
            {"\u0301", "LEADING_COMBINING_MARK 2"}, {"\u00DC", "CHARACTER_NOT_PERMITTED 2"},
            {"\uD83D\uDE00", "CHARACTER_NOT_PERMITTED 2"}};
        for (String[] label : beyond) {
            String rest = "a".repeat(59 - label[0].codePointCount(0, label[0].length()));
            assertEquals(label[1], refusal("x." + label[0] + rest + ".example"));
            assertEquals("LABEL_TOO_LONG 2", refusal("x." + label[0] + rest + "a.example"));
        }
    }

    /** Characters are counted, not their units; of 59, all beyond the BMP, each is judged, and none is permitted. */
    @Test
    void aLabelsSizeIsItsCharacters() {
        String pair = "\uD83D\uDE00";
        assertEquals("CHARACTER_NOT_PERMITTED 0", refusal(pair.repeat(59)));
        assertEquals("LABEL_TOO_LONG 0", refusal(pair.repeat(60)));
        assertEquals("CHARACTER_NOT_PERMITTED 0", refusal("\uD83D".repeat(59)));
        assertEquals("LABEL_TOO_LONG 0", refusal("\uD83D".repeat(60)));
        // a character of two units permitted in a label, at the most characters whose A-label may be short enough
        String extension = "\uD842\uDFB7";
        assertTrue(HostNameFormat.STANDARD.isValid("a".repeat(52) + extension));
        assertEquals("LABEL_TOO_LONG 0", refusal("a".repeat(59) + extension));
    }

    /** Short enough to be judged, and still more than 63 octets as an A-label: refused after the label's own checks. */
    @Test
    void aShorterLabelIsRefusedByItsALabel() {
        assertTrue(HostNameFormat.STANDARD.isValid("a".repeat(55) + "\u00FC"));
        String spread = "\u4E00\u9FA5\u3042\uAC00\u0E01".repeat(11);
        assertEquals("LABEL_TOO_LONG 0", refusal(spread));
        assertEquals("NOT_NFC 0", refusal(spread + "u\u0308"));
    }

    @Test
    void theRefusalSaysWhatALabelMayBe() {
        assertEquals("the text has label 1, which is more than 63 octets as an A-label, and a label is at most 63, "
                + "refused at index 0",
                assertThrows(HostSyntaxException.class,
                        () -> HostNameFormat.STANDARD.readHostName("a".repeat(64))).getMessage());
    }

    /** A host, a host and port, and a mailbox read their name by the same judgement. */
    @Test
    void everyFormatThatHoldsANameAgrees() {
        String name = "x._" + "a".repeat(63) + ".example";
        assertEquals(Reason.LABEL_TOO_LONG, assertThrows(HostSyntaxException.class,
                () -> HostFormat.STANDARD.readHost(name)).reason());
        HostPortSyntaxException port = assertThrows(HostPortSyntaxException.class,
                () -> HostPortFormat.STANDARD.readHostPort(name + ":80"));
        assertEquals("HOST 2", port.reason() + " " + port.index());
        MailboxSyntaxException mailbox = assertThrows(MailboxSyntaxException.class,
                () -> MailboxFormat.STANDARD.readMailbox("a@" + name));
        assertEquals("DOMAIN 4", mailbox.reason() + " " + mailbox.index());
    }
}
