package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.ltr8.unicode.units.CodePoints;
import io.ltr8.unicode.units.Utf8;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Octets are read as UTF-8 and nothing wider: no overlong form, no surrogate, nothing beyond U+10FFFF. */
class OctetsTest {

    private static final CharsetDecoder DECODER = StandardCharsets.UTF_8.newDecoder();

    /** Every lead and second octet, with the third and fourth at and beside the bounds of a continuation octet. */
    @Test
    void aSequenceIsReadExactlyWhereTheJdksStrictDecoderReadsIt() {
        int[] continuations = {0x7F, 0x80, 0xBF, 0xC0};
        for (int lead = 0x80; lead <= 0xFF; lead++) {
            for (int second = 0; second <= 0xFF; second++) {
                for (int third : continuations) {
                    for (int fourth : continuations) {
                        byte[] octets = {(byte) lead, (byte) second, (byte) third, (byte) fourth};
                        for (int to = 1; to <= octets.length; to++) {
                            if (decoded(octets, to) != Octets.codePoint(octets, 0, to)) {
                                assertEquals(decoded(octets, to), Octets.codePoint(octets, 0, to),
                                        "%02X %02X %02X %02X to %d".formatted(lead, second, third, fourth, to));
                            }
                        }
                    }
                }
            }
        }
    }

    /** The character at the start of {@code [0, to)}, which a lead octet says the length of, or -1. */
    private static int decoded(byte[] octets, int to) {
        int lead = octets[0] & 0xFF;
        int length = lead < 0xC0 ? 1 : lead < 0xE0 ? 2 : lead < 0xF0 ? 3 : 4;
        if (length > to) {
            return -1;
        }
        CharBuffer out = CharBuffer.allocate(4);
        boolean wellFormed = DECODER.reset().decode(ByteBuffer.wrap(octets, 0, length), out, true).isUnderflow();
        return wellFormed ? Character.codePointAt(out.array(), 0) : -1;
    }

    /** An overlong U+0000, an encoded U+D800, a value beyond U+10FFFF and an overlong U+FFFF, through each format. */
    @Test
    void octetsOfNoCharacterAreRefusedWhereTheyBegin() {
        for (int[] illFormed : new int[][] {{0xE0, 0x80, 0x80}, {0xED, 0xA0, 0x80}, {0xF4, 0x90, 0x80, 0x80},
                {0xF0, 0x8F, 0xBF, 0xBF}, {0xC0, 0x80}, {0xC3}}) {
            byte[] text = new byte[illFormed.length + 3];
            text[0] = 'a';
            for (int i = 0; i < illFormed.length; i++) {
                text[i + 1] = (byte) illFormed[i];
            }
            text[illFormed.length + 1] = '@';
            text[illFormed.length + 2] = 'b';
            int to = illFormed.length + 1;
            assertEquals(List.of(MailboxSyntaxException.Reason.CHARACTER, 1), Mailbox.parser()
                    .allowInternationalized(true).reading((t, from, end, at) -> List.of(),
                            SyntaxRefusals.mailbox((t, from, end, reason, index) -> List.of(reason, index))).build()
                    .parse(text, 0, text.length));
            assertEquals(List.of(IriSyntaxException.Reason.NOT_UCSCHAR, 1), Iri.iriParser().reading(
                    (t, from, end, schemeEnd, userinfoEnd, hostFrom, hostTo, kind, portAt, pathFrom, queryAt,
                            fragmentAt) -> List.of(),
                    SyntaxRefusals.iri((t, from, end, reason, index) -> List.of(reason, index))).build()
                    .parse(text, 0, to));
            assertEquals(List.of(HostSyntaxException.Reason.CHARACTER_NOT_PERMITTED, 1), HostName.parser().reading(
                    (t, from, end, idn) -> List.of(),
                    SyntaxRefusals.hostName((t, from, end, reason, index) -> List.of(reason, index))).build()
                    .parse(text, 0, to));
        }
    }

    /**
     * What stands in for octets of no character is one U+FFFD a maximal subpart: {@code ED A0} two, the surrogate's
     * lead refused at its second octet, and {@code E2 82}, a character cut short, one. An index into that text moves
     * back over the same.
     */
    @Test
    void theTextOfOctetsAndAnIndexIntoItCountAlike() {
        byte[] octets = {'<', (byte) 0xF0, (byte) 0x9F, (byte) 0x98, (byte) 0x80, (byte) 0xC3, (byte) 0xA9, (byte) 0xED,
            (byte) 0xA0, (byte) 0xE2, (byte) 0x82, 'b', '>'};
        String text = Octets.string(octets, 1, 12);
        assertEquals("\uD83D\uDE00\u00E9\uFFFD\uFFFD\uFFFDb", text);
        List<Integer> indexes = new ArrayList<>();
        for (int index : new int[] {0, 2, 3, 4, 5, 6, 7}) {
            indexes.add(Utf8.index(octets, 1, 12, CodePoints.index(text, index)));
        }
        assertEquals(List.of(1, 5, 7, 8, 9, 11, 12), indexes);
    }
}
