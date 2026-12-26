package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * A refusal holds nothing of the text, by every path that refuses one: syntax, length and constraint, of a text, a
 * builder, a range and octets whole and ranged. No message along the chain holds three characters together of the text
 * or of the text about its range, no accessor answers anything made from it, a cause is the library's own refusal, and
 * no refusal has a suppressed exception.
 *
 * <p>Every text is written so that no piece of it is a word of a message, which would be no leak: uppercase where the
 * grammar is case-blind, and {@code Q}, {@code Z} and {@code X} where it takes any letter.
 */
class RefusalHoldsNothingOfTheTextTest {

    /** Text about a range, which a message may not hold either. */
    private static final String BEFORE = "\u00C5\u00C6\u00C7";

    private static final String AFTER = "\u00D8\u00D9\u00DA";

    private static final HostValue<Object> HOST = HostValue.of(HostName.value(), address -> address,
            (high, low) -> high);

    @FunctionalInterface
    private interface Read {
        Object of(CharSequence text, int from, int to);
    }

    @FunctionalInterface
    private interface ReadOctets {
        Object of(byte[] text, int from, int to);
    }

    /** The text refused read whole and over a range, as a {@code String}, a builder and octets when given. */
    private static void each(String text, Read read, ReadOctets octets) {
        String ranged = BEFORE + text + AFTER;
        int from = BEFORE.length();
        int to = from + text.length();
        holdsNothing(text, () -> read.of(text, 0, text.length()));
        holdsNothing(text, () -> read.of(new StringBuilder(text), 0, text.length()));
        holdsNothing(ranged, () -> read.of(ranged, from, to));
        holdsNothing(ranged, () -> read.of(new StringBuilder(ranged), from, to));
        if (octets != null) {
            byte[] whole = text.getBytes(StandardCharsets.UTF_8);
            byte[] about = ranged.getBytes(StandardCharsets.UTF_8);
            int octetFrom = BEFORE.getBytes(StandardCharsets.UTF_8).length;
            holdsNothing(text, () -> octets.of(whole, 0, whole.length));
            holdsNothing(ranged, () -> octets.of(about, octetFrom, octetFrom + whole.length));
        }
    }

    private static void holdsNothing(String text, Executable refusal) {
        Throwable refused = assertThrows(IllegalArgumentException.class, refusal, text);
        for (Throwable t = refused; t != null; t = t.getCause()) {
            assertEquals(0, t.getSuppressed().length, t::toString);
            assertEquals(Iri.class.getPackageName(), t.getClass().getPackageName(), t::toString);
            holdsNothing(text, t.getMessage(), t);
            for (Method accessor : t.getClass().getDeclaredMethods()) {
                if (Modifier.isPublic(accessor.getModifiers()) && !Modifier.isStatic(accessor.getModifiers())
                        && accessor.getParameterCount() == 0) {
                    answersNothing(text, invoke(accessor, t), t);
                }
            }
        }
    }

    /** What an accessor may answer: a code, a number, a sentence holding nothing, or the next refusal in the chain. */
    private static void answersNothing(String text, Object answer, Throwable refused) {
        switch (answer) {
            case Enum<?> code -> { }
            case Integer number -> { }
            case String sentence -> holdsNothing(text, sentence, refused);
            case Throwable cause -> assertTrue(cause == refused.getCause(), refused::toString);
            case Optional<?> optional -> optional.ifPresent(present -> {
                Idna.Violation violation = assertInstanceOf(Idna.Violation.class, present, refused::toString);
                holdsNothing(text, violation.message(), refused);
            });
            default -> fail(refused + " answers a " + answer.getClass().getName());
        }
    }

    private static void holdsNothing(String text, String said, Throwable refused) {
        for (int i = 0; i + 3 <= text.length(); i++) {
            String piece = text.substring(i, i + 3);
            assertFalse(said.contains(piece), () -> refused.getClass().getSimpleName() + " holds \"" + piece
                    + "\" of the text: " + said);
        }
    }

    private static Object invoke(Method accessor, Throwable refused) {
        try {
            return accessor.invoke(refused);
        } catch (IllegalAccessException | InvocationTargetException e) {
            throw new AssertionError(accessor.toString(), e);
        }
    }

