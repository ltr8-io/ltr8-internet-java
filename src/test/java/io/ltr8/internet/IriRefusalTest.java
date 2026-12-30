package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.internet.Iri.Grammar;
import io.ltr8.internet.IriSyntaxException.Reason;
import java.util.EnumSet;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Every reason a reference is refused for, with its index. A literal's characters beyond ASCII are escapes. */
class IriRefusalTest {

    private static final IriFormat URI_FORMAT = IriFormat.builder().grammar(Iri.Grammar.URI).build();

    /** The format of {@code grammar}, with no option set. */
    private static IriFormat format(Iri.Grammar grammar) {
        return switch (grammar) {
            case URI -> URI_FORMAT;
            case IRI -> IriFormat.STANDARD;
        };
    }

    /** A reason only an option gives is read under that option. */
    private record Refusal(Grammar grammar, String text, Reason reason, int index) {

        IriFormat format() {
            IriFormat plain = IriRefusalTest.format(grammar);
            return switch (reason) {
                case MISSING_SCHEME -> IriFormat.builder().grammar(grammar).refuseRelative(true).build();
                case FRAGMENT -> IriFormat.builder().grammar(grammar).refuseFragment(true).build();
                default -> plain;
            };
        }
    }

    private static final List<Refusal> REFUSALS = List.of(
            new Refusal(Grammar.URI, "a b\u00E9", Reason.NON_ASCII, 3),
            new Refusal(Grammar.URI, "a\u00E9:x", Reason.NON_ASCII, 1),
            new Refusal(Grammar.URI, "http://[::1/\u00E9", Reason.NON_ASCII, 12),
            new Refusal(Grammar.URI, "http://h^/", Reason.CHARACTER, 8),
            new Refusal(Grammar.IRI, "a:b#f#", Reason.CHARACTER, 5),
            new Refusal(Grammar.URI, "a:b/%4", Reason.PERCENT_ENCODING, 4),
            new Refusal(Grammar.IRI, "http://h/\uE000", Reason.PRIVATE_USE, 9),
            new Refusal(Grammar.IRI, "http://h/\uFDD0", Reason.NOT_UCSCHAR, 9),
            new Refusal(Grammar.IRI, "http://h/\uD800", Reason.NOT_UCSCHAR, 9),
            new Refusal(Grammar.URI, "http://[::1/", Reason.UNCLOSED_IP_LITERAL, 7),
            new Refusal(Grammar.URI, "http://[::1]x/", Reason.AFTER_IP_LITERAL, 12),
            new Refusal(Grammar.URI, "http://[1::2::3]/", Reason.IPV6_ADDRESS, 8),
            new Refusal(Grammar.IRI, "http://[v1]/", Reason.IP_FUTURE, 8),
            new Refusal(Grammar.URI, "http://a:b/", Reason.PORT, 9),
            new Refusal(Grammar.URI, "1a:b", Reason.COLON_IN_FIRST_SEGMENT, 2),
            new Refusal(Grammar.URI, "//a b", Reason.MISSING_SCHEME, 0),
            new Refusal(Grammar.IRI, "#f", Reason.MISSING_SCHEME, 0),
            new Refusal(Grammar.URI, "a:b c#", Reason.CHARACTER, 3),
            new Refusal(Grammar.URI, "a:b#c d", Reason.FRAGMENT, 3),
            new Refusal(Grammar.IRI, "#", Reason.FRAGMENT, 0));

    @Test
    void eachRefusalHasItsReasonAndIndex() {
        assertAll(REFUSALS.stream().map(refusal -> () -> {
            IriSyntaxException thrown = assertThrows(IriSyntaxException.class,
                    () -> refusal.format().readIri(refusal.text()));
            assertEquals(List.of(refusal.reason(), refusal.index()), List.of(thrown.reason(), thrown.index()),
                    refusal.text());
            assertEquals("the text " + thrown.detail(), thrown.getMessage());
        }));
    }

    @Test
    void everyReasonIsReached() {
        assertEquals(EnumSet.allOf(Reason.class),
                EnumSet.copyOf(REFUSALS.stream().map(Refusal::reason).collect(Collectors.toSet())));
    }

    /** RFC 3986 §2: under the URI grammar the first character beyond US-ASCII is said before anything else. */
    @Test
    void aUriSaysItsFirstCharacterBeyondAsciiFirst() {
        IriSyntaxException thrown = assertThrows(IriSyntaxException.class,
                () -> URI_FORMAT.readIri("http://[::1]x/\u00E9\u00E8"));
        assertEquals(List.of(Reason.NON_ASCII, 14), List.of(thrown.reason(), thrown.index()));
        assertEquals(Reason.AFTER_IP_LITERAL, assertThrows(IriSyntaxException.class,
                () -> IriFormat.STANDARD.readIri("http://[::1]x/\u00E9\u00E8")).reason());
    }

    /** A refusal function's caller hands the two back, so a pair no read answers is a defect and is not worded. */
    @Test
    void aDetailIsOfTheRefusalAParseMakesAndOfNoOther() {
        assertEquals(assertThrows(IriSyntaxException.class, () -> URI_FORMAT.readIri("/a b")).detail(),
                IriSyntaxException.detail("/a b", 0, 4, Grammar.URI, Reason.CHARACTER, 2));
        assertThrows(IllegalArgumentException.class,
                () -> IriSyntaxException.detail("/a b", 0, 4, Grammar.URI, Reason.CHARACTER, 1));
        assertThrows(IllegalArgumentException.class,
                () -> IriSyntaxException.detail("/a b", 0, 4, Grammar.URI, Reason.PORT, 2));
        assertThrows(IllegalArgumentException.class,
                () -> IriSyntaxException.detail("/ab", 0, 3, Grammar.URI, Reason.CHARACTER, 2));
    }

    @Test
    void aGrammarIsRequired() {
        assertThrows(NullPointerException.class, () -> IriFormat.builder().grammar(null));
        assertThrows(NullPointerException.class, () -> URI_FORMAT.tryReadIri(null));
    }
}
