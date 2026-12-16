package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * Each family's refusals, caught as its sealed base and told apart by a switch with no {@code default}, which the
 * compiler holds to every kind the base permits; and the bound a length refusal carries, through every read of a text
 * that has one.
 */
class RefusalKindsTest {

    @Test
    void anAddressRefusalIsOneOfTheTwoKindsOfItsBase() {
        assertEquals("syntax UNEXPECTED_END 5", address(() -> InternetAddress.parseIpv4("1.2.3")));
        assertEquals("constraint WITHIN", address(() -> InternetAddress.ipv4Parser()
                .within(List.of(CidrInet4Network.parse("10.0.0.0/8"))).build().parse("192.0.2.1")));
    }

    @Test
    void aNetworkRefusalIsOneOfTheTwoKindsOfItsBase() {
        assertEquals("syntax SLASH 8", network(() -> CidrInet4Network.parse("10.0.0.0")));
        assertEquals("constraint MAX_PREFIX", network(() -> CidrInet4Network.parser().maxPrefix(16).build()
                .parse("10.0.0.0/24")));
    }

    @Test
    void aHostRefusalIsOneOfTheTwoKindsOfItsBase() {
        assertEquals("syntax EMPTY_LABEL 2", host(() -> HostName.parse("a..b")));
        assertEquals("syntax NOT_IPV6 2", host(() -> Host.parse("::g")));
        assertEquals("constraint ALLOW_IDN", host(() -> HostName.parser().allowIdn(false).build()
                .parse("bücher.example")));
    }

    @Test
    void aHostAndPortRefusalIsOneOfTheTwoKindsOfItsBase() {
        assertEquals("syntax UNCLOSED_IP_LITERAL 0", hostPort(() -> HostPort.parse("[::1")));
        assertEquals("constraint ALLOW_NO_PORT", hostPort(() -> HostPort.parser().allowNoPort(false).build()
                .parse("example.com")));
    }

    @Test
    void aReferenceRefusalIsOneOfTheTwoKindsOfItsBase() {
        assertEquals("syntax CHARACTER 8", reference(() -> Iri.parse("http://a b", Iri.Grammar.URI)));
        assertEquals("constraint ALLOW_RELATIVE -1", reference(() -> Iri.uriParser().allowRelative(false).build()
                .parse("a")));
    }

    @Test
    void aMailboxRefusalIsOneOfTheTwoKindsOfItsBase() {
        assertEquals("syntax EMPTY_DOMAIN 2", mailbox(() -> Mailbox.parse("a@")));
        assertEquals("constraint MAX_LENGTH 5", mailbox(() -> Mailbox.parser().allowDotAtomDomain(true).maxLength(5)
                .build().parse("ab@cd.ef")));
    }

    @Test
    void aTemplateRefusalIsOneOfTheTwoKindsOfItsBase() {
        assertEquals("syntax UNCLOSED_EXPRESSION 0", template(() -> UriTemplate.parse("{")));
        assertEquals("constraint MAX_LEVEL -1", template(() -> UriTemplate.parser().maxLevel(1).build()
                .parse("{+x}")));
    }

    /** A refusal that is no parse's, and an EUI's of one kind, stand outside every base. */
    @Test
    void whatIsNoKindOfABaseExtendsIllegalArgumentException() {
        for (Class<?> type : List.of(MacAddressSyntaxException.class, IriConversionException.class,
                JavaUriConversionException.class, UriTemplateExpansionException.class)) {
            assertEquals(IllegalArgumentException.class, type.getSuperclass(), type::toString);
        }
    }

    @Test
    void aReferencesLengthRefusalCarriesItsBoundThroughEveryRead() {
        String past = "a".repeat(8_193);
        byte[] octets = ("<" + past + ">").getBytes(StandardCharsets.UTF_8);
        String expected = "constraint MAX_LENGTH 8192";
        assertEquals(expected, reference(() -> Iri.parse(past, Iri.Grammar.URI)));
        assertEquals(expected, reference(() -> Iri.parse(past, Iri.Grammar.IRI)));
        assertEquals(expected, reference(() -> IriReferenceParser.URI_REFERENCE.parse(past)));
        assertEquals(expected, reference(() -> IriReferenceParser.IRI_REFERENCE.parse("<" + past + ">", 1, 8_194)));
        assertEquals(expected, reference(() -> IriReferenceParser.URI_REFERENCE.parse(octets, 1, 8_194)));
        assertEquals(expected, reference(() -> Iri.uriParser().reading(Iri.NEW, IriRefusal.throwing(Iri.Grammar.URI))
                .build().parse(past)));
        assertEquals(expected, reference(() -> UriTemplate.parse("{x}")
                .expand(Map.of("x", UriTemplate.Value.of(past)), IriReferenceParser.URI_REFERENCE)));
        assertEquals("constraint MAX_LENGTH 5", reference(() -> Iri.iriParser().maxLength(5).build()
                .parse("http:x")));
        assertEquals("constraint MIN_LENGTH 7", reference(() -> Iri.uriParser().minLength(7).build().parse("http:x")));
        assertEquals("constraint SCHEMES -1", reference(() -> Iri.uriParser().schemes(List.of("https")).build()
                .parse("http:x")));
        assertEquals("constraint ALLOW_FRAGMENT -1", reference(() -> Iri.uriParser().allowFragment(false).build()
                .parse("http:x#")));
    }

