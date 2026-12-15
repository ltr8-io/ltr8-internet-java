package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * A parse with the caller's functions: with the value's own factory and the format's {@code throwing()} refusal it is
 * the parse that throws, to the exception's message, whether the text is a sequence, a range of one or octets; a
 * refusal of text alone is a lambda whose constraint refusal throws as {@code throwing()} does; and a function of the
 * other family is refused where it is bound.
 * {@link AdmitOracleTest} holds what each function is handed.
 */
class CallerFunctionsTest {

    private static final InternetAddressParser<?, ?> V4 = InternetAddress.ipv4Parser()
            .within(List.of(CidrInet4Network.parse("192.0.2.0/24"))).build();
    private static final InternetAddressParser<?, ?> V6 = InternetAddress.ipv6Parser()
            .excluding(List.of(CidrInet6Network.parse("2001:db8::/32"))).build();
    private static final CidrNetworkParser<?> NET4 = CidrInet4Network.parser().maxPrefix(24).build();
    private static final CidrNetworkParser<?> NET6 = CidrInet6Network.parser().minPrefix(16).build();
    private static final HostNameParser NO_IDN = HostName.parser().allowIdn(false).build();
    private static final IriReferenceParser WEB = Iri.uriParser().schemes(List.of("https")).allowRelative(false)
            .allowFragment(false).build();
    private static final MailboxParser WIDEST = Mailbox.parser().allowDotAtomDomain(true).allowInternationalized(true)
            .build();
    private static final HostValue<Object> HOST = HostValue.of(HostName.value(),
            address -> new Host.Address(InternetAddress.inet4Address(address)),
            (high, low) -> new Host.Address(InternetAddress.inet6Address(high, low)));

    private static final List<String> NAMES = List.of("example.com", "B\u00FCcher.example", "xn--bcher-kva.example",
            "-bad.com", "", "a..b", "example.com.", "1.2.3.4", "a_b.example", "a".repeat(64) + ".com");
    private static final List<String> HOSTS = List.of("example.com", "192.0.2.1", "[2001:db8::1]", "::1",
            "fe80::1%eth0", "[::1", "300.1.1.1", "-bad.com", "b\u00FCcher.example");
    private static final List<String> REFERENCES = List.of("https://example.com/a?q", "http://example.com/",
            "https://example.com/#f", "/relative", "https://\u00FC.example/", "http://a:b/", "%zz",
            "http://[::1/", "https://[v1.x]/p");
    private static final List<String> MAILBOXES = List.of("ada@example.com", "a@-b.com", "a..b@c", "a@b@c", "@b",
            "j\u00F6rg@example.com", "a".repeat(65) + "@b", "a b@c");

    @Test
    void withTheFactoryAndTheThrowingRefusalItIsParse() {
        for (String text : List.of("192.0.2.1", "198.51.100.1", "192.0.2.256", "1.2.3")) {
            same(() -> V4.parse(text), () -> V4.parse(text, InternetAddress::inet4Address,
                    Inet4AddressRefusal.throwing()));
            same(() -> V4.parse(text), () -> V4.reader(InternetAddress::inet4Address, Inet4AddressRefusal.throwing())
                    .read(text));
        }
        for (String text : List.of("::1", "2001:db8::1", "::ffff:192.0.2.1", "1::2::3", "::g")) {
            same(() -> V6.parse(text), () -> V6.parse(text, InternetAddress::inet6Address,
                    Inet6AddressRefusal.throwing()));
            byte[] octets = text.getBytes(StandardCharsets.US_ASCII);
            same(() -> V6.parse(text), () -> V6.reader(InternetAddress::inet6Address, Inet6AddressRefusal.throwing())
                    .read(octets, 0, octets.length));
        }
        for (String text : List.of("10.0.0.0/8", "10.0.0.0/25", "10.0.0.1/8", "10.0.0.0/33", "10.0.0.0")) {
            same(() -> NET4.parse(text), () -> NET4.parse(text, CidrInet4Network::of,
                    CidrInet4NetworkRefusal.throwing()));
        }
        for (String text : List.of("2001:db8::/32", "2001::/8", "2001:db8::1/32", "::/129", "::/1/2")) {
            same(() -> NET6.parse(text), () -> NET6.parse(text, CidrInet6Network::of,
                    CidrInet6NetworkRefusal.throwing()));
        }
        for (String text : List.of("00:00:5e:00:53:01", "00-00-5E-00-53-0G", "00:00:5e:00:53")) {
            same(() -> MacAddress.parseEui48(text), () -> MacAddress.parseEui48(text, address ->
                    Networks.octets(0, address, 6), MacAddressRefusal.throwing()));
            same(() -> MacAddress.parseEui64(text + ":00:00"), () -> MacAddress.eui64Reader(address ->
                    Networks.octets(0, address, 8), MacAddressRefusal.throwing()).read(text + ":00:00"));
        }
    }

