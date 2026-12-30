package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * What each write hands its refusal, by the rule the TSON Java session relayed for the second pass. A write of a
 * {@code String} hands the caller's own {@code String}, the same reference. A write of a value hands the text the write
 * would have appended had it not been refused: the format's own spelling of the value, the same text a write that
 * succeeds appends, with the format's bounds set aside. A value the form has no text for, as an IPv6 address with a
 * scope or a prefix length past the width, is handed nothing of it: its refusal's {@code unwritable} is handed the
 * format and the reason alone. Each method is then handed the format that refused, the very instance written through,
 * and why. The sink is left as it was, and a write that succeeds calls no refusal.
 */
class WriteRefusalHandedTest {

    /** A refusal of any of the formats' interfaces, which records the call and answers an exception it holds. */
    private static final class Recorded implements InvocationHandler {

        final RuntimeException answer = new RuntimeException("held");
        String method;
        Object[] handed;

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            this.method = method.getName();
            this.handed = args;
            return answer;
        }

        <T> T as(Class<T> type) {
            return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, this));
        }

        /**
         * The write is refused with the held exception, through {@code method}, handed {@code expected}: a number or a
         * code is compared by value, a {@link Spelled} as a {@code String} equal to its text, and anything else by
         * identity, so that a caller's {@code String} is handed as itself.
         */
        void refuses(Executable write, StringBuilder sink, String method, Object... expected) {
            String before = sink.toString();
            this.method = null;
            assertSame(answer, assertThrows(RuntimeException.class, write));
            assertEquals(before, sink.toString(), "a refused write leaves the sink as it was");
            assertEquals(method, this.method);
            assertEquals(expected.length, handed.length, method);
            for (int i = 0; i < expected.length; i++) {
                if (expected[i] instanceof Number || expected[i] instanceof Enum<?> || expected[i] instanceof Optional<?>) {
                    assertEquals(expected[i], handed[i], method + " argument " + i);
                } else if (expected[i] instanceof Spelled(String text)) {
                    assertInstanceOf(String.class, handed[i], method + " argument " + i);
                    assertEquals(text, handed[i], method + " argument " + i);
                } else {
                    assertSame(expected[i], handed[i], method + " argument " + i);
                }
            }
        }

        /** The write succeeds, appends {@code text}, and calls no method of the refusal. */
        void admits(Consumer<StringBuilder> write, String text) {
            StringBuilder sink = new StringBuilder();
            this.method = null;
            write.accept(sink);
            assertNull(this.method, "a write that succeeds calls no refusal");
            assertEquals(text, sink.toString());
        }
    }

    /** A text the write spells of a value, compared by its characters, not by identity. */
    private record Spelled(String text) {
    }

    private static StringBuilder sink() {
        return new StringBuilder("kept");
    }

    /** What a write appends where it succeeds, which is what a refused write of the value is handed. */
    private static String appended(Consumer<StringBuilder> write) {
        StringBuilder sink = new StringBuilder();
        write.accept(sink);
        return sink.toString();
    }

    @Test
    void anIpv4AddressIsHandedAsTheTextItsWriteAppends() throws Throwable {
        Recorded refusal = new Recorded();
        Ipv4AddressFormat format = Ipv4AddressFormat.builder()
                .within(List.of(Ipv4NetworkFormat.STANDARD.readCidrInet4Network("192.0.2.0/24")))
                .writeRefusal(refusal.as(Ipv4AddressFormat.WriteRefusal.class)).build();
        Inet4Address outside = Ipv4AddressFormat.STANDARD.readInet4Address("198.51.100.7");
        InternetAddressConstraintException.Constraint within = InternetAddressConstraintException.Constraint.WITHIN;
        StringBuilder sink = sink();
        Spelled spelled = new Spelled(appended(s -> Ipv4AddressFormat.STANDARD.write(s, outside)));
        assertEquals("198.51.100.7", spelled.text());
        refusal.refuses(() -> format.write(sink, outside), sink, "constraint", spelled, format, within);
        refusal.refuses(() -> format.write(sink, 0xC6336407), sink, "constraint", spelled, format, within);
        refusal.refuses(() -> format.write(new byte[16], 0, 0xC6336407), sink, "constraint", spelled, format,
                within);
        String text = "198.51.100.7";
        refusal.refuses(() -> format.write(sink, text), sink, "constraint", text, format, within);
        String broken = "198.51.100.07";
        refusal.refuses(() -> format.write(sink, broken), sink, "syntax", broken, format,
                InternetAddressSyntaxException.Reason.LEADING_ZERO, 12);
        refusal.admits(s -> format.write(s, 0xC0000201), "192.0.2.1");
        refusal.admits(s -> format.write(s, "192.0.2.1"), "192.0.2.1");
    }

    @Test
    void anIpv6AddressIsHandedAsTheTextItsWriteAppends() throws Throwable {
        Recorded refusal = new Recorded();
        Ipv6AddressFormat format = Ipv6AddressFormat.builder()
                .within(List.of(Ipv6NetworkFormat.STANDARD.readCidrInet6Network("2001:db8::/32")))
                .writeRefusal(refusal.as(Ipv6AddressFormat.WriteRefusal.class)).build();
        Inet6Address outside = Ipv6AddressFormat.STANDARD.readInet6Address("2001:db9::1");
        InternetAddressConstraintException.Constraint within = InternetAddressConstraintException.Constraint.WITHIN;
        StringBuilder sink = sink();
        Spelled spelled = new Spelled("2001:db9::1");
        assertEquals(spelled.text(), appended(s -> Ipv6AddressFormat.STANDARD.write(s, outside)));
        refusal.refuses(() -> format.write(sink, outside), sink, "constraint", spelled, format, within);
        refusal.refuses(() -> format.write(sink, 0x20010DB900000000L, 1L), sink, "constraint", spelled, format,
                within);
        refusal.refuses(() -> format.write(new byte[64], 0, 0x20010DB900000000L, 1L), sink, "constraint", spelled,
                format, within);
        String text = "2001:db9::1";
        refusal.refuses(() -> format.write(sink, text), sink, "constraint", text, format, within);
        Inet6Address scoped = Inet6Address.getByAddress(null, outside.getAddress(), 3);
        refusal.refuses(() -> format.write(sink, scoped), sink, "unwritable", format,
                InternetTextException.Reason.SCOPED_ADDRESS);
        refusal.admits(s -> format.write(s, 0x20010DB800000000L, 1L), "2001:db8::1");
    }

    @Test
    void aNetworkIsHandedAsTheTextItsWriteAppends() throws Throwable {
        Recorded four = new Recorded();
        Ipv4NetworkFormat narrow4 = Ipv4NetworkFormat.builder().minPrefix(16).excluding(List.of(
                Ipv4NetworkFormat.STANDARD.readCidrInet4Network("10.9.0.0/16")))
                .writeRefusal(four.as(Ipv4NetworkFormat.WriteRefusal.class)).build();
        CidrInet4Network wide4 = Ipv4NetworkFormat.STANDARD.readCidrInet4Network("10.0.0.0/8");
        CidrConstraintException.Constraint min = CidrConstraintException.Constraint.MIN_PREFIX;
        StringBuilder sink = sink();
        Spelled text8 = new Spelled("10.0.0.0/8");
        four.refuses(() -> narrow4.write(sink, wide4), sink, "bound", text8, narrow4, min, 8L, 16L);
        four.refuses(() -> narrow4.write(sink, 0x0A000000, 8), sink, "bound", text8, narrow4, min, 8L, 16L);
        four.refuses(() -> narrow4.write(new byte[32], 0, 0x0A000000, 8), sink, "bound", text8, narrow4, min, 8L,
                16L);
        String text4 = "10.0.0.0/8";
        four.refuses(() -> narrow4.write(sink, text4), sink, "bound", text4, narrow4, min, 8L, 16L);
        four.refuses(() -> narrow4.write(sink, 0x0A090000, 16), sink, "constraint", new Spelled("10.9.0.0/16"),
                narrow4, CidrConstraintException.Constraint.EXCLUDING);
        Spelled hostBits4 = new Spelled("10.0.0.1/24");
        four.refuses(() -> narrow4.write(sink, 0x0A000001, 24), sink, "hostBits", hostBits4, narrow4, 24L);
        four.refuses(() -> narrow4.write(new byte[32], 0, 0x0A000001, 24), sink, "hostBits", hostBits4, narrow4,
                24L);
        four.refuses(() -> narrow4.write(sink, CidrInet4Network.parse("10.0.0.1/24")), sink, "hostBits", hostBits4,
                narrow4, 24L);
        String hostBitsText4 = "10.0.0.1/24";
        four.refuses(() -> narrow4.write(sink, hostBitsText4), sink, "hostBits", hostBitsText4, narrow4, 24L);
        four.refuses(() -> narrow4.write(sink, 0x0A000000, 33), sink, "unwritable", narrow4,
                InternetTextException.Reason.PREFIX_LENGTH);
        four.refuses(() -> narrow4.write(sink, 0x0A000000, -1), sink, "unwritable", narrow4,
                InternetTextException.Reason.PREFIX_LENGTH);
        four.admits(s -> narrow4.write(s, 0x0A000000, 16), "10.0.0.0/16");
        Recorded six = new Recorded();
        Ipv6NetworkFormat narrow6 = Ipv6NetworkFormat.builder().maxPrefix(48)
                .writeRefusal(six.as(Ipv6NetworkFormat.WriteRefusal.class)).build();
        CidrInet6Network long6 = Ipv6NetworkFormat.STANDARD.readCidrInet6Network("2001:db8::/64");
        CidrConstraintException.Constraint max = CidrConstraintException.Constraint.MAX_PREFIX;
        Spelled text64 = new Spelled("2001:db8::/64");
        six.refuses(() -> narrow6.write(sink, long6), sink, "bound", text64, narrow6, max, 64L, 48L);
        six.refuses(() -> narrow6.write(sink, 0x20010DB800000000L, 0L, 64), sink, "bound", text64, narrow6, max, 64L,
                48L);
        six.refuses(() -> narrow6.write(new byte[64], 0, 0x20010DB800000000L, 0L, 64), sink, "bound", text64,
                narrow6, max, 64L, 48L);
        String text6 = "2001:db8::/64";
        six.refuses(() -> narrow6.write(sink, text6), sink, "bound", text6, narrow6, max, 64L, 48L);
        six.refuses(() -> narrow6.write(sink, 0L, 0L, 129), sink, "unwritable", narrow6,
                InternetTextException.Reason.PREFIX_LENGTH);
        Spelled hostBits6 = new Spelled("2001:db8::1/32");
        six.refuses(() -> narrow6.write(sink, 0x20010DB800000000L, 1L, 32), sink, "hostBits", hostBits6, narrow6,
                32L);
        six.refuses(() -> narrow6.write(new byte[64], 0, 0x20010DB800000000L, 1L, 32), sink, "hostBits", hostBits6,
                narrow6, 32L);
        six.refuses(() -> narrow6.write(sink, CidrInet6Network.parse("2001:db8::1/32")), sink, "hostBits",
                hostBits6, narrow6, 32L);
        String hostBitsText6 = "2001:db8::1/32";
        six.refuses(() -> narrow6.write(sink, hostBitsText6), sink, "hostBits", hostBitsText6, narrow6, 32L);
    }

    @Test
    void aHostNameIsHandedAsTheTextItHolds() throws Throwable {
        Recorded refusal = new Recorded();
        HostNameFormat ascii = HostNameFormat.builder().refuseIdn(true)
                .writeRefusal(refusal.as(HostNameFormat.WriteRefusal.class)).build();
        HostName idn = HostNameFormat.STANDARD.readHostName("www.B\u00FCcher.example");
        HostSyntaxException.Reason internationalized = HostSyntaxException.Reason.INTERNATIONALIZED_LABEL;
        StringBuilder sink = sink();
        assertEquals(idn.unicode(), appended(s -> HostNameFormat.STANDARD.write(s, idn)));
        refusal.refuses(() -> ascii.write(sink, idn), sink, "syntax", idn.unicode(), ascii, internationalized, 4);
        String text = "b\u00FCcher.example";
        refusal.refuses(() -> ascii.write(sink, text), sink, "syntax", text, ascii, internationalized, 0);
        String broken = "a..b";
        refusal.refuses(() -> ascii.write(sink, broken), sink, "syntax", broken, ascii,
                HostSyntaxException.Reason.EMPTY_LABEL, 2);
        refusal.admits(s -> ascii.write(s, "example.com"), "example.com");
    }

    @Test
    void aHostAndPortIsHandedAsTheTextItsWriteAppends() throws Throwable {
        Recorded refusal = new Recorded();
        HostPortFormat format = HostPortFormat.builder().maxPort(9000).refuseIdn(true)
                .writeRefusal(refusal.as(HostPortFormat.WriteRefusal.class)).build();
        HostPort high = HostPortFormat.STANDARD.readHostPort("example.com:9001");
        HostPortConstraintException.Constraint max = HostPortConstraintException.Constraint.MAX_PORT;
        StringBuilder sink = sink();
        refusal.refuses(() -> format.write(sink, high), sink, "bound", new Spelled("example.com:9001"), format, max,
                9001, 9000);
        refusal.refuses(() -> format.write(sink, 0x0A000001, 9001), sink, "bound", new Spelled("10.0.0.1:9001"),
                format, max, 9001, 9000);
        Spelled parts6 = new Spelled(appended(s -> HostPortFormat.STANDARD.write(s, 1L, 2L, 9001)));
        assertEquals("[::1:0:0:0:2]:9001", parts6.text());
        refusal.refuses(() -> format.write(sink, 1L, 2L, 9001), sink, "bound", parts6, format, max, 9001, 9000);
        String text = "example.com:9001";
        refusal.refuses(() -> format.write(sink, text), sink, "bound", text, format, max, 9001, 9000);
        HostPort idn = HostPortFormat.STANDARD.readHostPort("b\u00FCcher.example:80");
        refusal.refuses(() -> format.write(sink, idn), sink, "syntax", new Spelled("b\u00FCcher.example:80"),
                format, HostPortSyntaxException.Reason.HOST, 0,
                Optional.of(HostSyntaxException.Reason.INTERNATIONALIZED_LABEL));
        HostPortFormat ported = HostPortFormat.builder().refuseNoPort(true)
                .writeRefusal(refusal.as(HostPortFormat.WriteRefusal.class)).build();
        HostPort bare = HostPortFormat.STANDARD.readHostPort("example.com:");
        refusal.refuses(() -> ported.write(sink, bare), sink, "syntax", new Spelled("example.com"), ported,
                HostPortSyntaxException.Reason.MISSING_PORT, 11, Optional.empty());
        refusal.refuses(() -> ported.write(sink, 1L, 2L, -1), sink, "syntax", new Spelled("[::1:0:0:0:2]"), ported,
                HostPortSyntaxException.Reason.MISSING_PORT, 13, Optional.empty());
        refusal.refuses(() -> format.write(sink, 0x0A000001, 65536), sink, "unwritable", format,
                InternetTextException.Reason.PORT);
        refusal.refuses(() -> format.write(sink, 1L, 2L, -2), sink, "unwritable", format,
                InternetTextException.Reason.PORT);
        Inet6Address scoped = Inet6Address.getByAddress(null, InetAddress.getByName("fe80::1").getAddress(), 3);
        refusal.refuses(() -> format.write(sink, HostPort.of(new Host.Address(scoped), 80)), sink, "unwritable",
                format, InternetTextException.Reason.SCOPED_ADDRESS);
        refusal.admits(s -> format.write(s, 0x0A000001, 80), "10.0.0.1:80");
    }

    @Test
    void aTextBackedValueIsHandedAsTheTextItHolds() throws Throwable {
        StringBuilder sink = sink();
        Recorded mailboxes = new Recorded();
        MailboxFormat short10 = MailboxFormat.builder().allowDotAtomDomain(true).maxLength(10)
                .writeRefusal(mailboxes.as(MailboxFormat.WriteRefusal.class)).build();
        Mailbox mailbox = MailboxFormat.STANDARD.readMailbox("user@example.com");
        mailboxes.refuses(() -> short10.write(sink, mailbox), sink, "length", short10,
                MailboxConstraintException.Constraint.MAX_LENGTH, 16L, 10L);
        String mailboxText = "user@example.com";
        mailboxes.refuses(() -> short10.write(sink, mailboxText), sink, "length", short10,
                MailboxConstraintException.Constraint.MAX_LENGTH, 16L, 10L);
        MailboxFormat ascii = MailboxFormat.builder().writeRefusal(mailboxes.as(MailboxFormat.WriteRefusal.class))
                .build();
        Mailbox wide = MailboxFormat.builder().allowInternationalized(true).build().readMailbox("\u00E9@b.example");
        mailboxes.refuses(() -> ascii.write(sink, wide), sink, "syntax", wide.toString(), ascii,
                MailboxSyntaxException.Reason.CHARACTER, 0);
        Recorded references = new Recorded();
        IriFormat absolute = IriFormat.builder().refuseRelative(true)
                .writeRefusal(references.as(IriFormat.WriteRefusal.class)).build();
        Iri relative = IriFormat.STANDARD.readIri("a/b");
        references.refuses(() -> absolute.write(sink, relative), sink, "syntax", relative.text(),
                absolute, IriSyntaxException.Reason.MISSING_SCHEME, 0);
        IriFormat web = IriFormat.builder().schemes(List.of("https")).refuseFragment(true)
                .writeRefusal(references.as(IriFormat.WriteRefusal.class)).build();
        Iri fragment = IriFormat.STANDARD.readIri("http:a#b");
        references.refuses(() -> web.write(sink, fragment), sink, "syntax", fragment.text(), web,
                IriSyntaxException.Reason.FRAGMENT, 6);
        IriFormat shortest = IriFormat.builder().maxLength(2)
                .writeRefusal(references.as(IriFormat.WriteRefusal.class)).build();
        references.refuses(() -> shortest.write(sink, relative), sink, "length", shortest,
                IriConstraintException.Constraint.MAX_LENGTH, 3L, 2L);
        Recorded templates = new Recorded();
        UriTemplateFormat levelOne = UriTemplateFormat.builder().maxLevel(1)
                .writeRefusal(templates.as(UriTemplateFormat.WriteRefusal.class)).build();
        UriTemplate reserved = UriTemplateFormat.STANDARD.readUriTemplate("{+x}");
        templates.refuses(() -> levelOne.write(sink, reserved), sink, "bound", reserved.text(), levelOne,
                UriTemplateConstraintException.Constraint.MAX_LEVEL, 2L, 1L);
        String reservedText = "{+x}";
        templates.refuses(() -> levelOne.write(sink, reservedText), sink, "bound", reservedText, levelOne,
                UriTemplateConstraintException.Constraint.MAX_LEVEL, 2L, 1L);
        templates.admits(s -> levelOne.write(s, "{x}"), "{x}");
    }

    @Test
    void aFormatThatRefusesOnlyTextIsHandedTheTextOrNothingOfTheValue() throws Throwable {
        StringBuilder sink = sink();
        Recorded macs = new Recorded();
        EuiFormat mac = EuiFormat.builder().writeRefusal(macs.as(EuiFormat.WriteRefusal.class))
                .build();
        String broken = "00-00-5E-00-53-0G";
        macs.refuses(() -> mac.write(sink, broken), sink, "syntax", broken, mac,
                MacAddressSyntaxException.Reason.DIGIT, 16);
        macs.refuses(() -> mac.write(sink, new byte[7]), sink, "unwritable", mac,
                InternetTextException.Reason.EUI_WIDTH);
        macs.refuses(() -> mac.write(sink, 1L << 48), sink, "unwritable", mac,
                InternetTextException.Reason.EUI_WIDTH);
        macs.refuses(() -> mac.write(new byte[32], 0, -1L), sink, "unwritable", mac,
                InternetTextException.Reason.EUI_WIDTH);
        macs.admits(s -> mac.write(s, new byte[6]), "00-00-00-00-00-00");
        Recorded hosts = new Recorded();
        HostFormat host = HostFormat.builder().writeRefusal(hosts.as(HostFormat.WriteRefusal.class)).build();
        String name = "a..b";
        hosts.refuses(() -> host.write(sink, name), sink, "syntax", name, host,
                HostSyntaxException.Reason.EMPTY_LABEL, 2);
        Inet6Address scoped = Inet6Address.getByAddress(null, InetAddress.getByName("fe80::1").getAddress(), 3);
        hosts.refuses(() -> host.write(sink, new Host.Address(scoped)), sink, "unwritable", host,
                InternetTextException.Reason.SCOPED_ADDRESS);
        hosts.refuses(() -> host.write(sink, (Host) new Host.Address(scoped)), sink, "unwritable", host,
                InternetTextException.Reason.SCOPED_ADDRESS);
        hosts.admits(s -> host.write(s, 1L, 2L), "::1:0:0:0:2");
    }
}
