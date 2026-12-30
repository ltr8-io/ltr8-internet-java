package io.ltr8.internet;

import static io.ltr8.internet.AllocationProbe.sink;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What a format's reads and writes allocate: a read of the library's value allocates that value, a read through a
 * value function that builds nothing and a check allocate nothing, a refusal whose function answers an exception it
 * holds allocates nothing, and a write into a sink of room enough allocates nothing.
 */
class FormatParseAllocationTest {

    private static final RuntimeException HELD = new RuntimeException(null, null, false, false) {
    };

    private static final String MAC = "00-00-5E-00-53-01";
    private static final String MAC_IN_BUFFER = "mac [00:00:5e:00:53:01] up";
    private static final int MAC_FROM = MAC_IN_BUFFER.indexOf('[') + 1;
    private static final int MAC_TO = MAC_IN_BUFFER.indexOf(']');
    private static final byte[] MAC_BYTES = MAC_IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final String MAC_REFUSED = "00-00-5E-00-53-0G";
    private static final EuiFormat MAC_HELD = EuiFormat.builder()
            .readRefusal((text, from, to, format, reason, index) -> HELD)
            .writeRefusal(HeldWriteRefusals.mac(HELD)).build();
    private static final MacAddressValue<Object> MAC_NOTHING = address -> Boolean.TRUE;

    private static final String V4 = "192.0.2.1";
    private static final String V4_IN_BUFFER = "host [192.0.2.1] port";
    private static final byte[] V4_BYTES = V4_IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final String V4_OUTSIDE = "198.51.100.1";
    private static final Ipv4AddressFormat V4_FORMAT = Ipv4AddressFormat.builder()
            .within(List.of(CidrInet4Network.parse("192.0.2.0/24")))
            .excluding(List.of(CidrInet4Network.parse("192.0.2.128/25"))).build();
    private static final Ipv4AddressFormat V4_HELD = Ipv4AddressFormat.builder()
            .within(List.of(CidrInet4Network.parse("192.0.2.0/24"))).readRefusal(new Ipv4AddressFormat.ReadRefusal() {
                @Override
                public RuntimeException syntax(CharSequence text, int from, int to, Ipv4AddressFormat format,
                        InternetAddressSyntaxException.Reason reason, int index) {
                    return HELD;
                }

                @Override
                public RuntimeException constraint(CharSequence text, int from, int to, Ipv4AddressFormat format,
                        InternetAddressConstraintException.Constraint constraint) {
                    return HELD;
                }
            }).build();
    private static final Inet4AddressValue<Object> V4_NOTHING = address -> Boolean.TRUE;
    private static final Inet4Address V4_ADDRESS = Ipv4AddressFormat.STANDARD.readInet4Address(V4);

    private static final String V6 = "2001:db8::1";
    private static final String V6_IN_BUFFER = "host [2001:db8::1] port";
    private static final byte[] V6_BYTES = V6_IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final String V6_OUTSIDE = "2001:db9::1";
    private static final Ipv6AddressFormat V6_FORMAT = Ipv6AddressFormat.builder()
            .within(List.of(CidrInet6Network.parse("2001:db8::/32")))
            .excluding(List.of(CidrInet6Network.parse("2001:db8:ffff::/48"))).build();
    private static final Inet6AddressValue<Object> V6_NOTHING = (high, low) -> Boolean.TRUE;
    private static final Inet6Address V6_ADDRESS = Ipv6AddressFormat.STANDARD.readInet6Address(V6);

    private static final String CIDR4 = "10.0.0.0/8";
    private static final Ipv4NetworkFormat CIDR4_FORMAT = Ipv4NetworkFormat.builder().minPrefix(8)
            .within(List.of(CidrInet4Network.parse("10.0.0.0/8"))).build();
    private static final CidrInet4NetworkValue<Object> CIDR4_NOTHING = (address, prefixLength) -> Boolean.TRUE;
    private static final String CIDR6 = "2001:db8::/32";
    private static final Ipv6NetworkFormat CIDR6_FORMAT = Ipv6NetworkFormat.builder().maxPrefix(64)
            .excluding(List.of(CidrInet6Network.parse("2001:db9::/32"))).build();
    private static final CidrInet6NetworkValue<Object> CIDR6_NOTHING = (high, low, prefixLength) -> Boolean.TRUE;

    private static final String NAME = "www.example.com";
    private static final HostNameFormat NAME_FORMAT = HostNameFormat.builder().refuseIdn(true).build();
    private static final HostNameValue<Object> NAME_NOTHING = (text, from, to, idn) -> Boolean.TRUE;
    private static final HostName LDH = HostNameFormat.STANDARD.readHostName(NAME);

    private static final HostValue<Object> HOST_NOTHING = HostValue.of((text, from, to, idn) -> Boolean.TRUE,
            address -> Boolean.TRUE, (high, low) -> Boolean.TRUE);
    private static final Host HOST_NAME = HostNameFormat.STANDARD.readHostName(NAME);
    private static final Host HOST_IPV6 = HostFormat.STANDARD.readHost("2001:db8::1");

    private static final String HOST_PORT = "www.example.com:8080";
    private static final HostPortFormat HOST_PORT_FORMAT = HostPortFormat.builder().refuseNoPort(true).maxPort(9000)
            .build();
    private static final HostPortValue<Object> HOST_PORT_NOTHING = new HostPortValue<>() {
        @Override
        public Object name(CharSequence text, int from, int to, boolean idn, int port) {
            return Boolean.TRUE;
        }

        @Override
        public Object ipv4(int address, int port) {
            return Boolean.TRUE;
        }

        @Override
        public Object ipv6(long high, long low, int port) {
            return Boolean.TRUE;
        }
    };
    private static final HostPort NAME_PORT = HostPortFormat.STANDARD.readHostPort(HOST_PORT);

    private static final String MAILBOX = "user.name@www.example.com";
    private static final MailboxFormat MAILBOX_FORMAT = MailboxFormat.builder().allowDotAtomDomain(true)
            .maxLength(64).build();
    private static final MailboxValue<Object> MAILBOX_NOTHING = (text, from, to, at) -> Boolean.TRUE;
    private static final Mailbox A_MAILBOX = MailboxFormat.STANDARD.readMailbox(MAILBOX);
    private static final String MAILBOX_LONG = "a".repeat(64) + MAILBOX;

