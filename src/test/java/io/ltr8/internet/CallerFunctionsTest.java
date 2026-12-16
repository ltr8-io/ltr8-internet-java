package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * A parser built with the caller's functions: with the value's own factory and the format's {@code throwing()} refusal
 * it is the default parse, to the exception's message, whether the text is a sequence, a range of one or octets; each
 * function is handed what the exception carries; {@code tryParse} makes its value with the bound value function and
 * never calls the bound refusal, and {@code isValid} calls neither; and {@code reading} copies its builder, takes no
 * null and no function of the other family. {@link AdmitOracleTest} holds what an address's functions are handed.
 */
class CallerFunctionsTest {

    private static final InternetAddressParser.Builder<Inet4Address, CidrInet4Network, Inet4Address> V4 =
            InternetAddress.ipv4Parser().within(List.of(CidrInet4Network.parse("192.0.2.0/24")));
    private static final InternetAddressParser.Builder<Inet6Address, CidrInet6Network, Inet6Address> V6 =
            InternetAddress.ipv6Parser().excluding(List.of(CidrInet6Network.parse("2001:db8::/32")));
    private static final CidrNetworkParser.Builder<CidrInet4Network, CidrInet4Network> NET4 =
            CidrInet4Network.parser().maxPrefix(24);
    private static final CidrNetworkParser.Builder<CidrInet6Network, CidrInet6Network> NET6 =
            CidrInet6Network.parser().minPrefix(16);
    private static final HostNameParser.Builder<HostName> NO_IDN = HostName.parser().allowIdn(false);
    private static final IriReferenceParser.Builder<Iri> WEB = Iri.uriParser().schemes(List.of("https"))
            .allowRelative(false).allowFragment(false).maxLength(64);
    private static final MailboxParser.Builder<Mailbox> DOT_ATOM = Mailbox.parser().allowDotAtomDomain(true)
            .allowInternationalized(true).minLength(4);
    private static final HostPortParser.Builder<HostPort> LISTENER = HostPort.parser().minPort(1024);
    private static final UriTemplateParser.Builder<UriTemplate> LEVEL_TWO = UriTemplate.parser().maxLevel(2)
            .maxLength(64);
    private static final HostValue<Object> HOST = HostValue.of(HostName.value(),
            address -> new Host.Address(InternetAddress.inet4Address(address)),
            (high, low) -> new Host.Address(InternetAddress.inet6Address(high, low)));

    private static final List<String> V4_TEXTS = List.of("192.0.2.1", "198.51.100.1", "192.0.2.256", "1.2.3", "");
    private static final List<String> V6_TEXTS = List.of("::1", "2001:db8::1", "::ffff:192.0.2.1", "1::2::3", "::g");
    private static final List<String> NET4_TEXTS = List.of("10.0.0.0/8", "10.0.0.0/25", "10.0.0.1/8", "10.0.0.0/33",
            "10.0.0.0");
    private static final List<String> NET6_TEXTS = List.of("2001:db8::/32", "2001::/8", "2001:db8::1/32", "::/129",
            "::/1/2");
    private static final List<String> EUIS = List.of("00:00:5e:00:53:01", "00-00-5E-00-53-0G", "00:00:5e:00:53",
            "00-00-5E-00-53-01-02-03");
    private static final List<String> NAMES = List.of("example.com", "Bücher.example", "xn--bcher-kva.example",
            "-bad.com", "", "a..b", "example.com.", "1.2.3.4", "a_b.example", "a".repeat(64) + ".com");
    private static final List<String> HOSTS = List.of("example.com", "192.0.2.1", "[2001:db8::1]", "::1",
            "fe80::1%eth0", "[::1", "300.1.1.1", "-bad.com", "bücher.example");
    private static final List<String> REFERENCES = List.of("https://example.com/a?q", "http://example.com/",
            "https://example.com/#f", "/relative", "https://ü.example/", "http://a:b/", "%zz",
            "http://[::1/", "https://[v1.x]/p", "https://example.com/" + "a".repeat(64));
    private static final List<String> MAILBOXES = List.of("ada@example.com", "a@-b.com", "a..b@c", "a@b@c", "@b",
            "jörg@example.com", "a".repeat(65) + "@b", "a b@c", "a@b");
    private static final List<String> HOST_PORTS = List.of("example.com:8080", "example.com:80", "192.0.2.1:443",
            "[::1]:8443", "[::1]", "example.com:8a", "bücher.example:1024", "a:b:c");
    private static final List<String> TEMPLATES = List.of("/a/{b}", "{+path}/x", "{/a*}", "{a", "/a}",
            "x".repeat(65));

    @Test
    void withTheFactoryAndTheThrowingRefusalItIsTheDefaultParse() {
        for (String text : V4_TEXTS) {
            InternetAddressParser<?, ?, ?> bound = V4.reading(InternetAddress::inet4Address,
                    Inet4AddressRefusal.throwing()).build();
            same(() -> V4.build().parse(text), () -> bound.parse(text));
            byte[] octets = text.getBytes(StandardCharsets.US_ASCII);
            same(() -> V4.build().parse(text), () -> bound.parse(octets, 0, octets.length));
        }
        for (String text : V6_TEXTS) {
            InternetAddressParser<?, ?, ?> bound = V6.reading(InternetAddress::inet6Address,
                    Inet6AddressRefusal.throwing()).build();
            same(() -> V6.build().parse(text), () -> bound.parse(text));
            byte[] octets = text.getBytes(StandardCharsets.US_ASCII);
            same(() -> V6.build().parse(text), () -> bound.parse(octets, 0, octets.length));
        }
        for (String text : NET4_TEXTS) {
            same(() -> NET4.build().parse(text), () -> NET4.reading(CidrInet4Network::of,
                    CidrInet4NetworkRefusal.throwing()).build().parse(text));
        }
        for (String text : NET6_TEXTS) {
            same(() -> NET6.build().parse(text), () -> NET6.reading(CidrInet6Network::of,
                    CidrInet6NetworkRefusal.throwing()).build().parse(text));
        }
        for (String text : EUIS) {
            same(() -> MacAddress.parseEui48(text), () -> MacAddress.eui48Parser().reading(address ->
                    Networks.octets(0, address, 6), MacAddressRefusal.throwing()).build().parse(text));
            same(() -> MacAddress.parseEui64(text + ":00:00"), () -> MacAddress.eui64Parser().reading(address ->
                    Networks.octets(0, address, 8), MacAddressRefusal.throwing()).build().parse(text + ":00:00"));
        }
    }

