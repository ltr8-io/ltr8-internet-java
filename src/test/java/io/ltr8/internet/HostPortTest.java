package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.internet.HostPortConstraintException.Constraint;
import io.ltr8.internet.HostPortSyntaxException.Reason;
import java.net.Inet6Address;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/** {@link HostPort} and {@link HostPortFormat}: the host language, the port, each refusal and each option. */
class HostPortTest {

    /** A host name of 255 octets, each label within 63: refused as too long, an index naming nothing. */
    private static final String LONG_NAME = ("a".repeat(63) + ".").repeat(4) + "abc";

    @Test
    void aHostAndPortIsReadToItsHostAndNumber() {
        HostPort read = HostPortFormat.STANDARD.readHostPort("example.com:8080");
        assertEquals(HostNameFormat.STANDARD.readHostName("example.com"), read.host());
        assertEquals(OptionalInt.of(8080), read.port());
        assertEquals("example.com:8080", read.text());
        assertEquals(OptionalInt.empty(), HostPortFormat.STANDARD.readHostPort("example.com").port());
        assertEquals(HostPort.of(HostFormat.STANDARD.readHost("192.0.2.1"), 80),
                HostPortFormat.STANDARD.readHostPort("192.0.2.1:80"));
        HostPort v6 = HostPortFormat.STANDARD.readHostPort("[2001:DB8:0::1]:443");
        assertInstanceOf(Inet6Address.class, ((Host.Address) v6.host()).address());
        assertEquals("[2001:db8::1]:443", v6.text());
        assertEquals("[::1]", HostPortFormat.STANDARD.readHostPort("[::1]").toString());
        assertEquals("[::ffff:192.0.2.1]:1", HostPortFormat.STANDARD.readHostPort("[::ffff:192.0.2.1]:1").text());
    }

    @Test
    void aHostIsEqualAsHostEquatesIt() {
        assertEquals(HostPortFormat.STANDARD.readHostPort("B\u00FCcher.example:80"),
                HostPortFormat.STANDARD.readHostPort("xn--bcher-kva.example:80"));
        assertEquals("b\u00FCcher.example:80", HostPortFormat.STANDARD.readHostPort("xn--bcher-kva.EXAMPLE:80").text());
        assertEquals(HostPortFormat.STANDARD.readHostPort("[0:0:0:0:0:0:0:1]:5"),
                HostPortFormat.STANDARD.readHostPort("[::1]:5"));
        assertFalse(HostPortFormat.STANDARD.readHostPort("[::ffff:127.0.0.1]")
                .equals(HostPortFormat.STANDARD.readHostPort("127.0.0.1")));
        assertFalse(HostPortFormat.STANDARD.readHostPort("example.com:80")
                .equals(HostPortFormat.STANDARD.readHostPort("example.com")));
    }

    @Test
    void anEmptyPortIsNoPort() {
        assertEquals(HostPortFormat.STANDARD.readHostPort("example.com"),
                HostPortFormat.STANDARD.readHostPort("example.com:"));
        assertEquals(HostPortFormat.STANDARD.readHostPort("[::1]"), HostPortFormat.STANDARD.readHostPort("[::1]:"));
        assertEquals("example.com", HostPortFormat.STANDARD.readHostPort("example.com:").text());
    }

    @Test
    void aPortIsZeroTo65535AndLeadingZerosReadAsTheNumber() {
        assertEquals(OptionalInt.of(80), HostPortFormat.STANDARD.readHostPort("example.com:0080").port());
        assertEquals(OptionalInt.of(0), HostPortFormat.STANDARD.readHostPort("example.com:0").port());
        assertEquals(OptionalInt.of(65535), HostPortFormat.STANDARD.readHostPort("example.com:65535").port());
        assertEquals(OptionalInt.of(65535), HostPortFormat.STANDARD.readHostPort("example.com:0000000000000065535").port());
        assertEquals(HostPortFormat.STANDARD.readHostPort("a.example:80"),
                HostPortFormat.STANDARD.readHostPort("a.example:000080"));
        assertRefused("example.com:65536", Reason.PORT_RANGE, 12);
        assertRefused("example.com:99999999999999999999", Reason.PORT_RANGE, 12);
        assertThrows(IllegalArgumentException.class,
                () -> HostPort.of(HostNameFormat.STANDARD.readHostName("a.example"), 65536));
        assertThrows(IllegalArgumentException.class, () -> new HostPort(HostNameFormat.STANDARD.readHostName("a.example"),
                OptionalInt.of(-1)));
    }

