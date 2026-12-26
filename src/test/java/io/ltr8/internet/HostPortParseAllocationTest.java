package io.ltr8.internet;

import static io.ltr8.internet.AllocationProbe.sink;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What a format's read of a host and port allocates: on success, beyond the value it returns; on a refusal, by the
 * throwing form and by the forms that do not throw. The README's table states these figures, and this test holds each.
 */
class HostPortParseAllocationTest {

    private static final String NAME = "example.com:8080";
    private static final String IPV6 = "[2001:db8::1]:443";
    private static final String REFUSED = "example.com:8a";
    private static final String HOST_REFUSED = "exa mple.com:80";
    private static final String LITERAL_REFUSED = "[v1.x]:80";
    private static final byte[] BYTES = NAME.getBytes(StandardCharsets.US_ASCII);
    private static final HostPortValue<Boolean> VALID = new HostPortValue<>() {
        @Override
        public Boolean name(CharSequence text, int from, int to, boolean idn, int port) {
            return Boolean.TRUE;
        }

        @Override
        public Boolean ipv4(int address, int port) {
            return Boolean.TRUE;
        }

        @Override
        public Boolean ipv6(long high, long low, int port) {
            return Boolean.TRUE;
        }
    };
    private static final HostPortFormat BOUNDED = HostPortFormat.builder().allowIdn(false).allowNoPort(false)
            .minPort(1024).build();

    @BeforeAll
    static void measurable() {
        assumeTrue(AllocationProbe.supported(), "needs HotSpot's per-thread allocation counter");
    }

    @BeforeAll
    static void theValueIsBuiltAsTheParseBuildsIt() {
        assertEquals(HostPortFormat.STANDARD.readHostPort(NAME), name());
        assertEquals(HostPortFormat.STANDARD.readHostPort(IPV6), ipv6());
    }

    private static HostPort name() {
        return HostPort.build(HostName.build(NAME, 0, 11, false), 8080);
    }

    private static HostPort ipv6() {
        return HostPort.build(HostValues.HOST.ipv6(0x20010db800000000L, 1), 443);
    }

    @Test
    void hostPort() {
        HostPortFormat format = HostPortFormat.STANDARD;
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("HostPortFormat");
        ledger.noneBeyond("readHostPort \"" + NAME + "\"", () -> sink = format.readHostPort(NAME), () -> sink = name());
        ledger.noneBeyond("readHostPort \"" + IPV6 + "\"", () -> sink = format.readHostPort(IPV6), () -> sink = ipv6());
        ledger.beyondAtMost("tryReadHostPort \"" + NAME + "\"", () -> sink = format.tryReadHostPort(NAME),
                () -> sink = name(), 16);
        ledger.beyondAtMost("tryReadHostPort \"" + IPV6 + "\"", () -> sink = format.tryReadHostPort(IPV6),
                () -> sink = ipv6(), 16);
        ledger.none("isValid \"" + NAME + "\"", () -> sink = format.isValid(NAME));
        ledger.none("isValid \"" + IPV6 + "\"", () -> sink = format.isValid(IPV6));
        ledger.throwsAtMost("readHostPort refused \"" + REFUSED + "\"", HostPortSyntaxException.class,
                () -> sink = format.readHostPort(REFUSED), 3016);
        ledger.throwsAtMost("readHostPort refused \"" + HOST_REFUSED + "\"", HostPortSyntaxException.class,
                () -> sink = format.readHostPort(HOST_REFUSED), 6488);
        ledger.none("tryReadHostPort refused \"" + REFUSED + "\"", () -> sink = format.tryReadHostPort(REFUSED));
        ledger.none("isValid refused \"" + HOST_REFUSED + "\"", () -> sink = format.isValid(HOST_REFUSED));
        ledger.none("isValid refused \"" + LITERAL_REFUSED + "\"", () -> sink = format.isValid(LITERAL_REFUSED));
        ledger.none("a bounded format's readValue of a Boolean", () -> sink = BOUNDED.readValue(NAME, VALID));
        ledger.none("the same, tryReadValue refused by an option \"" + IPV6 + "\"",
                () -> sink = BOUNDED.tryReadValue(IPV6, VALID));
        ledger.none("the same, refused by an option", () -> sink = BOUNDED.tryReadValue("a.example:80", VALID));
        ledger.none("the same, refused \"" + LITERAL_REFUSED + "\"",
                () -> sink = BOUNDED.tryReadValue(LITERAL_REFUSED, VALID));
        ledger.atMost("the same, readValue of octets", () -> sink = BOUNDED.readValue(BYTES, 0, BYTES.length, VALID),
                16);
    }
}