    @Test
    void forTheNamesTooTheFactoryAndTheThrowingRefusalAreParse() {
        for (String text : NAMES) {
            for (HostNameParser parser : List.of(HostNameParser.ANY, NO_IDN)) {
                same(() -> parser.parse(text), () -> parser.parse(text, HostName.value(),
                        HostNameRefusal.throwing()));
                assertEquals(shifted(outcome(() -> parser.parse(text)), 1), outcome(() -> parser.reader(
                        HostName.value(), HostNameRefusal.throwing()).read("<" + text + ">", 1, text.length() + 1)));
                if (text.chars().allMatch(c -> c < 0x80)) {
                    byte[] octets = text.getBytes(StandardCharsets.UTF_8);
                    same(() -> parser.parse(text), () -> parser.parse(octets, 0, octets.length, HostName.value(),
                            HostNameRefusal.throwing()));
                }
            }
        }
        for (String text : HOSTS) {
            same(() -> Host.parse(text), () -> Host.parse(text, HOST, HostRefusal.throwing()));
            same(() -> Host.parse(text), () -> Host.reader(HOST, HostRefusal.throwing()).read(text));
        }
        for (String text : REFERENCES) {
            for (IriReferenceParser parser : List.of(IriReferenceParser.URI_REFERENCE,
                    IriReferenceParser.IRI_REFERENCE, WEB)) {
                IriRefusal<Iri> refusal = IriRefusal.throwing(parser.grammar());
                same(() -> parser.parse(text), () -> parser.parse(text, Iri::of, refusal));
                same(() -> parser.parse(text), () -> parser.reader(Iri::of, refusal).read(text));
                if (text.chars().allMatch(c -> c < 0x80)) {
                    byte[] octets = text.getBytes(StandardCharsets.UTF_8);
                    same(() -> parser.parse(text), () -> parser.parse(octets, 0, octets.length, Iri::of, refusal));
                }
            }
        }
        for (String text : MAILBOXES) {
            for (MailboxParser parser : List.of(MailboxParser.SMTP, WIDEST)) {
                same(() -> parser.parse(text), () -> parser.parse(text, Mailbox.value(), MailboxRefusal.throwing()));
                same(() -> parser.parse(text), () -> parser.reader(Mailbox.value(), MailboxRefusal.throwing())
                        .read(text));
            }
        }
    }

