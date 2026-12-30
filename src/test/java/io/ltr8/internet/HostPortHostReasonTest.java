package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.internet.HostPortConstraintException.Constraint;
import io.ltr8.internet.HostPortSyntaxException.Reason;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * A host and port's syntax refusal, of a read and of a write, is handed the host's reason: for {@link Reason#HOST} and
 * {@link Reason#HOST_TOO_LONG} the reason of the library's own refusal's cause, under the format's options, and for
 * every other reason nothing. The suite states no cause, so these hold it.
 */
class HostPortHostReasonTest {

    private static final String LONG_NAME = ("a".repeat(63) + ".").repeat(4) + "a";

    private static final HostPortFormat NO_IDN = HostPortFormat.builder().refuseIdn(true).build();
    private static final HostPortFormat NO_IDN_NO_PORT = HostPortFormat.builder().refuseIdn(true).refuseNoPort(true)
            .build();

    /** What a refusal was handed, the format and the text set aside. */
    private record Handed(Reason reason, int index, Optional<HostSyntaxException.Reason> host) {
    }

    private static final class Caught extends RuntimeException {
        final Handed handed;

        Caught(Handed handed) {
            super(null, null, false, false);
            this.handed = handed;
        }
    }

    private static final HostPortFormat.ReadRefusal READ = new HostPortFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, HostPortFormat format, Reason reason,
                int index, Optional<HostSyntaxException.Reason> host) {
            return new Caught(new Handed(reason, index, host));
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, HostPortFormat format,
                Constraint constraint, int port, int bound) {
            throw new AssertionError("a bound refused " + constraint);
        }
    };

    private static final HostPortFormat.WriteRefusal WRITE = new HostPortFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, HostPortFormat format, Reason reason, int index,
                Optional<HostSyntaxException.Reason> host) {
            return new Caught(new Handed(reason, index, host));
        }

        @Override
        public RuntimeException bound(CharSequence text, HostPortFormat format, Constraint constraint, int port,
                int bound) {
            throw new AssertionError("a bound refused " + constraint);
        }

        @Override
        public RuntimeException unwritable(HostPortFormat format, InternetTextException.Reason reason) {
            throw new AssertionError("unwritable " + reason);
        }
    };

    /** The format of the options of {@code options}, with the refusals that keep what they are handed. */
    private static HostPortFormat handing(HostPortFormat options) {
        return HostPortFormat.builder().refuseIdn(options.refuseIdn()).refuseNoPort(options.refuseNoPort())
                .readRefusal(READ).writeRefusal(WRITE).build();
    }

    /** What the library's own refusal says, as a refusal of the caller's is handed it. */
    private static Handed own(HostPortFormat format, String text) {
        HostPortSyntaxException e = assertThrows(HostPortSyntaxException.class, () -> format.readHostPort(text), text);
        Optional<HostSyntaxException.Reason> host = e.getCause() == null ? Optional.empty()
                : Optional.of(assertInstanceOf(HostSyntaxException.class, e.getCause(), text).reason());
        return new Handed(e.reason(), e.index(), host);
    }

    private static Handed caught(Runnable call) {
        return assertThrows(Caught.class, call::run).handed;
    }

    /** Every read of {@code text} and its write as a {@code String} hand what the library's own refusal carries. */
    private static Handed handedEverywhere(HostPortFormat format, String text) {
        Handed own = own(format, text);
        HostPortFormat handing = handing(format);
        assertEquals(own, caught(() -> handing.readHostPort(text)), text);
        String around = "<<" + text + ">";
        Handed ranged = caught(() -> handing.readHostPort(around, 2, 2 + text.length()));
        assertEquals(new Handed(own.reason(), own.index() < 0 ? -1 : own.index() + 2, own.host()), ranged, text);
        byte[] octets = text.getBytes(StandardCharsets.UTF_8);
        Handed ofOctets = caught(() -> handing.readHostPort(octets, 0, octets.length));
        assertEquals(own.reason(), ofOctets.reason(), text);
        assertEquals(own.host(), ofOctets.host(), text);
        assertEquals(own, caught(() -> handing.write(new StringBuilder(), text)), text);
        assertEquals(HostPortSyntaxException.detail(text, 0, text.length(), own.reason(), own.index(), own.host()),
                assertThrows(HostPortSyntaxException.class, () -> format.readHostPort(text)).detail(), text);
        return own;
    }

    @Test
    void eachKindOfHostFaultHandsTheHostsReasonTheLibrarysCauseCarries() {
        record Fault(HostPortFormat format, String text, Reason reason, HostSyntaxException.Reason host) {
        }
        List<Fault> faults = List.of(
                new Fault(HostPortFormat.STANDARD, "a..b:80", Reason.HOST, HostSyntaxException.Reason.EMPTY_LABEL),
                new Fault(HostPortFormat.STANDARD, "a_b:80", Reason.HOST, HostSyntaxException.Reason.LABEL_CHARACTER),
                new Fault(HostPortFormat.STANDARD, "a".repeat(64) + ".example:80", Reason.HOST,
                        HostSyntaxException.Reason.LABEL_TOO_LONG),
                new Fault(HostPortFormat.STANDARD, LONG_NAME + ":80", Reason.HOST_TOO_LONG,
                        HostSyntaxException.Reason.NAME_TOO_LONG),
                new Fault(NO_IDN, LONG_NAME + ":80", Reason.HOST_TOO_LONG, HostSyntaxException.Reason.NAME_TOO_LONG),
                new Fault(HostPortFormat.STANDARD, "xn--zz:80", Reason.HOST,
                        HostSyntaxException.Reason.NOT_AN_A_LABEL),
                new Fault(NO_IDN, "xn--zz:80", Reason.HOST, HostSyntaxException.Reason.INTERNATIONALIZED_LABEL),
                new Fault(NO_IDN, "b\u00FCcher.example:80", Reason.HOST,
                        HostSyntaxException.Reason.INTERNATIONALIZED_LABEL),
                new Fault(NO_IDN_NO_PORT, "a.b\u00FCcher", Reason.HOST,
                        HostSyntaxException.Reason.INTERNATIONALIZED_LABEL),
                new Fault(NO_IDN, "a_b.b\u00FCcher:80", Reason.HOST, HostSyntaxException.Reason.LABEL_CHARACTER),
                new Fault(HostPortFormat.STANDARD, "bu\u0308cher.example:80", Reason.HOST,
                        HostSyntaxException.Reason.NOT_NFC),
                new Fault(HostPortFormat.STANDARD, "[1::2::3]:80", Reason.HOST, HostSyntaxException.Reason.NOT_IPV6),
                new Fault(HostPortFormat.STANDARD, "[fe80::1%25eth0]:80", Reason.HOST,
                        HostSyntaxException.Reason.ZONE_IDENTIFIER),
                new Fault(NO_IDN, "[v1.x]:80", Reason.HOST, HostSyntaxException.Reason.NOT_IPV6),
                new Fault(HostPortFormat.STANDARD, ":80", Reason.HOST, HostSyntaxException.Reason.EMPTY));
        for (Fault fault : faults) {
            Handed handed = handedEverywhere(fault.format(), fault.text());
            assertEquals(fault.reason(), handed.reason(), fault.text());
            assertEquals(Optional.of(fault.host()), handed.host(), fault.text());
        }
    }

    /** The one index names the place of the host's fault, and the host's reason tells the two causes apart. */
    @Test
    void oneIndexTwoCausesTheOptionTellsWhich() {
        assertEquals(new Handed(Reason.HOST, 0, Optional.of(HostSyntaxException.Reason.NOT_AN_A_LABEL)),
                handedEverywhere(HostPortFormat.STANDARD, "xn--zz:80"));
        assertEquals(new Handed(Reason.HOST, 0, Optional.of(HostSyntaxException.Reason.INTERNATIONALIZED_LABEL)),
                handedEverywhere(NO_IDN, "xn--zz:80"));
    }

    @Test
    void aReasonThatIsNotTheHostsHandsNothing() {
        HostPortFormat noPort = HostPortFormat.builder().refuseNoPort(true).build();
        record NotHost(HostPortFormat format, String text, Reason reason) {
        }
        for (NotHost refused : List.of(new NotHost(HostPortFormat.STANDARD, "a.example:8a", Reason.PORT),
                new NotHost(NO_IDN, "a.example:8a", Reason.PORT),
                new NotHost(HostPortFormat.STANDARD, "a.example:70000", Reason.PORT_RANGE),
                new NotHost(noPort, "a.example", Reason.MISSING_PORT),
                new NotHost(NO_IDN_NO_PORT, "a.example:", Reason.MISSING_PORT),
                new NotHost(HostPortFormat.STANDARD, "[::1", Reason.UNCLOSED_IP_LITERAL),
                new NotHost(HostPortFormat.STANDARD, "[::1]x", Reason.AFTER_IP_LITERAL),
                new NotHost(NO_IDN, "b\u00FCcher.example:1:2", Reason.UNBRACKETED_IPV6))) {
            Handed handed = handedEverywhere(refused.format(), refused.text());
            assertEquals(refused.reason(), handed.reason(), refused.text());
            assertSame(Optional.empty(), handed.host(), refused.text());
            assertNull(assertThrows(HostPortSyntaxException.class,
                    () -> refused.format().readHostPort(refused.text())).getCause(), refused.text());
        }
    }

    /** A write of a value hands what the read of the text it would have appended hands. */
    @Test
    void aWriteOfAValueHandsTheHostsReasonAsTheReadOfItsTextDoes() {
        HostPort idn = HostPortFormat.STANDARD.readHostPort("b\u00FCcher.example:80");
        HostPort aLabel = HostPortFormat.STANDARD.readHostPort("www.XN--BCHER-KVA.example");
        HostPort bare = HostPortFormat.STANDARD.readHostPort("example.com:");
        HostPortFormat writing = handing(NO_IDN_NO_PORT);
        assertEquals(new Handed(Reason.HOST, 0, Optional.of(HostSyntaxException.Reason.INTERNATIONALIZED_LABEL)),
                caught(() -> writing.write(new StringBuilder(), idn)));
        assertEquals(new Handed(Reason.HOST, 4, Optional.of(HostSyntaxException.Reason.INTERNATIONALIZED_LABEL)),
                caught(() -> writing.write(new StringBuilder(), aLabel)));
        assertEquals(new Handed(Reason.MISSING_PORT, 11, Optional.empty()),
                caught(() -> writing.write(new StringBuilder(), bare)));
        assertEquals(new Handed(Reason.MISSING_PORT, 9, Optional.empty()),
                caught(() -> writing.write(new StringBuilder(), 0xC0000201, -1)));
        HostPortSyntaxException own = assertThrows(HostPortSyntaxException.class,
                () -> NO_IDN.write(new StringBuilder(), idn));
        assertEquals(HostSyntaxException.Reason.INTERNATIONALIZED_LABEL,
                assertInstanceOf(HostSyntaxException.class, own.getCause()).reason());
    }

    /**
     * The library's own refusal is handed the host's reason it is to build its cause from, and a caller's refusal
     * that hands it on hands what it was handed; where it hands something else, the refusal says so where it enters.
     */
    @Test
    void theLibrarysRefusalRefusesAHostsReasonThatIsNotTheOneHanded() {
        HostPortFormat.ReadRefusal read = HostPortFormat.ReadRefusal.throwing();
        HostPortFormat.WriteRefusal write = HostPortFormat.WriteRefusal.throwing();
        HostPortFormat format = HostPortFormat.STANDARD;
        Optional<HostSyntaxException.Reason> label = Optional.of(HostSyntaxException.Reason.LABEL_CHARACTER);
        // As handed: the cause of the host's reason, and none for a reason not the host's.
        assertEquals(HostSyntaxException.Reason.LABEL_CHARACTER, assertInstanceOf(HostSyntaxException.class,
                read.syntax("a_b:80", 0, 6, format, Reason.HOST, 1, label).getCause()).reason());
        assertEquals(HostSyntaxException.Reason.LABEL_CHARACTER, assertInstanceOf(HostSyntaxException.class,
                write.syntax("a_b:80", format, Reason.HOST, 1, label).getCause()).reason());
        assertNull(read.syntax("a:8a", 0, 4, format, Reason.PORT, 2, Optional.empty()).getCause());
        assertNull(write.syntax("a:8a", format, Reason.PORT, 2, Optional.empty()).getCause());
        // None with the host's reasons.
        assertThrows(IllegalArgumentException.class,
                () -> read.syntax("a_b:80", 0, 6, format, Reason.HOST, 1, Optional.empty()));
        assertThrows(IllegalArgumentException.class,
                () -> write.syntax("a_b:80", format, Reason.HOST, 1, Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> read.syntax(LONG_NAME + ":80", 0, LONG_NAME.length() + 3,
                format, Reason.HOST_TOO_LONG, -1, Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> write.syntax(LONG_NAME + ":80", format,
                Reason.HOST_TOO_LONG, -1, Optional.empty()));
        // One with a reason that is not the host's.
        assertThrows(IllegalArgumentException.class,
                () -> read.syntax("a:8a", 0, 4, format, Reason.PORT, 2, label));
        assertThrows(IllegalArgumentException.class, () -> write.syntax("a:8a", format, Reason.PORT, 2, label));
        // One the text is not refused for.
        Optional<HostSyntaxException.Reason> empty = Optional.of(HostSyntaxException.Reason.EMPTY_LABEL);
        assertThrows(IllegalArgumentException.class,
                () -> read.syntax("a_b:80", 0, 6, format, Reason.HOST, 1, empty));
        assertThrows(IllegalArgumentException.class, () -> write.syntax("a_b:80", format, Reason.HOST, 1, empty));
        // Null.
        assertEquals("host", assertThrows(NullPointerException.class,
                () -> read.syntax("a_b:80", 0, 6, format, Reason.HOST, 1, null)).getMessage());
        assertEquals("host", assertThrows(NullPointerException.class,
                () -> write.syntax("a_b:80", format, Reason.HOST, 1, null)).getMessage());
        // A caller's refusal that drops what it was handed is refused when the format reads with it.
        HostPortFormat dropping = HostPortFormat.builder().readRefusal(new HostPortFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, HostPortFormat f, Reason reason,
                    int index, Optional<HostSyntaxException.Reason> host) {
                return read.syntax(text, from, to, f, reason, index, Optional.empty());
            }

            @Override
            public RuntimeException bound(CharSequence text, int from, int to, HostPortFormat f,
                    Constraint constraint, int port, int bound) {
                return read.bound(text, from, to, f, constraint, port, bound);
            }
        }).build();
        assertThrows(IllegalArgumentException.class, () -> dropping.readHostPort("a_b:80"));
        assertThrows(HostPortSyntaxException.class, () -> dropping.readHostPort("a:8a"));
    }

    /** The host's reason a refusal is handed words it, with no option given and no second format. */
    @Test
    void theHandedReasonWordsTheRefusal() {
        HostPortFormat handing = handing(NO_IDN);
        Handed handed = caught(() -> handing.readHostPort("xn--zz:80"));
        String words = HostPortSyntaxException.detail("xn--zz:80", 0, 9, handed.reason(), handed.index(),
                handed.host());
        assertEquals(assertThrows(HostPortSyntaxException.class, () -> NO_IDN.readHostPort("xn--zz:80")).detail(),
                words);
        assertThrows(IllegalArgumentException.class, () -> HostPortSyntaxException.detail("xn--zz:80", 0, 9,
                Reason.HOST, 0, Optional.of(HostSyntaxException.Reason.EMPTY_LABEL)));
    }
}