    @Test
    void forTheNamesTooTheFactoryAndTheThrowingRefusalAreTheDefaultParse() {
        for (String text : NAMES) {
            for (HostNameParser.Builder<HostName> builder : List.of(HostName.parser(), NO_IDN)) {
                HostNameParser<HostName> parser = builder.build();
                HostNameParser<HostName> bound = builder.reading(HostName.value(), HostNameRefusal.throwing()).build();
                same(() -> parser.parse(text), () -> bound.parse(text));
                assertEquals(shifted(outcome(() -> parser.parse(text)), 1), outcome(() -> bound.parse(
                        "<" + text + ">", 1, text.length() + 1)));
                if (text.chars().allMatch(c -> c < 0x80)) {
                    byte[] octets = text.getBytes(StandardCharsets.UTF_8);
                    same(() -> parser.parse(text), () -> bound.parse(octets, 0, octets.length));
                }
            }
        }
        HostParser<Object> host = Host.parser().reading(HOST, HostRefusal.throwing()).build();
        for (String text : HOSTS) {
            same(() -> Host.parse(text), () -> host.parse(text));
            same(() -> Host.parse(text), () -> Host.parser().build().parse(text));
        }
        for (String text : REFERENCES) {
            for (IriReferenceParser.Builder<Iri> builder : List.of(Iri.uriParser(), Iri.iriParser(), WEB)) {
                IriReferenceParser<Iri> parser = builder.build();
                IriReferenceParser<Iri> bound = builder.reading(Iri::of, IriRefusal.throwing(parser.grammar()))
                        .build();
                same(() -> parser.parse(text), () -> bound.parse(text));
                if (text.chars().allMatch(c -> c < 0x80)) {
                    byte[] octets = text.getBytes(StandardCharsets.UTF_8);
                    same(() -> parser.parse(text), () -> bound.parse(octets, 0, octets.length));
                }
            }
        }
        for (String text : MAILBOXES) {
            for (MailboxParser.Builder<Mailbox> builder : List.of(Mailbox.parser(), DOT_ATOM)) {
                same(() -> builder.build().parse(text), () -> builder.reading(Mailbox.value(),
                        MailboxRefusal.throwing()).build().parse(text));
            }
        }
        for (String text : TEMPLATES) {
            same(() -> LEVEL_TWO.build().parse(text), () -> LEVEL_TWO.reading((sequence, from, to, level) ->
                    UriTemplate.parse(sequence, from, to), UriTemplateRefusal.throwing()).build().parse(text));
        }
    }

    /**
     * The value function given the library's own factory makes the default parse's value of what it is handed, and the
     * refusal is handed the exception's reason or constraint and index, whole, over a range of a larger text, and over
     * octets, each index counted into what the parse was given.
     */
    @Test
    void theBoundFunctionsReceiveWhatTheExceptionCarries() {
        for (Format format : formats()) {
            for (String text : format.texts) {
                String expected = format.expected(text);
                assertEquals(expected, normal(format.whole(text)), () -> format.name + " " + text);
                assertEquals(expected, normal(format.ranged("<" + text + ">", 1, text.length() + 1)),
                        () -> format.name + " ranged " + text);
                if (format.readsOctets && text.chars().allMatch(c -> c < 0x80)) {
                    byte[] octets = ("<<" + text + ">").getBytes(StandardCharsets.US_ASCII);
                    assertEquals(expected, normal(format.octets(octets, 2, text.length() + 2)),
                            () -> format.name + " octets " + text);
                }
            }
        }
    }

    @Test
    void tryParseMakesItsValueWithTheBoundFunctionAndNeverCallsTheBoundRefusal() {
        for (Format format : formats()) {
            for (String text : format.texts) {
                String expected = format.expected(text);
                Optional<?> tried = format.tryParse(text);
                assertEquals(expected.startsWith("value ") ? expected : "empty",
                        tried.map(CallerFunctionsTest::normal).orElse("empty"), () -> format.name + " " + text);
            }
        }
    }

    @Test
    void isValidCallsNeitherFunction() {
        for (Format format : formats()) {
            for (String text : format.texts) {
                assertEquals(format.expected(text).startsWith("value "), format.isValid(text),
                        () -> format.name + " " + text);
            }
        }
    }

    @Test
    void aValueFunctionReturningNullIsNullToParseAndEmptyToTryParse() {
        HostNameParser<Object> name = HostName.parser().reading((text, from, to, idn) -> null,
                HostNameRefusal.throwing()).build();
        assertNull(name.parse("example.com"));
        assertEquals(Optional.empty(), name.tryParse("example.com"));
        InternetAddressParser<?, ?, Object> address = InternetAddress.ipv6Parser().reading((high, low) -> null,
                Inet6AddressRefusal.throwing()).build();
        assertNull(address.parse("::1"));
        assertEquals(Optional.empty(), address.tryParse("::1"));
        IriReferenceParser<Object> reference = Iri.uriParser().reading((text, from, to, schemeEnd, userinfoEnd,
                hostFrom, hostTo, kind, portAt, pathFrom, queryAt, fragmentAt) -> null,
                IriRefusal.throwing(Iri.Grammar.URI)).build();
        assertNull(reference.parse("https://example.com/"));
        assertEquals(Optional.empty(), reference.tryParse("https://example.com/"));
        UriTemplateParser<Object> template = UriTemplate.parser().reading((text, from, to, level) -> null,
                UriTemplateRefusal.throwing()).build();
        assertNull(template.parse("/{a}"));
        assertEquals(Optional.empty(), template.tryParse("/{a}"));
    }

    /** What a caller would write to ask why without an exception: true where valid, else false and the reason kept. */
    @Test
    void aBooleanParserValidatesAndItsRefusalKeepsTheReasonAndIndex() {
        List<Object> why = new ArrayList<>();
        HostNameParser<Boolean> names = HostName.parser().allowIdn(false).reading((text, from, to, idn) -> Boolean.TRUE,
                HostNameRefusal.of((text, from, to, reason, index) -> {
                    why.add(List.of(reason, index));
                    return Boolean.FALSE;
                }, (text, from, to, constraint) -> {
                    why.add(constraint);
                    return Boolean.FALSE;
                })).build();
        assertEquals(List.of(true, false, false), List.of(names.parse("example.com"), names.parse("a..b"),
                names.parse("bücher.example")));
        assertEquals(List.of(List.of(HostSyntaxException.Reason.EMPTY_LABEL, 2),
                HostNameConstraintException.Constraint.ALLOW_IDN), why);
        why.clear();
        CidrNetworkParser<CidrInet4Network, Boolean> networks = CidrInet4Network.parser().maxPrefix(24).reading(
                (address, prefixLength) -> Boolean.TRUE, CidrInet4NetworkRefusal.of((text, from, to, reason, index) -> {
                    why.add(List.of(reason, index));
                    return Boolean.FALSE;
                }, (text, from, to, constraint, address, prefixLength) -> {
                    why.add(constraint);
                    return Boolean.FALSE;
                })).build();
        byte[] octets = "10.0.0.0/25".getBytes(StandardCharsets.US_ASCII);
        assertEquals(List.of(true, false, false), List.of(networks.parse("10.0.0.0/8"), networks.parse("10.0.0.0"),
                networks.parse(octets, 0, octets.length)));
        assertEquals(List.of(List.of(CidrSyntaxException.Reason.SLASH, 8), CidrConstraintException.Constraint.MAX_PREFIX),
                why);
    }