    @Test
    void noRefusalOfAnAddressOrANetworkHoldsItsText() {
        InternetAddressParser<?, ?, ?> outside4 = InternetAddress.ipv4Parser()
                .excluding(List.of(CidrInet4Network.parse("198.51.100.0/24"))).build();
        InternetAddressParser<?, ?, ?> outside6 = InternetAddress.ipv6Parser()
                .within(List.of(CidrInet6Network.parse("2001:db8::/32"))).build();
        for (String text : List.of("198.51.100.07", "198.51.100.7.9", "198.51.100.256")) {
            each(text, InternetAddress::parseIpv4, InternetAddressParser.IPV4::parse);
        }
        each("198.51.100.7", outside4::parse, null);
        for (String text : List.of("FE80:ABCD::QZ", "FE80:ABCD::1::7", "FE80:ABCD:EF01:2345:6789:ABCD:EF01:2345:6789")) {
            each(text, InternetAddress::parseIpv6, InternetAddressParser.IPV6::parse);
        }
        each("FE80:ABCD::7", outside6::parse, null);
        CidrNetworkParser<CidrInet4Network, CidrInet4Network> narrow = CidrInet4Network.parser().minPrefix(28).build();
        for (String text : List.of("198.51.100.0/33", "198.51.100.256/24")) {
            each(text, CidrInet4Network::parse, CidrNetworkParser.IPV4::parse);
        }
        each("198.51.100.0/24", narrow::parse, null);
        each("198.51.100.7/28", narrow::parse, null);
        for (String text : List.of("FE80:ABCD::/129", "FE80:ABCD::QZ/64")) {
            each(text, CidrInet6Network::parse, CidrNetworkParser.IPV6::parse);
        }
        CidrNetworkParser<CidrInet6Network, CidrInet6Network> narrow6 = CidrInet6Network.parser().maxPrefix(48).build();
        each("FE80:ABCD::7/64", narrow6::parse, null);
        each("FE80:ABCD::/64", narrow6::parse, null);
        MacAddressParser<Long> eui48 = MacAddress.eui48Parser().reading(address -> address,
                MacAddressRefusal.throwing()).build();
        for (String text : List.of("0A-1B-2C-3D-4E-5G", "0A-1B-2C-3D-4E-5F-6A-7B")) {
            each(text, MacAddress::parseEui48, eui48::parse);
        }
        each("0A-1B-2C-3D-4E-5F", MacAddress::parseEui64, null);
    }

    @Test
    void noRefusalOfAHostHoldsItsText() {
        HostNameParser<HostName> ascii = HostName.parser().allowIdn(false).build();
        HostParser<Object> host = Host.parser().reading(HOST, HostRefusal.throwing()).build();
        for (String text : List.of("QZ_X.QWZ", "XN--A.QWZ", "QZ\u00DCX.QWZ", "\u05D0\u05D1QZ.QWZ", "Q".repeat(64)
                + ".QWZ", ("Q".repeat(63) + ".").repeat(4) + "QWZ", "QZX.QWZ.", "QZX..QWZ", "Q\uFF3AX.QWZ",
                "QZ-.QWZ", "QZX.QWZ.789", "QZ%C3%BCX.QWZ", "QZ--X.QWZ")) {
            each(text, HostName::parse, HostNameParser.ANY::parse);
            each(text, host::parse, host::parse);
        }
        each("q\u00FCzx.qwz", ascii::parse, ascii::parse);
        for (String text : List.of("198.51.100.256", "[FE80:ABCD::1%25ETH9]", "[FE80:ABCD::QZ]", "FE80:ABCD::1%QZX")) {
            each(text, host::parse, host::parse);
        }
    }

    @Test
    void noRefusalOfAHostAndPortHoldsItsText() {
        HostPortParser<HostPort> strict = HostPort.parser().allowIdn(false).allowNoPort(false).minPort(1024).build();
        for (String text : List.of("QZX.QWZ:8A", "QZX.QWZ:99999", "FE80:ABCD::7:9", "[FE80:ABCD::1]X", "[FE80:ABCD::1",
                "QZ_X.QWZ:80", ("Q".repeat(63) + ".").repeat(4) + "QWZ:80", ":80", "QZX.QWZ.:80")) {
            each(text, HostPort::parse, HostPortParser.ANY::parse);
        }
        for (String text : List.of("q\u00FCzx.qwz:8080", "QZX.QWZ", "QZX.QWZ:80")) {
            each(text, strict::parse, strict::parse);
        }
    }

