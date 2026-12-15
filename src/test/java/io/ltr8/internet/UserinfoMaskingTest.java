package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * A quotation of a URI or IRI reference shows nothing after the first {@code ':'} of a userinfo (RFC 3986 §3.2.1),
 * through every path that quotes one, whether or not the refusal read that far, and the refusal's index counts in the
 * text as it was given. A template, a mailbox and a host are quoted as written.
 */
class UserinfoMaskingTest {

    private static final String SECRET = "s3cr3t";

    private static String refused(Supplier<Object> parse) {
        String message = assertThrows(IllegalArgumentException.class, parse::get).getMessage();
        assertFalse(message.contains(SECRET), message);
        return message;
    }

    @Test
    void aSyntaxRefusalPastThePasswordMasksIt() {
        String text = "https://user:" + SECRET + "@host/a b";
        IriSyntaxException refused = assertThrows(IriSyntaxException.class, () -> Iri.parse(text, Iri.Grammar.URI));
        assertEquals("\"https://user:***@host/a b\" has \" \" at index 26, which a URI may not hold in the path",
                refused.getMessage());
        assertEquals(26, refused.index());
        assertEquals(text, refused.text());
    }

    /** The grammar stops at the space before it reaches the password; the quotation masks it all the same. */
    @Test
    void aRefusalBeforeThePasswordMasksIt() {
        String text = "ht tp://user:" + SECRET + "@host/";
        IriSyntaxException refused = assertThrows(IriSyntaxException.class, () -> Iri.parse(text, Iri.Grammar.URI));
        assertEquals(5, refused.index());
        assertTrue(refused.getMessage().startsWith("\"ht tp://user:***@host/\" "), refused.getMessage());
    }

    /** A character of the password is neither quoted nor named, and the index is where it stands. */
    @Test
    void aRefusalInThePasswordNamesNoCharacterOfIt() {
        for (Iri.Grammar grammar : Iri.Grammar.values()) {
            String text = "https://user:" + SECRET + "\u0000x@host/";
            IriSyntaxException refused = assertThrows(IriSyntaxException.class, () -> Iri.parse(text, grammar));
            assertEquals(19, refused.index());
            assertEquals("has a character at index 19 after the first ':' of the userinfo, which is not shown (RFC "
                    + "3986 \u00A73.2.1), and which " + (grammar == Iri.Grammar.IRI ? "an IRI" : "a URI")
                    + " may not hold there", refused.detail());
            assertEquals("\"https://user:***@host/\" " + refused.detail(), refused.getMessage());
        }
        IriSyntaxException beyond = assertThrows(IriSyntaxException.class,
                () -> Iri.parse("https://u:\u00E9" + SECRET + "@h/", Iri.Grammar.URI));
        assertEquals(10, beyond.index());
        assertFalse(beyond.getMessage().contains("U+00E9"), beyond.getMessage());
    }

    @Test
    void octetsAreMaskedAsText() {
        byte[] octets = ("<https://user:" + SECRET + "\u00E9@host/a b>").getBytes(StandardCharsets.UTF_8);
        IriSyntaxException refused = assertThrows(IriSyntaxException.class, () -> IriReferenceParser.IRI_REFERENCE
                .parse(octets, 1, octets.length - 1, Iri::of, IriRefusal.throwing(Iri.Grammar.IRI)));
        assertEquals(29, refused.index());
        assertEquals("\"https://user:***@host/a b\" has \" \" at index 29, which an IRI may not hold in the path",
                refused.getMessage());
    }