    /** Read from octets, a value is the text the octets encode, and a function is handed octets and their indexes. */
    @Test
    void octetsAreReadAsUtf8AndCountedInOctets() {
        byte[] name = "<Bücher.example>".getBytes(StandardCharsets.UTF_8);
        assertEquals(HostName.parse("bücher.example"), HostNameParser.ANY.parse(name, 1, name.length - 1));
        assertEquals(List.of(1, 16, true), HostName.parser().reading((text, from, to, idn) -> List.of(from, to, idn),
                SyntaxRefusals.hostName((text, from, to, reason, index) -> List.of())).build()
                .parse(name, 1, name.length - 1));
        byte[] reference = "https://ü.example/pé?q#f".getBytes(StandardCharsets.UTF_8);
        Iri iri = IriReferenceParser.IRI_REFERENCE.parse(reference, 0, reference.length);
        assertEquals(Iri.parse("https://ü.example/pé?q#f", Iri.Grammar.IRI), iri);
        assertEquals("pé", iri.path().substring(1));
        assertEquals(List.of(IriSyntaxException.Reason.NON_ASCII, 8), Iri.uriParser().reading(
                (text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo, kind, portAt, pathFrom, queryAt,
                        fragmentAt) -> List.of(),
                SyntaxRefusals.iri((text, from, to, reason, index) -> List.of(reason, index))).build()
                .parse(reference, 0, reference.length));
        assertEquals(List.of(18, 22, 24), Iri.iriParser().reading((text, from, to, schemeEnd, userinfoEnd, hostFrom,
                hostTo, kind, portAt, pathFrom, queryAt, fragmentAt) -> List.of(pathFrom, queryAt, fragmentAt),
                SyntaxRefusals.iri((text, from, to, reason, index) -> List.of())).build()
                .parse(reference, 0, reference.length));
        byte[] illFormed = {'a', ':', (byte) 0xFF};
        IriSyntaxException thrown = assertThrows(IriSyntaxException.class, () -> IriReferenceParser.IRI_REFERENCE
                .parse(illFormed, 0, 3));
        assertEquals(List.of(IriSyntaxException.Reason.NOT_UCSCHAR, 2), List.of(thrown.reason(), thrown.index()));
        byte[] host = "[2001:db8::1]".getBytes(StandardCharsets.US_ASCII);
        assertEquals(Host.parse("[2001:db8::1]"), Host.parser().build().parse(host, 0, host.length));
    }

    /** The refusal stands after a character beyond US-ASCII, so that an index counted in characters is another. */
    @Test
    void aHostNamesRefusalOverOctetsIsIndexedInOctets() {
        assertEquals(List.of(HostSyntaxException.Reason.LABEL_CHARACTER, 9), nameRefusal("bücher.a_b", 0, 11));
        assertEquals(List.of(HostSyntaxException.Reason.LABEL_CHARACTER, 11), nameRefusal("ébücher.a_b", 2,
                13));
    }

    @Test
    void aReferencesRefusalOverOctetsIsIndexedInOctets() {
        assertEquals(List.of(IriSyntaxException.Reason.CHARACTER, 9), referenceRefusal("bücher/a b", 0, 11));
        assertEquals(List.of(IriSyntaxException.Reason.CHARACTER, 11), referenceRefusal("ébücher/a b", 2, 13));
    }

    /** The octet that would complete the sequence is in the array and outside the range, so it is not read. */
    @Test
    void aHostNamesRangeOfOctetsThatCutsASequenceIsRefusedWhereItBegins() {
        assertEquals(List.of(HostSyntaxException.Reason.CHARACTER_NOT_PERMITTED, 1), nameRefusal("aé", 0, 2));
    }

    @Test
    void aReferencesRangeOfOctetsThatCutsASequenceIsRefusedWhereItBegins() {
        assertEquals(List.of(IriSyntaxException.Reason.NOT_UCSCHAR, 1), referenceRefusal("aé", 0, 2));
    }

    private static Object nameRefusal(String text, int from, int to) {
        return HostName.parser().reading((read, start, end, idn) -> "accepted",
                SyntaxRefusals.hostName((read, start, end, reason, index) -> List.of(reason, index))).build()
                .parse(text.getBytes(StandardCharsets.UTF_8), from, to);
    }

    private static Object referenceRefusal(String text, int from, int to) {
        return Iri.iriParser().reading((read, start, end, schemeEnd, userinfoEnd, hostFrom, hostTo, kind, portAt,
                pathFrom, queryAt, fragmentAt) -> "accepted",
                SyntaxRefusals.iri((read, start, end, reason, index) -> List.of(reason, index))).build()
                .parse(text.getBytes(StandardCharsets.UTF_8), from, to);
    }

