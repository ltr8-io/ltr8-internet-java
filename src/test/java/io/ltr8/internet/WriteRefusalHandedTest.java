package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * Every write hands its refusal what it was asked to write: the value of a write of a value, the parts of a write by
 * parts, and the text of a write of a {@code String}, with an {@code int} widened to {@code long}, and then the format
 * that refused, the very instance written through. A text-backed value hands the text it holds. The sink is left as
 * it was, and the library's own refusal holds nothing of what it was handed ({@link RefusalHoldsNothingOfTheTextTest}).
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
         * code is compared by value, anything else by identity, and a primitive's box names the parameter's type.
         */
        void refuses(Executable write, StringBuilder sink, String method, Object... expected) {
            String before = sink.toString();
            assertSame(answer, assertThrows(RuntimeException.class, write));
            assertEquals(before, sink.toString(), "a refused write leaves the sink as it was");
            assertEquals(method, this.method);
            assertEquals(expected.length, handed.length, method);
            for (int i = 0; i < expected.length; i++) {
                if (expected[i] instanceof Number || expected[i] instanceof Enum<?>) {
                    assertEquals(expected[i], handed[i], method + " argument " + i);
                } else {
                    assertSame(expected[i], handed[i], method + " argument " + i);
                }
            }
        }
    }

    private static StringBuilder sink() {
        return new StringBuilder("kept");
    }

    @Test
    void anIpv4AddressIsHandedAsItsValueItsBitsOrItsText() {
        Recorded refusal = new Recorded();
        Inet4AddressFormat format = Inet4AddressFormat.builder()
                .within(List.of(CidrInet4NetworkFormat.STANDARD.readCidrInet4Network("192.0.2.0/24")))
                .writeRefusal(refusal.as(Inet4AddressFormat.WriteRefusal.class)).build();
        Inet4Address outside = Inet4AddressFormat.STANDARD.readInet4Address("198.51.100.7");
        InternetAddressConstraintException.Constraint within = InternetAddressConstraintException.Constraint.WITHIN;
        StringBuilder sink = sink();
        refusal.refuses(() -> format.write(sink, outside), sink, "constraint", outside, format, within);
        refusal.refuses(() -> format.write(sink, 0xC6336407), sink, "constraint", (long) 0xC6336407, format,
                within);
        refusal.refuses(() -> format.write(new byte[16], 0, 0xC6336407), sink, "constraint", (long) 0xC6336407,
                format, within);
        String text = "198.51.100.7";
        refusal.refuses(() -> format.write(sink, text), sink, "constraint", text, format, within);
        String broken = "198.51.100.07";
        refusal.refuses(() -> format.write(sink, broken), sink, "syntax", broken, format,
                InternetAddressSyntaxException.Reason.LEADING_ZERO, 12);
    }

    @Test
    void anIpv6AddressIsHandedAsItsValueItsHalvesOrItsText() {
        Recorded refusal = new Recorded();
        Inet6AddressFormat format = Inet6AddressFormat.builder()
                .within(List.of(CidrInet6NetworkFormat.STANDARD.readCidrInet6Network("2001:db8::/32")))
                .writeRefusal(refusal.as(Inet6AddressFormat.WriteRefusal.class)).build();
        Inet6Address outside = Inet6AddressFormat.STANDARD.readInet6Address("2001:db9::1");
        InternetAddressConstraintException.Constraint within = InternetAddressConstraintException.Constraint.WITHIN;
        StringBuilder sink = sink();
        refusal.refuses(() -> format.write(sink, outside), sink, "constraint", outside, format, within);
        refusal.refuses(() -> format.write(sink, 0x20010DB900000000L, 1L), sink, "constraint", 0x20010DB900000000L,
                1L, format, within);
        refusal.refuses(() -> format.write(new byte[64], 0, 0x20010DB900000000L, 1L), sink, "constraint",
                0x20010DB900000000L, 1L, format, within);
        String text = "2001:db9::1";
        refusal.refuses(() -> format.write(sink, text), sink, "constraint", text, format, within);
    }

    @Test
    void aNetworkIsHandedAsItsValueItsPartsOrItsText() {
        Recorded four = new Recorded();
        CidrInet4NetworkFormat narrow4 = CidrInet4NetworkFormat.builder().minPrefix(16)
                .writeRefusal(four.as(CidrInet4NetworkFormat.WriteRefusal.class)).build();
        CidrInet4Network wide4 = CidrInet4NetworkFormat.STANDARD.readCidrInet4Network("10.0.0.0/8");
        CidrConstraintException.Constraint min = CidrConstraintException.Constraint.MIN_PREFIX;
        StringBuilder sink = sink();
        four.refuses(() -> narrow4.write(sink, wide4), sink, "constraint", wide4, narrow4, min);
        four.refuses(() -> narrow4.write(sink, 0x0A000000, 8), sink, "constraint", 0x0A000000L, 8L, narrow4,
                min);
        four.refuses(() -> narrow4.write(new byte[32], 0, 0x0A000000, 8), sink, "constraint", 0x0A000000L, 8L,
                narrow4, min);
        String text4 = "10.0.0.0/8";
        four.refuses(() -> narrow4.write(sink, text4), sink, "constraint", text4, narrow4, min);
        Recorded six = new Recorded();
        CidrInet6NetworkFormat narrow6 = CidrInet6NetworkFormat.builder().maxPrefix(48)
                .writeRefusal(six.as(CidrInet6NetworkFormat.WriteRefusal.class)).build();
        CidrInet6Network long6 = CidrInet6NetworkFormat.STANDARD.readCidrInet6Network("2001:db8::/64");
        CidrConstraintException.Constraint max = CidrConstraintException.Constraint.MAX_PREFIX;
        six.refuses(() -> narrow6.write(sink, long6), sink, "constraint", long6, narrow6, max);
        six.refuses(() -> narrow6.write(sink, 0x20010DB800000000L, 0L, 64), sink, "constraint", 0x20010DB800000000L,
                0L, 64L, narrow6, max);
        six.refuses(() -> narrow6.write(new byte[64], 0, 0x20010DB800000000L, 0L, 64), sink, "constraint",
                0x20010DB800000000L, 0L, 64L, narrow6, max);
        String text6 = "2001:db8::/64";
        six.refuses(() -> narrow6.write(sink, text6), sink, "constraint", text6, narrow6, max);
    }

    @Test
    void aHostNameIsHandedAsItsValueOrItsText() {
        Recorded refusal = new Recorded();
        HostNameFormat ascii = HostNameFormat.builder().allowIdn(false)
                .writeRefusal(refusal.as(HostNameFormat.WriteRefusal.class)).build();
        HostName idn = HostNameFormat.STANDARD.readHostName("b\u00FCcher.example");
        HostNameConstraintException.Constraint allowIdn = HostNameConstraintException.Constraint.ALLOW_IDN;
        StringBuilder sink = sink();
        refusal.refuses(() -> ascii.write(sink, idn), sink, "constraint", idn, ascii, allowIdn);
        String text = "b\u00FCcher.example";
        refusal.refuses(() -> ascii.write(sink, text), sink, "constraint", text, ascii, allowIdn);
        String broken = "a..b";
        refusal.refuses(() -> ascii.write(sink, broken), sink, "syntax", broken, ascii,
                HostSyntaxException.Reason.EMPTY_LABEL, 2);
    }

    @Test
    void aHostAndPortIsHandedAsItsValueItsPartsOrItsText() {
        Recorded refusal = new Recorded();
        HostPortFormat format = HostPortFormat.builder().maxPort(9000)
                .writeRefusal(refusal.as(HostPortFormat.WriteRefusal.class)).build();
        HostPort high = HostPortFormat.STANDARD.readHostPort("example.com:9001");
        HostPortConstraintException.Constraint max = HostPortConstraintException.Constraint.MAX_PORT;
        StringBuilder sink = sink();
        refusal.refuses(() -> format.write(sink, high), sink, "constraint", high, format, max);
        refusal.refuses(() -> format.write(sink, 0x0A000001, 9001), sink, "constraint", 0x0A000001L, 9001L, format,
                max);
        refusal.refuses(() -> format.write(sink, 1L, 2L, 9001), sink, "constraint", 1L, 2L, 9001L, format, max);
        String text = "example.com:9001";
        refusal.refuses(() -> format.write(sink, text), sink, "constraint", text, format, max);
    }

    @Test
    void aTextBackedValueIsHandedAsTheTextItHolds() {
        StringBuilder sink = sink();
        Recorded mailboxes = new Recorded();
        MailboxFormat short10 = MailboxFormat.builder().allowDotAtomDomain(true).maxLength(10)
                .writeRefusal(mailboxes.as(MailboxFormat.WriteRefusal.class)).build();
        Mailbox mailbox = MailboxFormat.STANDARD.readMailbox("user@example.com");
        mailboxes.refuses(() -> short10.write(sink, mailbox), sink, "length", mailbox.toString(), short10,
                MailboxConstraintException.Constraint.MAX_LENGTH, 10L);
        Recorded references = new Recorded();
        IriFormat absolute = IriFormat.builder().allowRelative(false)
                .writeRefusal(references.as(IriFormat.WriteRefusal.class)).build();
        Iri relative = IriFormat.STANDARD.readIri("a/b");
        references.refuses(() -> absolute.write(sink, relative), sink, "constraint", relative.text(),
                absolute, IriConstraintException.Constraint.ALLOW_RELATIVE, -1);
        IriFormat shortest = IriFormat.builder().maxLength(2)
                .writeRefusal(references.as(IriFormat.WriteRefusal.class)).build();
        references.refuses(() -> shortest.write(sink, relative), sink, "length", relative.text(),
                shortest, IriConstraintException.Constraint.MAX_LENGTH, 2L);
        Recorded templates = new Recorded();
        UriTemplateFormat levelOne = UriTemplateFormat.builder().maxLevel(1)
                .writeRefusal(templates.as(UriTemplateFormat.WriteRefusal.class)).build();
        UriTemplate reserved = UriTemplateFormat.STANDARD.readUriTemplate("{+x}");
        templates.refuses(() -> levelOne.write(sink, reserved), sink, "constraint", reserved.text(),
                levelOne, UriTemplateConstraintException.Constraint.MAX_LEVEL, 2L);
    }

    @Test
    void aFormatThatRefusesOnlyTextIsHandedTheText() {
        StringBuilder sink = sink();
        Recorded macs = new Recorded();
        MacAddressFormat mac = MacAddressFormat.builder().writeRefusal(macs.as(MacAddressFormat.WriteRefusal.class))
                .build();
        String broken = "00-00-5E-00-53-0G";
        macs.refuses(() -> mac.write(sink, broken), sink, "syntax", broken, mac,
                MacAddressSyntaxException.Reason.DIGIT, 16);
        Recorded hosts = new Recorded();
        HostFormat host = HostFormat.builder().writeRefusal(hosts.as(HostFormat.WriteRefusal.class)).build();
        String name = "a..b";
        hosts.refuses(() -> host.write(sink, name), sink, "syntax", name, host,
                HostSyntaxException.Reason.EMPTY_LABEL, 2);
    }
}