    @Test
    void noRefusalOfAReferenceHoldsItsText() {
        IriReferenceParser<Iri> web = Iri.uriParser().schemes(List.of("HTTPS")).allowRelative(false)
                .allowFragment(false).build();
        IriReferenceParser<Iri> shortest = Iri.iriParser().minLength(3).maxLength(5).build();
        for (IriReferenceParser<Iri> parser : List.of(IriReferenceParser.URI_REFERENCE, IriReferenceParser.IRI_REFERENCE)) {
            for (String text : List.of("HTTPS://QZ:PW9@HOST/Q Z", "H TTPS://QZX/", "HTTPS://QZX/\u00E9\u00E8",
                    "HTTPS://QZX/\uE000\uE001", "HTTPS://QZX/\uFFFE", "HTTPS://[QZX]/", "HTTPS://[FE80::1]QZ/",
                    "HTTPS://[V7.QZ", "HTTPS://QZX:8A/", "HTTPS://QZX/%QZ", "Q:Z/X", "QZ:X/WQ")) {
                if (!parser.isValid(text)) {
                    each(text, parser::parse, parser::parse);
                }
            }
        }
        for (String text : List.of("FTP://QZX/", "//QZX/", "HTTPS://QZX/#QW")) {
            each(text, web::parse, web::parse);
        }
        for (String text : List.of("QZ", "HTTPS://QZX/")) {
            each(text, shortest::parse, shortest::parse);
        }
        String long8 = "HTTPS://" + "QZX".repeat(LengthBound.REFERENCE);
        each(long8, IriReferenceParser.URI_REFERENCE::parse, IriReferenceParser.URI_REFERENCE::parse);
    }

    @Test
    void noConversionHoldsTheReference() {
        String text = "HTTPS://QZ:PW9@HOST/\u00E9\u00E8";
        holdsNothing(text, () -> Iri.fromJavaUri(URI.create(text), Iri.Grammar.URI));
        Iri literal = Iri.parse("HTTPS://QZ:PW9@[V7.QZX]/", Iri.Grammar.IRI);
        holdsNothing(literal.text(), literal::toJavaUri);
        JavaUriConversionException refused = assertThrows(JavaUriConversionException.class, literal::toJavaUri);
        assertEquals(null, refused.getCause());
    }

    @Test
    void noRefusalOfATemplateHoldsItsText() {
        UriTemplateParser<UriTemplate> levelOne = UriTemplate.parser().maxLevel(1).minLength(4).maxLength(9).build();
        for (String text : List.of("{QZX", "{QZX}}", "{QZ\u00E9X}", "{QZX:0}", "{QZX:12345}", "QZ%QW", "{=QZX}")) {
            each(text, UriTemplate::parse, null);
        }
        UriTemplateParser<Integer> bound = UriTemplate.parser().maxLevel(1).minLength(4).maxLength(9)
                .reading((text, from, to, level) -> level, UriTemplateRefusal.throwing()).build();
        for (String text : List.of("{+QZX}", "QZX", "{QZX}{QWZ}")) {
            each(text, levelOne::parse, null);
            each(text, bound::parse, null);
        }
        UriTemplate template = UriTemplate.parse("{QZX:3}{QWZ}");
        holdsNothing("QZX-QW", () -> template.expand(Map.of("QZX", UriTemplate.Value.of(List.of("QZX-QW")))));
        holdsNothing("QZX\uD800QW", () -> template.expand(Map.of("QZX", UriTemplate.Value.of("QZ"),
                "QWZ", UriTemplate.Value.of("QZX\uD800QW"))));
        IriReferenceParser<Iri> web = Iri.uriParser().allowFragment(false).build();
        holdsNothing("HTTPS://QZX/#QWZ", () -> UriTemplate.parse("{+QZX}").expand(
                Map.of("QZX", UriTemplate.Value.of("HTTPS://QZX/#QWZ")), web));
    }

    @Test
    void noRefusalOfAMailboxHoldsItsText() {
        MailboxParser<Mailbox> bounded = Mailbox.parser().allowDotAtomDomain(true).minLength(9).build();
        for (String text : List.of("QZX..QW@QZX.QWZ", "QZXQW", "QZXQW@", "QZ X@QZX.QWZ", "QZX@QZ_X.QWZ",
                "QZX@[198.51.100.256]", "Q".repeat(65) + "@QZX.QWZ", "\u00C9QZX@QZX.QWZ")) {
            each(text, Mailbox::parse, MailboxParser.SMTP::parse);
        }
        each("QZX@QW", bounded::parse, bounded::parse);
    }