    /** Each method of a refusal made by {@code of} calls its own function, and none throws of its own accord. */
    @Test
    void ofRoutesEachRefusalToItsOwnFunction() {
        HostNameRefusal<Object> name = HostNameRefusal.of((text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, constraint) -> "constraint " + constraint);
        HostNameParser<Object> noIdn = NO_IDN.reading(HostName.value()::of, name).build();
        assertEquals("syntax EMPTY_LABEL", noIdn.parse("a..b"));
        assertEquals("constraint ALLOW_IDN", noIdn.parse("bücher.example"));

        IriRefusal<Object> reference = IriRefusal.of((text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, constraint, limit) -> "length " + constraint + " " + limit,
                (text, from, to, constraint, schemeEnd) -> "constraint " + constraint + " " + schemeEnd);
        IriReferenceParser<Object> web = WEB.reading(Iri::of, reference).build();
        assertEquals("syntax PORT", web.parse("http://a:b/"));
        assertEquals("constraint SCHEMES 4", web.parse("http://example.com/"));
        assertEquals("constraint ALLOW_FRAGMENT 5", web.parse("https://example.com/#f"));
        assertEquals("length MAX_LENGTH 8192", Iri.uriParser().reading(Iri::of, reference).build()
                .parse("a".repeat(8_193)));

        MailboxRefusal<Object> mailbox = MailboxRefusal.of((text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, constraint, limit) -> "length " + constraint + " " + limit);
        MailboxParser<Object> dotAtom = Mailbox.parser().allowDotAtomDomain(true).minLength(4)
                .reading((text, from, to, at) -> "read", mailbox).build();
        assertEquals("syntax MISSING_AT", dotAtom.parse("abcde"));
        assertEquals("length MIN_LENGTH 4", dotAtom.parse("a@b"));

        List<String> answered = new ArrayList<>();
        HostPortRefusal<Boolean> hostPort = HostPortRefusal.of((text, from, to, reason, index) -> {
            answered.add("syntax " + reason);
            return false;
        }, (text, from, to, constraint) -> {
            answered.add("constraint " + constraint);
            return false;
        });
        HostPortParser<Boolean> listener = LISTENER.reading(HostPortParser.ADMITTED, hostPort).build();
        listener.parse("a.example:8a");
        listener.parse("a.example:80");
        assertEquals(List.of("syntax PORT", "constraint MIN_PORT"), answered);

        Inet4AddressRefusal<Object> v4 = Inet4AddressRefusal.of((text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, constraint, address) -> "constraint " + constraint + " " + Integer.toHexString(address));
        InternetAddressParser<?, ?, Object> within = V4.reading(address -> address, v4).build();
        assertEquals("syntax LEADING_ZERO", within.parse("01.2.3.4"));
        assertEquals("constraint WITHIN c6336401", within.parse("198.51.100.1"));
        Inet6AddressRefusal<Object> v6 = Inet6AddressRefusal.of((text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, constraint, high, low) -> "constraint " + constraint);
        assertEquals("syntax GROUP_TOO_LONG", V6.reading((high, low) -> high, v6).build().parse("::12345"));

        CidrInet4NetworkRefusal<Object> net4 = CidrInet4NetworkRefusal.of(
                (text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, constraint, address, prefixLength) -> "constraint " + constraint + " " + prefixLength);
        assertEquals("syntax SLASH", NET4.reading((address, prefixLength) -> address, net4).build()
                .parse("192.0.2.0"));
        CidrInet6NetworkRefusal<Object> net6 = CidrInet6NetworkRefusal.of(
                (text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, constraint, high, low, prefixLength) -> "constraint " + constraint + " "
                        + prefixLength);
        CidrNetworkParser<?, Object> wide = NET6.reading((high, low, prefixLength) -> high, net6).build();
        assertEquals("syntax PREFIX_ABOVE_WIDTH", wide.parse("2001:db8::/129"));
        assertEquals("constraint MIN_PREFIX 8", wide.parse("2000::/8"));

        UriTemplateRefusal<Object> template = UriTemplateRefusal.of(
                (text, from, to, reason, index) -> "syntax " + reason + " " + index,
                (text, from, to, constraint, limit) -> "length " + constraint + " " + limit,
                (text, from, to, constraint, level) -> "constraint " + constraint + " " + level);
        UriTemplateParser<Object> levelTwo = LEVEL_TWO.reading((text, from, to, level) -> "read", template).build();
        assertEquals("syntax UNCLOSED_EXPRESSION 0", levelTwo.parse("{a"));
        assertEquals("length MAX_LENGTH 64", levelTwo.parse("x".repeat(65)));
        assertEquals("constraint MAX_LEVEL 3", levelTwo.parse("{/a}"));
    }

    /**
     * The library's template refusal names the maximum of the parser it is bound to, which its arguments do not hold:
     * bound by {@code reading} or by default, its message is the default parse's.
     */
    @Test
    void theThrowingTemplateRefusalNamesItsParsersMaximum() {
        UriTemplateConstraintException thrown = assertThrows(UriTemplateConstraintException.class,
                () -> LEVEL_TWO.reading((text, from, to, level) -> level, UriTemplateRefusal.throwing()).build()
                        .parse("{/a}"));
        assertEquals("the template is a Level 3 template, above the maximum, 2", thrown.getMessage());
        assertEquals(thrown.getMessage(), assertThrows(UriTemplateConstraintException.class,
                () -> LEVEL_TWO.build().parse("{/a}")).getMessage());
    }

    /**
     * A text past the default maximum length is answered by the refusal's own {@code length} function: a refusal
     * whose functions answer and never throw is never thrown past.
     */
    @Test
    void aRefusalMadeByOfNeverThrowsForALongText() {
        String longReference = "https://example.com/" + "a".repeat(LengthLimit.REFERENCE);
        IriRefusal<Object> reference = IriRefusal.of((text, from, to, reason, index) -> null,
                (text, from, to, constraint, limit) -> null, (text, from, to, constraint, schemeEnd) -> null);
        assertNull(Iri.uriParser().reading(Iri::of, reference).build().parse(longReference));
        byte[] octets = longReference.getBytes(StandardCharsets.US_ASCII);
        assertNull(Iri.iriParser().reading(Iri::of, reference).build().parse(octets, 0, octets.length));
        String longMailbox = "a@" + "b".repeat(LengthLimit.MAILBOX);
        MailboxRefusal<Object> mailbox = MailboxRefusal.of((text, from, to, reason, index) -> null,
                (text, from, to, constraint, limit) -> null);
        MailboxParser<Object> dotAtom = Mailbox.parser().allowDotAtomDomain(true)
                .reading((text, from, to, at) -> "read", mailbox).build();
        assertNull(dotAtom.parse(longMailbox));
        byte[] mailboxOctets = longMailbox.getBytes(StandardCharsets.US_ASCII);
        assertNull(dotAtom.parse(mailboxOctets, 0, mailboxOctets.length));
        UriTemplateRefusal<Object> template = UriTemplateRefusal.of((text, from, to, reason, index) -> null,
                (text, from, to, constraint, limit) -> null, (text, from, to, constraint, level) -> null);
        assertNull(UriTemplate.parser().reading((text, from, to, level) -> "read", template).build()
                .parse("x".repeat(LengthLimit.TEMPLATE + 1)));
    }

    @Test
    void aFunctionOfTheOtherFamilyIsRefusedWhereItIsBound() {
        assertThrows(IllegalArgumentException.class, () -> V4.reading((high, low) -> high,
                SyntaxRefusals.inet6((text, from, to, reason, index) -> 0L)));
        assertThrows(IllegalArgumentException.class, () -> V6.reading(address -> address,
                SyntaxRefusals.inet4((text, from, to, reason, index) -> 0)));
        assertThrows(IllegalArgumentException.class, () -> NET4.reading((high, low, prefixLength) -> high,
                SyntaxRefusals.cidr6((text, from, to, reason, index) -> 0L)));
        assertThrows(IllegalArgumentException.class, () -> NET6.reading((address, prefixLength) -> address,
                SyntaxRefusals.cidr4((text, from, to, reason, index) -> 0)));
    }