    /** Read from octets, a value is the text the octets encode, and a function is handed octets and their indexes. */
    @Test
    void octetsAreReadAsUtf8AndCountedInOctets() {
        byte[] name = "<B\u00FCcher.example>".getBytes(StandardCharsets.UTF_8);
        assertEquals(HostName.parse("b\u00FCcher.example"), HostNameParser.ANY.parse(name, 1, name.length - 1,
                HostName.value(), HostNameRefusal.throwing()));
        assertEquals(List.of(1, 16, true), HostNameParser.ANY.parse(name, 1, name.length - 1,
                (text, from, to, idn) -> List.of(from, to, idn),
                SyntaxRefusals.hostName((text, from, to, reason, index) -> List.of())));
        byte[] reference = "https://\u00FC.example/p\u00E9?q#f".getBytes(StandardCharsets.UTF_8);
        Iri iri = IriReferenceParser.IRI_REFERENCE.parse(reference, 0, reference.length, Iri::of,
                IriRefusal.throwing(Iri.Grammar.IRI));
        assertEquals(Iri.parse("https://\u00FC.example/p\u00E9?q#f", Iri.Grammar.IRI), iri);
        assertEquals("p\u00E9", iri.path().substring(1));
        assertEquals(List.of(IriSyntaxException.Reason.NON_ASCII, 8), IriReferenceParser.URI_REFERENCE.parse(
                reference, 0, reference.length, (text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo, kind,
                        portAt, pathFrom, queryAt, fragmentAt) -> List.of(),
                SyntaxRefusals.iri((text, from, to, reason, index) -> List.of(reason, index))));
        assertEquals(List.of(18, 22, 24), IriReferenceParser.IRI_REFERENCE.parse(reference, 0, reference.length,
                (text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo, kind, portAt, pathFrom, queryAt,
                        fragmentAt) -> List.of(pathFrom, queryAt, fragmentAt),
                SyntaxRefusals.iri((text, from, to, reason, index) -> List.of())));
        byte[] illFormed = {'a', ':', (byte) 0xFF};
        IriSyntaxException thrown = assertThrows(IriSyntaxException.class, () -> IriReferenceParser.IRI_REFERENCE
                .parse(illFormed, 0, 3, Iri::of, IriRefusal.throwing(Iri.Grammar.IRI)));
        assertEquals(List.of(IriSyntaxException.Reason.NOT_UCSCHAR, 2), List.of(thrown.reason(), thrown.index()));
        byte[] host = "[2001:db8::1]".getBytes(StandardCharsets.US_ASCII);
        assertEquals(Host.parse("[2001:db8::1]"), Host.parse(host, 0, host.length, HOST, HostRefusal.throwing()));
    }

    /** The refusal stands after a character beyond US-ASCII, so that an index counted in characters is another. */
    @Test
    void aHostNamesRefusalOverOctetsIsIndexedInOctets() {
        assertEquals(List.of(HostSyntaxException.Reason.LABEL_CHARACTER, 9), nameRefusal("b\u00FCcher.a_b", 0, 11));
        assertEquals(List.of(HostSyntaxException.Reason.LABEL_CHARACTER, 11), nameRefusal("\u00E9b\u00FCcher.a_b", 2,
                13));
    }

    @Test
    void aReferencesRefusalOverOctetsIsIndexedInOctets() {
        assertEquals(List.of(IriSyntaxException.Reason.CHARACTER, 9), referenceRefusal("b\u00FCcher/a b", 0, 11));
        assertEquals(List.of(IriSyntaxException.Reason.CHARACTER, 11), referenceRefusal("\u00E9b\u00FCcher/a b", 2, 13));
    }

    /** The octet that would complete the sequence is in the array and outside the range, so it is not read. */
    @Test
    void aHostNamesRangeOfOctetsThatCutsASequenceIsRefusedWhereItBegins() {
        assertEquals(List.of(HostSyntaxException.Reason.CHARACTER_NOT_PERMITTED, 1), nameRefusal("a\u00E9", 0, 2));
    }

    @Test
    void aReferencesRangeOfOctetsThatCutsASequenceIsRefusedWhereItBegins() {
        assertEquals(List.of(IriSyntaxException.Reason.NOT_UCSCHAR, 1), referenceRefusal("a\u00E9", 0, 2));
    }

    private static Object nameRefusal(String text, int from, int to) {
        return HostNameParser.ANY.parse(text.getBytes(StandardCharsets.UTF_8), from, to,
                (read, start, end, idn) -> "accepted",
                SyntaxRefusals.hostName((read, start, end, reason, index) -> List.of(reason, index)));
    }

    private static Object referenceRefusal(String text, int from, int to) {
        return IriReferenceParser.IRI_REFERENCE.parse(text.getBytes(StandardCharsets.UTF_8), from, to,
                (read, start, end, schemeEnd, userinfoEnd, hostFrom, hostTo, kind, portAt, pathFrom, queryAt,
                        fragmentAt) -> "accepted",
                SyntaxRefusals.iri((read, start, end, reason, index) -> List.of(reason, index)));
    }

