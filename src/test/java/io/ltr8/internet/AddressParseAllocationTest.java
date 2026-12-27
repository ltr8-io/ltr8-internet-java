package io.ltr8.internet;

import static io.ltr8.internet.AllocationProbe.sink;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.ltr8.internet.MacAddressFormat.Width;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What a read of an address, a network or an EUI-48 or EUI-64 allocates: on success, beyond the value it returns; on a
 * refusal, by the throwing form and by the forms that do not throw; and with the caller's functions, of octets, and
 * written. The README's table states these figures, and this test holds each.
 *
 * <p>The text is read in place, so a {@code String}, another {@link CharSequence} and a range of a larger buffer
 * cost the same, and each is measured.
 */
class AddressParseAllocationTest {

    private static final String V4 = "192.0.2.1";
    private static final String V4_IN_BUFFER = "host [192.0.2.1] port";
    private static final int V4_FROM = V4_IN_BUFFER.indexOf('[') + 1;
    private static final int V4_TO = V4_IN_BUFFER.indexOf(']');
    private static final StringBuilder V4_BUILDER = new StringBuilder(V4);
    private static final String V4_REFUSED = "192.0.2.256";
    private static final byte[] V4_OCTETS = {(byte) 192, 0, 2, 1};

    private static final String V6 = "2001:db8::1";
    private static final String V6_IN_BUFFER = "host [2001:db8::1] port";
    private static final int V6_FROM = V6_IN_BUFFER.indexOf('[') + 1;
    private static final int V6_TO = V6_IN_BUFFER.indexOf(']');
    private static final StringBuilder V6_BUILDER = new StringBuilder(V6);
    private static final String V6_REFUSED = "2001:db8::g";
    private static final byte[] V6_OCTETS = {0x20, 0x01, 0x0d, (byte) 0xb8, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1};

    private static final Inet4AddressFormat IPV4 = Inet4AddressFormat.STANDARD;
    private static final Inet6AddressFormat IPV6 = Inet6AddressFormat.STANDARD;

    /** A refusal held before the measure, so that a read refused through it throws and allocates no exception. */
    private static final RuntimeException HELD = new RuntimeException(null, null, false, false) {
    };

    private static final Inet4AddressFormat V4_CONFIGURED = v4Options().build();
    private static final String V4_OUTSIDE = "198.51.100.1";
    private static final Inet6AddressFormat V6_CONFIGURED = v6Options().build();
    private static final String V6_OUTSIDE = "2001:db9::1";