    @Test
    void readingTakesNoNullFunction() {
        assertThrows(NullPointerException.class, () -> V4.reading((Inet4AddressValue<Object>) null,
                SyntaxRefusals.inet4((text, from, to, reason, index) -> 0)));
        assertThrows(NullPointerException.class, () -> V4.reading(address -> address, null));
        assertThrows(NullPointerException.class, () -> V6.reading((Inet6AddressValue<Object>) null,
                Inet6AddressRefusal.throwing()));
        assertThrows(NullPointerException.class, () -> NET4.reading((CidrInet4NetworkValue<Object>) null,
                CidrInet4NetworkRefusal.throwing()));
        assertThrows(NullPointerException.class, () -> NET6.reading((high, low, prefixLength) -> high, null));
        assertThrows(NullPointerException.class, () -> MacAddress.eui48Parser().reading(null,
                (text, from, to, bits, reason, index) -> 0L));
        assertThrows(NullPointerException.class, () -> MacAddress.eui64Parser().reading(address -> address, null));
        assertThrows(NullPointerException.class, () -> HostName.parser().reading(HostName.value(), null));
        assertThrows(NullPointerException.class, () -> HostName.parser().reading(null, HostNameRefusal.throwing()));
        assertThrows(NullPointerException.class, () -> Host.parser().reading(null, HostRefusal.throwing()));
        assertThrows(NullPointerException.class, () -> Host.parser().reading(HOST, null));
        assertThrows(NullPointerException.class, () -> Iri.iriParser().reading(Iri::of, null));
        assertThrows(NullPointerException.class, () -> Iri.uriParser().reading(null, IriRefusal.throwing(
                Iri.Grammar.URI)));
        assertThrows(NullPointerException.class, () -> Mailbox.parser().reading(null, MailboxRefusal.throwing()));
        assertThrows(NullPointerException.class, () -> Mailbox.parser().reading(Mailbox.value(), null));
        assertThrows(NullPointerException.class, () -> HostPort.parser().reading(null, HostPortRefusal.throwing()));
        assertThrows(NullPointerException.class, () -> HostPort.parser().reading(HostPort.value(), null));
        assertThrows(NullPointerException.class, () -> UriTemplate.parser().reading(null,
                UriTemplateRefusal.throwing()));
        assertThrows(NullPointerException.class, () -> UriTemplate.parser().reading((text, from, to, level) -> level,
                null));
        assertThrows(NullPointerException.class, () -> HostValue.of(HostName.value(), null, (high, low) -> null));
    }

    /**
     * {@code reading} makes a builder of its own, with the options given before it and the form the builder was made
     * for: the builder it is called on still builds the parser of its own value, and an option given to one is not
     * given to the other.
     */
    @Test
    void readingLeavesTheBuilderItIsCalledOnAsItWas() {
        HostNameParser.Builder<HostName> names = HostName.parser().allowIdn(false);
        HostNameParser.Builder<Boolean> valid = names.reading((text, from, to, idn) -> Boolean.TRUE,
                SyntaxRefusals.hostName((text, from, to, reason, index) -> Boolean.FALSE));
        names.allowIdn(true);
        assertEquals(HostName.parse("example.com"), names.build().parse("example.com"));
        assertTrue(names.build().allowIdn());
        assertFalse(valid.build().allowIdn());
        assertThrows(HostNameConstraintException.class, () -> HostName.parser().allowIdn(false)
                .reading(HostName.value(), HostNameRefusal.throwing()).build().parse("bücher.example"));

        IriReferenceParser.Builder<Iri> iri = Iri.iriParser().schemes(List.of("https")).maxLength(100);
        IriReferenceParser<Boolean> bound = iri.reading((text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo,
                kind, portAt, pathFrom, queryAt, fragmentAt) -> Boolean.TRUE,
                SyntaxRefusals.iri((text, from, to, reason, index) -> Boolean.FALSE)).build();
        assertEquals(List.of(Iri.Grammar.IRI, List.of("https"), 100), List.of(bound.grammar(), bound.schemes(),
                bound.maxLength()));
        assertEquals(Iri.parse("https://ü.example/", Iri.Grammar.IRI), iri.build().parse("https://ü.example/"));

        CidrNetworkParser.Builder<CidrInet6Network, CidrInet6Network> six = CidrInet6Network.parser().minPrefix(16)
                .excluding(List.of(CidrInet6Network.parse("2001:db8::/32")));
        CidrNetworkParser<CidrInet6Network, Long> sixBound = six.reading((high, low, prefixLength) -> high,
                CidrInet6NetworkRefusal.throwing()).build();
        assertEquals(List.of(16, List.of(CidrInet6Network.parse("2001:db8::/32"))), List.of(
                sixBound.minPrefix().getAsInt(), sixBound.excluding()));
        assertEquals(CidrInet6Network.parse("2002::/16"), six.build().parse("2002::/16"));
        MacAddressParser.Builder<byte[]> eui48 = MacAddress.eui48Parser();
        assertEquals(0x00005E005301L, eui48.reading(address -> address, MacAddressRefusal.throwing()).build()
                .parse("00:00:5e:00:53:01"));
        assertArrayEquals(MacAddress.parseEui48("00:00:5e:00:53:01"), eui48.build().parse("00:00:5e:00:53:01"));
        assertThrows(MacAddressSyntaxException.class, () -> MacAddress.eui64Parser().reading(address -> address,
                MacAddressRefusal.throwing()).build().parse("00:00:5e:00:53:01"));
    }

    /** A parser holds nothing that changes: every field of every parser and its builder's copy is final. */
    @Test
    void aParserIsImmutableByConstruction() {
        for (Class<?> type : List.of(InternetAddressParser.class, CidrNetworkParser.class, MacAddressParser.class,
                HostNameParser.class, HostParser.class, IriReferenceParser.class, MailboxParser.class,
                HostPortParser.class, UriTemplateParser.class)) {
            for (Field field : type.getDeclaredFields()) {
                assertTrue(Modifier.isFinal(field.getModifiers()), field::toString);
            }
        }
    }

    @Test
    void aNullTextIsRefusedWhateverTheParser() {
        HostNameParser<Boolean> valid = HostName.parser().reading((text, from, to, idn) -> Boolean.TRUE,
                SyntaxRefusals.hostName((text, from, to, reason, index) -> Boolean.FALSE)).build();
        assertThrows(NullPointerException.class, () -> valid.parse((CharSequence) null));
        assertThrows(NullPointerException.class, () -> valid.parse((byte[]) null, 0, 0));
        assertThrows(NullPointerException.class, () -> valid.tryParse(null));
        assertThrows(NullPointerException.class, () -> Host.parser().build().parse((CharSequence) null));
        assertThrows(NullPointerException.class, () -> MacAddress.eui48Parser().build().isValid(null));
        assertThrows(NullPointerException.class, () -> UriTemplateParser.ANY.tryParse(null));
    }