    /** Each method of a refusal made by {@code of} calls its own function, and none throws of its own accord. */
    @Test
    void ofRoutesEachRefusalToItsOwnFunction() {
        HostNameRefusal<Object> name = HostNameRefusal.of((text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, constraint) -> "constraint " + constraint);
        assertEquals("syntax EMPTY_LABEL", NO_IDN.parse("a..b", HostName.value()::of, name));
        assertEquals("constraint ALLOW_IDN", NO_IDN.parse("b\u00FCcher.example", HostName.value()::of, name));

        IriRefusal<Object> reference = IriRefusal.of((text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, constraint, limit) -> "length " + constraint + " " + limit,
                (text, from, to, constraint, schemeEnd) -> "constraint " + constraint + " " + schemeEnd);
        assertEquals("syntax PORT", WEB.parse("http://a:b/", Iri::of, reference));
        assertEquals("constraint SCHEMES 4", WEB.parse("http://example.com/", Iri::of, reference));
        assertEquals("constraint ALLOW_FRAGMENT 5", WEB.parse("https://example.com/#f", Iri::of, reference));
        assertEquals("length MAX_LENGTH 8192", IriReferenceParser.URI_REFERENCE.parse("a".repeat(8_193), Iri::of,
                reference));

        MailboxRefusal<Object> mailbox = MailboxRefusal.of((text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, constraint, limit) -> "length " + constraint + " " + limit);
        MailboxParser dotAtom = Mailbox.parser().allowDotAtomDomain(true).minLength(4).build();
        assertEquals("syntax MISSING_AT", dotAtom.parse("abcde", (text, from, to, at) -> "read", mailbox));
        assertEquals("length MIN_LENGTH 4", dotAtom.parse("a@b", (text, from, to, at) -> "read", mailbox));

        List<String> answered = new ArrayList<>();
        HostPortRefusal<Boolean> hostPort = HostPortRefusal.of((text, from, to, reason, index) -> {
            answered.add("syntax " + reason);
            return false;
        }, (text, from, to, constraint) -> {
            answered.add("constraint " + constraint);
            return false;
        });
        HostPortParser listener = HostPort.parser().minPort(1024).build();
        listener.parse("a.example:8a", HostPortParser.ADMITTED, hostPort);
        listener.parse("a.example:80", HostPortParser.ADMITTED, hostPort);
        assertEquals(List.of("syntax PORT", "constraint MIN_PORT"), answered);

        Inet4AddressRefusal<Object> v4 = Inet4AddressRefusal.of((text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, constraint, address) -> "constraint " + constraint + " " + Integer.toHexString(address));
        assertEquals("syntax LEADING_ZERO", V4.parse("01.2.3.4", address -> address, v4));
        assertEquals("constraint WITHIN c6336401", V4.parse("198.51.100.1", address -> address, v4));
        Inet6AddressRefusal<Object> v6 = Inet6AddressRefusal.of((text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, constraint, high, low) -> "constraint " + constraint);
        assertEquals("syntax GROUP_TOO_LONG", V6.parse("::12345", (high, low) -> high, v6));

        CidrInet4NetworkRefusal<Object> net4 = CidrInet4NetworkRefusal.of(
                (text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, constraint, address, prefixLength) -> "constraint " + constraint + " " + prefixLength);
        assertEquals("syntax SLASH", NET4.parse("192.0.2.0", (address, prefixLength) -> address, net4));
        CidrInet6NetworkRefusal<Object> net6 = CidrInet6NetworkRefusal.of(
                (text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, constraint, high, low, prefixLength) -> "constraint " + constraint + " "
                        + prefixLength);
        assertEquals("syntax PREFIX_ABOVE_WIDTH", NET6.parse("2001:db8::/129", (high, low, prefixLength) -> high,
                net6));
        assertEquals("constraint MIN_PREFIX 8", NET6.parse("2000::/8", (high, low, prefixLength) -> high, net6));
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
        assertNull(IriReferenceParser.URI_REFERENCE.parse(longReference, Iri::of, reference));
        byte[] octets = longReference.getBytes(StandardCharsets.US_ASCII);
        assertNull(IriReferenceParser.IRI_REFERENCE.parse(octets, 0, octets.length, Iri::of, reference));
        String longMailbox = "a@" + "b".repeat(LengthLimit.MAILBOX);
        MailboxRefusal<Object> mailbox = MailboxRefusal.of((text, from, to, reason, index) -> null,
                (text, from, to, constraint, limit) -> null);
        MailboxParser dotAtom = Mailbox.parser().allowDotAtomDomain(true).build();
        assertNull(dotAtom.parse(longMailbox, (text, from, to, at) -> "read", mailbox));
        byte[] mailboxOctets = longMailbox.getBytes(StandardCharsets.US_ASCII);
        assertNull(dotAtom.reader((text, from, to, at) -> "read", mailbox).read(mailboxOctets, 0,
                mailboxOctets.length));
    }

