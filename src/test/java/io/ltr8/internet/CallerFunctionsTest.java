package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * A format read with the caller's functions: with the value's own factory as the value function and the format's
 * {@code throwing()} refusal it is the default read, to the exception's message, whether the text is a sequence, a
 * range of one or octets; each method of a refusal is handed what the exception carries, and the read throws what it
 * answers; {@code tryReadValue} makes its value with the value function and never calls the refusal, and
 * {@code isValid} calls none. {@link AdmitOracleTest} holds what an address's functions are handed.
 */
class CallerFunctionsTest {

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

    private static Ipv4AddressFormat.Builder v4() {
        return Ipv4AddressFormat.builder().within(List.of(CidrInet4Network.parse("192.0.2.0/24")));
    }

    private static Ipv6AddressFormat.Builder v6() {
        return Ipv6AddressFormat.builder().excluding(List.of(CidrInet6Network.parse("2001:db8::/32")));
    }

    private static Ipv4NetworkFormat.Builder net4() {
        return Ipv4NetworkFormat.builder().maxPrefix(24);
    }

    private static Ipv6NetworkFormat.Builder net6() {
        return Ipv6NetworkFormat.builder().minPrefix(16);
    }

    private static HostNameFormat.Builder noIdn() {
        return HostNameFormat.builder().refuseIdn(true);
    }

    private static IriFormat.Builder uri() {
        return IriFormat.builder().grammar(Iri.Grammar.URI);
    }

    private static IriFormat.Builder web() {
        return uri().schemes(List.of("https")).refuseRelative(true).refuseFragment(true).maxLength(64);
    }

    private static MailboxFormat.Builder dotAtom() {
        return MailboxFormat.builder().allowDotAtomDomain(true).allowInternationalized(true).minLength(4);
    }

    private static HostPortFormat.Builder listener() {
        return HostPortFormat.builder().minPort(1024);
    }

    private static UriTemplateFormat.Builder levelTwo() {
        return UriTemplateFormat.builder().maxLevel(2).maxLength(64);
    }

    @Test
    void withTheFactoryAndTheThrowingRefusalAReadOfTheValueIsTheDefaultRead() {
        Ipv4AddressFormat v4 = v4().build();
        Ipv4AddressFormat v4Bound = v4().readRefusal(Ipv4AddressFormat.ReadRefusal.throwing()).build();
        for (String text : V4_TEXTS) {
            same(() -> v4.readInet4Address(text), () -> v4Bound.readValue(text, InternetAddress::inet4Address));
            byte[] octets = ascii(text);
            same(() -> v4.readInet4Address(text), () -> v4Bound.readValue(octets, 0, octets.length,
                    InternetAddress::inet4Address));
        }
        Ipv6AddressFormat v6 = v6().build();
        Ipv6AddressFormat v6Bound = v6().readRefusal(Ipv6AddressFormat.ReadRefusal.throwing()).build();
        for (String text : V6_TEXTS) {
            same(() -> v6.readInet6Address(text), () -> v6Bound.readValue(text, InternetAddress::inet6Address));
            byte[] octets = ascii(text);
            same(() -> v6.readInet6Address(text), () -> v6Bound.readValue(octets, 0, octets.length,
                    InternetAddress::inet6Address));
        }
        Ipv4NetworkFormat net4 = net4().build();
        Ipv4NetworkFormat net4Bound = net4().readRefusal(Ipv4NetworkFormat.ReadRefusal.throwing()).build();
        for (String text : NET4_TEXTS) {
            same(() -> net4.readCidrInet4Network(text), () -> net4Bound.readValue(text, CidrInet4Network::of));
        }
        Ipv6NetworkFormat net6 = net6().build();
        Ipv6NetworkFormat net6Bound = net6().readRefusal(Ipv6NetworkFormat.ReadRefusal.throwing()).build();
        for (String text : NET6_TEXTS) {
            same(() -> net6.readCidrInet6Network(text), () -> net6Bound.readValue(text, CidrInet6Network::of));
        }
        EuiFormat eui48 = EuiFormat.builder().readRefusal(EuiFormat.ReadRefusal.throwing()).build();
        EuiFormat eui64 = EuiFormat.builder().width(EuiFormat.Width.EUI_64).build();
        EuiFormat eui64Bound = EuiFormat.builder().width(EuiFormat.Width.EUI_64)
                .readRefusal(EuiFormat.ReadRefusal.throwing()).build();
        for (String text : EUIS) {
            same(() -> EuiFormat.STANDARD.readBytes(text), () -> eui48.readValue(text,
                    address -> octets(address, 6)));
            same(() -> eui64.readBytes(text + ":00:00"), () -> eui64Bound.readValue(text + ":00:00",
                    address -> octets(address, 8)));
        }
    }

    @Test
    void forTheNamesTooTheFactoryAndTheThrowingRefusalAreTheDefaultRead() {
        for (String text : NAMES) {
            for (boolean refuseIdn : List.of(true, false)) {
                HostNameFormat format = HostNameFormat.builder().refuseIdn(refuseIdn).build();
                HostNameFormat bound = HostNameFormat.builder().refuseIdn(refuseIdn)
                        .readRefusal(HostNameFormat.ReadRefusal.throwing()).build();
                same(() -> format.readHostName(text), () -> bound.readValue(text, HostName.value()));
                assertEquals(shifted(outcome(() -> format.readHostName(text)), 1), outcome(() -> bound.readValue(
                        "<" + text + ">", 1, text.length() + 1, HostName.value())));
                if (text.chars().allMatch(c -> c < 0x80)) {
                    byte[] octets = text.getBytes(StandardCharsets.UTF_8);
                    same(() -> format.readHostName(text), () -> bound.readValue(octets, 0, octets.length,
                            HostName.value()));
                }
            }
        }
        HostFormat host = HostFormat.builder().readRefusal(HostFormat.ReadRefusal.throwing()).build();
        for (String text : HOSTS) {
            same(() -> HostFormat.STANDARD.readHost(text), () -> host.readValue(text, HOST));
        }
        List<Supplier<IriFormat.Builder>> references = List.of(CallerFunctionsTest::uri, IriFormat::builder,
                CallerFunctionsTest::web);
        for (String text : REFERENCES) {
            for (Supplier<IriFormat.Builder> builder : references) {
                IriFormat format = builder.get().build();
                IriFormat bound = builder.get().readRefusal(IriFormat.ReadRefusal.throwing()).build();
                same(() -> format.readIri(text), () -> bound.readValue(text, Iri::of));
                if (text.chars().allMatch(c -> c < 0x80)) {
                    byte[] octets = text.getBytes(StandardCharsets.UTF_8);
                    same(() -> format.readIri(text), () -> bound.readValue(octets, 0, octets.length, Iri::of));
                }
            }
        }
        List<Supplier<MailboxFormat.Builder>> mailboxes = List.of(MailboxFormat::builder,
                CallerFunctionsTest::dotAtom);
        for (String text : MAILBOXES) {
            for (Supplier<MailboxFormat.Builder> builder : mailboxes) {
                same(() -> builder.get().build().readMailbox(text), () -> builder.get()
                        .readRefusal(MailboxFormat.ReadRefusal.throwing()).build().readValue(text, Mailbox.value()));
            }
        }
        UriTemplateFormat template = levelTwo().readRefusal(UriTemplateFormat.ReadRefusal.throwing()).build();
        for (String text : TEMPLATES) {
            same(() -> levelTwo().build().readUriTemplate(text), () -> template.readValue(text,
                    (sequence, from, to, level) -> UriTemplateFormat.STANDARD.readUriTemplate(sequence, from, to)));
        }
    }