    @Test
    void theThrowingRefusalIsOneInstanceForEveryValue() {
        assertSame(Inet4AddressRefusal.<String>throwing(), Inet4AddressRefusal.<Integer>throwing());
        assertSame(CidrInet6NetworkRefusal.<String>throwing(), CidrInet6NetworkRefusal.<Integer>throwing());
        assertSame(MacAddressRefusal.<String>throwing(), MacAddressRefusal.<Integer>throwing());
        assertSame(HostNameRefusal.<String>throwing(), HostRefusal.<Integer>throwing());
        assertSame(IriRefusal.<String>throwing(Iri.Grammar.IRI), IriRefusal.<Integer>throwing(Iri.Grammar.IRI));
        assertSame(MailboxRefusal.<String>throwing(), MailboxRefusal.<Integer>throwing());
        assertSame(UriTemplateRefusal.<String>throwing(), UriTemplateRefusal.<Integer>throwing());
    }

    /**
     * One format's parsers, each of the same options: one bound to the library's factory and a refusal that records
     * what it is handed, one to the factory and a refusal that fails, and one to functions that both fail.
     */
    private abstract static class Format {

        final String name;
        final List<String> texts;
        final boolean readsOctets;

        Format(String name, List<String> texts, boolean readsOctets) {
            this.name = name;
            this.texts = texts;
            this.readsOctets = readsOctets;
        }

        abstract Object whole(String text);

        abstract Object ranged(CharSequence text, int from, int to);

        Object octets(byte[] text, int from, int to) {
            throw new UnsupportedOperationException(name);
        }

        abstract Optional<?> tryParse(String text);

        abstract boolean isValid(String text);

        /** The default parser's outcome: its value, or what its exception carries. */
        abstract Object defaultParse(String text);

        final String expected(String text) {
            try {
                return normal(defaultParse(text));
            } catch (IllegalArgumentException e) {
                return refused(e);
            }
        }
    }

