package io.ltr8.internet;

import static io.ltr8.internet.AllocationProbe.sink;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.List;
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
    private static final MacAddressFormat MAC_HELD = MacAddressFormat.builder()
            .readRefusal((text, from, to, format, reason, index) -> HELD)
            .writeRefusal(HeldWriteRefusals.mac(HELD)).build();
    private static final MacAddressValue<Object> MAC_NOTHING = address -> Boolean.TRUE;

    private static final String V4 = "192.0.2.1";
    private static final String V4_IN_BUFFER = "host [192.0.2.1] port";
    private static final byte[] V4_BYTES = V4_IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final String V4_OUTSIDE = "198.51.100.1";
    private static final Inet4AddressFormat V4_FORMAT = Inet4AddressFormat.builder()
            .within(List.of(CidrInet4Network.parse("192.0.2.0/24")))
            .excluding(List.of(CidrInet4Network.parse("192.0.2.128/25"))).build();
    private static final Inet4AddressFormat V4_HELD = Inet4AddressFormat.builder()
            .within(List.of(CidrInet4Network.parse("192.0.2.0/24"))).readRefusal(new Inet4AddressFormat.ReadRefusal() {
                @Override
                public RuntimeException syntax(CharSequence text, int from, int to, Inet4AddressFormat format,
                        InternetAddressSyntaxException.Reason reason, int index) {
                    return HELD;
                }

                @Override
                public RuntimeException constraint(CharSequence text, int from, int to, Inet4AddressFormat format,
                        InternetAddressConstraintException.Constraint constraint) {
                    return HELD;
                }
            }).build();
    private static final Inet4AddressValue<Object> V4_NOTHING = address -> Boolean.TRUE;
    private static final Inet4Address V4_ADDRESS = Inet4AddressFormat.STANDARD.readInet4Address(V4);

    private static final String V6 = "2001:db8::1";
    private static final String V6_IN_BUFFER = "host [2001:db8::1] port";
    private static final byte[] V6_BYTES = V6_IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final String V6_OUTSIDE = "2001:db9::1";
    private static final Inet6AddressFormat V6_FORMAT = Inet6AddressFormat.builder()
            .within(List.of(CidrInet6Network.parse("2001:db8::/32")))
            .excluding(List.of(CidrInet6Network.parse("2001:db8:ffff::/48"))).build();
    private static final Inet6AddressValue<Object> V6_NOTHING = (high, low) -> Boolean.TRUE;
    private static final Inet6Address V6_ADDRESS = Inet6AddressFormat.STANDARD.readInet6Address(V6);

    private static final String CIDR4 = "10.0.0.0/8";
    private static final CidrInet4NetworkFormat CIDR4_FORMAT = CidrInet4NetworkFormat.builder().minPrefix(8)
            .within(List.of(CidrInet4Network.parse("10.0.0.0/8"))).build();
    private static final CidrInet4NetworkValue<Object> CIDR4_NOTHING = (address, prefixLength) -> Boolean.TRUE;
    private static final String CIDR6 = "2001:db8::/32";
    private static final CidrInet6NetworkFormat CIDR6_FORMAT = CidrInet6NetworkFormat.builder().maxPrefix(64)
            .excluding(List.of(CidrInet6Network.parse("2001:db9::/32"))).build();
    private static final CidrInet6NetworkValue<Object> CIDR6_NOTHING = (high, low, prefixLength) -> Boolean.TRUE;

    private static final String NAME = "www.example.com";
    private static final HostNameFormat NAME_FORMAT = HostNameFormat.builder().allowIdn(false).build();
    private static final HostNameValue<Object> NAME_NOTHING = (text, from, to, idn) -> Boolean.TRUE;
    private static final HostName LDH = HostNameFormat.STANDARD.readHostName(NAME);

    private static final HostValue<Object> HOST_NOTHING = HostValue.of((text, from, to, idn) -> Boolean.TRUE,
            address -> Boolean.TRUE, (high, low) -> Boolean.TRUE);
    private static final Host HOST_NAME = HostNameFormat.STANDARD.readHostName(NAME);
    private static final Host HOST_IPV6 = HostFormat.STANDARD.readHost("2001:db8::1");

    private static final String HOST_PORT = "www.example.com:8080";
    private static final HostPortFormat HOST_PORT_FORMAT = HostPortFormat.builder().allowNoPort(false).maxPort(9000)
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
            .schemes(List.of("https")).allowFragment(true).maxLength(100).build();
    private static final IriValue<Object> REFERENCE_NOTHING = (text, from, to, schemeEnd, userinfoEnd, hostFrom,
            hostTo, hostKind, portAt, pathFrom, queryAt, fragmentAt) -> Boolean.TRUE;
    private static final Iri A_REFERENCE = IriFormat.STANDARD.readIri(REFERENCE);

    private static final String TEMPLATE = "https://example.com/{id}{?q,r}";
    private static final UriTemplateFormat TEMPLATE_FORMAT = UriTemplateFormat.builder().maxLevel(3).maxLength(64)
            .build();
    private static final UriTemplateValue<Object> TEMPLATE_NOTHING = (text, from, to, level) -> Boolean.TRUE;
    private static final UriTemplate A_TEMPLATE = UriTemplateFormat.STANDARD.readUriTemplate(TEMPLATE);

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
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("MacAddressFormat");
        MacAddressFormat format = MacAddressFormat.STANDARD;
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
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("Inet4AddressFormat");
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
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("Inet6AddressFormat");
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
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("CidrInet4NetworkFormat, CidrInet6NetworkFormat");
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
        // An internationalized label is judged by IDNA2008 before allowIdn refuses it, and is held to that figure.
        ledger.atMost("isValid of an internationalized name refused", () -> sink = NAME_FORMAT.isValid(
                "b\u00FCcher.example"), 2368);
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

    /** Runs a write that its format refuses, keeping the exception its held refusal answers. */
    private static Runnable refused(Runnable write) {
        return () -> {
            try {
                write.run();
            } catch (RuntimeException e) {
                sink = e;
            }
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
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("refused writes");
        Inet4AddressFormat v4 = Inet4AddressFormat.builder().within(List.of(CidrInet4Network.parse("192.0.2.0/24")))
                .writeRefusal(HeldWriteRefusals.inet4(HELD)).build();
        Inet4Address outside4 = Inet4AddressFormat.STANDARD.readInet4Address(V4_OUTSIDE);
        ledger.atMost("IPv4 address: its octets, which the JDK copies, and its text", refused(() -> v4.write(ROOM,
                outside4)), 136);
        ledger.atMost("IPv4 bits: their text", refused(() -> v4.write(ROOM, 0xC6336401)), 112);
        ledger.atMost("IPv4 bits to octets: their text", refused(() -> v4.write(DESTINATION, 0, 0xC6336401)), 112);
        ledger.none("IPv4 String", refused(() -> v4.write(ROOM, V4_OUTSIDE)));
        ledger.none("IPv4 String of a syntax refused", refused(() -> v4.write(ROOM, "192.0.2.01")));
        Inet6AddressFormat v6 = Inet6AddressFormat.builder().within(List.of(CidrInet6Network.parse("2001:db8::/32")))
                .writeRefusal(HeldWriteRefusals.inet6(HELD)).build();
        Inet6Address outside6 = Inet6AddressFormat.STANDARD.readInet6Address(V6_OUTSIDE);
        ledger.atMost("IPv6 address: its octets, which the JDK copies, and its text", refused(() -> v6.write(ROOM,
                outside6)), 168);
        ledger.atMost("IPv6 halves: their text", refused(() -> v6.write(ROOM, 0x20010DB900000000L, 1L)), 136);
        ledger.none("IPv6 String", refused(() -> v6.write(ROOM, V6_OUTSIDE)));
        Inet6Address scoped = Inet6Address.getByAddress(null, Inet6AddressFormat.STANDARD.readInet6Address("fe80::1")
                .getAddress(), 3);
        Inet6AddressFormat v6Held = Inet6AddressFormat.builder().writeRefusal(HeldWriteRefusals.inet6(HELD)).build();
        ledger.none("IPv6 address with a scope: unwritable", refused(() -> v6Held.write(ROOM, scoped)));
        CidrInet4NetworkFormat cidr4 = CidrInet4NetworkFormat.builder().minPrefix(16)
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
        CidrInet6NetworkFormat cidr6 = CidrInet6NetworkFormat.builder().maxPrefix(16)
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
        HostNameFormat ascii = HostNameFormat.builder().allowIdn(false).writeRefusal(HeldWriteRefusals.hostName(HELD))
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
    }

    /**
     * A check of whether a write would succeed allocates nothing where the write's own judging allocates nothing: of
     * parts, of a host name, and of a value that is its text. Of a JDK address, and of a network, it copies the octets,
     * as the write does, and no more.
     */
    @Test
    void isWritable() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("isWritable");
        ledger.none("MAC address's number", () -> sink = MacAddressFormat.STANDARD.isWritable(0x00005E005301L));
        ledger.none("MAC address's number, too wide", () -> sink = MacAddressFormat.STANDARD.isWritable(-1L));
        byte[] six = {0, 0, 0x5E, 0, 0x53, 1};
        ledger.none("MAC address's octets", () -> sink = MacAddressFormat.STANDARD.isWritable(six));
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
        ledger.none("MAC address's String", () -> sink = MacAddressFormat.STANDARD.isWritable(MAC));
        ledger.none("null String", () -> sink = TEMPLATE_FORMAT.isWritable((CharSequence) null));
    }

    private static InetAddress inet(byte[] octets) {
        try {
            return InetAddress.getByAddress(octets);
        } catch (UnknownHostException e) {
            throw new IllegalStateException(e);
        }
    }
}