    @Test
    void aTemplatesLengthRefusalCarriesItsBoundThroughEveryRead() {
        String past = "a".repeat(8_193);
        String expected = "constraint MAX_LENGTH 8192";
        assertEquals(expected, template(() -> UriTemplate.parse(past)));
        assertEquals(expected, template(() -> UriTemplate.parse("<" + past + ">", 1, 8_194)));
        assertEquals(expected, template(() -> UriTemplateParser.ANY.parse(past)));
        assertEquals(expected, template(() -> UriTemplate.parser().reading(UriTemplate.NEW,
                UriTemplateRefusal.throwing()).build().parse(past)));
        assertEquals("constraint MAX_LENGTH 5", template(() -> UriTemplate.parser().maxLength(5).build()
                .parse("abcdef")));
        assertEquals("constraint MIN_LENGTH 7", template(() -> UriTemplate.parser().minLength(7).build()
                .parse("<abcdef>", 1, 7)));
    }

    @Test
    void aMailboxsLengthRefusalCarriesItsBoundThroughEveryRead() {
        MailboxParser<Mailbox> parser = Mailbox.parser().allowDotAtomDomain(true).build();
        String past = "a".repeat(1_020) + "@b.cd";
        byte[] octets = ("<" + past + ">").getBytes(StandardCharsets.UTF_8);
        String expected = "constraint MAX_LENGTH 1024";
        assertEquals(expected, mailbox(() -> parser.parse(past)));
        assertEquals(expected, mailbox(() -> parser.parse("<" + past + ">", 1, 1_026)));
        assertEquals(expected, mailbox(() -> parser.parse(octets, 1, 1_026)));
        assertEquals(expected, mailbox(() -> Mailbox.parser().allowDotAtomDomain(true)
                .reading(Mailbox.NEW, MailboxRefusal.throwing()).build().parse(past)));
        assertEquals("constraint MAX_LENGTH 5", mailbox(() -> Mailbox.parser().allowDotAtomDomain(true).maxLength(5)
                .build().parse("ab@cd.ef")));
        assertEquals("constraint MIN_LENGTH 9", mailbox(() -> Mailbox.parser().allowDotAtomDomain(true).minLength(9)
                .build().parse("ab@cd.ef")));
    }

    private static String address(Executable read) {
        return switch (assertThrows(InternetAddressParserException.class, read)) {
            case InternetAddressSyntaxException s -> "syntax " + s.reason() + " " + s.index();
            case InternetAddressConstraintException c -> "constraint " + c.constraint();
        };
    }

    private static String network(Executable read) {
        return switch (assertThrows(CidrNetworkParserException.class, read)) {
            case CidrSyntaxException s -> "syntax " + s.reason() + " " + s.index();
            case CidrConstraintException c -> "constraint " + c.constraint();
        };
    }

    private static String host(Executable read) {
        return switch (assertThrows(HostParserException.class, read)) {
            case HostSyntaxException s -> "syntax " + s.reason() + " " + s.index();
            case HostNameConstraintException c -> "constraint " + c.constraint();
        };
    }

    private static String hostPort(Executable read) {
        return switch (assertThrows(HostPortParserException.class, read)) {
            case HostPortSyntaxException s -> "syntax " + s.reason() + " " + s.index();
            case HostPortConstraintException c -> "constraint " + c.constraint();
        };
    }

    private static String reference(Executable read) {
        return switch (assertThrows(IriReferenceParserException.class, read)) {
            case IriSyntaxException s -> "syntax " + s.reason() + " " + s.index();
            case IriConstraintException c -> "constraint " + c.constraint() + " " + c.bound();
        };
    }

    private static String mailbox(Executable read) {
        return switch (assertThrows(MailboxParserException.class, read)) {
            case MailboxSyntaxException s -> "syntax " + s.reason() + " " + s.index();
            case MailboxConstraintException c -> "constraint " + c.constraint() + " " + c.bound();
        };
    }

    private static String template(Executable read) {
        return switch (assertThrows(UriTemplateParserException.class, read)) {
            case UriTemplateSyntaxException s -> "syntax " + s.reason() + " " + s.index();
            case UriTemplateConstraintException c -> "constraint " + c.constraint() + " " + c.bound();
        };
    }
}
