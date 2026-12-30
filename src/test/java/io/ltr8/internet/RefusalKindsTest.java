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

    private static final IriFormat URI = IriFormat.builder().grammar(Iri.Grammar.URI).build();

    @Test
    void anAddressRefusalIsOneOfTheTwoKindsOfItsBase() {
        assertEquals("syntax UNEXPECTED_END 5", address(() -> Ipv4AddressFormat.STANDARD.readInet4Address("1.2.3")));
        assertEquals("constraint WITHIN", address(() -> Ipv4AddressFormat.builder()
                .within(List.of(CidrInet4Network.parse("10.0.0.0/8"))).build().readInet4Address("192.0.2.1")));
    }

    @Test
    void aNetworkRefusalIsOneOfTheTwoKindsOfItsBase() {
        assertEquals("syntax SLASH 8", network(() -> CidrInet4Network.parse("10.0.0.0")));
        assertEquals("constraint MAX_PREFIX", network(() -> Ipv4NetworkFormat.builder().maxPrefix(16).build()
                .readCidrInet4Network("10.0.0.0/24")));
    }

    /** No option of a host or a host name judges the value read, so the base has one kind. */
    @Test
    void aHostRefusalIsTheOneKindOfItsBase() {
        assertEquals("syntax EMPTY_LABEL 2", host(() -> HostNameFormat.STANDARD.readHostName("a..b")));
        assertEquals("syntax NOT_IPV6 2", host(() -> HostFormat.STANDARD.readHost("::g")));
        assertEquals("syntax INTERNATIONALIZED_LABEL 0", host(() -> HostNameFormat.builder().refuseIdn(true).build()
                .readHostName("bücher.example")));
    }

    @Test
    void aHostAndPortRefusalIsOneOfTheTwoKindsOfItsBase() {
        assertEquals("syntax UNCLOSED_IP_LITERAL 0", hostPort(() -> HostPortFormat.STANDARD.readHostPort("[::1")));
        assertEquals("syntax MISSING_PORT 11", hostPort(() -> HostPortFormat.builder().refuseNoPort(true).build()
                .readHostPort("example.com")));
        assertEquals("constraint MIN_PORT", hostPort(() -> HostPortFormat.builder().minPort(81).build()
                .readHostPort("example.com:80")));
    }

    @Test
    void aReferenceRefusalIsOneOfTheTwoKindsOfItsBase() {
        assertEquals("syntax CHARACTER 8", reference(() -> URI.readIri("http://a b")));
        assertEquals("syntax MISSING_SCHEME 0", reference(() -> IriFormat.builder().grammar(Iri.Grammar.URI)
                .refuseRelative(true).build().readIri("a")));
    }

    @Test
    void aMailboxRefusalIsOneOfTheTwoKindsOfItsBase() {
        assertEquals("syntax EMPTY_DOMAIN 2", mailbox(() -> MailboxFormat.STANDARD.readMailbox("a@")));
        assertEquals("constraint MAX_LENGTH 5", mailbox(() -> MailboxFormat.builder().allowDotAtomDomain(true)
                .maxLength(5).build().readMailbox("ab@cd.ef")));
    }

    @Test
    void aTemplateRefusalIsOneOfTheTwoKindsOfItsBase() {
        assertEquals("syntax UNCLOSED_EXPRESSION 0", template(() -> UriTemplateFormat.STANDARD.readUriTemplate("{")));
        assertEquals("constraint MAX_LEVEL -1", template(() -> UriTemplateFormat.builder().maxLevel(1).build()
                .readUriTemplate("{+x}")));
    }

    /** A refusal that is no read's, and an EUI's of one kind, stand outside every base. */
    @Test
    void whatIsNoKindOfABaseExtendsIllegalArgumentException() {
        for (Class<?> type : List.of(MacAddressSyntaxException.class,
                JavaUriConversionException.class, UriTemplateExpansionException.class)) {
            assertEquals(IllegalArgumentException.class, type.getSuperclass(), type::toString);
        }
    }

    @Test
    void aReferencesLengthRefusalCarriesItsBoundThroughEveryRead() {
        String past = "a".repeat(8_193);
        byte[] octets = ("<" + past + ">").getBytes(StandardCharsets.UTF_8);
        String expected = "constraint MAX_LENGTH 8192";
        assertEquals(expected, reference(() -> URI.readIri(past)));
        assertEquals(expected, reference(() -> IriFormat.STANDARD.readIri(past)));
        assertEquals(expected, reference(() -> IriFormat.STANDARD.readIri("<" + past + ">", 1, 8_194)));
        assertEquals(expected, reference(() -> URI.readIri(octets, 1, 8_194)));
        assertEquals(expected, reference(() -> URI.readValue(past, Iri::of)));
        assertEquals(expected, reference(() -> UriTemplateFormat.STANDARD.readUriTemplate("{x}")
                .expand(Map.of("x", UriTemplate.Value.of(past)), URI)));
        assertEquals("constraint MAX_LENGTH 5", reference(() -> IriFormat.builder().maxLength(5).build()
                .readIri("http:x")));
        assertEquals("constraint MIN_LENGTH 7", reference(() -> IriFormat.builder().grammar(Iri.Grammar.URI)
                .minLength(7).build().readIri("http:x")));
        assertEquals("constraint SCHEMES -1", reference(() -> IriFormat.builder().grammar(Iri.Grammar.URI)
                .schemes(List.of("https")).build().readIri("http:x")));
        assertEquals("syntax FRAGMENT 6", reference(() -> IriFormat.builder().grammar(Iri.Grammar.URI)
                .refuseFragment(true).build().readIri("http:x#")));
    }

    @Test
    void aTemplatesLengthRefusalCarriesItsBoundThroughEveryRead() {
        UriTemplateFormat any = UriTemplateFormat.STANDARD;
        String past = "a".repeat(8_193);
        String expected = "constraint MAX_LENGTH 8192";
        assertEquals(expected, template(() -> any.readUriTemplate(past)));
        assertEquals(expected, template(() -> any.readUriTemplate("<" + past + ">", 1, 8_194)));
        assertEquals(expected, template(() -> any.readValue(past, (text, from, to, level) -> level)));
        assertEquals("constraint MAX_LENGTH 5", template(() -> UriTemplateFormat.builder().maxLength(5).build()
                .readUriTemplate("abcdef")));
        assertEquals("constraint MIN_LENGTH 7", template(() -> UriTemplateFormat.builder().minLength(7).build()
                .readUriTemplate("<abcdef>", 1, 7)));
    }

    @Test
    void aMailboxsLengthRefusalCarriesItsBoundThroughEveryRead() {
        MailboxFormat format = MailboxFormat.builder().allowDotAtomDomain(true).build();
        String past = "a".repeat(1_020) + "@b.cd";
        byte[] octets = ("<" + past + ">").getBytes(StandardCharsets.UTF_8);
        String expected = "constraint MAX_LENGTH 1024";
        assertEquals(expected, mailbox(() -> format.readMailbox(past)));
        assertEquals(expected, mailbox(() -> format.readMailbox("<" + past + ">", 1, 1_026)));
        assertEquals(expected, mailbox(() -> format.readMailbox(octets, 1, 1_026)));
        assertEquals(expected, mailbox(() -> format.readValue(past, Mailbox.value())));
        assertEquals("constraint MAX_LENGTH 5", mailbox(() -> MailboxFormat.builder().allowDotAtomDomain(true)
                .maxLength(5).build().readMailbox("ab@cd.ef")));
        assertEquals("constraint MIN_LENGTH 9", mailbox(() -> MailboxFormat.builder().allowDotAtomDomain(true)
                .minLength(9).build().readMailbox("ab@cd.ef")));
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