    private static final String REFERENCE = "https://user@www.example.com:8080/a/b?q=1#f";
    private static final IriFormat REFERENCE_FORMAT = IriFormat.builder().grammar(Iri.Grammar.URI)
            .schemes(List.of("https")).refuseFragment(false).maxLength(100).build();
    private static final IriValue<Object> REFERENCE_NOTHING = (text, from, to, schemeEnd, userinfoEnd, hostFrom,
            hostTo, hostKind, portAt, pathFrom, queryAt, fragmentAt) -> Boolean.TRUE;
    private static final Iri A_REFERENCE = IriFormat.STANDARD.readIri(REFERENCE);

    private static final String TEMPLATE = "https://example.com/{id}{?q,r}";
    private static final UriTemplateFormat TEMPLATE_FORMAT = UriTemplateFormat.builder().maxLevel(3).maxLength(64)
            .build();
    private static final UriTemplateValue<Object> TEMPLATE_NOTHING = (text, from, to, level) -> Boolean.TRUE;
    private static final UriTemplate A_TEMPLATE = UriTemplateFormat.STANDARD.readUriTemplate(TEMPLATE);

    private static final String IDN_NAME = "b\u00FCcher.example";
    private static final String A_LABEL_NAME = "xn--bcher-kva.example";
    private static final HostName IDN_HOST = HostNameFormat.STANDARD.readHostName(IDN_NAME);
    private static final String IDN_PORT_TEXT = IDN_NAME + ":80";
    private static final HostPort IDN_PORT = HostPortFormat.STANDARD.readHostPort(IDN_PORT_TEXT);
    private static final MailboxFormat INTERNATIONAL = MailboxFormat.builder().allowInternationalized(true).build();
    private static final String IDN_MAILBOX_TEXT = "\u00FC@" + IDN_NAME;
    private static final Mailbox IDN_MAILBOX = INTERNATIONAL.readMailbox(IDN_MAILBOX_TEXT);
    private static final Mailbox IDN_DOMAIN_MAILBOX = INTERNATIONAL.readMailbox("a@" + IDN_NAME);
    private static final Mailbox A_LABEL_MAILBOX = MailboxFormat.STANDARD.readMailbox("a@" + A_LABEL_NAME);
    private static final Iri IDN_REFERENCE = IriFormat.STANDARD.readIri("http://" + IDN_NAME + "/");
    private static final Iri A_LABEL_REFERENCE = IriFormat.STANDARD.readIri("http://" + A_LABEL_NAME + "/");

    private static final StringBuilder ROOM = new StringBuilder(256);
    private static final byte[] DESTINATION = new byte[64];

    @BeforeAll
    static void measurable() {
        assumeTrue(AllocationProbe.supported(), "needs HotSpot's per-thread allocation counter");
    }

    private static Runnable written(Runnable write) {
        return () -> {
            ROOM.setLength(0);
            write.run();
        };
    }

