package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.Inet6Address;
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

    /**
     * What an accessor may answer: a code, a number or a count, a sentence holding nothing, or the next refusal in the
     * chain.
     */
    private static void answersNothing(String text, Object answer, Throwable refused) {
        switch (answer) {
            case Enum<?> code -> { }
            case Integer number -> { }
            case Long count -> { }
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
        Ipv4AddressFormat ipv4 = Ipv4AddressFormat.STANDARD;
        Ipv6AddressFormat ipv6 = Ipv6AddressFormat.STANDARD;
        Ipv4AddressFormat outside4 = Ipv4AddressFormat.builder()
                .excluding(List.of(CidrInet4Network.parse("198.51.100.0/24"))).build();
        Ipv6AddressFormat outside6 = Ipv6AddressFormat.builder()
                .within(List.of(CidrInet6Network.parse("2001:db8::/32"))).build();
        for (String text : List.of("198.51.100.07", "198.51.100.7.9", "198.51.100.256")) {
            each(text, ipv4::readInet4Address, ipv4::readInet4Address);
        }
        each("198.51.100.7", outside4::readInet4Address, outside4::readInet4Address);
        for (String text : List.of("FE80:ABCD::QZ", "FE80:ABCD::1::7", "FE80:ABCD:EF01:2345:6789:ABCD:EF01:2345:6789")) {
            each(text, ipv6::readInet6Address, ipv6::readInet6Address);
        }
        each("FE80:ABCD::7", outside6::readInet6Address, outside6::readInet6Address);
        Ipv4NetworkFormat cidr4 = Ipv4NetworkFormat.STANDARD;
        Ipv4NetworkFormat narrow = Ipv4NetworkFormat.builder().minPrefix(28).build();
        for (String text : List.of("198.51.100.0/33", "198.51.100.256/24")) {
            each(text, CidrInet4Network::parse, cidr4::readCidrInet4Network);
        }
        each("198.51.100.0/24", narrow::readCidrInet4Network, narrow::readCidrInet4Network);
        each("198.51.100.7/28", narrow::readCidrInet4Network, narrow::readCidrInet4Network);
        Ipv6NetworkFormat cidr6 = Ipv6NetworkFormat.STANDARD;
        for (String text : List.of("FE80:ABCD::/129", "FE80:ABCD::QZ/64")) {
            each(text, CidrInet6Network::parse, cidr6::readCidrInet6Network);
        }
        Ipv6NetworkFormat narrow6 = Ipv6NetworkFormat.builder().maxPrefix(48).build();
        each("FE80:ABCD::7/64", narrow6::readCidrInet6Network, narrow6::readCidrInet6Network);
        each("FE80:ABCD::/64", narrow6::readCidrInet6Network, narrow6::readCidrInet6Network);
        EuiFormat eui48 = EuiFormat.STANDARD;
        EuiFormat eui64 = EuiFormat.builder().width(EuiFormat.Width.EUI_64).build();
        for (String text : List.of("0A-1B-2C-3D-4E-5G", "0A-1B-2C-3D-4E-5F-6A-7B")) {
            each(text, eui48::readBytes, (octets, from, to) -> eui48.readValue(octets, from, to, address -> address));
        }
        each("0A-1B-2C-3D-4E-5F", eui64::readBytes, eui64::readLong);
    }

    @Test
    void noRefusalOfAHostHoldsItsText() {
        HostNameFormat names = HostNameFormat.STANDARD;
        HostNameFormat ascii = HostNameFormat.builder().refuseIdn(true).build();
        HostFormat host = HostFormat.STANDARD;
        Read hostValue = (text, from, to) -> host.readValue(text, from, to, HOST);
        ReadOctets hostOctets = (text, from, to) -> host.readValue(text, from, to, HOST);
        for (String text : List.of("QZ_X.QWZ", "XN--A.QWZ", "QZ\u00DCX.QWZ", "\u05D0\u05D1QZ.QWZ", "Q".repeat(64)
                + ".QWZ", ("Q".repeat(63) + ".").repeat(4) + "QWZ", "QZX.QWZ.", "QZX..QWZ", "Q\uFF3AX.QWZ",
                "QZ-.QWZ", "QZX.QWZ.789", "QZ%C3%BCX.QWZ", "QZ--X.QWZ")) {
            each(text, names::readHostName, names::readHostName);
            each(text, hostValue, hostOctets);
        }
        for (String text : List.of("q\u00FCzx.qwz", "QZX.XN--QZX.QWZ", "QZX.\uD800QZ.QWZ")) {
            each(text, ascii::readHostName, ascii::readHostName);
        }
        for (String text : List.of("198.51.100.256", "[FE80:ABCD::1%25ETH9]", "[FE80:ABCD::QZ]", "FE80:ABCD::1%QZX")) {
            each(text, hostValue, hostOctets);
            each(text, host::readHost, host::readHost);
        }
    }

    @Test
    void noRefusalOfAHostAndPortHoldsItsText() {
        HostPortFormat any = HostPortFormat.STANDARD;
        HostPortFormat strict = HostPortFormat.builder().refuseIdn(true).refuseNoPort(true).minPort(1024).build();
        for (String text : List.of("QZX.QWZ:8A", "QZX.QWZ:99999", "FE80:ABCD::7:9", "[FE80:ABCD::1]X", "[FE80:ABCD::1",
                "QZ_X.QWZ:80", ("Q".repeat(63) + ".").repeat(4) + "QWZ:80", ":80", "QZX.QWZ.:80")) {
            each(text, any::readHostPort, any::readHostPort);
        }
        for (String text : List.of("q\u00FCzx.qwz:8080", "QZX.XN--QZX.QWZ:8080", "QZX.QWZ", "QZX.QWZ:", "QZX.QWZ:80")) {
            each(text, strict::readHostPort, strict::readHostPort);
        }
    }

    @Test
    void noRefusalOfAReferenceHoldsItsText() {
        IriFormat uri = IriFormat.builder().grammar(Iri.Grammar.URI).build();
        IriFormat web = IriFormat.builder().grammar(Iri.Grammar.URI).schemes(List.of("HTTPS")).refuseRelative(true)
                .refuseFragment(true).build();
        IriFormat shortest = IriFormat.builder().minLength(3).maxLength(5).build();
        for (IriFormat format : List.of(uri, IriFormat.STANDARD)) {
            for (String text : List.of("HTTPS://QZ:PW9@HOST/Q Z", "H TTPS://QZX/", "HTTPS://QZX/\u00E9\u00E8",
                    "HTTPS://QZX/\uE000\uE001", "HTTPS://QZX/\uFFFE", "HTTPS://[QZX]/", "HTTPS://[FE80::1]QZ/",
                    "HTTPS://[V7.QZ", "HTTPS://QZX:8A/", "HTTPS://QZX/%QZ", "Q:Z/X", "QZ:X/WQ")) {
                if (!format.isValid(text)) {
                    each(text, format::readIri, format::readIri);
                }
            }
        }
        for (String text : List.of("FTP://QZX/", "//QZX/", "HTTPS://QZX/#QW")) {
            each(text, web::readIri, web::readIri);
        }
        for (String text : List.of("QZ", "HTTPS://QZX/")) {
            each(text, shortest::readIri, shortest::readIri);
        }
        String long8 = "HTTPS://" + "QZX".repeat(LengthBound.REFERENCE);
        each(long8, uri::readIri, uri::readIri);
    }

    @Test
    void noConversionHoldsTheReference() {
        String text = "HTTPS://QZ:PW9@HOST/\u00E9\u00E8";
        holdsNothing(text, () -> Iri.fromJavaUri(URI.create(text),
                IriFormat.builder().grammar(Iri.Grammar.URI).build()));
        Iri literal = IriFormat.STANDARD.readIri("HTTPS://QZ:PW9@[V7.QZX]/");
        holdsNothing(literal.text(), literal::toJavaUri);
        JavaUriConversionException refused = assertThrows(JavaUriConversionException.class, literal::toJavaUri);
        assertEquals(null, refused.getCause());
    }

    @Test
    void noRefusalOfATemplateHoldsItsText() {
        UriTemplateFormat any = UriTemplateFormat.STANDARD;
        UriTemplateFormat levelOne = UriTemplateFormat.builder().maxLevel(1).minLength(4).maxLength(9).build();
        for (String text : List.of("{QZX", "{QZX}}", "{QZ\u00E9X}", "{QZX:0}", "{QZX:12345}", "QZ%QW", "{=QZX}")) {
            each(text, any::readUriTemplate, null);
        }
        Read bound = (text, from, to) -> levelOne.readValue(text, from, to, (t, f, end, level) -> level);
        for (String text : List.of("{+QZX}", "QZX", "{QZX}{QWZ}")) {
            each(text, levelOne::readUriTemplate, null);
            each(text, bound, null);
        }
        UriTemplate template = any.readUriTemplate("{QZX:3}{QWZ}");
        holdsNothing("QZX-QW", () -> template.expand(Map.of("QZX", UriTemplate.Value.of(List.of("QZX-QW")))));
        holdsNothing("QZX\uD800QW", () -> template.expand(Map.of("QZX", UriTemplate.Value.of("QZ"),
                "QWZ", UriTemplate.Value.of("QZX\uD800QW"))));
        IriFormat web = IriFormat.builder().grammar(Iri.Grammar.URI).refuseFragment(true).build();
        holdsNothing("HTTPS://QZX/#QWZ", () -> any.readUriTemplate("{+QZX}").expand(
                Map.of("QZX", UriTemplate.Value.of("HTTPS://QZX/#QWZ")), web));
    }

    @Test
    void noRefusalOfAMailboxHoldsItsText() {
        MailboxFormat any = MailboxFormat.STANDARD;
        MailboxFormat bounded = MailboxFormat.builder().allowDotAtomDomain(true).minLength(9).build();
        for (String text : List.of("QZX..QW@QZX.QWZ", "QZXQW", "QZXQW@", "QZ X@QZX.QWZ", "QZX@QZ_X.QWZ",
                "QZX@[198.51.100.256]", "Q".repeat(65) + "@QZX.QWZ", "\u00C9QZX@QZX.QWZ")) {
            each(text, any::readMailbox, any::readMailbox);
        }
        each("QZX@QW", bounded::readMailbox, bounded::readMailbox);
    }

    /**
     * A write's default refusal holds nothing of what the write was asked to write: a value, its parts or a text, each
     * written so that a leak would show as its text.
     */
    @Test
    void noRefusedWriteHoldsWhatItWasAskedToWrite() {
        StringBuilder sink = new StringBuilder();
        Ipv4AddressFormat within4 = Ipv4AddressFormat.builder()
                .within(List.of(Ipv4NetworkFormat.STANDARD.readCidrInet4Network("192.0.2.0/24"))).build();
        holdsNothing("198.51.100.7", () -> within4.write(sink, Ipv4AddressFormat.STANDARD.readInet4Address(
                "198.51.100.7")));
        holdsNothing("198.51.100.7", () -> within4.write(sink, 0xC6336407));
        holdsNothing("198.51.100.7", () -> within4.write(new byte[16], 0, 0xC6336407));
        for (String text : List.of("198.51.100.7", "198.51.100.07")) {
            holdsNothing(text, () -> within4.write(sink, text));
        }
        Ipv6AddressFormat within6 = Ipv6AddressFormat.builder()
                .within(List.of(Ipv6NetworkFormat.STANDARD.readCidrInet6Network("2001:db8::/32"))).build();
        holdsNothing("fe80:abcd::7", () -> within6.write(sink, Ipv6AddressFormat.STANDARD.readInet6Address(
                "FE80:ABCD::7")));
        for (String text : List.of("FE80:ABCD::7", "FE80:ABCD::QZ")) {
            holdsNothing(text, () -> within6.write(sink, text));
        }
        Ipv4NetworkFormat narrow4 = Ipv4NetworkFormat.builder().minPrefix(28).build();
        holdsNothing("198.51.100.0/24", () -> narrow4.write(sink, Ipv4NetworkFormat.STANDARD
                .readCidrInet4Network("198.51.100.0/24")));
        for (String text : List.of("198.51.100.0/24", "198.51.100.256/24")) {
            holdsNothing(text, () -> narrow4.write(sink, text));
        }
        Ipv6NetworkFormat narrow6 = Ipv6NetworkFormat.builder().maxPrefix(48).build();
        holdsNothing("fe80:abcd::/64", () -> narrow6.write(sink, Ipv6NetworkFormat.STANDARD
                .readCidrInet6Network("FE80:ABCD::/64")));
        HostNameFormat ascii = HostNameFormat.builder().refuseIdn(true).build();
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
        IriFormat web = IriFormat.builder().grammar(Iri.Grammar.URI).refuseRelative(true).maxLength(12).build();
        holdsNothing("QZX/QWZ", () -> web.write(sink, IriFormat.STANDARD.readIri("QZX/QWZ")));
        holdsNothing("HTTPS://QZX/QWZ", () -> web.write(sink, IriFormat.STANDARD.readIri("HTTPS://QZX/QWZ")));
        holdsNothing("HTTPS://QZX/\u00E9\u00E8", () -> web.write(sink, "HTTPS://QZX/\u00E9\u00E8"));
        UriTemplateFormat levelOne = UriTemplateFormat.builder().maxLevel(1).build();
        holdsNothing("{+QZX}", () -> levelOne.write(sink, UriTemplateFormat.STANDARD.readUriTemplate("{+QZX}")));
        holdsNothing("{QZX", () -> levelOne.write(sink, "{QZX"));
        holdsNothing("0A-1B-2C-3D-4E-5G", () -> EuiFormat.STANDARD.write(sink, "0A-1B-2C-3D-4E-5G"));
        assertEquals(0, sink.length(), "a refused write appends nothing");
    }

    /**
     * A value the form has no text for is refused with the reason alone, and its exception, an
     * {@link InternetTextException} of no cause, holds nothing of the value: each is checked against the text the value
     * would have, were it written.
     */
    @Test
    void noUnwritableValueIsHeldByItsRefusal() throws Exception {
        StringBuilder sink = new StringBuilder();
        Inet6Address scoped = Inet6Address.getByAddress(null, Ipv6AddressFormat.STANDARD
                .readInet6Address("fe80:abcd::7").getAddress(), 3);
        holdsNothing("fe80:abcd::7%3", () -> Ipv6AddressFormat.STANDARD.write(sink, scoped));
        holdsNothing("fe80:abcd::7%3", () -> HostFormat.STANDARD.write(sink, new Host.Address(scoped)));
        holdsNothing("[fe80:abcd::7%3]:8080", () -> HostPortFormat.STANDARD.write(sink,
                HostPort.of(new Host.Address(scoped), 8080)));
        holdsNothing("198.51.100.7:99999", () -> HostPortFormat.STANDARD.write(sink, 0xC6336407, 99999));
        holdsNothing("198.51.100.0/40", () -> Ipv4NetworkFormat.STANDARD.write(sink, 0xC6336400, 40));
        holdsNothing("fe80:abcd::/200", () -> Ipv6NetworkFormat.STANDARD.write(sink, 0xFE80ABCD00000000L, 0L,
                200));
        holdsNothing("0A-1B-2C-3D-4E-5F-6A", () -> EuiFormat.STANDARD.write(sink, new byte[] {0x0A, 0x1B,
            0x2C, 0x3D, 0x4E, 0x5F, 0x6A}));
        holdsNothing("1A-0A-1B-2C-3D-4E-5F", () -> EuiFormat.STANDARD.write(sink, 0x1A0A1B2C3D4E5FL));
        for (Executable unwritable : List.<Executable>of(() -> Ipv6AddressFormat.STANDARD.write(sink, scoped),
                () -> HostFormat.STANDARD.write(sink, new Host.Address(scoped)),
                () -> HostPortFormat.STANDARD.write(sink, HostPort.of(new Host.Address(scoped), 8080)),
                () -> HostPortFormat.STANDARD.write(sink, 0xC6336407, 99999),
                () -> Ipv4NetworkFormat.STANDARD.write(sink, 0xC6336400, 40),
                () -> Ipv6NetworkFormat.STANDARD.write(sink, 0L, 0L, 200),
                () -> EuiFormat.STANDARD.write(sink, new byte[7]))) {
            InternetTextException refused = assertThrows(InternetTextException.class, unwritable);
            assertNull(refused.getCause(), refused::toString);
        }
        assertEquals(0, sink.length(), "a refused write appends nothing");
    }

    /**
     * A refusal for a bound on the value holds the option's figure and never the figure read from the text: a port, a
     * prefix length or a template's level is in no message and is answered by no accessor, read or written. Each figure
     * read is set apart from every figure of the format's options.
     */
    @Test
    void noBoundsRefusalHoldsTheFigureReadFromTheText() {
        StringBuilder sink = new StringBuilder();
        HostPortFormat ports = HostPortFormat.builder().minPort(1000).maxPort(5000).build();
        holdsNoFigure(7777, () -> ports.readHostPort("example.com:7777"));
        holdsNoFigure(321, () -> ports.readHostPort("[::1]:321"));
        holdsNoFigure(7777, () -> ports.write(sink, 0xC0000201, 7777));
        Ipv4NetworkFormat prefixes = Ipv4NetworkFormat.builder().minPrefix(12).maxPrefix(17).build();
        holdsNoFigure(29, () -> prefixes.readCidrInet4Network("10.0.0.0/29"));
        holdsNoFigure(9, () -> prefixes.readCidrInet4Network("10.0.0.0/9"));
        holdsNoFigure(29, () -> prefixes.write(sink, 0x0A000000, 29));
        Ipv6NetworkFormat prefixes6 = Ipv6NetworkFormat.builder().minPrefix(40).maxPrefix(56).build();
        holdsNoFigure(96, () -> prefixes6.readCidrInet6Network("2001:db8::/96"));
        UriTemplateFormat levelOne = UriTemplateFormat.builder().maxLevel(1).build();
        holdsNoFigure(3, () -> levelOne.readUriTemplate("{/q}"));
        holdsNoFigure(4, () -> levelOne.readUriTemplate("{q*}"));
        holdsNoFigure(4, () -> levelOne.write(sink, UriTemplateFormat.STANDARD.readUriTemplate("{q:5}")));
        assertEquals(0, sink.length(), "a refused write appends nothing");
    }

    /** The refusal holds {@code figure} in no message along its chain and answers it from no accessor. */
    private static void holdsNoFigure(long figure, Executable refusal) {
        Throwable refused = assertThrows(IllegalArgumentException.class, refusal);
        for (Throwable t = refused; t != null; t = t.getCause()) {
            String message = t.getMessage();
            assertFalse(java.util.regex.Pattern.compile("(?<![0-9])" + figure + "(?![0-9])").matcher(message).find(),
                    message + " holds " + figure);
            for (Method accessor : t.getClass().getDeclaredMethods()) {
                if (Modifier.isPublic(accessor.getModifiers()) && !Modifier.isStatic(accessor.getModifiers())
                        && accessor.getParameterCount() == 0 && invoke(accessor, t) instanceof Number n) {
                    assertTrue(n.longValue() != figure, accessor.getName() + "() of " + message + " answers " + figure);
                }
            }
        }
    }

    /** A value already made is refused by its format's options with the constraint or the reason alone. */
    @Test
    void aViolationOfAValueMadeHoldsNothingOfIt() {
        List<IllegalArgumentException> refused = new ArrayList<>();
        refused.add(assertThrows(IriConstraintException.class, () -> IriFormat.builder().grammar(Iri.Grammar.URI)
                .schemes(List.of("HTTPS")).build().readIri("QZX/QWZ")));
        refused.add(assertThrows(IriSyntaxException.class, () -> IriFormat.builder().grammar(Iri.Grammar.URI)
                .refuseRelative(true).build().readIri("QZX/QWZ")));
        refused.add(assertThrows(HostSyntaxException.class, () -> HostNameFormat.builder().refuseIdn(true)
                .build().readHostName("XN--BCHER-KVA.QWZ")));
        for (IllegalArgumentException e : refused) {
            holdsNothing("QZX/QWZ XN--BCHER-KVA.QWZ", e.getMessage(), e);
        }
    }
}