    /**
     * The value function given the library's own factory makes the default read's value of what it is handed, and
     * the refusal is handed the exception's reason or constraint and index, whole, over a range of a larger text, and
     * over octets, each index counted into what the read was given.
     */
    @Test
    void theRefusalIsHandedWhatTheExceptionCarries() {
        for (Kind kind : kinds()) {
            for (String text : kind.texts) {
                String expected = kind.expected(text);
                assertEquals(expected, normal(answer(() -> kind.whole(text))), () -> kind.name + " " + text);
                assertEquals(expected, normal(answer(() -> kind.ranged("<" + text + ">", 1, text.length() + 1))),
                        () -> kind.name + " ranged " + text);
                if (kind.readsOctets && text.chars().allMatch(c -> c < 0x80)) {
                    byte[] octets = ("<<" + text + ">").getBytes(StandardCharsets.US_ASCII);
                    assertEquals(expected, normal(answer(() -> kind.octets(octets, 2, text.length() + 2))),
                            () -> kind.name + " octets " + text);
                }
            }
        }
    }

    @Test
    void tryReadValueMakesItsValueWithTheValueFunctionAndNeverCallsTheRefusal() {
        for (Kind kind : kinds()) {
            for (String text : kind.texts) {
                String expected = kind.expected(text);
                Optional<?> tried = kind.tryRead(text);
                assertEquals(expected.startsWith("value ") ? expected : "empty",
                        tried.map(CallerFunctionsTest::normal).orElse("empty"), () -> kind.name + " " + text);
            }
        }
    }

    @Test
    void isValidCallsNoRefusal() {
        for (Kind kind : kinds()) {
            for (String text : kind.texts) {
                assertEquals(kind.expected(text).startsWith("value "), kind.isValid(text),
                        () -> kind.name + " " + text);
            }
        }
    }

    /**
     * A value function that answers null is refused by {@code readValue} and {@code tryReadValue} alike, with a
     * {@link NullPointerException} whose message is the one of every format; a text the read refuses is still empty to
     * {@code tryReadValue}, which then calls no function.
     */
    @Test
    void aValueFunctionThatAnswersNullIsANullPointerExceptionOfTheOneMessage() {
        nullIsRefused("MacAddressValue", "00-00-5E-00-53-01", "00-00-5E-00-53-0G", EuiFormat.STANDARD::readValue,
                EuiFormat.STANDARD::tryReadValue,
                EuiFormat.STANDARD::readValue, EuiFormat.STANDARD::tryReadValue,
                (MacAddressValue<Object>) address -> null);
        nullIsRefused("Inet4AddressValue", "192.0.2.1", "192.0.2.256", Ipv4AddressFormat.STANDARD::readValue,
                Ipv4AddressFormat.STANDARD::tryReadValue,
                Ipv4AddressFormat.STANDARD::readValue, Ipv4AddressFormat.STANDARD::tryReadValue,
                (Inet4AddressValue<Object>) address -> null);
        nullIsRefused("Inet6AddressValue", "::1", "1::2::3", Ipv6AddressFormat.STANDARD::readValue,
                Ipv6AddressFormat.STANDARD::tryReadValue,
                Ipv6AddressFormat.STANDARD::readValue, Ipv6AddressFormat.STANDARD::tryReadValue,
                (Inet6AddressValue<Object>) (high, low) -> null);
        nullIsRefused("CidrInet4NetworkValue", "10.0.0.0/8", "10.0.0.0", Ipv4NetworkFormat.STANDARD::readValue,
                Ipv4NetworkFormat.STANDARD::tryReadValue,
                Ipv4NetworkFormat.STANDARD::readValue, Ipv4NetworkFormat.STANDARD::tryReadValue,
                (CidrInet4NetworkValue<Object>) (address, prefixLength) -> null);
        nullIsRefused("CidrInet6NetworkValue", "2001:db8::/32", "::/129", Ipv6NetworkFormat.STANDARD::readValue,
                Ipv6NetworkFormat.STANDARD::tryReadValue,
                Ipv6NetworkFormat.STANDARD::readValue, Ipv6NetworkFormat.STANDARD::tryReadValue,
                (CidrInet6NetworkValue<Object>) (high, low, prefixLength) -> null);
        nullIsRefused("HostNameValue", "example.com", "a..b", HostNameFormat.STANDARD::readValue,
                HostNameFormat.STANDARD::tryReadValue,
                HostNameFormat.STANDARD::readValue, HostNameFormat.STANDARD::tryReadValue,
                (HostNameValue<Object>) (text, from, to, idn) -> null);
        nullIsRefused("HostValue", "[::1]", "[::1", HostFormat.STANDARD::readValue, HostFormat.STANDARD::tryReadValue,
                HostFormat.STANDARD::readValue, HostFormat.STANDARD::tryReadValue,
                HostValue.<Object>of((text, from, to, idn) -> null, address -> null, (high, low) -> null));
        nullIsRefused("HostPortValue", "example.com:80", "a:b:c", HostPortFormat.STANDARD::readValue,
                HostPortFormat.STANDARD::tryReadValue,
                HostPortFormat.STANDARD::readValue, HostPortFormat.STANDARD::tryReadValue, new HostPortValue<Object>() {
                    @Override
                    public Object name(CharSequence text, int from, int to, boolean idn, int port) {
                        return null;
                    }

                    @Override
                    public Object ipv4(int address, int port) {
                        return null;
                    }

                    @Override
                    public Object ipv6(long high, long low, int port) {
                        return null;
                    }
                });
        nullIsRefused("MailboxValue", "ada@example.com", "a@b@c", MailboxFormat.STANDARD::readValue,
                MailboxFormat.STANDARD::tryReadValue,
                MailboxFormat.STANDARD::readValue, MailboxFormat.STANDARD::tryReadValue,
                (MailboxValue<Object>) (text, from, to, at) -> null);
        nullIsRefused("IriValue", "https://example.com/", "%zz", IriFormat.STANDARD::readValue,
                IriFormat.STANDARD::tryReadValue,
                IriFormat.STANDARD::readValue, IriFormat.STANDARD::tryReadValue,
                (IriValue<Object>) (text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo, kind, portAt, pathFrom,
                        queryAt, fragmentAt) -> null);
        nullIsRefused("UriTemplateValue", "/{a}", "{a", UriTemplateFormat.STANDARD::readValue,
                UriTemplateFormat.STANDARD::tryReadValue,
                null, null, (UriTemplateValue<Object>) (text, from, to, level) -> null);
    }

    /** A {@code readValue} of octets over a range. */
    private interface ReadOfOctets<F> {
        Object read(byte[] text, int from, int to, F value);
    }