    @Test
    void macAddress() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("EuiFormat");
        EuiFormat format = EuiFormat.STANDARD;
        ledger.noneBeyond("readBytes \"" + MAC + "\"", () -> sink = format.readBytes(MAC), () -> sink = new byte[6]);
        ledger.none("readLong", () -> AllocationProbe.index = (int) format.readLong(MAC));
        ledger.none("readLong ranged", () -> AllocationProbe.index = (int) format.readLong(MAC_IN_BUFFER, MAC_FROM,
                MAC_TO));
        ledger.none("readLong of octets", () -> AllocationProbe.index = (int) format.readLong(MAC_BYTES, MAC_FROM,
                MAC_TO));
        ledger.none("readValue of a function that builds nothing", () -> sink = format.readValue(MAC, MAC_NOTHING));
        ledger.none("readString of a whole String", () -> sink = format.readString(MAC));
        ledger.none("isValid", () -> sink = format.isValid(MAC));
        ledger.none("isValid refused", () -> sink = format.isValid(MAC_REFUSED));
        ledger.none("tryReadBytes refused", () -> sink = format.tryReadBytes(MAC_REFUSED));
        ledger.none("tryReadLong refused", () -> sink = format.tryReadLong(MAC_REFUSED));
        ledger.none("readLong refused, its refusal held", () -> {
            try {
                MAC_HELD.readLong(MAC_REFUSED);
            } catch (RuntimeException e) {
                sink = e;
            }
        });
        ledger.none("write of a long", written(() -> format.write(ROOM, 0x00005E005301L)));
        ledger.none("write of a String", written(() -> format.write(ROOM, MAC)));
        ledger.none("write to octets", () -> AllocationProbe.index = format.write(DESTINATION, 0, 0x00005E005301L));
    }

    @Test
    void ipv4() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("Ipv4AddressFormat");
        Runnable value = () -> sink = inet(new byte[] {(byte) 192, 0, 2, 1});
        ledger.beyondAtMost("readInet4Address \"" + V4 + "\", within and excluding", () -> sink =
                V4_FORMAT.readInet4Address(V4), value, 24);
        ledger.beyondAtMost("readInet4Address ranged", () -> sink = V4_FORMAT.readInet4Address(V4_IN_BUFFER, 6, 15),
                value, 24);
        ledger.none("readValue of a function that builds nothing", () -> sink = V4_FORMAT.readValue(V4, V4_NOTHING));
        ledger.none("the same, of octets", () -> sink = V4_FORMAT.readValue(V4_BYTES, 6, 15, V4_NOTHING));
        ledger.none("readString of a whole String", () -> sink = V4_FORMAT.readString(V4));
        ledger.none("isValid", () -> sink = V4_FORMAT.isValid(V4));
        ledger.none("isValid refused by an option", () -> sink = V4_FORMAT.isValid(V4_OUTSIDE));
        ledger.none("tryReadInet4Address refused", () -> sink = V4_FORMAT.tryReadInet4Address(V4_OUTSIDE));
        ledger.none("readValue refused by an option, its refusal held", () -> {
            try {
                V4_HELD.readValue(V4_OUTSIDE, V4_NOTHING);
            } catch (RuntimeException e) {
                sink = e;
            }
        });
        ledger.atMost("write of an Inet4Address: its octets, which the JDK copies", written(() -> V4_FORMAT.write(ROOM,
                V4_ADDRESS)), 24);
        ledger.none("write of its bits", written(() -> V4_FORMAT.write(ROOM, 0xC0000201)));
        ledger.none("write of a String", written(() -> V4_FORMAT.write(ROOM, V4)));
        ledger.none("write to octets", () -> AllocationProbe.index = V4_FORMAT.write(DESTINATION, 0, 0xC0000201));
    }

    @Test
    void ipv6() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("Ipv6AddressFormat");
        ledger.none("readValue of a function that builds nothing", () -> sink = V6_FORMAT.readValue(V6, V6_NOTHING));
        ledger.none("the same, of octets", () -> sink = V6_FORMAT.readValue(V6_BYTES, 6, 17, V6_NOTHING));
        ledger.none("readString of a whole String", () -> sink = V6_FORMAT.readString(V6));
        ledger.none("isValid", () -> sink = V6_FORMAT.isValid(V6));
        ledger.none("isValid refused by an option", () -> sink = V6_FORMAT.isValid(V6_OUTSIDE));
        ledger.none("tryReadInet6Address refused", () -> sink = V6_FORMAT.tryReadInet6Address(V6_OUTSIDE));
        ledger.atMost("write of an Inet6Address: its octets, which the JDK copies", written(() -> V6_FORMAT.write(ROOM,
                V6_ADDRESS)), 32);
        ledger.none("write of its halves", written(() -> V6_FORMAT.write(ROOM, 0x20010DB800000000L, 1)));
        ledger.none("write of a String", written(() -> V6_FORMAT.write(ROOM, V6)));
        ledger.none("write to octets", () -> AllocationProbe.index = V6_FORMAT.write(DESTINATION, 0,
                0x20010DB800000000L, 1));
    }

    @Test
    void networks() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("Ipv4NetworkFormat, Ipv6NetworkFormat");
        ledger.none("IPv4 readValue of a function that builds nothing", () -> sink = CIDR4_FORMAT.readValue(CIDR4,
                CIDR4_NOTHING));
        ledger.none("IPv4 readString of a whole String", () -> sink = CIDR4_FORMAT.readString(CIDR4));
        ledger.none("IPv4 isValid", () -> sink = CIDR4_FORMAT.isValid(CIDR4));
        ledger.none("IPv4 isValid of host bits set", () -> sink = CIDR4_FORMAT.isValid("10.0.0.1/8"));
        ledger.none("IPv4 write of its bits", written(() -> CIDR4_FORMAT.write(ROOM, 0x0A000000, 8)));
        ledger.none("IPv4 write of a String", written(() -> CIDR4_FORMAT.write(ROOM, CIDR4)));
        ledger.none("IPv4 write to octets", () -> AllocationProbe.index = CIDR4_FORMAT.write(DESTINATION, 0,
                0x0A000000, 8));
        ledger.none("IPv6 readValue of a function that builds nothing", () -> sink = CIDR6_FORMAT.readValue(CIDR6,
                CIDR6_NOTHING));
        ledger.none("IPv6 isValid", () -> sink = CIDR6_FORMAT.isValid(CIDR6));
        ledger.none("IPv6 write of its halves", written(() -> CIDR6_FORMAT.write(ROOM, 0x20010DB800000000L, 0, 32)));
        ledger.none("IPv6 write to octets", () -> AllocationProbe.index = CIDR6_FORMAT.write(DESTINATION, 0,
                0x20010DB800000000L, 0, 32));
    }

    @Test
    void hostName() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("HostNameFormat");
        ledger.noneBeyond("readHostName of a whole lowercase String, which the value holds",
                () -> sink = NAME_FORMAT.readHostName(NAME), () -> sink = HostName.build(NAME, 0, NAME.length(),
                        false));
        ledger.none("readValue of a function that builds nothing", () -> sink = NAME_FORMAT.readValue(NAME,
                NAME_NOTHING));
        ledger.none("readString of a whole String", () -> sink = NAME_FORMAT.readString(NAME));
        ledger.none("isValid", () -> sink = NAME_FORMAT.isValid(NAME));
        // refuseIdn refuses an internationalized label before IDNA2008 would judge it.
        ledger.none("isValid of an internationalized name refused", () -> sink = NAME_FORMAT.isValid(
                "b\u00FCcher.example"));
        ledger.none("write of a name", written(() -> NAME_FORMAT.write(ROOM, LDH)));
        ledger.none("write of a String", written(() -> NAME_FORMAT.write(ROOM, NAME)));
    }

    @Test
    void host() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("HostFormat");
        ledger.noneBeyond("readHost of a whole lowercase String, which the name holds",
                () -> sink = HostFormat.STANDARD.readHost(NAME), () -> sink = HostName.build(NAME, 0, NAME.length(),
                        false));
        ledger.none("readValue of a name, a function that builds nothing", () -> sink = HostFormat.STANDARD.readValue(
                NAME, HOST_NOTHING));
        ledger.none("readValue of a bracketed address", () -> sink = HostFormat.STANDARD.readValue("[2001:db8::1]",
                HOST_NOTHING));
        ledger.none("readString of a whole String", () -> sink = HostFormat.STANDARD.readString(V4));
        ledger.none("isValid", () -> sink = HostFormat.STANDARD.isValid("[2001:db8::1]"));
        ledger.none("write of a name", written(() -> HostFormat.STANDARD.write(ROOM, HOST_NAME)));
        ledger.atMost("write of an IPv6 address: its octets, which the JDK copies", written(
                () -> HostFormat.STANDARD.write(ROOM, HOST_IPV6)), 32);
        ledger.none("write of the halves", written(() -> HostFormat.STANDARD.write(ROOM, 1L, 2L)));
        ledger.none("write of a String", written(() -> HostFormat.STANDARD.write(ROOM, "[2001:db8::1]")));
    }

    @Test
    void hostPort() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("HostPortFormat");
        ledger.none("readValue of a name, a function that builds nothing", () -> sink = HOST_PORT_FORMAT.readValue(
                HOST_PORT, HOST_PORT_NOTHING));
        ledger.none("readValue of a bracketed address", () -> sink = HOST_PORT_FORMAT.readValue("[2001:db8::1]:443",
                HOST_PORT_NOTHING));
        ledger.none("readString of a whole String", () -> sink = HOST_PORT_FORMAT.readString(HOST_PORT));
        ledger.none("isValid", () -> sink = HOST_PORT_FORMAT.isValid(HOST_PORT));
        ledger.none("isValid of a port refused", () -> sink = HOST_PORT_FORMAT.isValid("www.example.com:9001"));
        ledger.none("write of a name and port", written(() -> HOST_PORT_FORMAT.write(ROOM, NAME_PORT)));
        ledger.none("write of an address's halves and port", written(() -> HOST_PORT_FORMAT.write(ROOM, 1L, 2L,
                443)));
        ledger.none("write of a String", written(() -> HOST_PORT_FORMAT.write(ROOM, HOST_PORT)));
    }

    @Test
    void mailbox() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("MailboxFormat");
        ledger.none("readValue of a function that builds nothing", () -> sink = MAILBOX_FORMAT.readValue(MAILBOX,
                MAILBOX_NOTHING));
        ledger.none("readValue, the standard's", () -> sink = MailboxFormat.STANDARD.readValue(MAILBOX,
                MAILBOX_NOTHING));
        ledger.none("readString of a whole String", () -> sink = MAILBOX_FORMAT.readString(MAILBOX));
        ledger.none("isValid", () -> sink = MAILBOX_FORMAT.isValid(MAILBOX));
        ledger.none("isValid of a text too long", () -> sink = MAILBOX_FORMAT.isValid(MAILBOX_LONG));
        ledger.none("write of a mailbox", written(() -> MAILBOX_FORMAT.write(ROOM, A_MAILBOX)));
        ledger.none("write of a String", written(() -> MailboxFormat.STANDARD.write(ROOM, MAILBOX)));
    }

    @Test
    void reference() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("IriFormat");
        ledger.none("readValue of a function that builds nothing", () -> sink = REFERENCE_FORMAT.readValue(REFERENCE,
                REFERENCE_NOTHING));
        ledger.none("readValue, the standard's", () -> sink = IriFormat.STANDARD.readValue(REFERENCE,
                REFERENCE_NOTHING));
        ledger.none("readString of a whole String", () -> sink = REFERENCE_FORMAT.readString(REFERENCE));
        ledger.none("isValid", () -> sink = REFERENCE_FORMAT.isValid(REFERENCE));
        ledger.none("isValid of a scheme refused", () -> sink = REFERENCE_FORMAT.isValid("ftp://x/"));
        ledger.none("write of a reference", written(() -> REFERENCE_FORMAT.write(ROOM, A_REFERENCE)));
        ledger.none("write of a String", written(() -> IriFormat.STANDARD.write(ROOM, REFERENCE)));
    }

    @Test
    void template() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("UriTemplateFormat");
        ledger.none("readValue of a function that builds nothing", () -> sink = TEMPLATE_FORMAT.readValue(TEMPLATE,
                TEMPLATE_NOTHING));
        ledger.none("readString of a whole String", () -> sink = TEMPLATE_FORMAT.readString(TEMPLATE));
        ledger.none("isValid", () -> sink = TEMPLATE_FORMAT.isValid(TEMPLATE));
        ledger.none("isValid of a level refused", () -> sink = TEMPLATE_FORMAT.isValid("{#x}"));
        ledger.none("write of a template", written(() -> TEMPLATE_FORMAT.write(ROOM, A_TEMPLATE)));
        ledger.none("write of a String", written(() -> UriTemplateFormat.STANDARD.write(ROOM, TEMPLATE)));
    }

    /** A {@code tryRead} of characters over a range. */
    private interface OfText {
        Object read(CharSequence text, int from, int to);
    }

    /** A {@code tryRead} of octets over a range. */
    private interface OfOctets {
        Object read(byte[] text, int from, int to);
    }

    /**
     * A {@code tryRead} of {@code text}, an ASCII text the read refuses, allocates nothing, of its characters and of
     * its octets, and each answers empty.
     */
    private static void refusedAlike(AllocationProbe.Ledger ledger, String entry, String text, OfText characters,
            OfOctets octets) {
        byte[] encoded = text.getBytes(StandardCharsets.US_ASCII);
        int length = text.length();
        if (!isEmpty(characters.read(text, 0, length)) || !isEmpty(octets.read(encoded, 0, encoded.length))) {
            throw new AssertionError(entry + " was not refused");
        }
        ledger.none(entry, () -> sink = characters.read(text, 0, length));
        ledger.none(entry + " of octets", () -> sink = octets.read(encoded, 0, encoded.length));
    }

    /**
     * The most a {@code tryRead} of octets allocates where {@code refuseIdn} refuses a label beyond ASCII before
     * IDNA2008 judges it: the octets' decoded text, 112 bytes on JDK 21 and 27 for {@code bücher.example}.
     */
    private static final long OCTETS_DECODED = 128;

    /**
     * A {@code tryRead} of {@code text}, which {@code refuseIdn} refuses before IDNA2008 judges a label of it,
     * allocates nothing of its characters and at most {@link #OCTETS_DECODED} bytes of its UTF-8 octets, and each
     * answers empty.
     */
    private static void refusedBeforeIdna(AllocationProbe.Ledger ledger, String entry, String text,
            OfText characters, OfOctets octets) {
        byte[] encoded = text.getBytes(StandardCharsets.UTF_8);
        int length = text.length();
        if (!isEmpty(characters.read(text, 0, length)) || !isEmpty(octets.read(encoded, 0, encoded.length))) {
            throw new AssertionError(entry + " was not refused");
        }
        ledger.none(entry, () -> sink = characters.read(text, 0, length));
        ledger.atMost(entry + " of octets", () -> sink = octets.read(encoded, 0, encoded.length), OCTETS_DECODED);
    }

    /**
     * The most a refused {@code tryRead} of octets allocates beyond the same read of the text's characters, where
     * IDNA2008 judges a label: the octets are judged as characters, through a view and the decoded label.
     */
    private static final long OCTETS_BEYOND_TEXT = 320;

    /**
     * A {@code tryRead} of the UTF-8 octets of {@code text}, which the read refuses after IDNA2008 has judged a label
     * of it, allocates at most {@link #OCTETS_BEYOND_TEXT} bytes more than the {@code tryRead} of its characters, and
     * each answers empty.
     */
    private static void refusedByIdna(AllocationProbe.Ledger ledger, String entry, String text, OfText characters,
            OfOctets octets) {
        byte[] encoded = text.getBytes(StandardCharsets.UTF_8);
        int length = text.length();
        if (!isEmpty(characters.read(text, 0, length)) || !isEmpty(octets.read(encoded, 0, encoded.length))) {
            throw new AssertionError(entry + " was not refused");
        }
        ledger.noMoreThanBeyond(entry + " of octets", () -> sink = octets.read(encoded, 0, encoded.length), entry,
                () -> sink = characters.read(text, 0, length), OCTETS_BEYOND_TEXT);
    }

    private static boolean isEmpty(Object answer) {
        return answer instanceof OptionalLong number ? number.isEmpty() : ((Optional<?>) answer).isEmpty();
    }

    /**
     * Each {@code tryRead} of an ASCII text refused allocates nothing, of its characters and of its octets. Where
     * IDNA2008 judges a label, beyond ASCII or an A-label, before the read refuses the text, the read allocates, and
     * of octets up to {@link #OCTETS_BEYOND_TEXT} bytes more than of the characters.
     */
    @Test
    void aRefusedTryReadOfOctets() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("tryRead of octets, refused");
        EuiFormat mac = EuiFormat.STANDARD;
        refusedAlike(ledger, "tryReadBytes", MAC_REFUSED, mac::tryReadBytes, mac::tryReadBytes);
        refusedAlike(ledger, "tryReadLong", MAC_REFUSED, mac::tryReadLong, mac::tryReadLong);
        refusedAlike(ledger, "MAC tryReadValue", MAC_REFUSED, (t, f, e) -> mac.tryReadValue(t, f, e, MAC_NOTHING),
                (t, f, e) -> mac.tryReadValue(t, f, e, MAC_NOTHING));
        refusedAlike(ledger, "MAC tryReadString", MAC_REFUSED, mac::tryReadString, mac::tryReadString);
        refusedAlike(ledger, "tryReadInet4Address", V4_OUTSIDE, V4_FORMAT::tryReadInet4Address,
                V4_FORMAT::tryReadInet4Address);
        refusedAlike(ledger, "tryReadInet4Address of a leading zero", "192.0.2.01", V4_FORMAT::tryReadInet4Address,
                V4_FORMAT::tryReadInet4Address);
        refusedAlike(ledger, "IPv4 tryReadValue", V4_OUTSIDE, (t, f, e) -> V4_FORMAT.tryReadValue(t, f, e,
                V4_NOTHING), (t, f, e) -> V4_FORMAT.tryReadValue(t, f, e, V4_NOTHING));
        refusedAlike(ledger, "IPv4 tryReadString", V4_OUTSIDE, V4_FORMAT::tryReadString, V4_FORMAT::tryReadString);
        refusedAlike(ledger, "tryReadInet6Address", V6_OUTSIDE, V6_FORMAT::tryReadInet6Address,
                V6_FORMAT::tryReadInet6Address);
        refusedAlike(ledger, "IPv6 tryReadValue", V6_OUTSIDE, (t, f, e) -> V6_FORMAT.tryReadValue(t, f, e,
                V6_NOTHING), (t, f, e) -> V6_FORMAT.tryReadValue(t, f, e, V6_NOTHING));
        refusedAlike(ledger, "IPv6 tryReadString", V6_OUTSIDE, V6_FORMAT::tryReadString, V6_FORMAT::tryReadString);
        refusedAlike(ledger, "tryReadCidrInet4Network of host bits", "10.0.0.1/8",
                CIDR4_FORMAT::tryReadCidrInet4Network, CIDR4_FORMAT::tryReadCidrInet4Network);
        refusedAlike(ledger, "IPv4 network tryReadValue outside", "9.0.0.0/8", (t, f, e) -> CIDR4_FORMAT.tryReadValue(
                t, f, e, CIDR4_NOTHING), (t, f, e) -> CIDR4_FORMAT.tryReadValue(t, f, e, CIDR4_NOTHING));
        refusedAlike(ledger, "IPv4 network tryReadString", "10.0.0.0/7", CIDR4_FORMAT::tryReadString,
                CIDR4_FORMAT::tryReadString);
        refusedAlike(ledger, "tryReadCidrInet6Network excluded", "2001:db9::/32",
                CIDR6_FORMAT::tryReadCidrInet6Network, CIDR6_FORMAT::tryReadCidrInet6Network);
        refusedAlike(ledger, "IPv6 network tryReadValue", "2001:db8::/96", (t, f, e) -> CIDR6_FORMAT.tryReadValue(t,
                f, e, CIDR6_NOTHING), (t, f, e) -> CIDR6_FORMAT.tryReadValue(t, f, e, CIDR6_NOTHING));
        refusedAlike(ledger, "IPv6 network tryReadString", "2001:db8::1/32", CIDR6_FORMAT::tryReadString,
                CIDR6_FORMAT::tryReadString);
        refusedAlike(ledger, "tryReadHostName", "a..b", NAME_FORMAT::tryReadHostName, NAME_FORMAT::tryReadHostName);
        // refuseIdn refuses a label before IDNA2008 judges it: of octets beyond ASCII, the decoded text alone.
        refusedBeforeIdna(ledger, "tryReadHostName of an internationalized name, refuseIdn", IDN_NAME,
                NAME_FORMAT::tryReadHostName, NAME_FORMAT::tryReadHostName);
        refusedAlike(ledger, "tryReadHostName of an A-label, refuseIdn", A_LABEL_NAME,
                NAME_FORMAT::tryReadHostName, NAME_FORMAT::tryReadHostName);
        // IDNA2008 judges a label beyond ASCII, or an A-label, before the read refuses the text, of octets as of
        // characters, and its judgement of octets may allocate more than of characters.
        HostNameFormat names = HostNameFormat.STANDARD;
        refusedByIdna(ledger, "tryReadHostName of a Bidi fault", "a\u05D0.example", names::tryReadHostName,
                names::tryReadHostName);
        refusedByIdna(ledger, "tryReadHostName of a disallowed character", "b\u00FCcher\u2603.example",
                names::tryReadHostName, names::tryReadHostName);
        refusedByIdna(ledger, "tryReadHostName of a label not in NFC", "bu\u0308cher.example",
                names::tryReadHostName, names::tryReadHostName);
        refusedByIdna(ledger, "tryReadHostName of a U-label too long", "\u00FC".repeat(60) + ".example",
                names::tryReadHostName, names::tryReadHostName);
        refusedByIdna(ledger, "host tryReadValue of a Bidi fault", "a\u05D0.example",
                (t, f, e) -> HostFormat.STANDARD.tryReadValue(t, f, e, HOST_NOTHING),
                (t, f, e) -> HostFormat.STANDARD.tryReadValue(t, f, e, HOST_NOTHING));
        HostPortFormat noIdn = HostPortFormat.builder().refuseIdn(true).build();
        refusedBeforeIdna(ledger, "tryReadHostPort of an internationalized name, refuseIdn", IDN_PORT_TEXT,
                noIdn::tryReadHostPort, noIdn::tryReadHostPort);
        refusedByIdna(ledger, "tryReadHostPort of an A-label past maxPort", A_LABEL_NAME + ":9001",
                HOST_PORT_FORMAT::tryReadHostPort, HOST_PORT_FORMAT::tryReadHostPort);
        refusedByIdna(ledger, "tryReadHostPort of an internationalized name past maxPort", IDN_NAME + ":9001",
                HOST_PORT_FORMAT::tryReadHostPort, HOST_PORT_FORMAT::tryReadHostPort);
        refusedByIdna(ledger, "tryReadMailbox of an internationalized domain's syntax fault",
                "a@b\u00FCcher_x.example", INTERNATIONAL::tryReadMailbox, INTERNATIONAL::tryReadMailbox);
        refusedByIdna(ledger, "mailbox tryReadString of a Bidi fault", "a@a\u05D0.example",
                INTERNATIONAL::tryReadString, INTERNATIONAL::tryReadString);
        refusedAlike(ledger, "host name tryReadValue", "a..b", (t, f, e) -> NAME_FORMAT.tryReadValue(t, f, e,
                NAME_NOTHING), (t, f, e) -> NAME_FORMAT.tryReadValue(t, f, e, NAME_NOTHING));
        refusedAlike(ledger, "host name tryReadString", "a..b", NAME_FORMAT::tryReadString,
                NAME_FORMAT::tryReadString);
        HostFormat hosts = HostFormat.STANDARD;
        refusedAlike(ledger, "tryReadHost", "[::1", hosts::tryReadHost, hosts::tryReadHost);
        refusedAlike(ledger, "host tryReadValue", "[::1", (t, f, e) -> hosts.tryReadValue(t, f, e, HOST_NOTHING),
                (t, f, e) -> hosts.tryReadValue(t, f, e, HOST_NOTHING));
        refusedAlike(ledger, "host tryReadString", "[::1", hosts::tryReadString, hosts::tryReadString);
        String highPort = "www.example.com:9001";
        refusedAlike(ledger, "tryReadHostPort", highPort, HOST_PORT_FORMAT::tryReadHostPort,
                HOST_PORT_FORMAT::tryReadHostPort);
        refusedAlike(ledger, "host and port tryReadValue", highPort, (t, f, e) -> HOST_PORT_FORMAT.tryReadValue(t, f,
                e, HOST_PORT_NOTHING), (t, f, e) -> HOST_PORT_FORMAT.tryReadValue(t, f, e, HOST_PORT_NOTHING));
        refusedAlike(ledger, "host and port tryReadString", highPort, HOST_PORT_FORMAT::tryReadString,
                HOST_PORT_FORMAT::tryReadString);
        refusedAlike(ledger, "tryReadMailbox", MAILBOX_LONG, MAILBOX_FORMAT::tryReadMailbox,
                MAILBOX_FORMAT::tryReadMailbox);
        refusedAlike(ledger, "mailbox tryReadValue", "a.b", (t, f, e) -> MAILBOX_FORMAT.tryReadValue(t, f, e,
                MAILBOX_NOTHING), (t, f, e) -> MAILBOX_FORMAT.tryReadValue(t, f, e, MAILBOX_NOTHING));
        refusedAlike(ledger, "mailbox tryReadString", MAILBOX_LONG, MAILBOX_FORMAT::tryReadString,
                MAILBOX_FORMAT::tryReadString);
        refusedAlike(ledger, "tryReadIri", "ftp://x/", REFERENCE_FORMAT::tryReadIri, REFERENCE_FORMAT::tryReadIri);
        refusedAlike(ledger, "reference tryReadValue", "a b", (t, f, e) -> REFERENCE_FORMAT.tryReadValue(t, f, e,
                REFERENCE_NOTHING), (t, f, e) -> REFERENCE_FORMAT.tryReadValue(t, f, e, REFERENCE_NOTHING));
        refusedAlike(ledger, "reference tryReadString", "ftp://x/", REFERENCE_FORMAT::tryReadString,
                REFERENCE_FORMAT::tryReadString);
    }

    /** What {@link #ROOM} holds through the refused writes, which append nothing. */
    private static final String KEPT = "kept";
    /** What every octet of {@link #DESTINATION} holds through the refused writes, which write nothing. */
    private static final byte UNWRITTEN = 0x7F;

    /**
     * Runs a write that its format refuses: it must throw {@link #HELD}, the exception its held refusal answers, and
     * leave {@link #ROOM} and {@link #DESTINATION} as they were. Each check allocates nothing where it holds.
     */
    private static Runnable refused(Runnable write) {
        return () -> {
            try {
                write.run();
            } catch (RuntimeException e) {
                if (e != HELD) {
                    throw new AssertionError("the write threw what its refusal did not answer", e);
                }
                if (!KEPT.contentEquals(ROOM)) {
                    throw new AssertionError("the refused write changed the sink: " + ROOM);
                }
                for (byte octet : DESTINATION) {
                    if (octet != UNWRITTEN) {
                        throw new AssertionError("the refused write changed the destination");
                    }
                }
                sink = e;
                return;
            }
            throw new AssertionError("the write was not refused");
        };
    }

    /**
     * A refused write through a refusal that answers an exception it holds: a write of a {@code String} allocates
     * nothing, since the refusal is handed the caller's own {@code String}. A write of a value the options refuse spells
     * the text the write would have appended, only once it is refused, and hands that: what it allocates is that
     * text's builder and its {@code String}, and for a JDK address the octets the JDK copies. A value the form has no
     * text for is refused with the reason alone, and allocates nothing of the value.
     */
    @Test
    void aRefusedWriteThroughAHeldRefusal() throws Exception {
        ROOM.setLength(0);
        ROOM.append(KEPT);
        Arrays.fill(DESTINATION, UNWRITTEN);
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("refused writes");
        Ipv4AddressFormat v4 = Ipv4AddressFormat.builder().within(List.of(CidrInet4Network.parse("192.0.2.0/24")))
                .writeRefusal(HeldWriteRefusals.inet4(HELD)).build();
        Inet4Address outside4 = Ipv4AddressFormat.STANDARD.readInet4Address(V4_OUTSIDE);
        ledger.atMost("IPv4 address: its octets, which the JDK copies, and its text", refused(() -> v4.write(ROOM,
                outside4)), 136);
        ledger.atMost("IPv4 bits: their text", refused(() -> v4.write(ROOM, 0xC6336401)), 112);
        ledger.atMost("IPv4 bits to octets: their text", refused(() -> v4.write(DESTINATION, 0, 0xC6336401)), 112);
        ledger.none("IPv4 String", refused(() -> v4.write(ROOM, V4_OUTSIDE)));
        ledger.none("IPv4 String of a syntax refused", refused(() -> v4.write(ROOM, "192.0.2.01")));
        Ipv6AddressFormat v6 = Ipv6AddressFormat.builder().within(List.of(CidrInet6Network.parse("2001:db8::/32")))
                .writeRefusal(HeldWriteRefusals.inet6(HELD)).build();
        Inet6Address outside6 = Ipv6AddressFormat.STANDARD.readInet6Address(V6_OUTSIDE);
        ledger.atMost("IPv6 address: its octets, which the JDK copies, and its text", refused(() -> v6.write(ROOM,
                outside6)), 168);
        ledger.atMost("IPv6 halves: their text", refused(() -> v6.write(ROOM, 0x20010DB900000000L, 1L)), 136);
        ledger.none("IPv6 String", refused(() -> v6.write(ROOM, V6_OUTSIDE)));
        Inet6Address scoped = Inet6Address.getByAddress(null, Ipv6AddressFormat.STANDARD.readInet6Address("fe80::1")
                .getAddress(), 3);
        Ipv6AddressFormat v6Held = Ipv6AddressFormat.builder().writeRefusal(HeldWriteRefusals.inet6(HELD)).build();
        ledger.none("IPv6 address with a scope: unwritable", refused(() -> v6Held.write(ROOM, scoped)));
        Ipv4NetworkFormat cidr4 = Ipv4NetworkFormat.builder().minPrefix(16)
                .writeRefusal(HeldWriteRefusals.cidr4(HELD)).build();
        CidrInet4Network wide4 = CidrInet4Network.parse(CIDR4);
        ledger.atMost("IPv4 network: its prefix's octets, which it copies, and its text", refused(() -> cidr4.write(
                ROOM, wide4)), 144);
        ledger.atMost("IPv4 network's parts: their text", refused(() -> cidr4.write(ROOM, 0x0A000000, 8)), 120);
        ledger.none("IPv4 network's String", refused(() -> cidr4.write(ROOM, CIDR4)));
        ledger.none("IPv4 network's prefix length past the width: unwritable", refused(() -> cidr4.write(ROOM,
                0x0A000000, 33)));
        ledger.atMost("IPv4 network's parts of host bits set: their text, at hostBits", refused(() -> cidr4.write(
                ROOM, 0x0A000001, 24)), 120);
        ledger.none("IPv4 network's String of host bits set, at hostBits", refused(() -> cidr4.write(ROOM,
                "10.0.0.1/24")));
        Ipv6NetworkFormat cidr6 = Ipv6NetworkFormat.builder().maxPrefix(16)
                .writeRefusal(HeldWriteRefusals.cidr6(HELD)).build();
        CidrInet6Network long6 = CidrInet6Network.parse(CIDR6);
        ledger.atMost("IPv6 network: its prefix's octets, which it copies, and its text", refused(() -> cidr6.write(
                ROOM, long6)), 176);
        ledger.atMost("IPv6 network's parts: their text", refused(() -> cidr6.write(ROOM, 0x20010DB800000000L, 0L,
                32)), 144);
        ledger.none("IPv6 network's String", refused(() -> cidr6.write(ROOM, CIDR6)));
        ledger.none("IPv6 network's negative prefix length: unwritable", refused(() -> cidr6.write(ROOM, 0L, 0L,
                -1)));
        ledger.atMost("IPv6 network's parts of host bits set: their text, at hostBits", refused(() -> cidr6.write(
                ROOM, 0x20010DB800000000L, 1L, 32)), 144);
        ledger.none("IPv6 network's String of host bits set, at hostBits", refused(() -> cidr6.write(ROOM,
                "2001:db8::1/32")));
        HostNameFormat ascii = HostNameFormat.builder().refuseIdn(true).writeRefusal(HeldWriteRefusals.hostName(HELD))
                .build();
        HostName idn = HostNameFormat.STANDARD.readHostName("b\u00FCcher.example");
        ledger.none("host name: its text, which it holds", refused(() -> ascii.write(ROOM, idn)));
        ledger.none("host name's String of a syntax refused", refused(() -> ascii.write(ROOM, "a..b")));
        HostFormat host = HostFormat.builder().writeRefusal(HeldWriteRefusals.host(HELD)).build();
        Host.Address scopedHost = new Host.Address(scoped);
        ledger.none("host of an IPv6 address with a scope: unwritable", refused(() -> host.write(ROOM,
                scopedHost)));
        ledger.none("host's String of a syntax refused", refused(() -> host.write(ROOM, "a..b")));
        HostPortFormat low = HostPortFormat.builder().maxPort(80).writeRefusal(HeldWriteRefusals.hostPort(HELD))
                .build();
        ledger.atMost("host and port: its text", refused(() -> low.write(ROOM, NAME_PORT)), 64);
        ledger.atMost("host and port's parts: their text", refused(() -> low.write(ROOM, 0x0A000001, 8080)), 120);
        ledger.atMost("host and port's IPv6 parts: their text", refused(() -> low.write(ROOM, 1L, 2L, 8080)),
                152);
        ledger.none("host and port's String", refused(() -> low.write(ROOM, HOST_PORT)));
        ledger.none("host and port's port past 65535: unwritable", refused(() -> low.write(ROOM, 0x0A000001,
                65536)));
        MailboxFormat short9 = MailboxFormat.builder().allowDotAtomDomain(true).maxLength(9)
                .writeRefusal(HeldWriteRefusals.mailbox(HELD)).build();
        ledger.none("mailbox", refused(() -> short9.write(ROOM, A_MAILBOX)));
        ledger.none("mailbox's String", refused(() -> short9.write(ROOM, MAILBOX)));
        MailboxFormat asciiMailbox = MailboxFormat.builder().writeRefusal(HeldWriteRefusals.mailbox(HELD)).build();
        // RFC 5321's mailbox refuses a U-label domain before IDNA2008 judges it.
        ledger.none("mailbox of a U-label domain", refused(() -> asciiMailbox.write(ROOM, IDN_DOMAIN_MAILBOX)));
        ledger.none("mailbox's String of a U-label domain", refused(() -> asciiMailbox.write(ROOM,
                IDN_DOMAIN_MAILBOX.toString())));
        // refuseIdn refuses a String's internationalized label before IDNA2008 would judge it.
        ledger.none("host name's String of a U-label", refused(() -> ascii.write(ROOM, IDN_NAME)));
        IriFormat absolute = IriFormat.builder().schemes(List.of("ftp")).writeRefusal(HeldWriteRefusals.iri(HELD))
                .build();
        ledger.none("reference", refused(() -> absolute.write(ROOM, A_REFERENCE)));
        UriTemplateFormat levelOne = UriTemplateFormat.builder().maxLevel(1)
                .writeRefusal(HeldWriteRefusals.template(HELD)).build();
        ledger.none("template", refused(() -> levelOne.write(ROOM, A_TEMPLATE)));
        ledger.none("MAC address's String", refused(() -> MAC_HELD.write(ROOM, MAC_REFUSED)));
        byte[] seven = new byte[7];
        ledger.none("MAC address of 7 octets: unwritable", refused(() -> MAC_HELD.write(ROOM, seven)));
        ledger.none("MAC address's number past 48 bits: unwritable", refused(() -> MAC_HELD.write(ROOM, 1L << 48)));
        ledger.none("MAC address's number past 48 bits to octets: unwritable", refused(() -> MAC_HELD.write(
                DESTINATION, 0, -1L)));
    }

    /**
     * A check of whether a write would succeed allocates nothing where the write's own judging allocates nothing: of
     * parts, of a host name, and of a value that is its text. Of a JDK address, and of a network, it copies the octets,
     * as the write does, and no more.
     */
    @Test
    void isWritable() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("isWritable");
        ledger.none("MAC address's number", () -> sink = EuiFormat.STANDARD.isWritable(0x00005E005301L));
        ledger.none("MAC address's number, too wide", () -> sink = EuiFormat.STANDARD.isWritable(-1L));
        byte[] six = {0, 0, 0x5E, 0, 0x53, 1};
        ledger.none("MAC address's octets", () -> sink = EuiFormat.STANDARD.isWritable(six));
        ledger.none("IPv4 bits", () -> sink = V4_FORMAT.isWritable(0xC0000201));
        ledger.none("IPv4 bits refused", () -> sink = V4_FORMAT.isWritable(0xC6336401));
        ledger.atMost("IPv4 address: its octets, which the JDK copies", () -> sink = V4_FORMAT.isWritable(V4_ADDRESS),
                24);
        ledger.none("IPv6 halves", () -> sink = V6_FORMAT.isWritable(0x20010DB800000000L, 1L));
        ledger.none("IPv6 halves refused", () -> sink = V6_FORMAT.isWritable(0x20010DB900000000L, 1L));
        ledger.atMost("IPv6 address: its octets, which the JDK copies", () -> sink = V6_FORMAT.isWritable(V6_ADDRESS),
                32);
        ledger.none("IPv4 network's parts", () -> sink = CIDR4_FORMAT.isWritable(0x0A000000, 8));
        ledger.none("IPv4 network's parts refused", () -> sink = CIDR4_FORMAT.isWritable(0x0A000000, 33));
        CidrInet4Network network4 = CidrInet4Network.parse(CIDR4);
        ledger.atMost("IPv4 network: its prefix's octets, which it copies",
                () -> sink = CIDR4_FORMAT.isWritable(network4), 24);
        ledger.none("IPv6 network's parts", () -> sink = CIDR6_FORMAT.isWritable(0x20010DB800000000L, 0L, 32));
        CidrInet6Network network6 = CidrInet6Network.parse(CIDR6);
        ledger.atMost("IPv6 network: its prefix's octets, which it copies",
                () -> sink = CIDR6_FORMAT.isWritable(network6), 32);
        ledger.none("host name", () -> sink = NAME_FORMAT.isWritable(LDH));
        ledger.none("host of a name", () -> sink = HostFormat.STANDARD.isWritable(HOST_NAME));
        ledger.none("host of an IPv6 address", () -> sink = HostFormat.STANDARD.isWritable(HOST_IPV6));
        ledger.none("host's IPv4 bits", () -> sink = HostFormat.STANDARD.isWritable(0xC0000201));
        ledger.none("host's IPv6 halves", () -> sink = HostFormat.STANDARD.isWritable(1L, 2L));
        ledger.none("host and port", () -> sink = HOST_PORT_FORMAT.isWritable(NAME_PORT));
        ledger.none("host and port's parts", () -> sink = HOST_PORT_FORMAT.isWritable(0x0A000001, 8080));
        ledger.none("host and port's IPv6 parts", () -> sink = HOST_PORT_FORMAT.isWritable(1L, 2L, 8080));
        ledger.none("mailbox", () -> sink = MAILBOX_FORMAT.isWritable(A_MAILBOX));
        ledger.none("reference", () -> sink = REFERENCE_FORMAT.isWritable(A_REFERENCE));
        ledger.none("template", () -> sink = TEMPLATE_FORMAT.isWritable(A_TEMPLATE));
        ledger.none("null", () -> sink = TEMPLATE_FORMAT.isWritable((UriTemplate) null));
        ledger.none("IPv4 String", () -> sink = V4_FORMAT.isWritable(V4));
        ledger.none("IPv4 String refused", () -> sink = V4_FORMAT.isWritable(V4_OUTSIDE));
        ledger.none("host and port's String", () -> sink = HOST_PORT_FORMAT.isWritable(HOST_PORT));
        ledger.none("mailbox's String", () -> sink = MAILBOX_FORMAT.isWritable(MAILBOX));
        ledger.none("reference's String", () -> sink = REFERENCE_FORMAT.isWritable(REFERENCE));
        ledger.none("template's String", () -> sink = TEMPLATE_FORMAT.isWritable(TEMPLATE));
        ledger.none("MAC address's String", () -> sink = EuiFormat.STANDARD.isWritable(MAC));
        ledger.none("null String", () -> sink = TEMPLATE_FORMAT.isWritable((CharSequence) null));
        // A host name's internationalized label is judged by IDNA2008 for any text that holds one: what a check of a
        // value read again as text, or of a text, allocates beside the ASCII form's nothing.
        ledger.atMost("host name's String, a U-label", () -> sink = HostNameFormat.STANDARD.isWritable(IDN_NAME), 2368);
        ledger.atMost("host name's String, an A-label", () -> sink = HostNameFormat.STANDARD.isWritable(A_LABEL_NAME),
                2616);
        ledger.atMost("host's String, a U-label", () -> sink = HostFormat.STANDARD.isWritable(IDN_NAME), 2368);
        ledger.atMost("host and port's String, a U-label", () -> sink = HostPortFormat.STANDARD.isWritable(
                IDN_PORT_TEXT), 2368);
        ledger.none("host and port of a U-label", () -> sink = HostPortFormat.STANDARD.isWritable(IDN_PORT));
        ledger.none("host name of a U-label", () -> sink = HostNameFormat.STANDARD.isWritable(IDN_HOST));
        ledger.atMost("mailbox of a U-label domain", () -> sink = INTERNATIONAL.isWritable(IDN_MAILBOX), 2368);
        ledger.atMost("mailbox of an A-label domain", () -> sink = MailboxFormat.STANDARD.isWritable(
                A_LABEL_MAILBOX), 2616);
        ledger.atMost("mailbox's String, a U-label domain", () -> sink = INTERNATIONAL.isWritable(IDN_MAILBOX_TEXT),
                2368);
        // An IRI's host is RFC 3987's ireg-name, which IDNA2008 does not judge.
        ledger.none("reference of a U-label host", () -> sink = IriFormat.STANDARD.isWritable(IDN_REFERENCE));
        ledger.none("reference of an A-label host", () -> sink = IriFormat.STANDARD.isWritable(A_LABEL_REFERENCE));
    }

    private static InetAddress inet(byte[] octets) {
        try {
            return InetAddress.getByAddress(octets);
        } catch (UnknownHostException e) {
            throw new IllegalStateException(e);
        }
    }
}