    /** A caller's functions that build nothing: what the library itself allocates around them. */
    private static final Inet4AddressValue<Object> V4_VALUE = address -> Boolean.TRUE;
    private static final Inet6AddressValue<Object> V6_VALUE = (high, low) -> Boolean.TRUE;
    private static final Inet4AddressFormat.ReadRefusal V4_REFUSAL = new Inet4AddressFormat.ReadRefusal() {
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
    };
    private static final Inet6AddressFormat.ReadRefusal V6_REFUSAL = new Inet6AddressFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, Inet6AddressFormat format,
                InternetAddressSyntaxException.Reason reason, int index) {
            return HELD;
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, Inet6AddressFormat format,
                InternetAddressConstraintException.Constraint constraint) {
            return HELD;
        }
    };
    private static final byte[] V4_BYTES = V4_IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final byte[] V6_BYTES = V6_IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final byte[] V4_REFUSED_BYTES = V4_REFUSED.getBytes(StandardCharsets.US_ASCII);
    private static final byte[] V6_REFUSED_BYTES = V6_REFUSED.getBytes(StandardCharsets.US_ASCII);
    private static final Inet4AddressFormat V4_BOUND = v4Options().readRefusal(V4_REFUSAL).build();
    private static final Inet6AddressFormat V6_BOUND = v6Options().readRefusal(V6_REFUSAL).build();
    /** A validating read: its refusal keeps why, as a caller would, and answers the refusal held. */
    private static final Inet4AddressFormat V4_VALID = Inet4AddressFormat.builder()
            .readRefusal(new Inet4AddressFormat.ReadRefusal() {
                @Override
                public RuntimeException syntax(CharSequence text, int from, int to, Inet4AddressFormat format,
                        InternetAddressSyntaxException.Reason reason, int index) {
                    AllocationProbe.refused(reason, index);
                    return HELD;
                }

                @Override
                public RuntimeException constraint(CharSequence text, int from, int to, Inet4AddressFormat format,
                        InternetAddressConstraintException.Constraint constraint) {
                    AllocationProbe.refused(constraint, -1);
                    return HELD;
                }
            }).build();
    private static final Inet6AddressFormat V6_VALID = Inet6AddressFormat.builder()
            .readRefusal(new Inet6AddressFormat.ReadRefusal() {
                @Override
                public RuntimeException syntax(CharSequence text, int from, int to, Inet6AddressFormat format,
                        InternetAddressSyntaxException.Reason reason, int index) {
                    AllocationProbe.refused(reason, index);
                    return HELD;
                }

                @Override
                public RuntimeException constraint(CharSequence text, int from, int to, Inet6AddressFormat format,
                        InternetAddressConstraintException.Constraint constraint) {
                    AllocationProbe.refused(constraint, -1);
                    return HELD;
                }
            }).build();
    private static final byte[] DESTINATION = new byte[64];
    private static final StringBuilder BUILDER = new StringBuilder(64);
    private static final int V4_ADDRESS = 0xC0000201;
    private static final long V6_HIGH = 0x20010DB800000000L;
    private static final long V6_LOW = 1L;

    private static final String NET4 = "192.0.2.0/24";
    private static final String NET4_IN_BUFFER = "route 192.0.2.0/24 via";
    private static final int NET4_FROM = NET4_IN_BUFFER.indexOf(' ') + 1;
    private static final int NET4_TO = NET4_IN_BUFFER.lastIndexOf(' ');
    private static final StringBuilder NET4_BUILDER = new StringBuilder(NET4);
    private static final String NET4_REFUSED = "192.0.2.0/33";
    private static final byte[] NET4_PREFIX = {(byte) 192, 0, 2, 0};

    private static final String NET6 = "2001:db8::/32";
    private static final String NET6_IN_BUFFER = "route 2001:db8::/32 via";
    private static final int NET6_FROM = NET6_IN_BUFFER.indexOf(' ') + 1;
    private static final int NET6_TO = NET6_IN_BUFFER.lastIndexOf(' ');
    private static final StringBuilder NET6_BUILDER = new StringBuilder(NET6);
    private static final String NET6_REFUSED = "2001:db8::/129";
    private static final byte[] NET6_PREFIX = {0x20, 0x01, 0x0d, (byte) 0xb8, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0};

    private static final CidrInet4NetworkFormat NET4_STANDARD = CidrInet4NetworkFormat.STANDARD;
    private static final CidrInet6NetworkFormat NET6_STANDARD = CidrInet6NetworkFormat.STANDARD;
    private static final CidrInet4NetworkFormat NET4_CONFIGURED = net4Options().build();
    private static final String NET4_ADMITTED = "10.2.0.0/16";
    private static final byte[] NET4_ADMITTED_PREFIX = {10, 2, 0, 0};
    private static final String NET4_EXCLUDED = "10.1.2.0/24";
    private static final CidrInet6NetworkFormat NET6_CONFIGURED = net6Options().build();
    private static final String NET6_ADMITTED = "2001:db8:1::/48";
    private static final byte[] NET6_ADMITTED_PREFIX = {0x20, 0x01, 0x0d, (byte) 0xb8, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0};
    private static final String NET6_EXCLUDED = "2001:db8:ffff::/56";

    private static final CidrInet4NetworkValue<Object> NET4_VALUE = (address, prefixLength) -> Boolean.TRUE;
    private static final CidrInet6NetworkValue<Object> NET6_VALUE = (high, low, prefixLength) -> Boolean.TRUE;
    private static final CidrInet4NetworkFormat.ReadRefusal NET4_REFUSAL = new CidrInet4NetworkFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                CidrSyntaxException.Reason reason, int index) {
            return HELD;
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                CidrConstraintException.Constraint constraint) {
            return HELD;
        }

        @Override
        public RuntimeException hostBits(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                long prefixLength) {
            return HELD;
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                CidrConstraintException.Constraint constraint, long prefixLength, long bound) {
            return HELD;
        }
    };
    private static final CidrInet6NetworkFormat.ReadRefusal NET6_REFUSAL = new CidrInet6NetworkFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                CidrSyntaxException.Reason reason, int index) {
            return HELD;
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                CidrConstraintException.Constraint constraint) {
            return HELD;
        }

        @Override
        public RuntimeException hostBits(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                long prefixLength) {
            return HELD;
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                CidrConstraintException.Constraint constraint, long prefixLength, long bound) {
            return HELD;
        }
    };
    private static final byte[] NET4_BYTES = NET4_ADMITTED.getBytes(StandardCharsets.US_ASCII);
    private static final byte[] NET6_BYTES = NET6_ADMITTED.getBytes(StandardCharsets.US_ASCII);
    private static final CidrInet4NetworkFormat NET4_BOUND = net4Options().readRefusal(NET4_REFUSAL).build();
    private static final CidrInet6NetworkFormat NET6_BOUND = net6Options().readRefusal(NET6_REFUSAL).build();
    private static final CidrInet4NetworkFormat NET4_VALID = CidrInet4NetworkFormat.builder()
            .readRefusal(new CidrInet4NetworkFormat.ReadRefusal() {
                @Override
                public RuntimeException syntax(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                        CidrSyntaxException.Reason reason, int index) {
                    AllocationProbe.refused(reason, index);
                    return HELD;
                }

                @Override
                public RuntimeException constraint(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                        CidrConstraintException.Constraint constraint) {
                    AllocationProbe.refused(constraint, -1);
                    return HELD;
                }

                @Override
                public RuntimeException hostBits(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                        long prefixLength) {
                    AllocationProbe.refused(CidrConstraintException.Constraint.ZERO_HOST_BITS, -1);
                    return HELD;
                }

                @Override
                public RuntimeException bound(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                        CidrConstraintException.Constraint constraint, long prefixLength, long bound) {
                    AllocationProbe.refused(constraint, -1);
                    return HELD;
                }
            }).build();
    private static final CidrInet6NetworkFormat NET6_VALID = CidrInet6NetworkFormat.builder()
            .readRefusal(new CidrInet6NetworkFormat.ReadRefusal() {
                @Override
                public RuntimeException syntax(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                        CidrSyntaxException.Reason reason, int index) {
                    AllocationProbe.refused(reason, index);
                    return HELD;
                }

                @Override
                public RuntimeException constraint(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                        CidrConstraintException.Constraint constraint) {
                    AllocationProbe.refused(constraint, -1);
                    return HELD;
                }

                @Override
                public RuntimeException hostBits(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                        long prefixLength) {
                    AllocationProbe.refused(CidrConstraintException.Constraint.ZERO_HOST_BITS, -1);
                    return HELD;
                }

                @Override
                public RuntimeException bound(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                        CidrConstraintException.Constraint constraint, long prefixLength, long bound) {
                    AllocationProbe.refused(constraint, -1);
                    return HELD;
                }
            }).build();

    private static final String MAC = "00:00:5e:00:53:01";
    private static final String MAC_IN_BUFFER = "ether 00:00:5e:00:53:01 up";
    private static final int MAC_FROM = MAC_IN_BUFFER.indexOf(' ') + 1;
    private static final int MAC_TO = MAC_IN_BUFFER.lastIndexOf(' ');
    private static final StringBuilder MAC_BUILDER = new StringBuilder(MAC);
    private static final String MAC_REFUSED = "00:00:5e:00:53:0g";

    private static final String EUI64 = "02:00:5e:10:00:00:00:01";
    private static final String EUI64_IN_BUFFER = "eui64 02:00:5e:10:00:00:00:01 up";
    private static final int EUI64_FROM = EUI64_IN_BUFFER.indexOf(' ') + 1;
    private static final int EUI64_TO = EUI64_IN_BUFFER.lastIndexOf(' ');
    private static final StringBuilder EUI64_BUILDER = new StringBuilder(EUI64);
    private static final String EUI64_REFUSED = "02:00:5e:10:00:00:00:0g";

    private static final MacAddressFormat EUI48_FORMAT = MacAddressFormat.STANDARD;
    private static final MacAddressFormat EUI64_FORMAT = MacAddressFormat.builder().width(Width.EUI_64).build();
    private static final MacAddressValue<Object> MAC_VALUE = address -> Boolean.TRUE;
    private static final MacAddressFormat.ReadRefusal MAC_REFUSAL = (text, from, to, format, reason, index) -> HELD;
    private static final byte[] MAC_BYTES = MAC_IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final byte[] EUI64_BYTES = EUI64_IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final MacAddressFormat MAC_BOUND = MacAddressFormat.builder().readRefusal(MAC_REFUSAL).build();
    private static final MacAddressFormat EUI64_BOUND = MacAddressFormat.builder().width(Width.EUI_64)
            .readRefusal(MAC_REFUSAL).build();
    private static final MacAddressFormat MAC_VALID = MacAddressFormat.builder()
            .readRefusal((text, from, to, format, reason, index) -> {
                AllocationProbe.refused(reason, index);
                return HELD;
            }).build();

    private static Inet4AddressFormat.Builder v4Options() {
        return Inet4AddressFormat.builder().within(List.of(CidrInet4Network.parse("192.0.2.0/24")))
                .excluding(List.of(CidrInet4Network.parse("192.0.2.128/25")));
    }

    private static Inet6AddressFormat.Builder v6Options() {
        return Inet6AddressFormat.builder().within(List.of(CidrInet6Network.parse("2001:db8::/32")))
                .excluding(List.of(CidrInet6Network.parse("2001:db8:ffff::/48")));
    }

    private static CidrInet4NetworkFormat.Builder net4Options() {
        return CidrInet4NetworkFormat.builder().minPrefix(16).maxPrefix(28)
                .within(List.of(CidrInet4Network.parse("10.0.0.0/8")))
                .excluding(List.of(CidrInet4Network.parse("10.1.0.0/16")));
    }

    private static CidrInet6NetworkFormat.Builder net6Options() {
        return CidrInet6NetworkFormat.builder().minPrefix(32).maxPrefix(64)
                .within(List.of(CidrInet6Network.parse("2001:db8::/32")))
                .excluding(List.of(CidrInet6Network.parse("2001:db8:ffff::/48")));
    }

    /** Reads through a format whose refusal answers {@link #HELD}, which it catches: a refusal that throws nothing new. */
    private static Runnable held(Runnable read) {
        return () -> {
            try {
                read.run();
            } catch (RuntimeException e) {
                sink = e;
            }
        };
    }

    @BeforeAll
    static void measurable() {
        assumeTrue(AllocationProbe.supported(), "needs HotSpot's per-thread allocation counter");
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
    void ipv4() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("IPv4 address");
        Runnable value = () -> sink = inet4(V4_OCTETS);
        ledger.beyondAtMost("Inet4AddressFormat.STANDARD.readInet4Address \"" + V4 + "\"",
                () -> sink = IPV4.readInet4Address(V4), value, 24);
        ledger.beyondAtMost("Inet4AddressFormat.STANDARD.readInet4Address ranged", () -> sink = IPV4.readInet4Address(
                V4_IN_BUFFER, V4_FROM, V4_TO), value, 24);
        ledger.beyondAtMost("Inet4AddressFormat.STANDARD.readInet4Address StringBuilder",
                () -> sink = IPV4.readInet4Address(V4_BUILDER), value, 24);
        ledger.beyondAtMost("Inet4AddressFormat.STANDARD.tryReadInet4Address", () -> sink = IPV4.tryReadInet4Address(
                V4), value, 40);
        ledger.beyondAtMost("Inet4AddressFormat.STANDARD.tryReadInet4Address ranged",
                () -> sink = IPV4.tryReadInet4Address(V4_IN_BUFFER, V4_FROM, V4_TO), value, 40);
        ledger.none("Inet4AddressFormat.STANDARD.isValid", () -> sink = IPV4.isValid(V4));
        ledger.none("Inet4AddressFormat.STANDARD.isValid ranged", () -> sink = IPV4.isValid(V4_IN_BUFFER, V4_FROM,
                V4_TO));
        ledger.throwsAtMost("Inet4AddressFormat.STANDARD.readInet4Address refused \"" + V4_REFUSED + "\"",
                InternetAddressSyntaxException.class, () -> sink = IPV4.readInet4Address(V4_REFUSED), 3000);
        ledger.none("Inet4AddressFormat.STANDARD.tryReadInet4Address refused",
                () -> sink = IPV4.tryReadInet4Address(V4_REFUSED));
        ledger.none("Inet4AddressFormat.STANDARD.isValid refused", () -> sink = IPV4.isValid(V4_REFUSED));

        ledger.beyondAtMost("within+excluding format .readInet4Address", () -> sink = V4_CONFIGURED.readInet4Address(
                V4), value, 24);
        ledger.beyondAtMost("within+excluding format .tryReadInet4Address",
                () -> sink = V4_CONFIGURED.tryReadInet4Address(V4), value, 40);
        ledger.none("within+excluding format .isValid", () -> sink = V4_CONFIGURED.isValid(V4));
        ledger.throwsAtMost("within+excluding format .readInet4Address refused \"" + V4_OUTSIDE + "\"",
                InternetAddressConstraintException.class, () -> sink = V4_CONFIGURED.readInet4Address(V4_OUTSIDE),
                2792);
        ledger.none("within+excluding format .tryReadInet4Address refused",
                () -> sink = V4_CONFIGURED.tryReadInet4Address(V4_OUTSIDE));
        ledger.none("within+excluding format .isValid refused", () -> sink = V4_CONFIGURED.isValid(V4_OUTSIDE));

        ledger.none("the same options read with functions that build nothing, .readValue",
                () -> sink = V4_BOUND.readValue(V4, V4_VALUE));
        ledger.none("the same, refused by an option, its refusal held", held(() -> sink = V4_BOUND.readValue(
                V4_OUTSIDE, V4_VALUE)));
        ledger.none("the same, refused as text", held(() -> sink = V4_BOUND.readValue(V4_REFUSED, V4_VALUE)));
        ledger.none("the same, of octets", () -> sink = V4_BOUND.readValue(V4_BYTES, V4_FROM, V4_TO, V4_VALUE));
        ledger.atMost("the same, of octets refused as text: the view the refusal is handed", held(() -> sink =
                V4_BOUND.readValue(V4_REFUSED_BYTES, 0, V4_REFUSED_BYTES.length, V4_VALUE)), 16);
        ledger.none("a validating read, .readValue", () -> sink = V4_VALID.readValue(V4, V4_VALUE));
        ledger.none("the same, refused", held(() -> sink = V4_VALID.readValue(V4_REFUSED, V4_VALUE)));
        ledger.none("Inet4AddressFormat.STANDARD.write to octets", () -> sink = IPV4.write(DESTINATION, 0,
                V4_ADDRESS));
        ledger.none("Inet4AddressFormat.STANDARD.write to a StringBuilder", () -> {
            BUILDER.setLength(0);
            IPV4.write(BUILDER, V4_ADDRESS);
        });
    }

    @Test
    void ipv6() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("IPv6 address");
        Runnable value = () -> sink = inet6(V6_OCTETS);
        ledger.beyondAtMost("Inet6AddressFormat.STANDARD.readInet6Address \"" + V6 + "\"",
                () -> sink = IPV6.readInet6Address(V6), value, 32);
        ledger.beyondAtMost("Inet6AddressFormat.STANDARD.readInet6Address ranged", () -> sink = IPV6.readInet6Address(
                V6_IN_BUFFER, V6_FROM, V6_TO), value, 32);
        ledger.beyondAtMost("Inet6AddressFormat.STANDARD.readInet6Address StringBuilder",
                () -> sink = IPV6.readInet6Address(V6_BUILDER), value, 32);
        ledger.beyondAtMost("Inet6AddressFormat.STANDARD.tryReadInet6Address", () -> sink = IPV6.tryReadInet6Address(
                V6), value, 48);
        ledger.beyondAtMost("Inet6AddressFormat.STANDARD.tryReadInet6Address ranged",
                () -> sink = IPV6.tryReadInet6Address(V6_IN_BUFFER, V6_FROM, V6_TO), value, 48);
        ledger.none("Inet6AddressFormat.STANDARD.isValid", () -> sink = IPV6.isValid(V6));
        ledger.none("Inet6AddressFormat.STANDARD.isValid ranged", () -> sink = IPV6.isValid(V6_IN_BUFFER, V6_FROM,
                V6_TO));
        ledger.throwsAtMost("Inet6AddressFormat.STANDARD.readInet6Address refused \"" + V6_REFUSED + "\"",
                InternetAddressSyntaxException.class, () -> sink = IPV6.readInet6Address(V6_REFUSED), 3056);
        ledger.none("Inet6AddressFormat.STANDARD.tryReadInet6Address refused",
                () -> sink = IPV6.tryReadInet6Address(V6_REFUSED));
        ledger.none("Inet6AddressFormat.STANDARD.isValid refused", () -> sink = IPV6.isValid(V6_REFUSED));

        ledger.beyondAtMost("within+excluding format .readInet6Address", () -> sink = V6_CONFIGURED.readInet6Address(
                V6), value, 32);
        ledger.beyondAtMost("within+excluding format .tryReadInet6Address",
                () -> sink = V6_CONFIGURED.tryReadInet6Address(V6), value, 48);
        ledger.none("within+excluding format .isValid", () -> sink = V6_CONFIGURED.isValid(V6));
        ledger.throwsAtMost("within+excluding format .readInet6Address refused \"" + V6_OUTSIDE + "\"",
                InternetAddressConstraintException.class, () -> sink = V6_CONFIGURED.readInet6Address(V6_OUTSIDE),
                2824);
        ledger.none("within+excluding format .tryReadInet6Address refused",
                () -> sink = V6_CONFIGURED.tryReadInet6Address(V6_OUTSIDE));
        ledger.none("within+excluding format .isValid refused", () -> sink = V6_CONFIGURED.isValid(V6_OUTSIDE));

        ledger.none("the same options read with functions that build nothing, .readValue",
                () -> sink = V6_BOUND.readValue(V6, V6_VALUE));
        ledger.none("the same, refused by an option, its refusal held", held(() -> sink = V6_BOUND.readValue(
                V6_OUTSIDE, V6_VALUE)));
        ledger.none("the same, refused as text", held(() -> sink = V6_BOUND.readValue(V6_REFUSED, V6_VALUE)));
        ledger.none("the same, of octets", () -> sink = V6_BOUND.readValue(V6_BYTES, V6_FROM, V6_TO, V6_VALUE));
        ledger.atMost("the same, of octets refused as text: the view the refusal is handed", held(() -> sink =
                V6_BOUND.readValue(V6_REFUSED_BYTES, 0, V6_REFUSED_BYTES.length, V6_VALUE)), 16);
        ledger.none("a validating read, .readValue", () -> sink = V6_VALID.readValue(V6, V6_VALUE));
        ledger.none("the same, refused", held(() -> sink = V6_VALID.readValue(V6_REFUSED, V6_VALUE)));
        ledger.none("Inet6AddressFormat.STANDARD.write to octets", () -> sink = IPV6.write(DESTINATION, 0, V6_HIGH,
                V6_LOW));
    }

    @Test
    void cidrIpv4() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("IPv4 CIDR network");
        Runnable value = () -> sink = new CidrInet4Network(NET4_PREFIX, 24);
        ledger.beyondAtMost("CidrInet4Network.parse \"" + NET4 + "\"", () -> sink = CidrInet4Network.parse(NET4),
                value, 24);
        ledger.beyondAtMost("CidrInet4Network.parse ranged", () -> sink = CidrInet4Network.parse(NET4_IN_BUFFER,
                NET4_FROM, NET4_TO), value, 24);
        ledger.beyondAtMost("CidrInet4Network.parse StringBuilder", () -> sink = CidrInet4Network.parse(NET4_BUILDER),
                value, 24);
        ledger.beyondAtMost("CidrInet4Network.tryParse", () -> sink = CidrInet4Network.tryParse(NET4), value, 40);
        ledger.beyondAtMost("CidrInet4Network.tryParse ranged", () -> sink = CidrInet4Network.tryParse(NET4_IN_BUFFER,
                NET4_FROM, NET4_TO), value, 40);
        ledger.none("CidrInet4Network.isWellFormed", () -> sink = CidrInet4Network.isWellFormed(NET4));
        ledger.none("CidrInet4Network.isWellFormed ranged", () -> sink = CidrInet4Network.isWellFormed(
                NET4_IN_BUFFER, NET4_FROM, NET4_TO));
        ledger.throwsAtMost("CidrInet4Network.parse refused \"" + NET4_REFUSED + "\"", CidrSyntaxException.class,
                () -> sink = CidrInet4Network.parse(NET4_REFUSED), 2920);
        ledger.none("CidrInet4Network.tryParse refused", () -> sink = CidrInet4Network.tryParse(NET4_REFUSED));
        ledger.none("CidrInet4Network.isWellFormed refused", () -> sink = CidrInet4Network.isWellFormed(
                NET4_REFUSED));

        ledger.beyondAtMost("CidrInet4NetworkFormat.STANDARD.readCidrInet4Network",
                () -> sink = NET4_STANDARD.readCidrInet4Network(NET4), value, 24);
        ledger.beyondAtMost("CidrInet4NetworkFormat.STANDARD.readCidrInet4Network ranged",
                () -> sink = NET4_STANDARD.readCidrInet4Network(NET4_IN_BUFFER, NET4_FROM, NET4_TO), value, 24);
        ledger.beyondAtMost("CidrInet4NetworkFormat.STANDARD.tryReadCidrInet4Network",
                () -> sink = NET4_STANDARD.tryReadCidrInet4Network(NET4), value, 40);
        ledger.none("CidrInet4NetworkFormat.STANDARD.isValid", () -> sink = NET4_STANDARD.isValid(NET4));
        ledger.throwsAtMost("CidrInet4NetworkFormat.STANDARD.readCidrInet4Network refused", CidrSyntaxException.class,
                () -> sink = NET4_STANDARD.readCidrInet4Network(NET4_REFUSED), 2920);
        ledger.none("CidrInet4NetworkFormat.STANDARD.tryReadCidrInet4Network refused",
                () -> sink = NET4_STANDARD.tryReadCidrInet4Network(NET4_REFUSED));
        ledger.none("CidrInet4NetworkFormat.STANDARD.isValid refused", () -> sink = NET4_STANDARD.isValid(
                NET4_REFUSED));

        Runnable admitted = () -> sink = new CidrInet4Network(NET4_ADMITTED_PREFIX, 16);
        ledger.beyondAtMost("prefix+within+excluding format .readCidrInet4Network \"" + NET4_ADMITTED + "\"",
                () -> sink = NET4_CONFIGURED.readCidrInet4Network(NET4_ADMITTED), admitted, 24);
        ledger.beyondAtMost("prefix+within+excluding format .tryReadCidrInet4Network",
                () -> sink = NET4_CONFIGURED.tryReadCidrInet4Network(NET4_ADMITTED), admitted, 40);
        ledger.none("prefix+within+excluding format .isValid", () -> sink = NET4_CONFIGURED.isValid(NET4_ADMITTED));
        ledger.throwsAtMost("prefix+within+excluding format .readCidrInet4Network refused \"" + NET4_EXCLUDED + "\"",
                CidrConstraintException.class, () -> sink = NET4_CONFIGURED.readCidrInet4Network(NET4_EXCLUDED),
                2872);
        ledger.none("prefix+within+excluding format .tryReadCidrInet4Network refused",
                () -> sink = NET4_CONFIGURED.tryReadCidrInet4Network(NET4_EXCLUDED));
        ledger.none("prefix+within+excluding format .isValid refused", () -> sink = NET4_CONFIGURED.isValid(
                NET4_EXCLUDED));

        ledger.none("the same options read with functions that build nothing, .readValue",
                () -> sink = NET4_BOUND.readValue(NET4_ADMITTED, NET4_VALUE));
        ledger.none("the same, refused by an option, its refusal held", held(() -> sink = NET4_BOUND.readValue(
                NET4_EXCLUDED, NET4_VALUE)));
        ledger.none("the same, refused as text", held(() -> sink = NET4_BOUND.readValue(NET4_REFUSED, NET4_VALUE)));
        ledger.none("the same, of octets", () -> sink = NET4_BOUND.readValue(NET4_BYTES, 0, NET4_BYTES.length,
                NET4_VALUE));
        ledger.none("a validating read, .readValue", () -> sink = NET4_VALID.readValue(NET4, NET4_VALUE));
        ledger.none("the same, refused", held(() -> sink = NET4_VALID.readValue(NET4_REFUSED, NET4_VALUE)));
        ledger.none("CidrInet4Network.writeText to octets", () -> sink = CidrInet4Network.writeText(0xC0000200, 24,
                DESTINATION, 0));
        ledger.none("CidrInet4Network.writeText to a StringBuilder", () -> {
            BUILDER.setLength(0);
            CidrInet4Network.writeText(0xC0000200, 24, BUILDER);
        });
    }

    @Test
    void cidrIpv6() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("IPv6 CIDR network");
        Runnable value = () -> sink = new CidrInet6Network(NET6_PREFIX, 32);
        ledger.beyondAtMost("CidrInet6Network.parse \"" + NET6 + "\"", () -> sink = CidrInet6Network.parse(NET6),
                value, 32);
        ledger.beyondAtMost("CidrInet6Network.parse ranged", () -> sink = CidrInet6Network.parse(NET6_IN_BUFFER,
                NET6_FROM, NET6_TO), value, 32);
        ledger.beyondAtMost("CidrInet6Network.parse StringBuilder", () -> sink = CidrInet6Network.parse(NET6_BUILDER),
                value, 32);
        ledger.beyondAtMost("CidrInet6Network.tryParse", () -> sink = CidrInet6Network.tryParse(NET6), value, 48);
        ledger.beyondAtMost("CidrInet6Network.tryParse ranged", () -> sink = CidrInet6Network.tryParse(NET6_IN_BUFFER,
                NET6_FROM, NET6_TO), value, 48);
        ledger.none("CidrInet6Network.isWellFormed", () -> sink = CidrInet6Network.isWellFormed(NET6));
        ledger.none("CidrInet6Network.isWellFormed ranged", () -> sink = CidrInet6Network.isWellFormed(
                NET6_IN_BUFFER, NET6_FROM, NET6_TO));
        ledger.throwsAtMost("CidrInet6Network.parse refused \"" + NET6_REFUSED + "\"", CidrSyntaxException.class,
                () -> sink = CidrInet6Network.parse(NET6_REFUSED), 2920);
        ledger.none("CidrInet6Network.tryParse refused", () -> sink = CidrInet6Network.tryParse(NET6_REFUSED));
        ledger.none("CidrInet6Network.isWellFormed refused", () -> sink = CidrInet6Network.isWellFormed(
                NET6_REFUSED));

        ledger.beyondAtMost("CidrInet6NetworkFormat.STANDARD.readCidrInet6Network",
                () -> sink = NET6_STANDARD.readCidrInet6Network(NET6), value, 32);
        ledger.beyondAtMost("CidrInet6NetworkFormat.STANDARD.tryReadCidrInet6Network",
                () -> sink = NET6_STANDARD.tryReadCidrInet6Network(NET6), value, 48);
        ledger.none("CidrInet6NetworkFormat.STANDARD.isValid", () -> sink = NET6_STANDARD.isValid(NET6));
        ledger.throwsAtMost("CidrInet6NetworkFormat.STANDARD.readCidrInet6Network refused", CidrSyntaxException.class,
                () -> sink = NET6_STANDARD.readCidrInet6Network(NET6_REFUSED), 2920);
        ledger.none("CidrInet6NetworkFormat.STANDARD.tryReadCidrInet6Network refused",
                () -> sink = NET6_STANDARD.tryReadCidrInet6Network(NET6_REFUSED));
        ledger.none("CidrInet6NetworkFormat.STANDARD.isValid refused", () -> sink = NET6_STANDARD.isValid(
                NET6_REFUSED));

        Runnable admitted = () -> sink = new CidrInet6Network(NET6_ADMITTED_PREFIX, 48);
        ledger.beyondAtMost("prefix+within+excluding format .readCidrInet6Network \"" + NET6_ADMITTED + "\"",
                () -> sink = NET6_CONFIGURED.readCidrInet6Network(NET6_ADMITTED), admitted, 32);
        ledger.beyondAtMost("prefix+within+excluding format .tryReadCidrInet6Network",
                () -> sink = NET6_CONFIGURED.tryReadCidrInet6Network(NET6_ADMITTED), admitted, 48);
        ledger.none("prefix+within+excluding format .isValid", () -> sink = NET6_CONFIGURED.isValid(NET6_ADMITTED));
        ledger.throwsAtMost("prefix+within+excluding format .readCidrInet6Network refused \"" + NET6_EXCLUDED + "\"",
                CidrConstraintException.class, () -> sink = NET6_CONFIGURED.readCidrInet6Network(NET6_EXCLUDED),
                2872);
        ledger.none("prefix+within+excluding format .tryReadCidrInet6Network refused",
                () -> sink = NET6_CONFIGURED.tryReadCidrInet6Network(NET6_EXCLUDED));
        ledger.none("prefix+within+excluding format .isValid refused", () -> sink = NET6_CONFIGURED.isValid(
                NET6_EXCLUDED));

        ledger.none("the same options read with functions that build nothing, .readValue",
                () -> sink = NET6_BOUND.readValue(NET6_ADMITTED, NET6_VALUE));
        ledger.none("the same, refused by an option, its refusal held", held(() -> sink = NET6_BOUND.readValue(
                NET6_EXCLUDED, NET6_VALUE)));
        ledger.none("the same, refused as text", held(() -> sink = NET6_BOUND.readValue(NET6_REFUSED, NET6_VALUE)));
        ledger.none("the same, of octets", () -> sink = NET6_BOUND.readValue(NET6_BYTES, 0, NET6_BYTES.length,
                NET6_VALUE));
        ledger.none("a validating read, .readValue", () -> sink = NET6_VALID.readValue(NET6, NET6_VALUE));
        ledger.none("the same, refused", held(() -> sink = NET6_VALID.readValue(NET6_REFUSED, NET6_VALUE)));
        ledger.none("CidrInet6Network.writeText to octets", () -> sink = CidrInet6Network.writeText(
                0x20010DB800000000L, 0, 32, DESTINATION, 0));
    }

    @Test
    void eui48() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("EUI-48");
        Runnable value = () -> sink = new byte[6];
        ledger.noneBeyond("MacAddressFormat.STANDARD.readBytes \"" + MAC + "\"", () -> sink = EUI48_FORMAT.readBytes(
                MAC), value);
        ledger.noneBeyond("MacAddressFormat.STANDARD.readBytes ranged", () -> sink = EUI48_FORMAT.readBytes(
                MAC_IN_BUFFER, MAC_FROM, MAC_TO), value);
        ledger.noneBeyond("MacAddressFormat.STANDARD.readBytes StringBuilder", () -> sink = EUI48_FORMAT.readBytes(
                MAC_BUILDER), value);
        ledger.beyondAtMost("MacAddressFormat.STANDARD.tryReadBytes", () -> sink = EUI48_FORMAT.tryReadBytes(MAC),
                value, 16);
        ledger.beyondAtMost("MacAddressFormat.STANDARD.tryReadBytes ranged", () -> sink = EUI48_FORMAT.tryReadBytes(
                MAC_IN_BUFFER, MAC_FROM, MAC_TO), value, 16);
        ledger.none("MacAddressFormat.STANDARD.isValid", () -> sink = EUI48_FORMAT.isValid(MAC));
        ledger.none("MacAddressFormat.STANDARD.isValid ranged", () -> sink = EUI48_FORMAT.isValid(MAC_IN_BUFFER,
                MAC_FROM, MAC_TO));
        ledger.throwsAtMost("MacAddressFormat.STANDARD.readBytes refused \"" + MAC_REFUSED + "\"",
                MacAddressSyntaxException.class, () -> sink = EUI48_FORMAT.readBytes(MAC_REFUSED), 2904);
        ledger.none("MacAddressFormat.STANDARD.tryReadBytes refused", () -> sink = EUI48_FORMAT.tryReadBytes(
                MAC_REFUSED));
        ledger.none("MacAddressFormat.STANDARD.isValid refused", () -> sink = EUI48_FORMAT.isValid(MAC_REFUSED));

        ledger.none("an EUI-48 format read with functions that build nothing, .readValue",
                () -> sink = MAC_BOUND.readValue(MAC, MAC_VALUE));
        ledger.none("the same, refused, its refusal held", held(() -> sink = MAC_BOUND.readValue(MAC_REFUSED,
                MAC_VALUE)));
        ledger.none("the same, of octets", () -> sink = MAC_BOUND.readValue(MAC_BYTES, MAC_FROM, MAC_TO, MAC_VALUE));
        ledger.none("a validating read, .readValue", () -> sink = MAC_VALID.readValue(MAC, MAC_VALUE));
        ledger.none("the same, refused", held(() -> sink = MAC_VALID.readValue(MAC_REFUSED, MAC_VALUE)));
        ledger.none("MacAddressFormat.STANDARD.write to octets", () -> sink = EUI48_FORMAT.write(DESTINATION, 0,
                0x00005E005301L));
    }

    @Test
    void eui64() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("EUI-64");
        Runnable value = () -> sink = new byte[8];
        ledger.noneBeyond("the EUI-64 format's readBytes \"" + EUI64 + "\"", () -> sink = EUI64_FORMAT.readBytes(
                EUI64), value);
        ledger.noneBeyond("the EUI-64 format's readBytes ranged", () -> sink = EUI64_FORMAT.readBytes(EUI64_IN_BUFFER,
                EUI64_FROM, EUI64_TO), value);
        ledger.noneBeyond("the EUI-64 format's readBytes StringBuilder", () -> sink = EUI64_FORMAT.readBytes(
                EUI64_BUILDER), value);
        ledger.beyondAtMost("the EUI-64 format's tryReadBytes", () -> sink = EUI64_FORMAT.tryReadBytes(EUI64), value,
                16);
        ledger.beyondAtMost("the EUI-64 format's tryReadBytes ranged", () -> sink = EUI64_FORMAT.tryReadBytes(
                EUI64_IN_BUFFER, EUI64_FROM, EUI64_TO), value, 16);
        ledger.none("the EUI-64 format's isValid", () -> sink = EUI64_FORMAT.isValid(EUI64));
        ledger.none("the EUI-64 format's isValid ranged", () -> sink = EUI64_FORMAT.isValid(EUI64_IN_BUFFER,
                EUI64_FROM, EUI64_TO));
        ledger.throwsAtMost("the EUI-64 format's readBytes refused \"" + EUI64_REFUSED + "\"",
                MacAddressSyntaxException.class, () -> sink = EUI64_FORMAT.readBytes(EUI64_REFUSED), 2904);
        ledger.none("the EUI-64 format's tryReadBytes refused", () -> sink = EUI64_FORMAT.tryReadBytes(
                EUI64_REFUSED));
        ledger.none("the EUI-64 format's isValid refused", () -> sink = EUI64_FORMAT.isValid(EUI64_REFUSED));

        ledger.none("an EUI-64 format read with functions that build nothing, .readValue",
                () -> sink = EUI64_BOUND.readValue(EUI64, MAC_VALUE));
        ledger.none("the same, of octets", () -> sink = EUI64_BOUND.readValue(EUI64_BYTES, EUI64_FROM, EUI64_TO,
                MAC_VALUE));
        ledger.none("the EUI-64 format's write to octets", () -> sink = EUI64_FORMAT.write(DESTINATION, 0,
                0x02005E1000000001L));
    }
}