    @Test
    void everyPathThatQuotesAReferenceMasksIt() {
        String text = "https://user:" + SECRET + "@host/#f";
        byte[] octets = text.getBytes(StandardCharsets.US_ASCII);
        IriReferenceParser noFragment = Iri.uriParser().allowFragment(false).build();
        IriReferenceParser shortest = Iri.uriParser().maxLength(5).build();
        String quoted = "\"https://user:***@host/#f\"";
        List<String> messages = List.of(
                refused(() -> noFragment.parse(text)),
                refused(() -> noFragment.parse(octets, 0, octets.length, Iri::of, IriRefusal.throwing(Iri.Grammar.URI))),
                refused(() -> shortest.parse(text)),
                refused(() -> shortest.parse(octets, 0, octets.length, Iri::of, IriRefusal.throwing(Iri.Grammar.URI))),
                refused(() -> Iri.uriParser().minLength(100).build().parse(text)));
        for (String message : messages) {
            assertTrue(message.startsWith(quoted + " "), message);
        }
        String conversion = refused(() -> Iri.fromJavaUri(URI.create("https://user:" + SECRET + "@host/\u20AC"),
                Iri.Grammar.URI));
        assertTrue(conversion.startsWith("\"https://user:***@host/\u20AC\" is not a URI (RFC 3986): it has U+20AC "),
                conversion);
        Iri literal = Iri.parse("http://user:" + SECRET + "@[v7.abc]/\u3000", Iri.Grammar.IRI);
        String toJava = refused(() -> literal.toJavaUri());
        assertEquals("\"http://user:***@[v7.abc]/\u3000\" cannot be held by java.net.URI", toJava);
    }

    /** After each {@code "//"}, the last {@code '@'} before a {@code '/'}, {@code '?'} or {@code '#'} ends a userinfo. */
    @Test
    void theMaskIsFoundLexically() {
        assertEquals("\"//u:***@h/\" has \"@\" at index 12, which a URI may not hold in the host",
                refused(() -> Iri.parse("//u:p@" + SECRET + "@h/", Iri.Grammar.URI)));
        assertEquals("\"https://h/?r=https://u:***@h2 x\"", refused(() -> Iri.parse("https://h/?r=https://u:" + SECRET
                + "@h2 x", Iri.Grammar.URI)).split(" has ")[0]);
        assertEquals("\"https://u:***@h/a//v:***@w x\"", refused(() -> Iri.parse("https://u:" + SECRET + "@h/a//v:"
                + SECRET + "@w x", Iri.Grammar.URI)).split(" has ")[0]);
        assertEquals("\"https://u:***@h/ x\"", refused(() -> Iri.parse("https://u:@h/ x", Iri.Grammar.URI))
                .split(" has ")[0]);
        // no ':' before the '@', and no '@' before the '/': nothing is masked
        assertEquals("\"https://user@h:8080/ x\"", refusedQuote("https://user@h:8080/ x"));
        assertEquals("\"https://h:8080/u:p@x/ y\"", refusedQuote("https://h:8080/u:p@x/ y"));
    }

    private static String refusedQuote(String text) {
        return assertThrows(IriSyntaxException.class, () -> Iri.parse(text, Iri.Grammar.URI)).getMessage()
                .split(" has ")[0];
    }

    /** A quotation shows 40 code points: a password past them is not shown, and one within them is masked. */
    @Test
    void aLongReferenceIsMaskedWithinItsQuotation() {
        String user = "u".repeat(25);
        assertEquals("\"https://" + user + ":***@h/" + "...\"", refusedQuote("https://" + user + ":" + SECRET
                + "@h/" + "a".repeat(100) + " "));
        String longer = "u".repeat(50);
        assertEquals("\"https://" + longer.substring(0, 32) + "...\"", refusedQuote("https://" + longer + ":"
                + SECRET + "@h/ "));
        String password = SECRET.repeat(30);
        assertEquals("\"https://u:***@h/" + "a".repeat(24) + "...\"", refused(() -> Iri.parse("https://u:" + password
                + "@h/" + "a".repeat(100) + " ", Iri.Grammar.URI)).split(" has ")[0]);
    }

    /** A template, a mailbox and a host are no reference, and are quoted as they are written. */
    @Test
    void whatIsNoReferenceIsNotMasked() {
        String template = "https://user:" + SECRET + "@host/{x";
        assertTrue(assertThrows(UriTemplateSyntaxException.class, () -> UriTemplate.parse(template)).getMessage()
                .endsWith(" in \"" + template + "\""));
        String mailbox = "//u:" + SECRET + "@h";
        assertTrue(assertThrows(MailboxSyntaxException.class, () -> Mailbox.parse(mailbox)).getMessage()
                .endsWith(" in \"" + mailbox + "\""));
    }
}