    @Test
    void eachRefusalNamesItsReasonAndIndex() {
        assertRefused("::1", Reason.UNBRACKETED_IPV6, 1);
        assertRefused("2001:db8::1:443", Reason.UNBRACKETED_IPV6, 8);
        assertRefused("fe80::1%eth0", Reason.UNBRACKETED_IPV6, 5);
        assertRefused("example.com:80:90", Reason.UNBRACKETED_IPV6, 14);
        assertRefused("[::1", Reason.UNCLOSED_IP_LITERAL, 0);
        assertRefused("[::1]x", Reason.AFTER_IP_LITERAL, 5);
        assertRefused("[::1]]:80", Reason.AFTER_IP_LITERAL, 5);
        assertRefused("[zz]x", Reason.AFTER_IP_LITERAL, 4);
        assertRefused("example.com:8a", Reason.PORT, 13);
        assertRefused("example.com: 80", Reason.PORT, 12);
        assertRefused("example.com:+80", Reason.PORT, 12);
        assertRefused("example.com:99999x", Reason.PORT, 17);
        assertRefused("example.com:\u0663", Reason.PORT, 12);
        assertRefused("[::1]:x", Reason.PORT, 6);
    }

    @Test
    void aHostIsRefusedAsHostRefusesIt() {
        for (String text : List.of(":8080", "", "exa mple.com:1", "300.1.1.1:80", "example.com.:80", "[v1.x]:80",
                "[fe80::1%25eth0]:80", "[]", "[192.0.2.1]", "-a.example", "a_b:x", "[::1%eth0]", "B\u00DCCHER.de")) {
            HostPortSyntaxException e = assertThrows(HostPortSyntaxException.class,
                    () -> HostPortFormat.STANDARD.readHostPort(text), text);
            assertEquals(Reason.HOST, e.reason(), text);
            HostSyntaxException cause = assertInstanceOf(HostSyntaxException.class, e.getCause(), text);
            int colon = text.startsWith("[") ? text.indexOf(':', text.indexOf(']')) : text.lastIndexOf(':');
            String host = colon < 0 ? text : text.substring(0, colon);
            HostSyntaxException direct = assertThrows(HostSyntaxException.class,
                    () -> HostFormat.STANDARD.readHost(host), text);
            assertEquals(direct.reason(), cause.reason(), text);
            assertEquals(direct.index(), cause.index(), text);
            assertEquals(direct.index(), e.index(), text);
            assertEquals(e.detail(), HostPortSyntaxException.detail(text, 0, text.length(), Reason.HOST, e.index(),
                    Optional.of(cause.reason())));
        }
        assertEquals(HostSyntaxException.Reason.EMPTY, ((HostSyntaxException) assertThrows(
                HostPortSyntaxException.class, () -> HostPortFormat.STANDARD.readHostPort(":8080")).getCause()).reason());
        assertEquals(HostSyntaxException.Reason.NOT_IPV6, ((HostSyntaxException) assertThrows(
                HostPortSyntaxException.class, () -> HostPortFormat.STANDARD.readHostPort("[v1.x]")).getCause()).reason());
    }

    @Test
    void aNameTooLongIsHostTooLongWithNoIndexAndTheHostsRefusalItsCause() {
        for (String text : List.of(LONG_NAME, LONG_NAME + ":1", LONG_NAME + ":")) {
            assertRefused(text, Reason.HOST_TOO_LONG, -1);
            HostPortSyntaxException e = assertThrows(HostPortSyntaxException.class,
                    () -> HostPortFormat.STANDARD.readHostPort(text), text);
            HostSyntaxException cause = assertInstanceOf(HostSyntaxException.class, e.getCause(), text);
            assertEquals(HostSyntaxException.Reason.NAME_TOO_LONG, cause.reason(), text);
            assertEquals(e.detail(), HostPortSyntaxException.detail(text, 0, text.length(), Reason.HOST_TOO_LONG, -1,
                    Optional.of(HostSyntaxException.Reason.NAME_TOO_LONG)));
        }
        assertRefused(LONG_NAME + ":x", Reason.HOST_TOO_LONG, -1);
        String longest = ("a".repeat(63) + ".").repeat(3) + "a".repeat(61);
        assertEquals(longest + ":1", HostPortFormat.STANDARD.readHostPort(longest + ":1").text());
        assertRefused(longest + "a:1", Reason.HOST_TOO_LONG, -1);
    }