    private static List<Format> formats() {
        List<Format> formats = new ArrayList<>();
        InternetAddressParser<?, ?, Object> v4 = V4.<Object>reading(InternetAddress::inet4Address, Inet4AddressRefusal.of(
                (text, from, to, reason, index) -> syntax(text, from, to, reason, index),
                (text, from, to, constraint, address) -> constraint(text, from, to, constraint))).build();
        InternetAddressParser<?, ?, Object> v4Try = V4.<Object>reading(InternetAddress::inet4Address,
                Inet4AddressRefusal.of(CallerFunctionsTest::fail, CallerFunctionsTest::fail)).build();
        InternetAddressParser<?, ?, Object> v4Valid = V4.<Object>reading(address -> fail(),
                Inet4AddressRefusal.of(CallerFunctionsTest::fail, CallerFunctionsTest::fail)).build();
        formats.add(new Format("ipv4", V4_TEXTS, true) {
            Object whole(String text) { return v4.parse(text); }
            Object ranged(CharSequence text, int from, int to) { return v4.parse(text, from, to); }
            Object octets(byte[] text, int from, int to) { return v4.parse(text, from, to); }
            Optional<?> tryParse(String text) { return v4Try.tryParse(text); }
            boolean isValid(String text) { return v4Valid.isValid(text); }
            Object defaultParse(String text) { return V4.build().parse(text); }
        });
        InternetAddressParser<?, ?, Object> v6 = V6.<Object>reading(InternetAddress::inet6Address, Inet6AddressRefusal.of(
                (text, from, to, reason, index) -> syntax(text, from, to, reason, index),
                (text, from, to, constraint, high, low) -> constraint(text, from, to, constraint))).build();
        InternetAddressParser<?, ?, Object> v6Try = V6.<Object>reading(InternetAddress::inet6Address,
                Inet6AddressRefusal.of(CallerFunctionsTest::fail, CallerFunctionsTest::fail)).build();
        InternetAddressParser<?, ?, Object> v6Valid = V6.<Object>reading((high, low) -> fail(),
                Inet6AddressRefusal.of(CallerFunctionsTest::fail, CallerFunctionsTest::fail)).build();
        formats.add(new Format("ipv6", V6_TEXTS, true) {
            Object whole(String text) { return v6.parse(text); }
            Object ranged(CharSequence text, int from, int to) { return v6.parse(text, from, to); }
            Object octets(byte[] text, int from, int to) { return v6.parse(text, from, to); }
            Optional<?> tryParse(String text) { return v6Try.tryParse(text); }
            boolean isValid(String text) { return v6Valid.isValid(text); }
            Object defaultParse(String text) { return V6.build().parse(text); }
        });
        CidrNetworkParser<?, Object> net4 = NET4.<Object>reading(CidrInet4Network::of, CidrInet4NetworkRefusal.of(
                (text, from, to, reason, index) -> syntax(text, from, to, reason, index),
                (text, from, to, constraint, address, prefixLength) -> constraint(text, from, to, constraint))).build();
        CidrNetworkParser<?, Object> net4Try = NET4.<Object>reading(CidrInet4Network::of,
                CidrInet4NetworkRefusal.of(CallerFunctionsTest::fail, CallerFunctionsTest::fail)).build();
        CidrNetworkParser<?, Object> net4Valid = NET4.<Object>reading((address, prefixLength) -> fail(),
                CidrInet4NetworkRefusal.of(CallerFunctionsTest::fail, CallerFunctionsTest::fail)).build();
        formats.add(new Format("ipv4 network", NET4_TEXTS, true) {
            Object whole(String text) { return net4.parse(text); }
            Object ranged(CharSequence text, int from, int to) { return net4.parse(text, from, to); }
            Object octets(byte[] text, int from, int to) { return net4.parse(text, from, to); }
            Optional<?> tryParse(String text) { return net4Try.tryParse(text); }
            boolean isValid(String text) { return net4Valid.isValid(text); }
            Object defaultParse(String text) { return NET4.build().parse(text); }
        });
        CidrNetworkParser<?, Object> net6 = NET6.<Object>reading(CidrInet6Network::of, CidrInet6NetworkRefusal.of(
                (text, from, to, reason, index) -> syntax(text, from, to, reason, index),
                (text, from, to, constraint, high, low, prefixLength) -> constraint(text, from, to, constraint)))
                .build();
        CidrNetworkParser<?, Object> net6Try = NET6.<Object>reading(CidrInet6Network::of,
                CidrInet6NetworkRefusal.of(CallerFunctionsTest::fail, CallerFunctionsTest::fail)).build();
        CidrNetworkParser<?, Object> net6Valid = NET6.<Object>reading((high, low, prefixLength) -> fail(),
                CidrInet6NetworkRefusal.of(CallerFunctionsTest::fail, CallerFunctionsTest::fail)).build();
        formats.add(new Format("ipv6 network", NET6_TEXTS, true) {
            Object whole(String text) { return net6.parse(text); }
            Object ranged(CharSequence text, int from, int to) { return net6.parse(text, from, to); }
            Object octets(byte[] text, int from, int to) { return net6.parse(text, from, to); }
            Optional<?> tryParse(String text) { return net6Try.tryParse(text); }
            boolean isValid(String text) { return net6Valid.isValid(text); }
            Object defaultParse(String text) { return NET6.build().parse(text); }
        });
        MacAddressParser<Object> eui = MacAddress.eui48Parser().<Object>reading(address -> Networks.octets(0, address, 6),
                (MacAddressRefusal<Object>) (text, from, to, bits, reason, index) -> {
                    assertEquals(48, bits);
                    return syntax(text, from, to, reason, index);
                }).build();
        MacAddressParser<Object> euiTry = MacAddress.eui48Parser().<Object>reading(address -> Networks.octets(0, address, 6),
                (text, from, to, bits, reason, index) -> fail()).build();
        MacAddressParser<Object> euiValid = MacAddress.eui48Parser().<Object>reading(address -> fail(),
                (text, from, to, bits, reason, index) -> fail()).build();
        formats.add(new Format("eui-48", EUIS, true) {
            Object whole(String text) { return eui.parse(text); }
            Object ranged(CharSequence text, int from, int to) { return eui.parse(text, from, to); }
            Object octets(byte[] text, int from, int to) { return eui.parse(text, from, to); }
            Optional<?> tryParse(String text) { return euiTry.tryParse(text); }
            boolean isValid(String text) { return euiValid.isValid(text); }
            Object defaultParse(String text) { return MacAddress.parseEui48(text); }
        });
        HostNameParser<Object> names = NO_IDN.<Object>reading(HostName.value()::of, HostNameRefusal.of(
                (text, from, to, reason, index) -> syntax(text, from, to, reason, index),
                (text, from, to, constraint) -> constraint(text, from, to, constraint))).build();
        HostNameParser<Object> nameTry = NO_IDN.<Object>reading(HostName.value()::of,
                HostNameRefusal.of(CallerFunctionsTest::fail, CallerFunctionsTest::fail)).build();
        HostNameParser<Object> nameValid = NO_IDN.<Object>reading((text, from, to, idn) -> fail(),
                HostNameRefusal.of(CallerFunctionsTest::fail, CallerFunctionsTest::fail)).build();
        formats.add(new Format("host name", NAMES, true) {
            Object whole(String text) { return names.parse(text); }
            Object ranged(CharSequence text, int from, int to) { return names.parse(text, from, to); }
            Object octets(byte[] text, int from, int to) { return names.parse(text, from, to); }
            Optional<?> tryParse(String text) { return nameTry.tryParse(text); }
            boolean isValid(String text) { return nameValid.isValid(text); }
            Object defaultParse(String text) { return NO_IDN.build().parse(text); }
        });
        HostParser<Object> host = Host.parser().<Object>reading(HOST, (text, from, to, reason, index) ->
                syntax(text, from, to, reason, index)).build();
        HostParser<Object> hostTry = Host.parser().<Object>reading(HOST, CallerFunctionsTest::fail).build();
        HostParser<Object> hostValid = Host.parser().<Object>reading(HostValue.of((text, from, to, idn) -> fail(),
                address -> fail(), (high, low) -> fail()), CallerFunctionsTest::fail).build();
        formats.add(new Format("host", HOSTS, true) {
            Object whole(String text) { return host.parse(text); }
            Object ranged(CharSequence text, int from, int to) { return host.parse(text, from, to); }
            Object octets(byte[] text, int from, int to) { return host.parse(text, from, to); }
            Optional<?> tryParse(String text) { return hostTry.tryParse(text); }
            boolean isValid(String text) { return hostValid.isValid(text); }
            Object defaultParse(String text) { return Host.parse(text); }
        });
        IriReferenceParser<Object> web = WEB.<Object>reading(Iri::of, IriRefusal.of(
                (text, from, to, reason, index) -> syntax(text, from, to, reason, index),
                (text, from, to, constraint, limit) -> constraint(text, from, to, constraint),
                (text, from, to, constraint, schemeEnd) -> constraint(text, from, to, constraint))).build();
        IriReferenceParser<Object> webTry = WEB.<Object>reading(Iri::of, IriRefusal.of(CallerFunctionsTest::fail,
                CallerFunctionsTest::fail, CallerFunctionsTest::fail)).build();
        IriReferenceParser<Object> webValid = WEB.<Object>reading((text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo,
                kind, portAt, pathFrom, queryAt, fragmentAt) -> fail(), IriRefusal.of(CallerFunctionsTest::fail,
                CallerFunctionsTest::fail, CallerFunctionsTest::fail)).build();
        formats.add(new Format("reference", REFERENCES, true) {
            Object whole(String text) { return web.parse(text); }
            Object ranged(CharSequence text, int from, int to) { return web.parse(text, from, to); }
            Object octets(byte[] text, int from, int to) { return web.parse(text, from, to); }
            Optional<?> tryParse(String text) { return webTry.tryParse(text); }
            boolean isValid(String text) { return webValid.isValid(text); }
            Object defaultParse(String text) { return WEB.build().parse(text); }
        });
        MailboxParser<Object> mailbox = DOT_ATOM.<Object>reading(Mailbox.value()::of, MailboxRefusal.of(
                (text, from, to, reason, index) -> syntax(text, from, to, reason, index),
                (text, from, to, constraint, limit) -> constraint(text, from, to, constraint))).build();
        MailboxParser<Object> mailboxTry = DOT_ATOM.<Object>reading(Mailbox.value()::of,
                MailboxRefusal.of(CallerFunctionsTest::fail, CallerFunctionsTest::fail)).build();
        MailboxParser<Object> mailboxValid = DOT_ATOM.<Object>reading((text, from, to, at) -> fail(),
                MailboxRefusal.of(CallerFunctionsTest::fail, CallerFunctionsTest::fail)).build();
        formats.add(new Format("mailbox", MAILBOXES, true) {
            Object whole(String text) { return mailbox.parse(text); }
            Object ranged(CharSequence text, int from, int to) { return mailbox.parse(text, from, to); }
            Object octets(byte[] text, int from, int to) { return mailbox.parse(text, from, to); }
            Optional<?> tryParse(String text) { return mailboxTry.tryParse(text); }
            boolean isValid(String text) { return mailboxValid.isValid(text); }
            Object defaultParse(String text) { return DOT_ATOM.build().parse(text); }
        });
        HostPortParser<Object> hostPort = LISTENER.<Object>reading(objects(HostPort.value()), HostPortRefusal.of(
                (text, from, to, reason, index) -> syntax(text, from, to, reason, index),
                (text, from, to, constraint) -> constraint(text, from, to, constraint))).build();
        HostPortParser<Object> hostPortTry = LISTENER.<Object>reading(objects(HostPort.value()),
                HostPortRefusal.of(CallerFunctionsTest::fail, CallerFunctionsTest::fail)).build();
        HostPortParser<Object> hostPortValid = LISTENER.<Object>reading(new HostPortValue<Object>() {
            @Override
            public Object name(CharSequence text, int from, int to, boolean idn, int port) {
                return fail();
            }

            @Override
            public Object ipv4(int address, int port) {
                return fail();
            }

            @Override
            public Object ipv6(long high, long low, int port) {
                return fail();
            }
        }, HostPortRefusal.of(CallerFunctionsTest::fail, CallerFunctionsTest::fail)).build();
        formats.add(new Format("host and port", HOST_PORTS, true) {
            Object whole(String text) { return hostPort.parse(text); }
            Object ranged(CharSequence text, int from, int to) { return hostPort.parse(text, from, to); }
            Object octets(byte[] text, int from, int to) { return hostPort.parse(text, from, to); }
            Optional<?> tryParse(String text) { return hostPortTry.tryParse(text); }
            boolean isValid(String text) { return hostPortValid.isValid(text); }
            Object defaultParse(String text) { return LISTENER.build().parse(text); }
        });
        UriTemplateParser<Object> template = LEVEL_TWO.<Object>reading(CallerFunctionsTest::template, UriTemplateRefusal.of(
                (text, from, to, reason, index) -> syntax(text, from, to, reason, index),
                (text, from, to, constraint, limit) -> constraint(text, from, to, constraint),
                (text, from, to, constraint, level) -> constraint(text, from, to, constraint))).build();
        UriTemplateParser<Object> templateTry = LEVEL_TWO.<Object>reading(CallerFunctionsTest::template,
                UriTemplateRefusal.of(CallerFunctionsTest::fail, CallerFunctionsTest::fail, CallerFunctionsTest::fail))
                .build();
        UriTemplateParser<Object> templateValid = LEVEL_TWO.<Object>reading((text, from, to, level) -> fail(),
                UriTemplateRefusal.of(CallerFunctionsTest::fail, CallerFunctionsTest::fail, CallerFunctionsTest::fail))
                .build();
        formats.add(new Format("template", TEMPLATES, false) {
            Object whole(String text) { return template.parse(text); }
            Object ranged(CharSequence text, int from, int to) { return template.parse(text, from, to); }
            Optional<?> tryParse(String text) { return templateTry.tryParse(text); }
            boolean isValid(String text) { return templateValid.isValid(text); }
            Object defaultParse(String text) { return LEVEL_TWO.build().parse(text); }
        });
        return formats;
    }