    /** A {@code tryReadValue} of octets over a range. */
    private interface TryReadOfOctets<F> {
        Optional<?> read(byte[] text, int from, int to, F value);
    }

    /**
     * {@code read} and {@code tryRead} of characters, and {@code readOctets} and {@code tryReadOctets} of the texts'
     * UTF-8 octets where the format reads octets, each refuse the function's null with the one message.
     */
    private static <F> void nullIsRefused(String function, String admitted, String refused,
            BiFunction<CharSequence, F, Object> read, BiFunction<CharSequence, F, Optional<?>> tryRead,
            ReadOfOctets<F> readOctets, TryReadOfOctets<F> tryReadOctets, F value) {
        String message = "the value function answered null";
        assertEquals(message, assertThrows(NullPointerException.class, () -> read.apply(admitted, value)).getMessage());
        assertEquals(message, assertThrows(NullPointerException.class, () -> tryRead.apply(admitted, value))
                .getMessage());
        assertEquals(Optional.empty(), tryRead.apply(refused, value), function);
        if (readOctets == null) {
            return;
        }
        byte[] octets = admitted.getBytes(StandardCharsets.UTF_8);
        byte[] refusedOctets = refused.getBytes(StandardCharsets.UTF_8);
        assertEquals(message, assertThrows(NullPointerException.class,
                () -> readOctets.read(octets, 0, octets.length, value)).getMessage(), function + " of octets");
        assertEquals(message, assertThrows(NullPointerException.class,
                () -> tryReadOctets.read(octets, 0, octets.length, value)).getMessage(), function + " of octets");
        assertEquals(Optional.empty(), tryReadOctets.read(refusedOctets, 0, refusedOctets.length, value),
                function + " of octets");
    }

    /** Each read refusal is handed the very format that refused, so that it can read the options back from it. */
    @Test
    void aReadRefusalIsHandedTheFormatThatRefused() {
        List<Object> handed = new ArrayList<>();
        handedFormat(handed, EuiFormat.builder()
                .readRefusal(keeping(EuiFormat.ReadRefusal.class, handed)).build(), f -> f.readBytes("00"));
        handedFormat(handed, v4().readRefusal(keeping(Ipv4AddressFormat.ReadRefusal.class, handed)).build(),
                f -> f.readInet4Address("198.51.100.1"));
        handedFormat(handed, v6().readRefusal(keeping(Ipv6AddressFormat.ReadRefusal.class, handed)).build(),
                f -> f.readInet6Address("2001:db8::1"));
        handedFormat(handed, net4().readRefusal(keeping(Ipv4NetworkFormat.ReadRefusal.class, handed)).build(),
                f -> f.readCidrInet4Network("10.0.0.0/25"));
        handedFormat(handed, net6().readRefusal(keeping(Ipv6NetworkFormat.ReadRefusal.class, handed)).build(),
                f -> f.readCidrInet6Network("2000::/8"));
        handedFormat(handed, noIdn().readRefusal(keeping(HostNameFormat.ReadRefusal.class, handed)).build(),
                f -> f.readHostName("bücher.example"));
        handedFormat(handed, HostFormat.builder().readRefusal(keeping(HostFormat.ReadRefusal.class, handed)).build(),
                f -> f.readHost("[::1"));
        handedFormat(handed, listener().readRefusal(keeping(HostPortFormat.ReadRefusal.class, handed)).build(),
                f -> f.readHostPort("a.example:80"));
        handedFormat(handed, dotAtom().readRefusal(keeping(MailboxFormat.ReadRefusal.class, handed)).build(),
                f -> f.readMailbox("a@b"));
        handedFormat(handed, web().readRefusal(keeping(IriFormat.ReadRefusal.class, handed)).build(),
                f -> f.readIri("http://example.com/"));
        handedFormat(handed, levelTwo().readRefusal(keeping(UriTemplateFormat.ReadRefusal.class, handed)).build(),
                f -> f.readUriTemplate("{/a}"));
    }

    /** A refusal that keeps the format it is handed, the fourth argument of every read refusal's method. */
    private static <R> R keeping(Class<R> type, List<Object> handed) {
        return refusal(type, (method, a) -> {
            handed.add(a[3]);
            return new Answered(method);
        });
    }

    private static <F> void handedFormat(List<Object> handed, F format, Function<F, Object> read) {
        handed.clear();
        answer(() -> read.apply(format));
        assertEquals(1, handed.size(), format::toString);
        assertTrue(handed.get(0) == format, format::toString);
    }

