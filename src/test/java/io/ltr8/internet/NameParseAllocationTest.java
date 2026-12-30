package io.ltr8.internet;

import static io.ltr8.internet.AllocationProbe.sink;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What a format's read of a host name, a host or a reference allocates: on success, beyond the value it returns; on
 * a refusal, by the throwing form and by the forms that do not throw. The README's table states these figures, and
 * this test holds each.
 *
 * <p>These formats read the text in place, so another {@link CharSequence} adds only the one copy of the text that a
 * reference keeps as its value's text and a host name already in its one form as its name; each is measured. Read
 * from octets, a function is handed them as a {@link CharSequence}, which is the one allocation of that read.
 */
class NameParseAllocationTest {

    /** A host name's value as the read builds it: its constructor is private, so it is reached by a handle. */
    private static final MethodHandle HOST_NAME;

    static {
        try {
            HOST_NAME = MethodHandles.privateLookupIn(HostName.class, MethodHandles.lookup()).findConstructor(
                    HostName.class, MethodType.methodType(void.class, String.class, String.class, boolean.class));
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static final String NAME = "www.example.com";
    /** A fresh copy of the name per call, as a read holds of a sequence that is not a {@code String}: a substring. */
    private static final String NAME_COPIED = "_" + NAME;
    private static final StringBuilder NAME_BUILDER = new StringBuilder(NAME);
    private static final String IDN = "b\u00FCcher.example";
    private static final String IDN_COPIED = "_" + IDN;
    private static final String IDN_ASCII_COPIED = "_xn--bcher-kva.example";
    private static final String NAME_REFUSED = "www..example.com";
    private static final HostNameFormat NO_IDN = HostNameFormat.builder().refuseIdn(true).build();
    private static final byte[] NAME_BYTES = NAME.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    private static final HostNameValue<Boolean> NAME_VALID = (text, from, to, idn) -> Boolean.TRUE;
    private static final HostValue<Boolean> HOST_VALID = HostValue.of((text, from, to, idn) -> Boolean.TRUE,
            address -> Boolean.TRUE, (high, low) -> Boolean.TRUE);

    private static final String V4 = "192.0.2.1";
    private static final byte[] V4_OCTETS = {(byte) 192, 0, 2, 1};
    private static final String V6 = "[2001:db8::1]";
    private static final byte[] V6_OCTETS = {0x20, 0x01, 0x0d, (byte) 0xb8, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1};
    private static final String V4_REFUSED = "192.0.2.256";

    private static final String URI = "https://user@example.com:8443/a/b?q=1#frag";
    private static final StringBuilder URI_BUILDER = new StringBuilder(URI);
    private static final String URI_REFUSED = "https://example.com/a b";
    private static final String IRI = "https://\u4F8B\u3048.jp/\u30D1\u30B9?q=\u5024#\u7BC0";
    private static final String IRI_REFUSED = "https://\u4F8B\u3048.jp/\u30D1 \u30B9";
    private static final IriFormat URI_FORMAT = IriFormat.builder().grammar(Iri.Grammar.URI).build();
    private static final IriFormat HTTPS_ONLY = IriFormat.builder().grammar(Iri.Grammar.URI).schemes(List.of("https"))
            .refuseRelative(true).refuseFragment(true).build();
    private static final String HTTPS = "https://example.com/a?q=1";
    private static final String HTTP = "http://example.com/a?q=1";
    private static final Iri IRI_VALUE = IriFormat.STANDARD.readIri(IRI);
    /** {@code java.net.URI} refuses U+3000, which an IRI may hold: the conversion percent-encodes it. */
    private static final Iri SPACED = IriFormat.STANDARD.readIri("https://\u4F8B\u3048.jp/a\u3000b");
    private static final String SPACED_ENCODED_COPIED = "_https://\u4F8B\u3048.jp/a%E3%80%80b";
    private static final byte[] URI_BYTES = URI.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    private static final IriValue<Boolean> URI_VALID = (text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo, kind,
            portAt, pathFrom, queryAt, fragmentAt) -> Boolean.TRUE;
    private static final URI JAVA_URI = javaUri(URI);
    private static final URI JAVA_IRI = javaUri(IRI);

    @BeforeAll
    static void measurable() {
        assumeTrue(AllocationProbe.supported(), "needs HotSpot's per-thread allocation counter");
    }

    @BeforeAll
    static void eachValueIsBuiltAsTheReadBuildsIt() {
        HostName name = hostName(NAME, NAME, false);
        assertEquals(List.of(name.unicode(), name.ascii(), name.isIdn()),
                parts(HostNameFormat.STANDARD.readHostName(NAME)));
        HostName idn = hostName(IDN_COPIED.substring(1), IDN_ASCII_COPIED.substring(1), true);
        assertEquals(List.of(idn.unicode(), idn.ascii(), idn.isIdn()), parts(HostNameFormat.STANDARD.readHostName(IDN)));
        for (String text : List.of(URI, IRI, HTTPS)) {
            assertEquals(parts(IriFormat.STANDARD.readIri(text)), parts(reference(text)), text);
        }
        assertEquals(IRI, IRI_VALUE.toJavaUri().toString());
        assertEquals(SPACED_ENCODED_COPIED.substring(1), SPACED.toJavaUri().toString());
    }

    private static List<Object> parts(HostName name) {
        return List.of(name.unicode(), name.ascii(), name.isIdn());
    }

    private static List<Object> parts(Iri iri) {
        return List.of(iri.text(), iri.scheme(), iri.authority(), iri.path(), iri.query(), iri.fragment());
    }

    private static HostName hostName(String unicode, String ascii, boolean idn) {
        try {
            return (HostName) HOST_NAME.invokeExact(unicode, ascii, idn);
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    /** {@code text}'s reference, from the same substrings the grammar takes: a scheme, a host, a path and a query. */
    private static Iri reference(String text) {
        int colon = text.indexOf(':');
        int authorityFrom = colon + 3;
        int pathFrom = text.indexOf('/', authorityFrom);
        int queryAt = text.indexOf('?');
        int fragmentAt = text.indexOf('#');
        int queryTo = fragmentAt < 0 ? text.length() : fragmentAt;
        int at = text.indexOf('@', authorityFrom);
        int hostFrom = at < 0 || at > pathFrom ? authorityFrom : at + 1;
        int portAt = text.indexOf(':', hostFrom);
        int hostTo = portAt < 0 || portAt > pathFrom ? pathFrom : portAt;
        Optional<String> userinfo = hostFrom == authorityFrom ? Optional.empty()
                : Optional.of(text.substring(authorityFrom, at));
        Iri.Host host = new Iri.Host(Iri.Host.Kind.REG_NAME, text.substring(hostFrom, hostTo));
        Optional<String> port = hostTo == pathFrom ? Optional.empty() : Optional.of(text.substring(portAt + 1, pathFrom));
        return new Iri(text, Optional.of(text.substring(0, colon)), Optional.of(new Iri.Authority(userinfo, host, port)),
                text.substring(pathFrom, queryAt), Optional.of(text.substring(queryAt + 1, queryTo)),
                fragmentAt < 0 ? Optional.empty() : Optional.of(text.substring(fragmentAt + 1)));
    }

    private static URI javaUri(String text) {
        try {
            return new URI(text);
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Inet4Address inet4(byte[] octets) {
        try {
            return (Inet4Address) InetAddress.getByAddress(octets);
        } catch (UnknownHostException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Inet6Address inet6(byte[] octets) {
        try {
            return Inet6Address.getByAddress(null, octets, -1);
        } catch (UnknownHostException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void hostName() {
        HostNameFormat format = HostNameFormat.STANDARD;
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("HostNameFormat");
        Runnable value = () -> sink = hostName(NAME, NAME, false);
        Runnable copied = () -> {
            String name = NAME_COPIED.substring(1);
            sink = hostName(name, name, false);
        };
        ledger.noneBeyond("readHostName \"" + NAME + "\"", () -> sink = format.readHostName(NAME), value);
        ledger.noneBeyond("readHostName StringBuilder", () -> sink = format.readHostName(NAME_BUILDER), copied);
        ledger.beyondAtMost("tryReadHostName", () -> sink = format.tryReadHostName(NAME), value, 16);
        ledger.none("isValid", () -> sink = format.isValid(NAME));
        Runnable idn = () -> sink = hostName(IDN_COPIED.substring(1), IDN_ASCII_COPIED.substring(1), true);
        ledger.beyondAtMost("readHostName \"" + IDN + "\"", () -> sink = format.readHostName(IDN), idn, 2752);
        ledger.throwsAtMost("readHostName refused \"" + NAME_REFUSED + "\"", HostSyntaxException.class,
                () -> sink = format.readHostName(NAME_REFUSED), 3056);
        ledger.none("tryReadHostName refused", () -> sink = format.tryReadHostName(NAME_REFUSED));
        ledger.none("isValid refused", () -> sink = format.isValid(NAME_REFUSED));
        ledger.none("readValue of a Boolean", () -> sink = format.readValue(NAME, NAME_VALID));
        ledger.none("tryReadValue of a Boolean, refused", () -> sink = format.tryReadValue(NAME_REFUSED, NAME_VALID));
        ledger.atMost("readValue of a Boolean, of octets", () -> sink = format.readValue(NAME_BYTES, 0,
                NAME_BYTES.length, NAME_VALID), 16);
        ledger.noneBeyond("refuseIdn(true) readHostName", () -> sink = NO_IDN.readHostName(NAME), value);
        ledger.beyondAtMost("refuseIdn(true) tryReadHostName", () -> sink = NO_IDN.tryReadHostName(NAME), value, 16);
        ledger.none("refuseIdn(true) isValid", () -> sink = NO_IDN.isValid(NAME));
        ledger.throwsAtMost("refuseIdn(true) readHostName refused \"" + IDN + "\"",
                HostSyntaxException.class, () -> sink = NO_IDN.readHostName(IDN), 3256);
        // refuseIdn refuses the label before IDNA2008 judges it, so the quiet forms allocate nothing.
        ledger.none("refuseIdn(true) tryReadHostName refused", () -> sink = NO_IDN.tryReadHostName(IDN));
        ledger.none("refuseIdn(true) isValid refused", () -> sink = NO_IDN.isValid(IDN));
    }

    /** A label that passes costs the derived property of its characters beyond ASCII and nothing for its checks. */
    @Test
    void idna() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("IDNA2008 checks of a label that passes");
        ledger.none("Idna.characterViolation of ASCII", () -> sink = Idna.characterViolation("abc"));
        ledger.noneBeyond("Idna.characterViolation beyond ASCII", () -> sink = Idna.characterViolation("b\u00FCcher"),
                () -> sink = Idna.property('\u00FC'));
        ledger.none("Idna.bidiViolation", () -> sink = Idna.bidiViolation("\u05E9\u05DC\u05D5\u05DD"));
        ledger.none("Idna.bidiViolation left to right", () -> sink = Idna.bidiViolation("b\u00FCcher"));
        ledger.none("Idna.hasRightToLeft", () -> sink = Idna.hasRightToLeft("b\u00FCcher"));
    }

    @Test
    void host() {
        HostFormat format = HostFormat.STANDARD;
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("HostFormat");
        Runnable name = () -> sink = hostName(NAME, NAME, false);
        ledger.noneBeyond("readHost \"" + NAME + "\"", () -> sink = format.readHost(NAME), name);
        ledger.beyondAtMost("tryReadHost", () -> sink = format.tryReadHost(NAME), name, 16);
        ledger.none("isValid", () -> sink = format.isValid(NAME));
        // An address's value is built from its octets, which the InetAddress copies.
        Runnable v4 = () -> sink = new Host.Address(inet4(V4_OCTETS));
        ledger.beyondAtMost("readHost \"" + V4 + "\"", () -> sink = format.readHost(V4), v4, 24);
        ledger.beyondAtMost("tryReadHost", () -> sink = format.tryReadHost(V4), v4, 40);
        ledger.none("isValid", () -> sink = format.isValid(V4));
        Runnable v6 = () -> sink = new Host.Address(inet6(V6_OCTETS));
        ledger.beyondAtMost("readHost \"" + V6 + "\"", () -> sink = format.readHost(V6), v6, 32);
        ledger.beyondAtMost("tryReadHost", () -> sink = format.tryReadHost(V6), v6, 48);
        ledger.none("isValid", () -> sink = format.isValid(V6));
        ledger.throwsAtMost("readHost refused \"" + NAME_REFUSED + "\"", HostSyntaxException.class,
                () -> sink = format.readHost(NAME_REFUSED), 3056);
        ledger.none("tryReadHost refused", () -> sink = format.tryReadHost(NAME_REFUSED));
        ledger.none("isValid refused", () -> sink = format.isValid(NAME_REFUSED));
        ledger.throwsAtMost("readHost refused \"" + V4_REFUSED + "\"", HostSyntaxException.class,
                () -> sink = format.readHost(V4_REFUSED), 3048);
        ledger.none("tryReadHost refused", () -> sink = format.tryReadHost(V4_REFUSED));
        ledger.none("isValid refused", () -> sink = format.isValid(V4_REFUSED));
        ledger.none("readValue of a Boolean \"" + V6 + "\"", () -> sink = format.readValue(V6, HOST_VALID));
        ledger.none("tryReadValue of a Boolean, refused", () -> sink = format.tryReadValue(V4_REFUSED, HOST_VALID));
    }

    @Test
    void reference() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("IriFormat");
        Runnable uri = () -> sink = reference(URI);
        ledger.noneBeyond("URI readIri \"" + URI + "\"", () -> sink = URI_FORMAT.readIri(URI), uri);
        ledger.noneBeyond("URI readIri StringBuilder", () -> sink = URI_FORMAT.readIri(URI_BUILDER),
                () -> sink = reference(URI_BUILDER.toString()));
        ledger.beyondAtMost("URI tryReadIri", () -> sink = URI_FORMAT.tryReadIri(URI), uri, 16);
        ledger.none("URI isValid", () -> sink = URI_FORMAT.isValid(URI));
        ledger.throwsAtMost("URI readIri refused \"" + URI_REFUSED + "\"", IriSyntaxException.class,
                () -> sink = URI_FORMAT.readIri(URI_REFUSED), 3040);
        ledger.none("URI tryReadIri refused", () -> sink = URI_FORMAT.tryReadIri(URI_REFUSED));
        ledger.none("URI isValid refused", () -> sink = URI_FORMAT.isValid(URI_REFUSED));
        Runnable iri = () -> sink = reference(IRI);
        IriFormat format = IriFormat.STANDARD;
        ledger.noneBeyond("IRI readIri \"" + IRI + "\"", () -> sink = format.readIri(IRI), iri);
        ledger.beyondAtMost("IRI tryReadIri", () -> sink = format.tryReadIri(IRI), iri, 16);
        ledger.none("IRI isValid", () -> sink = format.isValid(IRI));
        ledger.throwsAtMost("IRI readIri refused \"" + IRI_REFUSED + "\"", IriSyntaxException.class,
                () -> sink = format.readIri(IRI_REFUSED), 3048);
        ledger.none("IRI tryReadIri refused", () -> sink = format.tryReadIri(IRI_REFUSED));
        ledger.none("IRI isValid refused", () -> sink = format.isValid(IRI_REFUSED));
        ledger.none("URI readValue of a Boolean", () -> sink = URI_FORMAT.readValue(URI, URI_VALID));
        ledger.none("URI tryReadValue of a Boolean, refused", () -> sink = URI_FORMAT.tryReadValue(URI_REFUSED,
                URI_VALID));
        ledger.atMost("URI readValue of a Boolean, of octets", () -> sink = URI_FORMAT.readValue(URI_BYTES, 0,
                URI_BYTES.length, URI_VALID), 16);

        Runnable https = () -> sink = reference(HTTPS);
        ledger.noneBeyond("schemes(https), no relative, no fragment readIri \"" + HTTPS + "\"",
                () -> sink = HTTPS_ONLY.readIri(HTTPS), https);
        ledger.beyondAtMost("schemes(https), no relative, no fragment tryReadIri", () -> sink = HTTPS_ONLY.tryReadIri(
                HTTPS), https, 16);
        ledger.none("schemes(https), no relative, no fragment isValid", () -> sink = HTTPS_ONLY.isValid(HTTPS));
        ledger.throwsAtMost("schemes(https), no relative, no fragment readIri refused \"" + HTTP + "\"",
                IriConstraintException.class, () -> sink = HTTPS_ONLY.readIri(HTTP), 2904);
        ledger.none("schemes(https), no relative, no fragment tryReadIri refused", () -> sink = HTTPS_ONLY.tryReadIri(
                HTTP));
        ledger.none("schemes(https), no relative, no fragment isValid refused", () -> sink = HTTPS_ONLY.isValid(
                HTTP));
    }

    /**
     * A conversion and not a read: beyond the value is what it adds to {@code java.net.URI}'s own reading, which is
     * of the reference's own text where nothing is encoded and of a new one where something is.
     */
    @Test
    void javaUri() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("Iri to java.net.URI");
        Runnable plain = () -> sink = javaUri(IRI);
        ledger.noneBeyond("Iri.toJavaUri \"" + IRI + "\"", () -> sink = IRI_VALUE.toJavaUri(), plain);
        ledger.beyondAtMost("Iri.tryToJavaUri", () -> sink = IRI_VALUE.tryToJavaUri(), plain, 16);
        Runnable encoded = () -> sink = javaUri(SPACED_ENCODED_COPIED.substring(1));
        ledger.beyondAtMost("Iri.toJavaUri of a U+3000", () -> sink = SPACED.toJavaUri(), encoded, 192);
        ledger.beyondAtMost("Iri.tryToJavaUri of a U+3000", () -> sink = SPACED.tryToJavaUri(), encoded, 208);
    }

    /** A {@code URI} read from text holds that text, which the conversion reads under the grammar as it stands. */
    @Test
    void fromJavaUri() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("java.net.URI to Iri");
        Runnable uri = () -> sink = reference(URI);
        Runnable iri = () -> sink = reference(IRI);
        ledger.noneBeyond("Iri.fromJavaUri URI \"" + URI + "\"", () -> sink = Iri.fromJavaUri(JAVA_URI,
                URI_FORMAT), uri);
        ledger.noneBeyond("Iri.fromJavaUri IRI \"" + IRI + "\"", () -> sink = Iri.fromJavaUri(JAVA_IRI,
                IriFormat.STANDARD), iri);
        ledger.beyondAtMost("Iri.tryFromJavaUri URI", () -> sink = Iri.tryFromJavaUri(JAVA_URI, URI_FORMAT),
                uri, 16);
        ledger.beyondAtMost("Iri.tryFromJavaUri IRI", () -> sink = Iri.tryFromJavaUri(JAVA_IRI, IriFormat.STANDARD),
                iri, 16);
        ledger.throwsAtMost("Iri.fromJavaUri URI refused, the IRI", IriSyntaxException.class,
                () -> sink = Iri.fromJavaUri(JAVA_IRI, URI_FORMAT), 3064);
        ledger.none("Iri.tryFromJavaUri URI refused, the IRI", () -> sink = Iri.tryFromJavaUri(JAVA_IRI,
                URI_FORMAT));
    }
}