    /** {@link HostPort#value()} as a value function of {@code Object}, which {@code reading} binds at its type. */
    private static HostPortValue<Object> objects(HostPortValue<HostPort> value) {
        return new HostPortValue<>() {
            @Override
            public Object name(CharSequence text, int from, int to, boolean idn, int port) {
                return value.name(text, from, to, idn, port);
            }

            @Override
            public Object ipv4(int address, int port) {
                return value.ipv4(address, port);
            }

            @Override
            public Object ipv6(long high, long low, int port) {
                return value.ipv6(high, low, port);
            }
        };
    }

    /** A template has no value function of the library's, so this one reads its range again, at the level given. */
    private static Object template(CharSequence text, int from, int to, int level) {
        UriTemplate template = UriTemplate.parse(text, from, to);
        assertEquals(template.level(), level);
        return template;
    }

    /** The text's span handed, and the index counted from where the parse was given it. */
    private static String syntax(CharSequence text, int from, int to, Object reason, int index) {
        assertSpan(text, from, to);
        return "syntax " + reason + " " + (index < 0 ? index : index - from);
    }

    private static String constraint(CharSequence text, int from, int to, Object constraint) {
        assertSpan(text, from, to);
        return "constraint " + constraint;
    }

    /** The span is the text the test put between its brackets, whatever the input. */
    private static void assertSpan(CharSequence text, int from, int to) {
        assertTrue(from == 0 || text.charAt(from - 1) == '<', "from " + from);
        assertTrue(to == text.length() || text.charAt(to) == '>', "to " + to);
    }

    private static String refused(IllegalArgumentException e) {
        try {
            Object constraint = e.getClass().getMethod("constraint").invoke(e);
            return "constraint " + constraint;
        } catch (NoSuchMethodException absent) {
            try {
                return "syntax " + e.getClass().getMethod("reason").invoke(e) + " "
                        + e.getClass().getMethod("index").invoke(e);
            } catch (ReflectiveOperationException unexpected) {
                throw new AssertionError(unexpected);
            }
        } catch (ReflectiveOperationException unexpected) {
            throw new AssertionError(unexpected);
        }
    }

    private static String normal(Object value) {
        if (value instanceof String refused) {
            return refused;
        }
        return "value " + (value instanceof byte[] octets ? Arrays.toString(octets) : String.valueOf(value));
    }

    private static <T> T fail(Object... arguments) {
        throw new AssertionError("a function was called with " + Arrays.toString(arguments));
    }

    private static <T> T fail(CharSequence text, int from, int to, Object reason, int index) {
        return fail(text, from, to, reason, index, null);
    }

    private static <T> T fail(CharSequence text, int from, int to, Object constraint) {
        return fail(text, from, to, constraint, null, null);
    }

    /** The two come to the same: an equal value, or exceptions of one type and message. */
    private static void same(Supplier<Object> expected, Supplier<Object> actual) {
        assertEquals(outcome(expected), outcome(actual));
    }

    /** An outcome of the text read at {@code by} in a larger one, the index its message states counted there. */
    private static String shifted(String outcome, int by) {
        return Pattern.compile("at index (\\d+)").matcher(outcome)
                .replaceAll(found -> "at index " + (Integer.parseInt(found.group(1)) + by));
    }

    private static String outcome(Supplier<Object> parse) {
        try {
            Object value = parse.get();
            return value instanceof byte[] octets ? "octets " + Arrays.toString(octets) : "value " + value;
        } catch (RuntimeException e) {
            return e.getClass().getSimpleName() + ": " + e.getMessage() + " cause " + (e.getCause() == null ? null
                    : e.getCause().getMessage());
        }
    }
}