    /**
     * A write's default refusal holds nothing of what the write was asked to write: a value, its parts or a text, each
     * written so that a leak would show as its text.
     */
    @Test
    void noRefusedWriteHoldsWhatItWasAskedToWrite() {
        StringBuilder sink = new StringBuilder();
        Inet4AddressFormat within4 = Inet4AddressFormat.builder()
                .within(List.of(CidrInet4NetworkFormat.STANDARD.readCidrInet4Network("192.0.2.0/24"))).build();
        holdsNothing("198.51.100.7", () -> within4.write(sink, Inet4AddressFormat.STANDARD.readInet4Address(
                "198.51.100.7")));
        holdsNothing("198.51.100.7", () -> within4.write(sink, 0xC6336407));
        holdsNothing("198.51.100.7", () -> within4.write(new byte[16], 0, 0xC6336407));
        for (String text : List.of("198.51.100.7", "198.51.100.07")) {
            holdsNothing(text, () -> within4.write(sink, text));
        }
        Inet6AddressFormat within6 = Inet6AddressFormat.builder()
                .within(List.of(CidrInet6NetworkFormat.STANDARD.readCidrInet6Network("2001:db8::/32"))).build();
        holdsNothing("fe80:abcd::7", () -> within6.write(sink, Inet6AddressFormat.STANDARD.readInet6Address(
                "FE80:ABCD::7")));
        for (String text : List.of("FE80:ABCD::7", "FE80:ABCD::QZ")) {
            holdsNothing(text, () -> within6.write(sink, text));
        }
        CidrInet4NetworkFormat narrow4 = CidrInet4NetworkFormat.builder().minPrefix(28).build();
        holdsNothing("198.51.100.0/24", () -> narrow4.write(sink, CidrInet4NetworkFormat.STANDARD
                .readCidrInet4Network("198.51.100.0/24")));
        for (String text : List.of("198.51.100.0/24", "198.51.100.256/24")) {
            holdsNothing(text, () -> narrow4.write(sink, text));
        }
        CidrInet6NetworkFormat narrow6 = CidrInet6NetworkFormat.builder().maxPrefix(48).build();
        holdsNothing("fe80:abcd::/64", () -> narrow6.write(sink, CidrInet6NetworkFormat.STANDARD
                .readCidrInet6Network("FE80:ABCD::/64")));
        HostNameFormat ascii = HostNameFormat.builder().allowIdn(false).build();
        holdsNothing("q\u00FCzx.qwz", () -> ascii.write(sink, HostNameFormat.STANDARD.readHostName("q\u00FCzx.qwz")));
        for (String text : List.of("q\u00FCzx.qwz", "QZ_X.QWZ")) {
            holdsNothing(text, () -> ascii.write(sink, text));
            holdsNothing(text, () -> HostFormat.STANDARD.write(sink, text + "%"));
        }
        HostPortFormat low = HostPortFormat.builder().maxPort(80).build();
        holdsNothing("qzx.qwz:8080", () -> low.write(sink, HostPortFormat.STANDARD.readHostPort("QZX.QWZ:8080")));
        for (String text : List.of("QZX.QWZ:8080", "QZX.QWZ:8A")) {
            holdsNothing(text, () -> low.write(sink, text));
        }
        MailboxFormat short9 = MailboxFormat.builder().allowDotAtomDomain(true).maxLength(9).build();
        holdsNothing("QZXQW@QZX.QWZ", () -> short9.write(sink, MailboxFormat.STANDARD.readMailbox("QZXQW@QZX.QWZ")));
        holdsNothing("QZX..QW@QZX.QWZ", () -> short9.write(sink, "QZX..QW@QZX.QWZ"));
        IriFormat web = IriFormat.builder().grammar(Iri.Grammar.URI).allowRelative(false).maxLength(12).build();
        holdsNothing("QZX/QWZ", () -> web.write(sink, IriFormat.STANDARD.readIri("QZX/QWZ")));
        holdsNothing("HTTPS://QZX/QWZ", () -> web.write(sink, IriFormat.STANDARD.readIri("HTTPS://QZX/QWZ")));
        holdsNothing("HTTPS://QZX/\u00E9\u00E8", () -> web.write(sink, "HTTPS://QZX/\u00E9\u00E8"));
        UriTemplateFormat levelOne = UriTemplateFormat.builder().maxLevel(1).build();
        holdsNothing("{+QZX}", () -> levelOne.write(sink, UriTemplateFormat.STANDARD.readUriTemplate("{+QZX}")));
        holdsNothing("{QZX", () -> levelOne.write(sink, "{QZX"));
        holdsNothing("0A-1B-2C-3D-4E-5G", () -> MacAddressFormat.STANDARD.write(sink, "0A-1B-2C-3D-4E-5G"));
        assertEquals(0, sink.length(), "a refused write appends nothing");
    }

    /** A value already made is refused by its parser's options with the constraint alone. */
    @Test
    void aViolationOfAValueMadeHoldsNothingOfIt() {
        List<IllegalArgumentException> refused = new ArrayList<>();
        refused.add(assertThrows(IriConstraintException.class, () -> Iri.uriParser().allowRelative(false).build()
                .parse("QZX/QWZ")));
        refused.add(assertThrows(HostNameConstraintException.class, () -> HostName.parser().allowIdn(false).build()
                .parse("XN--BCHER-KVA.QWZ")));
        for (IllegalArgumentException e : refused) {
            holdsNothing("QZX/QWZ XN--BCHER-KVA.QWZ", e.getMessage(), e);
        }
    }
}