    /**
     * What a caller would write to ask why: a refusal that keeps the reason and the index, and answers an exception
     * the caller catches; {@code isValid} answers whether alone.
     */
    @Test
    void aRefusalThatKeepsTheReasonAndIndexAnswersWhy() {
        List<Object> why = new ArrayList<>();
        HostNameFormat names = noIdn().readRefusal((text, from, to, format, reason, index) -> {
            why.add(List.of(reason, index));
            return new Answered(Boolean.FALSE);
        }).build();
        HostNameValue<Object> admitted = (text, from, to, idn) -> Boolean.TRUE;
        assertEquals(List.of(true, false, false), List.of(answer(() -> names.readValue("example.com", admitted)),
                answer(() -> names.readValue("a..b", admitted)), answer(() -> names.readValue("bücher.example",
                        admitted))));
        assertEquals(List.of(List.of(HostSyntaxException.Reason.EMPTY_LABEL, 2),
                List.of(HostSyntaxException.Reason.INTERNATIONALIZED_LABEL, 0)), why);
        assertEquals(List.of(true, false, false), List.of(names.isValid("example.com"), names.isValid("a..b"),
                names.isValid("bücher.example")));
        why.clear();
        Ipv4NetworkFormat networks = net4().readRefusal(new Ipv4NetworkFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, Ipv4NetworkFormat format,
                    CidrSyntaxException.Reason reason, int index) {
                why.add(List.of(reason, index));
                return new Answered(Boolean.FALSE);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, Ipv4NetworkFormat format,
                    CidrConstraintException.Constraint constraint) {
                why.add(constraint);
                return new Answered(Boolean.FALSE);
            }

            @Override
            public RuntimeException hostBits(CharSequence text, int from, int to, Ipv4NetworkFormat format,
                    long prefixLength) {
                why.add(CidrConstraintException.Constraint.ZERO_HOST_BITS);
                return new Answered(Boolean.FALSE);
            }

            @Override
            public RuntimeException bound(CharSequence text, int from, int to, Ipv4NetworkFormat format,
                    CidrConstraintException.Constraint constraint, long prefixLength, long bound) {
                why.add(constraint);
                return new Answered(Boolean.FALSE);
            }
        }).build();
        CidrInet4NetworkValue<Object> network = (address, prefixLength) -> Boolean.TRUE;
        byte[] octets = "10.0.0.0/25".getBytes(StandardCharsets.US_ASCII);
        assertEquals(List.of(true, false, false), List.of(answer(() -> networks.readValue("10.0.0.0/8", network)),
                answer(() -> networks.readValue("10.0.0.0", network)),
                answer(() -> networks.readValue(octets, 0, octets.length, network))));
        assertEquals(List.of(List.of(CidrSyntaxException.Reason.SLASH, 8), CidrConstraintException.Constraint.MAX_PREFIX),
                why);
    }

    /** Read from octets, a value is the text the octets encode, and a function is handed octets and their indexes. */
    @Test
    void octetsAreReadAsUtf8AndCountedInOctets() {
        byte[] name = "<Bücher.example>".getBytes(StandardCharsets.UTF_8);
        assertEquals(HostNameFormat.STANDARD.readHostName("bücher.example"),
                HostNameFormat.STANDARD.readHostName(name, 1, name.length - 1));
        assertEquals(List.of(1, 16, true), HostNameFormat.builder()
                .readRefusal(reasons(HostNameFormat.ReadRefusal.class)).build()
                .readValue(name, 1, name.length - 1, (text, from, to, idn) -> List.of(from, to, idn)));
        byte[] reference = "https://ü.example/pé?q#f".getBytes(StandardCharsets.UTF_8);
        Iri iri = IriFormat.STANDARD.readIri(reference, 0, reference.length);
        assertEquals(IriFormat.STANDARD.readIri("https://ü.example/pé?q#f"), iri);
        assertEquals("pé", iri.path().substring(1));
        assertEquals(List.of(IriSyntaxException.Reason.NON_ASCII, 8), answer(() -> uri()
                .readRefusal(reasons(IriFormat.ReadRefusal.class)).build().readValue(reference, 0, reference.length,
                        (text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo, kind, portAt, pathFrom, queryAt,
                                fragmentAt) -> List.of())));
        assertEquals(List.of(18, 22, 24), IriFormat.builder().readRefusal(reasons(IriFormat.ReadRefusal.class))
                .build().readValue(reference, 0, reference.length, (text, from, to, schemeEnd, userinfoEnd, hostFrom,
                        hostTo, kind, portAt, pathFrom, queryAt, fragmentAt) -> List.of(pathFrom, queryAt, fragmentAt)));
        byte[] illFormed = {'a', ':', (byte) 0xFF};
        IriSyntaxException thrown = assertThrows(IriSyntaxException.class, () -> IriFormat.STANDARD
                .readIri(illFormed, 0, 3));
        assertEquals(List.of(IriSyntaxException.Reason.NOT_UCSCHAR, 2), List.of(thrown.reason(), thrown.index()));
        byte[] host = "[2001:db8::1]".getBytes(StandardCharsets.US_ASCII);
        assertEquals(HostFormat.STANDARD.readHost("[2001:db8::1]"), HostFormat.STANDARD.readHost(host, 0, host.length));
    }

    /** The refusal stands after a character beyond US-ASCII, so that an index counted in characters is another. */
    @Test
    void aHostNamesRefusalOverOctetsIsIndexedInOctets() {
        assertEquals(List.of(HostSyntaxException.Reason.LABEL_CHARACTER, 9), nameRefusal("bücher.a_b", 0, 11));
        assertEquals(List.of(HostSyntaxException.Reason.LABEL_CHARACTER, 11), nameRefusal("ébücher.a_b", 2,
                13));
    }

    /** A maximal subpart of an ill-formed sequence is a character beyond ASCII, which {@code refuseIdn} refuses. */
    @Test
    void anInternationalizedLabelOverOctetsIsRefusedAtItsStartInOctets() {
        HostNameFormat format = noIdn().readRefusal(reasons(HostNameFormat.ReadRefusal.class)).build();
        byte[] later = "a.é.ü".getBytes(StandardCharsets.UTF_8);
        assertEquals(List.of(HostSyntaxException.Reason.INTERNATIONALIZED_LABEL, 2), answer(() -> format.readValue(
                later, 0, later.length, (read, start, end, idn) -> "accepted")));
        byte[] afterOne = "é.a_b.ü".getBytes(StandardCharsets.UTF_8);
        assertEquals(List.of(HostSyntaxException.Reason.INTERNATIONALIZED_LABEL, 0), answer(() -> format.readValue(
                afterOne, 0, afterOne.length, (read, start, end, idn) -> "accepted")));
        byte[] illFormed = {'a', 'b', '.', 'c', (byte) 0xFF, '.', 'd'};
        assertEquals(List.of(HostSyntaxException.Reason.INTERNATIONALIZED_LABEL, 3), answer(() -> format.readValue(
                illFormed, 0, illFormed.length, (read, start, end, idn) -> "accepted")));
        byte[] surrogate = {'a', '.', (byte) 0xED, (byte) 0xA0, (byte) 0x80, '.', 'b'};
        assertEquals(List.of(HostSyntaxException.Reason.INTERNATIONALIZED_LABEL, 2), answer(() -> format.readValue(
                surrogate, 0, surrogate.length, (read, start, end, idn) -> "accepted")));
        assertEquals(List.of(HostSyntaxException.Reason.CHARACTER_NOT_PERMITTED, 4), answer(() -> HostNameFormat
                .builder().readRefusal(reasons(HostNameFormat.ReadRefusal.class)).build().readValue(illFormed, 0,
                        illFormed.length, (read, start, end, idn) -> "accepted")));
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
        HostNameFormat format = HostNameFormat.builder().readRefusal(reasons(HostNameFormat.ReadRefusal.class)).build();
        return answer(() -> format.readValue(text.getBytes(StandardCharsets.UTF_8), from, to,
                (read, start, end, idn) -> "accepted"));
    }

    private static Object referenceRefusal(String text, int from, int to) {
        IriFormat format = IriFormat.builder().readRefusal(reasons(IriFormat.ReadRefusal.class)).build();
        return answer(() -> format.readValue(text.getBytes(StandardCharsets.UTF_8), from, to, (read, start, end,
                schemeEnd, userinfoEnd, hostFrom, hostTo, kind, portAt, pathFrom, queryAt, fragmentAt) -> "accepted"));
    }

    /** Each kind of refusal reaches its own method of the format's refusal, and the read throws what it answers. */
    @Test
    void eachKindOfRefusalReachesItsOwnMethod() {
        HostNameFormat noIdn = noIdn().readRefusal((text, from, to, format, reason, index) ->
                new Answered("syntax " + reason)).build();
        assertEquals("syntax EMPTY_LABEL", answer(() -> noIdn.readHostName("a..b")));
        assertEquals("syntax INTERNATIONALIZED_LABEL", answer(() -> noIdn.readHostName("bücher.example")));

        IriFormat.ReadRefusal reference = new IriFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, IriFormat format,
                    IriSyntaxException.Reason reason, int index) {
                return new Answered("syntax " + reason);
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, IriFormat format,
                    IriConstraintException.Constraint constraint, long count, long bound) {
                return new Answered("length " + constraint + " " + count + " of " + bound);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, IriFormat format,
                    IriConstraintException.Constraint constraint, int schemeEnd) {
                return new Answered("constraint " + constraint + " " + schemeEnd);
            }
        };
        IriFormat web = web().readRefusal(reference).build();
        assertEquals("syntax PORT", answer(() -> web.readIri("http://a:b/")));
        assertEquals("constraint SCHEMES 4", answer(() -> web.readIri("http://example.com/")));
        assertEquals("syntax FRAGMENT", answer(() -> web.readIri("https://example.com/#f")));
        assertEquals("syntax MISSING_SCHEME", answer(() -> web.readIri("//example.com/")));
        assertEquals("length MAX_LENGTH 8193 of 8192", answer(() -> uri().readRefusal(reference).build()
                .readIri("a".repeat(8_193))));

        MailboxFormat dotAtom = MailboxFormat.builder().allowDotAtomDomain(true).minLength(4)
                .readRefusal(new MailboxFormat.ReadRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, int from, int to, MailboxFormat format,
                            MailboxSyntaxException.Reason reason, int index) {
                        return new Answered("syntax " + reason);
                    }

                    @Override
                    public RuntimeException length(CharSequence text, int from, int to, MailboxFormat format,
                            MailboxConstraintException.Constraint constraint, long count, long bound) {
                        return new Answered("length " + constraint + " " + count + " of " + bound);
                    }
                }).build();
        assertEquals("syntax MISSING_AT", answer(() -> dotAtom.readMailbox("abcde")));
        assertEquals("length MIN_LENGTH 3 of 4", answer(() -> dotAtom.readMailbox("a@b")));

        List<String> answered = new ArrayList<>();
        HostPortFormat listener = listener().readRefusal(new HostPortFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, HostPortFormat format,
                    HostPortSyntaxException.Reason reason, int index, Optional<HostSyntaxException.Reason> host) {
                answered.add("syntax " + reason);
                return new Answered(false);
            }

            @Override
            public RuntimeException bound(CharSequence text, int from, int to, HostPortFormat format,
                    HostPortConstraintException.Constraint constraint, int port, int bound) {
                answered.add("bound " + constraint + " " + port + " of " + bound);
                return new Answered(false);
            }
        }).build();
        answer(() -> listener.readHostPort("a.example:8a"));
        answer(() -> listener.readHostPort("a.example:80"));
        assertEquals(List.of("syntax PORT", "bound MIN_PORT 80 of 1024"), answered);

        Ipv4AddressFormat within = v4().readRefusal(new Ipv4AddressFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, Ipv4AddressFormat format,
                    InternetAddressSyntaxException.Reason reason, int index) {
                return new Answered("syntax " + reason);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, Ipv4AddressFormat format,
                    InternetAddressConstraintException.Constraint constraint) {
                return new Answered("constraint " + constraint);
            }
        }).build();
        assertEquals("syntax LEADING_ZERO", answer(() -> within.readInet4Address("01.2.3.4")));
        assertEquals("constraint WITHIN", answer(() -> within.readInet4Address("198.51.100.1")));
        Ipv6AddressFormat v6 = v6().readRefusal(new Ipv6AddressFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, Ipv6AddressFormat format,
                    InternetAddressSyntaxException.Reason reason, int index) {
                return new Answered("syntax " + reason);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, Ipv6AddressFormat format,
                    InternetAddressConstraintException.Constraint constraint) {
                return new Answered("constraint " + constraint);
            }
        }).build();
        assertEquals("syntax GROUP_TOO_LONG", answer(() -> v6.readInet6Address("::12345")));

        Ipv4NetworkFormat net4 = net4().readRefusal(new Ipv4NetworkFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, Ipv4NetworkFormat format,
                    CidrSyntaxException.Reason reason, int index) {
                return new Answered("syntax " + reason);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, Ipv4NetworkFormat format,
                    CidrConstraintException.Constraint constraint) {
                return new Answered("constraint " + constraint);
            }

            @Override
            public RuntimeException hostBits(CharSequence text, int from, int to, Ipv4NetworkFormat format,
                    long prefixLength) {
                return new Answered("constraint " + CidrConstraintException.Constraint.ZERO_HOST_BITS);
            }

            @Override
            public RuntimeException bound(CharSequence text, int from, int to, Ipv4NetworkFormat format,
                    CidrConstraintException.Constraint constraint, long prefixLength, long bound) {
                return new Answered("bound " + constraint + " " + prefixLength + " of " + bound);
            }
        }).build();
        assertEquals("syntax SLASH", answer(() -> net4.readCidrInet4Network("192.0.2.0")));
        Ipv6NetworkFormat wide = net6().readRefusal(new Ipv6NetworkFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, Ipv6NetworkFormat format,
                    CidrSyntaxException.Reason reason, int index) {
                return new Answered("syntax " + reason);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, Ipv6NetworkFormat format,
                    CidrConstraintException.Constraint constraint) {
                return new Answered("constraint " + constraint);
            }

            @Override
            public RuntimeException hostBits(CharSequence text, int from, int to, Ipv6NetworkFormat format,
                    long prefixLength) {
                return new Answered("constraint " + CidrConstraintException.Constraint.ZERO_HOST_BITS);
            }

            @Override
            public RuntimeException bound(CharSequence text, int from, int to, Ipv6NetworkFormat format,
                    CidrConstraintException.Constraint constraint, long prefixLength, long bound) {
                return new Answered("bound " + constraint + " " + prefixLength + " of " + bound);
            }
        }).build();
        assertEquals("syntax PREFIX_ABOVE_WIDTH", answer(() -> wide.readCidrInet6Network("2001:db8::/129")));
        assertEquals("bound MIN_PREFIX 8 of 16", answer(() -> wide.readCidrInet6Network("2000::/8")));

        UriTemplateFormat template = levelTwo().readRefusal(new UriTemplateFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, UriTemplateFormat format,
                    UriTemplateSyntaxException.Reason reason, int index) {
                return new Answered("syntax " + reason + " " + index);
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, UriTemplateFormat format,
                    UriTemplateConstraintException.Constraint constraint, long count, long bound) {
                return new Answered("length " + constraint + " " + count + " of " + bound);
            }

            @Override
            public RuntimeException bound(CharSequence text, int from, int to, UriTemplateFormat format,
                    UriTemplateConstraintException.Constraint constraint, long level, long bound) {
                return new Answered("bound " + constraint + " " + level + " of " + bound);
            }
        }).build();
        assertEquals("syntax UNCLOSED_EXPRESSION 0", answer(() -> template.readUriTemplate("{a")));
        assertEquals("length MAX_LENGTH 65 of 64", answer(() -> template.readUriTemplate("x".repeat(65))));
        assertEquals("bound MAX_LEVEL 3 of 2", answer(() -> template.readUriTemplate("{/a}")));
    }

    /**
     * The library's template refusal names the maximum it is made for, which its arguments do not hold: given on the
     * builder or by default, its message is the default read's.
     */
    @Test
    void theThrowingTemplateRefusalNamesItsFormatsMaximum() {
        UriTemplateConstraintException thrown = assertThrows(UriTemplateConstraintException.class,
                () -> levelTwo().readRefusal(UriTemplateFormat.ReadRefusal.throwing()).build()
                        .readValue("{/a}", (text, from, to, level) -> level));
        assertEquals("the template's level is above the maximum, 2", thrown.getMessage());
        assertEquals(2, thrown.bound());
        assertEquals(thrown.getMessage(), assertThrows(UriTemplateConstraintException.class,
                () -> levelTwo().build().readUriTemplate("{/a}")).getMessage());
    }

    /**
     * A text past the default maximum length is answered by the refusal's own {@code length} method: the read throws
     * what it answers, and nothing of its own.
     */
    @Test
    void aTextPastTheMaximumLengthIsAnsweredByTheRefusalsLengthMethod() {
        String longReference = "https://example.com/" + "a".repeat(LengthBound.REFERENCE);
        IriFormat.ReadRefusal named = named(IriFormat.ReadRefusal.class);
        assertEquals("length", answer(() -> uri().readRefusal(named).build().readIri(longReference)));
        byte[] octets = longReference.getBytes(StandardCharsets.US_ASCII);
        assertEquals("length", answer(() -> IriFormat.builder().readRefusal(named).build()
                .readIri(octets, 0, octets.length)));
        String longMailbox = "a@" + "b".repeat(LengthBound.MAILBOX);
        MailboxFormat dotAtom = MailboxFormat.builder().allowDotAtomDomain(true)
                .readRefusal(named(MailboxFormat.ReadRefusal.class)).build();
        assertEquals("length", answer(() -> dotAtom.readMailbox(longMailbox)));
        byte[] mailboxOctets = longMailbox.getBytes(StandardCharsets.US_ASCII);
        assertEquals("length", answer(() -> dotAtom.readMailbox(mailboxOctets, 0, mailboxOctets.length)));
        assertEquals("length", answer(() -> UriTemplateFormat.builder()
                .readRefusal(named(UriTemplateFormat.ReadRefusal.class)).build()
                .readUriTemplate("x".repeat(LengthBound.TEMPLATE + 1))));
    }

    @Test
    void aReadTakesNoNullValueFunctionAndABuilderNoNullRefusal() {
        assertThrows(NullPointerException.class, () -> v4().build().readValue("192.0.2.1", null));
        assertThrows(NullPointerException.class, () -> v6().build().readValue("::1", null));
        assertThrows(NullPointerException.class, () -> net4().build().readValue("10.0.0.0/8", null));
        assertThrows(NullPointerException.class, () -> net6().build().readValue("2001::/16", null));
        assertThrows(NullPointerException.class, () -> EuiFormat.STANDARD.readValue("00:00:5e:00:53:01", null));
        assertThrows(NullPointerException.class, () -> HostNameFormat.STANDARD.readValue("example.com", null));
        assertThrows(NullPointerException.class, () -> HostFormat.STANDARD.readValue("example.com", null));
        assertThrows(NullPointerException.class, () -> IriFormat.STANDARD.readValue("https://example.com/", null));
        assertThrows(NullPointerException.class, () -> MailboxFormat.STANDARD.readValue("ada@example.com", null));
        assertThrows(NullPointerException.class, () -> HostPortFormat.STANDARD.readValue("example.com:80", null));
        assertThrows(NullPointerException.class, () -> UriTemplateFormat.STANDARD.readValue("/{a}", null));
        assertThrows(NullPointerException.class, () -> v4().readRefusal(null));
        assertThrows(NullPointerException.class, () -> v6().readRefusal(null));
        assertThrows(NullPointerException.class, () -> net4().readRefusal(null));
        assertThrows(NullPointerException.class, () -> net6().readRefusal(null));
        assertThrows(NullPointerException.class, () -> EuiFormat.builder().readRefusal(null));
        assertThrows(NullPointerException.class, () -> HostNameFormat.builder().readRefusal(null));
        assertThrows(NullPointerException.class, () -> HostFormat.builder().readRefusal(null));
        assertThrows(NullPointerException.class, () -> IriFormat.builder().readRefusal(null));
        assertThrows(NullPointerException.class, () -> MailboxFormat.builder().readRefusal(null));
        assertThrows(NullPointerException.class, () -> HostPortFormat.builder().readRefusal(null));
        assertThrows(NullPointerException.class, () -> UriTemplateFormat.builder().readRefusal(null));
        assertThrows(NullPointerException.class, () -> HostValue.of(HostName.value(), null, (high, low) -> null));
    }

    /** A format holds nothing that changes: every field of every format is final. */
    @Test
    void aFormatIsImmutableByConstruction() {
        for (Class<?> type : List.of(Ipv4AddressFormat.class, Ipv6AddressFormat.class, Ipv4NetworkFormat.class,
                Ipv6NetworkFormat.class, EuiFormat.class, HostNameFormat.class, HostFormat.class,
                IriFormat.class, MailboxFormat.class, HostPortFormat.class, UriTemplateFormat.class)) {
            for (Field field : type.getDeclaredFields()) {
                assertTrue(Modifier.isFinal(field.getModifiers()), field::toString);
            }
        }
    }

    @Test
    void aNullTextIsRefusedWhateverTheFormat() {
        HostNameValue<Object> admitted = (text, from, to, idn) -> Boolean.TRUE;
        assertThrows(NullPointerException.class, () -> HostNameFormat.STANDARD.readValue((CharSequence) null,
                admitted));
        assertThrows(NullPointerException.class, () -> HostNameFormat.STANDARD.readValue((byte[]) null, 0, 0,
                admitted));
        assertThrows(NullPointerException.class, () -> HostNameFormat.STANDARD.tryReadValue(null, admitted));
        assertThrows(NullPointerException.class, () -> HostFormat.STANDARD.readHost((CharSequence) null));
        assertThrows(NullPointerException.class, () -> EuiFormat.STANDARD.isValid(null));
        assertThrows(NullPointerException.class, () -> UriTemplateFormat.STANDARD.tryReadUriTemplate(null));
    }

    /**
     * One kind of value's formats, each of the same options: one with a refusal that records what it is handed, one
     * with a refusal that fails, and one with the library's refusal, the default read.
     */
    private abstract static class Kind {

        final String name;
        final List<String> texts;
        final boolean readsOctets;

        Kind(String name, List<String> texts, boolean readsOctets) {
            this.name = name;
            this.texts = texts;
            this.readsOctets = readsOctets;
        }

        abstract Object whole(String text);

        abstract Object ranged(CharSequence text, int from, int to);

        Object octets(byte[] text, int from, int to) {
            throw new UnsupportedOperationException(name);
        }

        abstract Optional<?> tryRead(String text);

        abstract boolean isValid(String text);

        /** The default read's outcome: its value, or what its exception carries. */
        abstract Object defaultRead(String text);

        final String expected(String text) {
            try {
                return normal(defaultRead(text));
            } catch (IllegalArgumentException e) {
                return refused(e);
            }
        }
    }

    private static List<Kind> kinds() {
        List<Kind> kinds = new ArrayList<>();
        Ipv4AddressFormat v4 = v4().readRefusal(recording(Ipv4AddressFormat.ReadRefusal.class)).build();
        Ipv4AddressFormat v4Try = v4().readRefusal(failing(Ipv4AddressFormat.ReadRefusal.class)).build();
        Ipv4AddressFormat v4Default = v4().build();
        kinds.add(new Kind("ipv4", V4_TEXTS, true) {
            Object whole(String text) { return v4.readValue(text, InternetAddress::inet4Address); }
            Object ranged(CharSequence text, int from, int to) {
                return v4.readValue(text, from, to, InternetAddress::inet4Address);
            }
            Object octets(byte[] text, int from, int to) {
                return v4.readValue(text, from, to, InternetAddress::inet4Address);
            }
            Optional<?> tryRead(String text) { return v4Try.tryReadValue(text, InternetAddress::inet4Address); }
            boolean isValid(String text) { return v4Try.isValid(text); }
            Object defaultRead(String text) { return v4Default.readInet4Address(text); }
        });
        Ipv6AddressFormat v6 = v6().readRefusal(recording(Ipv6AddressFormat.ReadRefusal.class)).build();
        Ipv6AddressFormat v6Try = v6().readRefusal(failing(Ipv6AddressFormat.ReadRefusal.class)).build();
        Ipv6AddressFormat v6Default = v6().build();
        kinds.add(new Kind("ipv6", V6_TEXTS, true) {
            Object whole(String text) { return v6.readValue(text, InternetAddress::inet6Address); }
            Object ranged(CharSequence text, int from, int to) {
                return v6.readValue(text, from, to, InternetAddress::inet6Address);
            }
            Object octets(byte[] text, int from, int to) {
                return v6.readValue(text, from, to, InternetAddress::inet6Address);
            }
            Optional<?> tryRead(String text) { return v6Try.tryReadValue(text, InternetAddress::inet6Address); }
            boolean isValid(String text) { return v6Try.isValid(text); }
            Object defaultRead(String text) { return v6Default.readInet6Address(text); }
        });
        Ipv4NetworkFormat net4 = net4().readRefusal(recording(Ipv4NetworkFormat.ReadRefusal.class)).build();
        Ipv4NetworkFormat net4Try = net4().readRefusal(failing(Ipv4NetworkFormat.ReadRefusal.class)).build();
        Ipv4NetworkFormat net4Default = net4().build();
        kinds.add(new Kind("ipv4 network", NET4_TEXTS, true) {
            Object whole(String text) { return net4.readValue(text, CidrInet4Network::of); }
            Object ranged(CharSequence text, int from, int to) {
                return net4.readValue(text, from, to, CidrInet4Network::of);
            }
            Object octets(byte[] text, int from, int to) { return net4.readValue(text, from, to, CidrInet4Network::of); }
            Optional<?> tryRead(String text) { return net4Try.tryReadValue(text, CidrInet4Network::of); }
            boolean isValid(String text) { return net4Try.isValid(text); }
            Object defaultRead(String text) { return net4Default.readCidrInet4Network(text); }
        });
        Ipv6NetworkFormat net6 = net6().readRefusal(recording(Ipv6NetworkFormat.ReadRefusal.class)).build();
        Ipv6NetworkFormat net6Try = net6().readRefusal(failing(Ipv6NetworkFormat.ReadRefusal.class)).build();
        Ipv6NetworkFormat net6Default = net6().build();
        kinds.add(new Kind("ipv6 network", NET6_TEXTS, true) {
            Object whole(String text) { return net6.readValue(text, CidrInet6Network::of); }
            Object ranged(CharSequence text, int from, int to) {
                return net6.readValue(text, from, to, CidrInet6Network::of);
            }
            Object octets(byte[] text, int from, int to) { return net6.readValue(text, from, to, CidrInet6Network::of); }
            Optional<?> tryRead(String text) { return net6Try.tryReadValue(text, CidrInet6Network::of); }
            boolean isValid(String text) { return net6Try.isValid(text); }
            Object defaultRead(String text) { return net6Default.readCidrInet6Network(text); }
        });
        MacAddressValue<byte[]> eui48 = address -> octets(address, 6);
        EuiFormat eui = EuiFormat.builder().readRefusal((text, from, to, format, reason, index) -> {
            assertEquals(48, format.width().bits());
            return new Answered(syntax(text, from, to, reason, index));
        }).build();
        EuiFormat euiTry = EuiFormat.builder()
                .readRefusal((text, from, to, format, reason, index) -> fail(text, from, to, format, reason, index))
                .build();
        kinds.add(new Kind("eui-48", EUIS, true) {
            Object whole(String text) { return eui.readValue(text, eui48); }
            Object ranged(CharSequence text, int from, int to) { return eui.readValue(text, from, to, eui48); }
            Object octets(byte[] text, int from, int to) { return eui.readValue(text, from, to, eui48); }
            Optional<?> tryRead(String text) { return euiTry.tryReadValue(text, eui48); }
            boolean isValid(String text) { return euiTry.isValid(text); }
            Object defaultRead(String text) { return EuiFormat.STANDARD.readBytes(text); }
        });
        HostNameFormat names = noIdn().readRefusal(recording(HostNameFormat.ReadRefusal.class)).build();
        HostNameFormat nameTry = noIdn().readRefusal(failing(HostNameFormat.ReadRefusal.class)).build();
        HostNameFormat nameDefault = noIdn().build();
        kinds.add(new Kind("host name", NAMES, true) {
            Object whole(String text) { return names.readValue(text, HostName.value()); }
            Object ranged(CharSequence text, int from, int to) {
                return names.readValue(text, from, to, HostName.value());
            }
            Object octets(byte[] text, int from, int to) { return names.readValue(text, from, to, HostName.value()); }
            Optional<?> tryRead(String text) { return nameTry.tryReadValue(text, HostName.value()); }
            boolean isValid(String text) { return nameTry.isValid(text); }
            Object defaultRead(String text) { return nameDefault.readHostName(text); }
        });
        HostFormat host = HostFormat.builder().readRefusal((text, from, to, format, reason, index) ->
                new Answered(syntax(text, from, to, reason, index))).build();
        HostFormat hostTry = HostFormat.builder()
                .readRefusal((text, from, to, format, reason, index) -> fail(text, from, to, format, reason, index))
                .build();
        kinds.add(new Kind("host", HOSTS, true) {
            Object whole(String text) { return host.readValue(text, HOST); }
            Object ranged(CharSequence text, int from, int to) { return host.readValue(text, from, to, HOST); }
            Object octets(byte[] text, int from, int to) { return host.readValue(text, from, to, HOST); }
            Optional<?> tryRead(String text) { return hostTry.tryReadValue(text, HOST); }
            boolean isValid(String text) { return hostTry.isValid(text); }
            Object defaultRead(String text) { return HostFormat.STANDARD.readHost(text); }
        });
        IriFormat web = web().readRefusal(recording(IriFormat.ReadRefusal.class)).build();
        IriFormat webTry = web().readRefusal(failing(IriFormat.ReadRefusal.class)).build();
        IriFormat webDefault = web().build();
        kinds.add(new Kind("reference", REFERENCES, true) {
            Object whole(String text) { return web.readValue(text, Iri::of); }
            Object ranged(CharSequence text, int from, int to) { return web.readValue(text, from, to, Iri::of); }
            Object octets(byte[] text, int from, int to) { return web.readValue(text, from, to, Iri::of); }
            Optional<?> tryRead(String text) { return webTry.tryReadValue(text, Iri::of); }
            boolean isValid(String text) { return webTry.isValid(text); }
            Object defaultRead(String text) { return webDefault.readIri(text); }
        });
        MailboxFormat mailbox = dotAtom().readRefusal(recording(MailboxFormat.ReadRefusal.class)).build();
        MailboxFormat mailboxTry = dotAtom().readRefusal(failing(MailboxFormat.ReadRefusal.class)).build();
        MailboxFormat mailboxDefault = dotAtom().build();
        kinds.add(new Kind("mailbox", MAILBOXES, true) {
            Object whole(String text) { return mailbox.readValue(text, Mailbox.value()); }
            Object ranged(CharSequence text, int from, int to) {
                return mailbox.readValue(text, from, to, Mailbox.value());
            }
            Object octets(byte[] text, int from, int to) { return mailbox.readValue(text, from, to, Mailbox.value()); }
            Optional<?> tryRead(String text) { return mailboxTry.tryReadValue(text, Mailbox.value()); }
            boolean isValid(String text) { return mailboxTry.isValid(text); }
            Object defaultRead(String text) { return mailboxDefault.readMailbox(text); }
        });
        HostPortFormat hostPort = listener().readRefusal(recording(HostPortFormat.ReadRefusal.class)).build();
        HostPortFormat hostPortTry = listener().readRefusal(failing(HostPortFormat.ReadRefusal.class)).build();
        HostPortFormat hostPortDefault = listener().build();
        kinds.add(new Kind("host and port", HOST_PORTS, true) {
            Object whole(String text) { return hostPort.readValue(text, HostPort.value()); }
            Object ranged(CharSequence text, int from, int to) {
                return hostPort.readValue(text, from, to, HostPort.value());
            }
            Object octets(byte[] text, int from, int to) {
                return hostPort.readValue(text, from, to, HostPort.value());
            }
            Optional<?> tryRead(String text) { return hostPortTry.tryReadValue(text, HostPort.value()); }
            boolean isValid(String text) { return hostPortTry.isValid(text); }
            Object defaultRead(String text) { return hostPortDefault.readHostPort(text); }
        });
        UriTemplateFormat template = levelTwo().readRefusal(recording(UriTemplateFormat.ReadRefusal.class)).build();
        UriTemplateFormat templateTry = levelTwo().readRefusal(failing(UriTemplateFormat.ReadRefusal.class)).build();
        UriTemplateFormat templateDefault = levelTwo().build();
        kinds.add(new Kind("template", TEMPLATES, false) {
            Object whole(String text) { return template.readValue(text, CallerFunctionsTest::template); }
            Object ranged(CharSequence text, int from, int to) {
                return template.readValue(text, from, to, CallerFunctionsTest::template);
            }
            Optional<?> tryRead(String text) { return templateTry.tryReadValue(text, CallerFunctionsTest::template); }
            boolean isValid(String text) { return templateTry.isValid(text); }
            Object defaultRead(String text) { return templateDefault.readUriTemplate(text); }
        });
        return kinds;
    }

    /** What a test's refusal answers, for the read to throw: it carries what the refusal made of its arguments. */
    private static final class Answered extends RuntimeException {

        private final Object answer;

        Answered(Object answer) {
            super(null, null, false, false);
            this.answer = answer;
        }
    }

    /** What {@code read} answers, or what the refusal it threw carries. */
    private static Object answer(Supplier<Object> read) {
        try {
            return read.get();
        } catch (Answered answered) {
            return answered.answer;
        }
    }

    /**
     * A refusal of the interface {@code type}, whose every method answers what {@code answer} makes of its name and
     * its arguments. Each method of a format's read refusal is handed the text, the range, the format and then what is
     * wrong, and a syntax method's last two arguments are the reason and the index.
     */
    private static <R> R refusal(Class<R> type, BiFunction<String, Object[], RuntimeException> answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
                (proxy, method, arguments) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        throw new UnsupportedOperationException(method.getName());
                    }
                    return answer.apply(method.getName(), arguments);
                }));
    }

    /**
     * A refusal that answers what its arguments carry, as {@link #syntax} and {@link #constraint} state it, once it has
     * checked that it is handed a format of the type it refuses for, after the text and the range.
     */
    private static <R> R recording(Class<R> type) {
        return refusal(type, (method, a) -> {
            assertEquals(type.getEnclosingClass(), a[3].getClass(), method);
            int n = reasonEnd(a);
            return new Answered(method.equals("syntax")
                    ? syntax((CharSequence) a[0], (int) a[1], (int) a[2], a[n - 2], (int) a[n - 1])
                    : constraint((CharSequence) a[0], (int) a[1], (int) a[2], method.equals("hostBits")
                            ? CidrConstraintException.Constraint.ZERO_HOST_BITS : a[4]));
        });
    }

    /** A refusal that fails the test whatever it is handed. */
    private static <R> R failing(Class<R> type) {
        return refusal(type, (method, a) -> fail(a));
    }

    /** A refusal that answers a syntax refusal's reason and index, for a read the test knows refuses nothing else. */
    private static <R> R reasons(Class<R> type) {
        return refusal(type, (method, a) -> method.equals("syntax")
                ? new Answered(List.of(a[reasonEnd(a) - 2], a[reasonEnd(a) - 1])) : fail(a));
    }

    /** Where a syntax refusal's reason and index end: last, but before a host and port's host's reason. */
    private static int reasonEnd(Object[] a) {
        return a[a.length - 1] instanceof Optional<?> ? a.length - 1 : a.length;
    }

    /** A refusal that answers the name of the method called. */
    private static <R> R named(Class<R> type) {
        return refusal(type, (method, a) -> new Answered(method));
    }

    /** A template has no value function of the library's, so this one reads its range again, at the level given. */
    private static Object template(CharSequence text, int from, int to, int level) {
        UriTemplate template = UriTemplateFormat.STANDARD.readUriTemplate(text, from, to);
        assertEquals(template.level(), level);
        return template;
    }

    /** The address's octets, most significant first. */
    private static byte[] octets(long address, int length) {
        byte[] octets = new byte[length];
        for (int i = 0; i < length; i++) {
            octets[i] = (byte) (address >>> (8 * (length - 1 - i)));
        }
        return octets;
    }

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    /** The text's span handed, and the index counted from where the read was given it. */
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

    /** The two come to the same: an equal value, or exceptions of one type and message. */
    private static void same(Supplier<Object> expected, Supplier<Object> actual) {
        assertEquals(outcome(expected), outcome(actual));
    }

    /** An outcome of the text read at {@code by} in a larger one, the index its message states counted there. */
    private static String shifted(String outcome, int by) {
        return Pattern.compile("at index (\\d+)").matcher(outcome)
                .replaceAll(found -> "at index " + (Integer.parseInt(found.group(1)) + by));
    }

    private static String outcome(Supplier<Object> read) {
        try {
            Object value = read.get();
            return value instanceof byte[] octets ? "octets " + Arrays.toString(octets) : "value " + value;
        } catch (RuntimeException e) {
            return e.getClass().getSimpleName() + ": " + e.getMessage() + " cause " + (e.getCause() == null ? null
                    : e.getCause().getMessage());
        }
    }
}
