package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.unicode.units.Quote;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * A refusal's message quotes the text by ltr8-unicode-units' quotation, octets as the text UTF-8 decodes them to, and
 * holds nothing more of it than its quotations, each 40 code points at most, and no message of the JDK's.
 */
class RefusedTextQuotingTest {

    /**
     * Controls (U+0007, U+0085), a format character in the Basic Multilingual Plane (U+200B) and beyond it (U+E0001),
     * the separators, a lone high and a lone low surrogate, and the Hangul fillers, which are default ignorable: each
     * escaped. U+00E9 is written as it is.
     */
    private static final String MIXED = "\u0007\u0085\u200B\uDB40\uDC01\u2028\u2029\uD800\u115F\u3164\uFFA0"
            + "\uDC00\u00E9";

    private static final String QUOTED = "\"\\u0007\\u0085\\u200B\\u{E0001}\\u2028\\u2029\\uD800\\u115F\\u3164"
            + "\\uFFA0\\uDC00\u00E9\"";

    private static final IriReferenceParser LONGEST = Iri.iriParser().maxLength(1 << 16).build();

    private static final String LONG = "\u0007" + "a".repeat((1 << 16) - 1);

    @Test
    void aRefusedTextIsQuotedByTheUnitsQuotation() {
        assertEquals(QUOTED, Quote.of(MIXED));
        for (String message : messages(MIXED)) {
            assertTrue(message.contains(QUOTED), message);
        }
    }

    @Test
    void aLongRefusedTextIsQuotedToItsBound() {
        for (String message : messages(LONG)) {
            assertTrue(message.contains("\"\\u0007" + "a".repeat(40 - 1) + "...\""), message);
            assertTrue(message.length() < 400, message);
        }
    }

    /** Each maximal subpart of an ill-formed sequence is the one U+FFFD it decodes to: {@code E2 82} is one. */
    @Test
    void octetsAreQuotedAsTheTextUtf8DecodesThemTo() {
        byte[] address = {'1', '.', '2', '.', '3', '.', (byte) 0xE2, (byte) 0x82};
        assertEquals("not an IPv4 address: unexpected character at index 6 in \"1.2.3.\uFFFD\"",
                assertThrows(InternetAddressSyntaxException.class, () -> InternetAddressParser.IPV4.parse(address, 0,
                        address.length, a -> a, Inet4AddressRefusal.throwing())).getMessage());
        byte[] mailbox = {'a', (byte) 0xE2, (byte) 0x82, '@', 'b'};
        String message = assertThrows(MailboxSyntaxException.class, () -> MailboxParser.SMTP.parse(mailbox, 0,
                mailbox.length, (text, from, to, at) -> at, MailboxRefusal.throwing())).getMessage();
        assertTrue(message.endsWith(" in \"a\uFFFD@b\""), message);
        byte[] accented = "\u00E9.1".getBytes(StandardCharsets.UTF_8);
        assertEquals("not an IPv4 address: unexpected character at index 0 in \"\u00E9.1\"",
                assertThrows(InternetAddressSyntaxException.class, () -> InternetAddressParser.IPV4.parse(accented, 0,
                        accented.length, a -> a, Inet4AddressRefusal.throwing())).getMessage());
    }

    /**
     * A text refused after its 40th code point, whose characters past those are of none of the first 40: a message
     * that quotes the text and names the reason and index holds none of them, whatever the text's length, and one
     * that also quotes a part of the text, as a host's and a reference's detail does, quotes that to 40 code points
     * too.
     */
    @Test
    void aMessageHoldsNothingOfTheTextBeyondItsQuotations() {
        String tail = "*_~<";
        List<String> quotationOnly = new ArrayList<>();
        for (Executable parse : List.<Executable>of(
                () -> InternetAddress.parseIpv4("1".repeat(44) + tail),
                () -> MacAddress.parseEui48("0".repeat(44) + tail),
                () -> CidrInet4Network.parse("1".repeat(44) + tail),
                () -> Mailbox.parse("a".repeat(44) + tail + "@b"),
                () -> UriTemplate.parse("a".repeat(44) + "{" + tail),
                () -> Iri.parse("s:/" + "a".repeat(LengthLimit.REFERENCE) + tail, Iri.Grammar.IRI))) {
            quotationOnly.add(assertThrows(IllegalArgumentException.class, parse).getMessage());
        }
        for (String message : quotationOnly) {
            for (char c : tail.toCharArray()) {
                assertFalse(message.indexOf(c) >= 0, message);
            }
            assertTrue(message.contains("...\""), message);
        }
        String million = "a".repeat(1 << 20);
        for (Executable parse : List.<Executable>of(
                () -> HostName.parse("x." + million + ".example"),
                () -> HostName.parse("x." + million + "\u0007"),
                () -> HostPort.parse("x." + million + ":80"),
                () -> HostPort.parse("x.example:" + "9".repeat(1 << 20)),
                () -> LONGEST.parse("s:/" + "a".repeat(60_000) + "<"),
                () -> LONGEST.parse("s://[" + "a".repeat(60_000) + "]"))) {
            String message = assertThrows(IllegalArgumentException.class, parse).getMessage();
            assertTrue(message.length() < 600, message);
        }
    }

    @Test
    void aLabelADetailQuotesIsQuotedByTheSameRule() {
        String message = assertThrows(HostSyntaxException.class, () -> HostName.parse("x.a\u0007b")).getMessage();
        assertTrue(message.contains("has the label \"a\\u0007b\", which holds \"\\u0007\""), message);
        message = assertThrows(HostSyntaxException.class, () -> HostName.parse(LONG.substring(1) + ".x")).getMessage();
        assertTrue(message.contains("has the label \"" + "a".repeat(40) + "...\""), message);
        assertTrue(message.length() < 400, message);
    }

    /** {@code java.net.URI}'s words are the exception's {@code reason()}, and not its message. */
    @Test
    void aConversionsMessageHoldsNoneOfTheJdksWords() {
        Iri value = Iri.parse("http://[v7.abc]/", Iri.Grammar.IRI);
        JavaUriConversionException refused = assertThrows(JavaUriConversionException.class, value::toJavaUri);
        assertEquals("\"http://[v7.abc]/\" cannot be held by java.net.URI", refused.getMessage());
        assertEquals("Malformed IPv6 address", refused.reason());
    }

    private static List<String> messages(String text) {
        return List.of(
                assertThrows(IriSyntaxException.class, () -> LONGEST.parse(text)).getMessage(),
                assertThrows(MailboxSyntaxException.class, () -> Mailbox.parse(text)).getMessage(),
                assertThrows(InternetAddressSyntaxException.class, () -> InternetAddress.parseIpv4(text)).getMessage(),
                assertThrows(MacAddressSyntaxException.class, () -> MacAddress.parseEui48(text)).getMessage());
    }
}
