package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * No refusal carries more of the text than its own message does: its causes are the library's refusals, worded by the
 * same rules, and none is the JDK's, which would hold the text whole; none has a suppressed exception. Of a reference
 * holding a userinfo's password, no message along the chain holds the password, by every path that refuses one.
 */
class RefusalHoldsNothingOfTheTextTest {

    private static final String SECRET = "s3cr3t";

    private static List<Throwable> chain(Executable refusal) {
        Throwable refused = assertThrows(IllegalArgumentException.class, refusal);
        List<Throwable> chain = new ArrayList<>();
        for (Throwable t = refused; t != null; t = t.getCause()) {
            chain.add(t);
            assertEquals(0, t.getSuppressed().length, t::toString);
            assertEquals(IriSyntaxException.class.getPackageName(), t.getClass().getPackageName(), t::toString);
        }
        return chain;
    }

    @Test
    void noRefusalOfAReferenceHoldsItsPassword() {
        String refused = "https://user:" + SECRET + "@host/a b";
        String fragment = "https://user:" + SECRET + "@host/a#f";
        byte[] octets = refused.getBytes(StandardCharsets.UTF_8);
        IriReferenceParser noFragment = Iri.uriParser().allowFragment(false).schemes(List.of("ftp")).build();
        IriReferenceParser shortest = Iri.iriParser().maxLength(5).build();
        UriTemplate template = UriTemplate.parse("{+u}");
        Map<String, UriTemplate.Value> variables = Map.of("u", UriTemplate.Value.of(fragment));
        List<Executable> refusals = List.of(
                () -> Iri.parse(refused, Iri.Grammar.URI),
                () -> Iri.parse(new StringBuilder(refused), Iri.Grammar.IRI),
                () -> Iri.parse("ht tp://user:" + SECRET + "@host/", Iri.Grammar.URI),
                () -> Iri.parse("https://user:" + SECRET + "\u0000@host/", Iri.Grammar.IRI),
                () -> IriReferenceParser.URI_REFERENCE.parse(octets, 0, octets.length, Iri::of,
                        IriRefusal.throwing(Iri.Grammar.URI)),
                () -> noFragment.parse(fragment),
                () -> Iri.uriParser().allowRelative(false).build().parse("//user:" + SECRET + "@host/"),
                () -> shortest.parse(fragment),
                () -> shortest.parse(octets, 0, octets.length, Iri::of, IriRefusal.throwing(Iri.Grammar.IRI)),
                () -> template.expand(variables, noFragment),
                () -> Iri.fromJavaUri(URI.create("https://user:" + SECRET + "@host/\u00E9"), Iri.Grammar.URI),
                () -> Iri.parse("http://user:" + SECRET + "@[v7.abc]/\u3000", Iri.Grammar.IRI).toJavaUri());
        int causes = 0;
        for (Executable refusal : refusals) {
            List<Throwable> chain = chain(refusal);
            for (Throwable t : chain) {
                assertFalse(t.getMessage().contains(SECRET), t::toString);
                assertTrue(t.getMessage().contains(":***@"), t::toString);
            }
            causes += chain.size() - 1;
        }
        assertEquals(1, causes);
    }

    @Test
    void aConversionHasNoCauseOfTheJdks() {
        Iri literal = Iri.parse("http://user:" + SECRET + "@[v7.abc]/", Iri.Grammar.IRI);
        assertEquals(List.of(JavaUriConversionException.class), chain(literal::toJavaUri).stream()
                .map(Object::getClass).toList());
    }

    /**
     * The formats that are no reference quote their text as written, and their causes are their own refusals. Punycode
     * alone answers empty, and refuses nothing.
     */
    @Test
    void everyOtherRefusalsCausesAreTheLibrarys() {
        List<Executable> refusals = List.of(
                () -> HostPort.parse("exa mple.com:80"),
                () -> HostPort.parse("example.com:8a"),
                () -> HostPort.parse(("a".repeat(63) + ".").repeat(4) + "a:80"),
                () -> CidrInet4Network.parse("192.0.2.256/24"),
                () -> CidrInet6Network.parse("2001:db8::g/32"),
                () -> Host.parse("192.0.2.256"),
                () -> HostName.parse("xn--a.example"),
                () -> HostName.parser().allowIdn(false).build().parse("b\u00FCcher.example"),
                () -> Mailbox.parse("a@b..c"),
                () -> HostName.parse("xn--" + "a".repeat(300) + ".example"),
                () -> UriTemplate.parse("{x"),
                () -> InternetAddress.parseIpv6("::g"),
                () -> MacAddress.parseEui48("00:00:5e:00:53:0g"));
        for (Executable refusal : refusals) {
            chain(refusal);
        }
    }
}