    @Test
    void aFunctionOfTheOtherFamilyIsRefusedWhereItIsBound() {
        assertThrows(IllegalArgumentException.class, () -> V4.reader((high, low) -> high,
                SyntaxRefusals.inet6((text, from, to, reason, index) -> 0L)));
        assertThrows(IllegalArgumentException.class, () -> V6.parse("::1", address -> address,
                SyntaxRefusals.inet4((text, from, to, reason, index) -> 0)));
        assertThrows(IllegalArgumentException.class, () -> NET4.reader((high, low, prefixLength) -> high,
                SyntaxRefusals.cidr6((text, from, to, reason, index) -> 0L)));
        assertThrows(IllegalArgumentException.class, () -> NET6.parse("::/0", (address, prefixLength) -> address,
                SyntaxRefusals.cidr4((text, from, to, reason, index) -> 0)));
    }

    @Test
    void aNullFunctionIsRefusedWhenItIsBound() {
        assertThrows(NullPointerException.class, () -> V4.reader((Inet4AddressValue<Object>) null,
                SyntaxRefusals.inet4((text, from, to, reason, index) -> 0)));
        assertThrows(NullPointerException.class, () -> V4.reader(address -> address, null));
        assertThrows(NullPointerException.class, () -> NET6.reader((high, low, prefixLength) -> high, null));
        assertThrows(NullPointerException.class, () -> MacAddress.eui48Reader(null,
                (text, from, to, bits, reason, index) -> 0L));
        assertThrows(NullPointerException.class, () -> HostNameParser.ANY.reader(HostName.value(), null));
        assertThrows(NullPointerException.class, () -> Host.reader(null, HostRefusal.throwing()));
        assertThrows(NullPointerException.class, () -> IriReferenceParser.IRI_REFERENCE.reader(Iri::of, null));
        assertThrows(NullPointerException.class, () -> MailboxParser.SMTP.reader(null, MailboxRefusal.throwing()));
        assertThrows(NullPointerException.class, () -> HostValue.of(HostName.value(), null, (high, low) -> null));
    }

    @Test
    void theThrowingRefusalIsOneInstanceForEveryValue() {
        assertSame(Inet4AddressRefusal.<String>throwing(), Inet4AddressRefusal.<Integer>throwing());
        assertSame(CidrInet6NetworkRefusal.<String>throwing(), CidrInet6NetworkRefusal.<Integer>throwing());
        assertSame(MacAddressRefusal.<String>throwing(), MacAddressRefusal.<Integer>throwing());
        assertSame(HostNameRefusal.<String>throwing(), HostRefusal.<Integer>throwing());
        assertSame(IriRefusal.<String>throwing(Iri.Grammar.IRI), IriRefusal.<Integer>throwing(Iri.Grammar.IRI));
        assertSame(MailboxRefusal.<String>throwing(), MailboxRefusal.<Integer>throwing());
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
            return value instanceof byte[] octets ? "octets " + java.util.Arrays.toString(octets) : "value " + value;
        } catch (RuntimeException e) {
            return e.getClass().getSimpleName() + ": " + e.getMessage() + " cause " + (e.getCause() == null ? null
                    : e.getCause().getMessage());
        }
    }
}