    @Test
    void theDelimitersAreJudgedBeforeTheHostAndTheHostBeforeThePort() {
        assertRefused("a_b:1:2", Reason.UNBRACKETED_IPV6, 5);
        assertRefused("[v1.x]x", Reason.AFTER_IP_LITERAL, 6);
        assertRefused("a_b:x", Reason.HOST, 1);
        assertRefused("example.com:99999x", Reason.PORT, 17);
    }

    @Test
    void theDetailNamesTheFixAndIsRecoveredFromTheReasonAndIndex() {
        HostPortSyntaxException e = assertThrows(HostPortSyntaxException.class,
                () -> HostPortFormat.STANDARD.readHostPort("::1"));
        assertTrue(e.detail().contains("brackets"), e.detail());
        assertEquals("the text " + e.detail(), e.getMessage());
        e = assertThrows(HostPortSyntaxException.class, () -> HostPortFormat.STANDARD.readHostPort("example.com.:80"));
        assertEquals("has a host that ends with a dot, and a host name carries no trailing dot -- write it without "
                + "the dot, refused at index 11", e.detail());
        assertEquals("has no host",
                assertThrows(HostPortSyntaxException.class, () -> HostPortFormat.STANDARD.readHostPort(":80")).detail());
        for (String text : List.of("[::1", "[::1]x", "::1", "a:8a", "a:70000", "[v1.x]")) {
            HostPortSyntaxException refused = assertThrows(HostPortSyntaxException.class,
                    () -> HostPortFormat.STANDARD.readHostPort(text));
            Optional<HostSyntaxException.Reason> host = refused.getCause() instanceof HostSyntaxException cause
                    ? Optional.of(cause.reason()) : Optional.empty();
            assertEquals(refused.detail(), HostPortSyntaxException.detail(new StringBuilder(text), 0, text.length(),
                    refused.reason(), refused.index(), host), text);
        }
        assertThrows(IllegalArgumentException.class, () -> HostPortSyntaxException.detail("a:8a", 0, 4, Reason.PORT,
                2, Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> HostPortSyntaxException.detail("a:80", 0, 4, Reason.PORT,
                3, Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> HostPortSyntaxException.detail("a:8a", 0, 4, Reason.PORT,
                2, Optional.of(HostSyntaxException.Reason.EMPTY)), "a host's reason for a reason not the host's");
        assertThrows(IllegalArgumentException.class, () -> HostPortSyntaxException.detail("a_b:1", 0, 5, Reason.HOST,
                1, Optional.empty()), "no host's reason for HOST");
        assertThrows(NullPointerException.class, () -> HostPortSyntaxException.detail("a_b:1", 0, 5, Reason.HOST,
                1, null));
    }

    private static String refused(HostPortFormat format, String text) {
        HostPortSyntaxException e = assertThrows(HostPortSyntaxException.class, () -> format.readHostPort(text), text);
        return e.reason() + " at " + e.index() + (e.getCause() instanceof HostSyntaxException cause
                ? " of " + cause.reason() + " at " + cause.index() : "");
    }

    /** {@code refuseIdn} refuses the host as a name under it, and its cause is the host's own refusal. */
    @Test
    void refuseIdnRefusesTheHostAndItsCauseIsTheNamesRefusal() {
        HostPortFormat ascii = HostPortFormat.builder().refuseIdn(true).build();
        assertEquals("HOST at 0 of INTERNATIONALIZED_LABEL at 0", refused(ascii, "b\u00FCcher.example:80"));
        assertEquals("HOST at 0 of INTERNATIONALIZED_LABEL at 0", refused(ascii, "xn--bcher-kva.example"));
        assertEquals("HOST at 4 of INTERNATIONALIZED_LABEL at 4", refused(ascii, "www.XN--BCHER-KVA.example:x"));
        assertEquals("HOST at 0 of INTERNATIONALIZED_LABEL at 0", refused(ascii, "bu\u0308cher.example"));
        assertEquals("HOST at 0 of NOT_NFC at 0", refused(HostPortFormat.STANDARD, "bu\u0308cher.example"));
        assertEquals("UNBRACKETED_IPV6 at 16", refused(ascii, "b\u00FCcher.example:1:2"));
        assertEquals("HOST at 1 of LABEL_CHARACTER at 1", refused(ascii, "a_b.b\u00FCcher.example"));
        assertEquals(HostPortFormat.STANDARD.readHostPort("example.com:80"), ascii.readHostPort("example.com:80"));
        assertEquals(HostPortFormat.STANDARD.readHostPort("[::1]:80"), ascii.readHostPort("[::1]:80"));
        assertEquals(HostPortFormat.STANDARD.readHostPort("192.0.2.1"), ascii.readHostPort("192.0.2.1"));
        HostSyntaxException cause = assertInstanceOf(HostSyntaxException.class, assertThrows(
                HostPortSyntaxException.class, () -> ascii.readHostPort("<a.b\u00FCcher:1>", 1, 11)).getCause());
        assertEquals(HostSyntaxException.Reason.INTERNATIONALIZED_LABEL, cause.reason());
        assertEquals(3, cause.index());
        Optional<HostSyntaxException.Reason> il = Optional.of(HostSyntaxException.Reason.INTERNATIONALIZED_LABEL);
        String detail = HostPortSyntaxException.detail("a.b\u00FCcher:1", 0, 10, Reason.HOST, 2, il);
        assertTrue(detail.contains("internationalized"), detail);
        assertThrows(IllegalArgumentException.class, () -> HostPortSyntaxException.detail("a.b\u00FCcher:1", 0, 10,
                Reason.HOST, 2, Optional.of(HostSyntaxException.Reason.NOT_NFC)));
        assertTrue(HostPortSyntaxException.detail("bu\u0308cher.example", 0, 15, Reason.HOST, 0,
                Optional.of(HostSyntaxException.Reason.NOT_NFC)).contains("Normalization"));
        assertTrue(HostPortSyntaxException.detail("bu\u0308cher.example", 0, 15, Reason.HOST, 0, il)
                .contains("internationalized"));
    }

    /** {@code refuseNoPort} refuses after the host and before the port's characters, at the text's end. */
    @Test
    void refuseNoPortRefusesAnAbsentPortAtTheTextsEnd() {
        HostPortFormat ported = HostPortFormat.builder().refuseNoPort(true).build();
        for (String text : List.of("example.com", "example.com:", "[::1]", "[::1]:", "192.0.2.1:")) {
            assertEquals("MISSING_PORT at " + text.length(), refused(ported, text));
        }
        assertEquals("PORT at 12", refused(ported, "example.com:x"));
        assertEquals("HOST at 2 of EMPTY_LABEL at 2", refused(ported, "a..b"));
        assertEquals("AFTER_IP_LITERAL at 5", refused(ported, "[::1]x"));
        assertEquals("MISSING_PORT at 12", refused(ported, "<example.com>", 1, 12));
        assertEquals(OptionalInt.of(0), ported.readHostPort("example.com:0").port());
        assertTrue(HostPortSyntaxException.detail("example.com", 0, 11, Reason.MISSING_PORT, 11, Optional.empty())
                .contains("port"));
        HostPortFormat both = HostPortFormat.builder().refuseIdn(true).refuseNoPort(true).build();
        assertEquals("HOST at 0 of INTERNATIONALIZED_LABEL at 0", refused(both, "b\u00FCcher.example"));
        assertEquals("MISSING_PORT at 11", refused(both, "example.com"));
        HostPortFormat bound = HostPortFormat.builder().refuseNoPort(true).minPort(1024).build();
        assertEquals("MISSING_PORT at 11", refused(bound, "example.com"));
        assertEquals(Constraint.MIN_PORT, assertThrows(HostPortConstraintException.class,
                () -> bound.readHostPort("example.com:80")).constraint());
        assertEquals(OptionalInt.empty(), HostPortFormat.builder().minPort(1024).build().readHostPort("example.com")
                .port(), "a port bound admits a value with no port");
    }

    private static String refused(HostPortFormat format, String text, int from, int to) {
        HostPortSyntaxException e = assertThrows(HostPortSyntaxException.class,
                () -> format.readHostPort(text, from, to), text);
        return e.reason() + " at " + e.index();
    }

    @Test
    void aPortBoundRefusesAsAConstraintAfterTheRead() {
        HostPortFormat bounded = HostPortFormat.builder().refuseIdn(true).minPort(1024).maxPort(2048).build();
        assertEquals(Constraint.MIN_PORT, assertThrows(HostPortConstraintException.class,
                () -> bounded.readHostPort("a.example:80")).constraint());
        assertEquals(Constraint.MAX_PORT, assertThrows(HostPortConstraintException.class,
                () -> bounded.readHostPort("a.example:3000")).constraint());
        assertEquals("HOST at 0 of INTERNATIONALIZED_LABEL at 0", refused(bounded, "b\u00FCcher.example:80"));
        assertEquals(OptionalInt.of(1024), bounded.readHostPort("a.example:1024").port());
        assertEquals(OptionalInt.of(2048), bounded.readHostPort("[::1]:2048").port());
        assertEquals(OptionalInt.empty(), bounded.readHostPort("a.example").port());
        assertFalse(bounded.isValid("a.example:80"));
        assertEquals(Optional.empty(), bounded.tryReadHostPort("a.example:3000"));
        assertFalse(bounded.isWritable(HostPortFormat.STANDARD.readHostPort("a.example:3000")));
        assertTrue(bounded.isWritable(HostPortFormat.STANDARD.readHostPort("a.example:1500")));
        assertEquals(OptionalInt.of(1024), bounded.minPort());
        assertEquals(OptionalInt.of(2048), bounded.maxPort());
        assertTrue(bounded.refuseIdn());
        assertFalse(bounded.refuseNoPort());
        assertFalse(HostPortFormat.STANDARD.refuseIdn() || HostPortFormat.STANDARD.refuseNoPort());
        assertEquals(OptionalInt.empty(), HostPortFormat.STANDARD.minPort());
        assertTrue(assertThrows(HostPortSyntaxException.class, () -> bounded.readHostPort("a.example:x"))
                .getMessage().contains("port"));
    }

    @Test
    void buildRefusesABoundOutsideThePortsOrInverted() {
        assertTrue(assertThrows(IllegalArgumentException.class, () -> HostPortFormat.builder().minPort(-1).build())
                .getMessage().startsWith("minPort -1"));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> HostPortFormat.builder().maxPort(65536).build())
                .getMessage().startsWith("maxPort 65536"));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> HostPortFormat.builder().minPort(2).maxPort(1)
                .build()).getMessage().startsWith("minPort 2"));
        assertEquals(OptionalInt.of(7), HostPortFormat.builder().minPort(7).maxPort(7).build()
                .readHostPort("a.example:7").port());
    }

    @Test
    void theCallersFunctionsReceiveTheHostOnceAndThePort() {
        List<String> calls = new ArrayList<>();
        HostPortValue<String> value = new HostPortValue<>() {
            @Override
            public String name(CharSequence text, int from, int to, boolean idn, int port) {
                return "name " + text.subSequence(from, to) + " " + idn + " " + port;
            }

            @Override
            public String ipv4(int address, int port) {
                return "ipv4 " + Integer.toHexString(address) + " " + port;
            }

            @Override
            public String ipv6(long high, long low, int port) {
                return "ipv6 " + Long.toHexString(high) + " " + Long.toHexString(low) + " " + port;
            }
        };
        RuntimeException answered = new RuntimeException();
        HostPortFormat.ReadRefusal refusal = new HostPortFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, HostPortFormat format, Reason reason,
                    int index, Optional<HostSyntaxException.Reason> host) {
                calls.add(text.subSequence(from, to) + " " + reason + " " + index);
                return answered;
            }

            @Override
            public RuntimeException bound(CharSequence text, int from, int to, HostPortFormat format,
                    Constraint constraint, int port, int bound) {
                return new RuntimeException("bound " + constraint + " " + text.subSequence(from, to) + " " + port + " "
                        + bound);
            }
        };
        HostPortFormat format = HostPortFormat.builder().readRefusal(refusal).build();
        assertEquals("name xn--bcher-kva.example true 8080", format.readValue("xn--bcher-kva.example:8080", value));
        assertEquals("name a.example false -1", format.readValue("a.example:", value));
        assertEquals("ipv4 c0000201 -1", format.readValue("192.0.2.1", value));
        assertEquals("ipv6 20010db800000000 1 443", format.readValue("[2001:db8::1]:443", value));
        assertEquals("name a.example false 9", format.readValue("<a.example:9>", 1, 12, value));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.readValue("<a.example:9x>", 1, 13,
                value)));
        assertEquals(List.of("a.example:9x PORT 12"), calls);

        byte[] octets = "[b\u00FCcher.example:8x]".getBytes(StandardCharsets.UTF_8);
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.readValue(octets, 1,
                octets.length - 1, value)));
        assertEquals("b\u00C3\u00BCcher.example:8x PORT 18", calls.get(1));
        byte[] good = "b\u00FCcher.example:80".getBytes(StandardCharsets.UTF_8);
        assertEquals("name b\u00C3\u00BCcher.example true 80", format.readValue(good, 0, good.length, value));
        assertEquals(HostPortFormat.STANDARD.readHostPort("b\u00FCcher.example:80"),
                HostPortFormat.STANDARD.readHostPort(good, 0, good.length));

        assertEquals("bound MIN_PORT [::1]:99 99 100", assertThrows(RuntimeException.class,
                () -> HostPortFormat.builder().minPort(100).readRefusal(refusal).build().readValue("[::1]:99", value))
                .getMessage());
    }

    @Test
    void theLibrarysValueFunctionCalledDirectlyJudgesItsRangeAgain() {
        HostPortValue<HostPort> value = HostPort.value();
        assertEquals(HostPortFormat.STANDARD.readHostPort("a.example:5"), value.name("a.example", 0, 9, false, 5));
        assertThrows(IllegalArgumentException.class, () -> value.name("a..example", 0, 10, false, 5));
        assertThrows(IllegalArgumentException.class, () -> value.name("a.example", 0, 9, true, 5));
        assertThrows(IllegalArgumentException.class, () -> value.ipv4(1, -2));
        assertEquals(HostPortFormat.STANDARD.readHostPort("[::1]"), value.ipv6(0, 1, -1));
    }

    /** An equal function in the library's place is handed a range it cannot trust, and judges it again. */
    @Test
    void aParseJudgesTheHostOnce() {
        int[] reads = new int[1];
        CharSequence counted = new MailboxCharSequenceTest.Counted("a.example:5", reads);
        assertTrue(HostPortFormat.STANDARD.isValid(counted));
        int once = reads[0];
        reads[0] = 0;
        HostPort hostPort = HostPortFormat.STANDARD.readHostPort(counted);
        assertEquals(once, reads[0]);
        HostPortValue<HostPort> library = HostPort.value();
        HostPortValue<HostPort> equal = new HostPortValue<>() {
            @Override
            public HostPort name(CharSequence text, int from, int to, boolean idn, int port) {
                return library.name(text, from, to, idn, port);
            }

            @Override
            public HostPort ipv4(int address, int port) {
                return library.ipv4(address, port);
            }

            @Override
            public HostPort ipv6(long high, long low, int port) {
                return library.ipv6(high, low, port);
            }
        };
        reads[0] = 0;
        assertEquals(hostPort, HostPortFormat.STANDARD.readValue(counted, equal));
        assertTrue(reads[0] > once);
    }

    @Test
    void theNonThrowingFormsAnswerWithoutAnException() {
        assertTrue(HostPortFormat.STANDARD.isValid("example.com:443"));
        assertFalse(HostPortFormat.STANDARD.isValid("::1"));
        assertEquals(Optional.of(HostPortFormat.STANDARD.readHostPort("[::1]:1")),
                HostPortFormat.STANDARD.tryReadHostPort("[::1]:1"));
        assertEquals(Optional.empty(), HostPortFormat.STANDARD.tryReadHostPort("[::1"));
        assertTrue(HostPortFormat.STANDARD.isValid("x[a.example:1]", 2, 13));
        assertEquals(Optional.of(HostPortFormat.STANDARD.readHostPort("a.example:1")),
                HostPortFormat.STANDARD.tryReadHostPort("x[a.example:1]", 2, 13));
        assertEquals(HostPortFormat.STANDARD.readHostPort("a.example:1"),
                HostPortFormat.STANDARD.readHostPort("x[a.example:1]", 2, 13));
    }

    /** The packed judgement {@link HostPortFormat} reads a host by agrees with {@link HostFormat}'s reading. */
    @Test
    void hostGrammarsPackedJudgementIsHostsReading() {
        for (String text : List.of("example.com", "B\u00FCcher.example", "xn--bcher-kva.example", "-bad.com", "",
                "a..b", "example.com.", "1.2.3.4", "[::1]", "::1", "fe80::1%eth0", "300.1.1.1", "[::1", "[]",
                "[v1.x]", "[::1]x", "B\u00DCCHER.example", "ex%41mple.com", "1.2.3", "a." + "b".repeat(260))) {
            long judged = HostGrammar.judge(text, 0, text.length(), false);
            Optional<Host> host = HostFormat.STANDARD.tryReadHost(text);
            if (judged >= 0) {
                HostSyntaxException e = assertThrows(HostSyntaxException.class,
                        () -> HostFormat.STANDARD.readHost(text), text);
                assertEquals(e.reason(), HostName.REASONS[HostName.reason(judged)], text);
                assertEquals(e.index(), HostName.index(judged), text);
            } else if (judged == HostGrammar.IPV6_ADDRESS) {
                assertInstanceOf(Inet6Address.class, ((Host.Address) host.orElseThrow()).address(), text);
            } else if (HostGrammar.isIpv4(judged)) {
                assertEquals(host.orElseThrow(), HostValues.HOST.ipv4((int) judged), text);
            } else {
                assertEquals(judged == HostName.IDN, ((HostName) host.orElseThrow()).isIdn(), text);
            }
        }
    }

    @Test
    void nullIsRefusedAtEntry() {
        assertThrows(NullPointerException.class, () -> HostPortFormat.STANDARD.readHostPort(null));
        assertThrows(NullPointerException.class, () -> HostPort.of(null, 1));
        assertThrows(NullPointerException.class,
                () -> new HostPort(HostNameFormat.STANDARD.readHostName("a.example"), null));
        assertThrows(NullPointerException.class, () -> HostPortFormat.STANDARD.readValue("a.example:1", null));
        assertThrows(NullPointerException.class, () -> HostPortFormat.builder().readRefusal(null));
        assertFalse(HostPortFormat.STANDARD.isWritable((HostPort) null), "isWritable answers false for null");
        assertFalse(HostPortFormat.STANDARD.isWritable((CharSequence) null), "isWritable answers false for null");
    }

    private static void assertRefused(String text, Reason reason, int index) {
        HostPortSyntaxException e = assertThrows(HostPortSyntaxException.class,
                () -> HostPortFormat.STANDARD.readHostPort(text), text);
        assertEquals(reason, e.reason(), text);
        assertEquals(index, e.index(), text);
        assertFalse(HostPortFormat.STANDARD.isValid(text), text);
        assertEquals(Optional.empty(), HostPortFormat.STANDARD.tryReadHostPort(text), text);
        List<Object> refused = new ArrayList<>();
        HostPortFormat recording = HostPortFormat.builder().readRefusal(new HostPortFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence t, int from, int to, HostPortFormat format, Reason r, int i,
                    Optional<HostSyntaxException.Reason> h) {
                refused.add(r);
                refused.add(i);
                return new IllegalStateException();
            }

            @Override
            public RuntimeException bound(CharSequence t, int from, int to, HostPortFormat format,
                    Constraint constraint, int port, int bound) {
                throw new AssertionError("refused for " + constraint);
            }
        }).build();
        assertThrows(IllegalStateException.class, () -> recording.readHostPort(text), text);
        assertEquals(List.of(reason, index), refused, text);
    }
}
