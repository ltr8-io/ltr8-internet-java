package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * A read's refusal is handed the very sequence the read was given, the same reference, with the range: of a
 * {@code String} and of a {@code StringBuilder}, whole and as a range of a longer one, through each method of the
 * refusal a read reaches, of every format. A read of octets hands a {@code CharSequence} view of the array, one
 * character for each octet, over the caller's own array.
 */
class ReadRefusalHandedTest {

    /** A read refusal of any format, which records what it was handed and answers an exception it holds. */
    private static final class Recorded implements InvocationHandler {

        final RuntimeException answer = new RuntimeException("held", null, false, false) {
        };
        String method;
        Object text;
        int from;
        int to;
        Object last;

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            this.method = method.getName();
            this.text = args[0];
            this.last = args[args.length - 1];
            this.from = (Integer) args[1];
            this.to = (Integer) args[2];
            return answer;
        }
    }

    /** One refused text of a format, as a builder with its options makes it, and the method it reaches. */
    private record Refused(String format, Supplier<Object> builder, String text, String method) {
    }

    private static final List<Refused> REFUSED = List.of(
            new Refused("MacAddressFormat", MacAddressFormat::builder, "00-00-5E-00-53-0G", "syntax"),
            new Refused("Inet4AddressFormat", Inet4AddressFormat::builder, "192.0.2.01", "syntax"),
            new Refused("Inet4AddressFormat", () -> Inet4AddressFormat.builder().within(List.of(
                    CidrInet4Network.parse("192.0.2.0/24"))), "198.51.100.1", "constraint"),
            new Refused("Inet6AddressFormat", Inet6AddressFormat::builder, "1::2::3", "syntax"),
            new Refused("Inet6AddressFormat", () -> Inet6AddressFormat.builder().excluding(List.of(
                    CidrInet6Network.parse("2001:db8::/32"))), "2001:db8::1", "constraint"),
            new Refused("CidrInet4NetworkFormat", CidrInet4NetworkFormat::builder, "10.0.0.0/33", "syntax"),
            new Refused("CidrInet4NetworkFormat", CidrInet4NetworkFormat::builder, "10.0.0.1/8", "hostBits"),
            new Refused("CidrInet4NetworkFormat", () -> CidrInet4NetworkFormat.builder().within(List.of(
                    CidrInet4Network.parse("192.0.2.0/24"))), "198.51.100.0/24", "constraint"),
            new Refused("CidrInet4NetworkFormat", () -> CidrInet4NetworkFormat.builder().minPrefix(16), "10.0.0.0/8",
                    "bound"),
            new Refused("CidrInet6NetworkFormat", CidrInet6NetworkFormat::builder, "::/129", "syntax"),
            new Refused("CidrInet6NetworkFormat", CidrInet6NetworkFormat::builder, "2001:db8::1/32", "hostBits"),
            new Refused("CidrInet6NetworkFormat", () -> CidrInet6NetworkFormat.builder().excluding(List.of(
                    CidrInet6Network.parse("2001:db8::/32"))), "2001:db8:1::/48", "constraint"),
            new Refused("CidrInet6NetworkFormat", () -> CidrInet6NetworkFormat.builder().maxPrefix(32),
                    "2001:db8::/64", "bound"),
            new Refused("HostNameFormat", HostNameFormat::builder, "a..b", "syntax"),
            new Refused("HostNameFormat", () -> HostNameFormat.builder().allowIdn(false), "xn--bcher-kva.example",
                    "constraint"),
            new Refused("HostFormat", HostFormat::builder, "[::1", "syntax"),
            new Refused("HostPortFormat", HostPortFormat::builder, "a.example:8x", "syntax"),
            new Refused("HostPortFormat", () -> HostPortFormat.builder().allowNoPort(false), "a.example",
                    "constraint"),
            new Refused("HostPortFormat", () -> HostPortFormat.builder().maxPort(80), "a.example:8080", "bound"),
            new Refused("MailboxFormat", MailboxFormat::builder, "a.b", "syntax"),
            new Refused("MailboxFormat", () -> MailboxFormat.builder().allowDotAtomDomain(true).maxLength(5),
                    "ab@cd.example", "length"),
            new Refused("IriFormat", IriFormat::builder, "a b", "syntax"),
            new Refused("IriFormat", () -> IriFormat.builder().maxLength(4), "a:bcde", "length"),
            new Refused("IriFormat", () -> IriFormat.builder().allowRelative(false), "a/b", "constraint"),
            new Refused("UriTemplateFormat", UriTemplateFormat::builder, "{a", "syntax"),
            new Refused("UriTemplateFormat", () -> UriTemplateFormat.builder().maxLength(2), "abc", "length"),
            new Refused("UriTemplateFormat", () -> UriTemplateFormat.builder().maxLevel(1), "{+a}", "bound"));

    private static Object format(Refused refused, Recorded recorded) throws ReflectiveOperationException {
        Object builder = refused.builder().get();
        Class<?> format = Class.forName("io.ltr8.internet." + refused.format());
        Class<?> refusal = Class.forName(format.getName() + "$ReadRefusal");
        Object proxy = Proxy.newProxyInstance(refusal.getClassLoader(), new Class<?>[] {refusal}, recorded);
        builder.getClass().getMethod("readRefusal", refusal).invoke(builder, proxy);
        return builder.getClass().getMethod("build").invoke(builder);
    }

    /** The read throws what the refusal answered. */
    private static void refuses(Recorded recorded, Object format, String what, Object... args) throws Exception {
        Class<?>[] types = new Class<?>[args.length];
        for (int i = 0; i < args.length; i++) {
            types[i] = args[i] instanceof byte[] ? byte[].class : args[i] instanceof Integer ? int.class
                    : CharSequence.class;
        }
        recorded.method = null;
        try {
            format.getClass().getMethod("readString", types).invoke(format, args);
            fail(what + " was read");
        } catch (InvocationTargetException e) {
            assertSame(recorded.answer, e.getCause(), what);
        }
    }

    @Test
    void aReadsRefusalIsHandedTheSequenceTheReadWasGiven() throws Exception {
        for (Refused refused : REFUSED) {
            Recorded recorded = new Recorded();
            Object format = format(refused, recorded);
            String what = refused.format() + " " + refused.text();
            String text = new String(refused.text());
            refuses(recorded, format, what, text);
            assertEquals(refused.method(), recorded.method, what);
            if (refused.method().equals("hostBits")) {
                assertEquals(Long.parseLong(text.substring(text.indexOf('/') + 1)), recorded.last,
                        what + ": the text's prefix length, past which a bit is set");
            }
            assertSame(text, recorded.text, what + ": the String read");
            assertEquals(List.of(0, text.length()), List.of(recorded.from, recorded.to), what);

            StringBuilder builder = new StringBuilder(text);
            refuses(recorded, format, what, builder);
            assertSame(builder, recorded.text, what + ": the StringBuilder read");

            String around = "<<" + text + ">";
            refuses(recorded, format, what, around, 2, 2 + text.length());
            assertSame(around, recorded.text, what + ": the String a range was read of");
            assertEquals(List.of(2, 2 + text.length()), List.of(recorded.from, recorded.to), what);

            StringBuilder aroundBuilder = new StringBuilder(around);
            refuses(recorded, format, what, aroundBuilder, 2, 2 + text.length());
            assertSame(aroundBuilder, recorded.text, what + ": the StringBuilder a range was read of");
            assertEquals(List.of(2, 2 + text.length()), List.of(recorded.from, recorded.to), what);

            if (refused.format().equals("UriTemplateFormat")) {
                continue;
            }
            byte[] octets = around.getBytes(StandardCharsets.UTF_8);
            refuses(recorded, format, what, octets, 2, 2 + text.length());
            CharSequence view = assertInstanceOf(CharSequence.class, recorded.text, what);
            assertSame(octets, Octets.source(view), what + ": a view over the caller's own array");
            assertEquals(octets.length, view.length(), what);
            for (int i = 0; i < octets.length; i++) {
                assertEquals((char) (octets[i] & 0xFF), view.charAt(i), what + " at " + i);
            }
            assertEquals(List.of(2, 2 + text.length()), List.of(recorded.from, recorded.to), what);
        }
    }

    /** Each method of every format's read refusal is reached by a case above. */
    @Test
    void everyMethodOfEveryReadRefusalIsReached() throws Exception {
        for (String format : List.of("MacAddressFormat", "Inet4AddressFormat", "Inet6AddressFormat",
                "CidrInet4NetworkFormat", "CidrInet6NetworkFormat", "HostNameFormat", "HostFormat", "HostPortFormat",
                "MailboxFormat", "IriFormat", "UriTemplateFormat")) {
            for (Method method : Class.forName("io.ltr8.internet." + format + "$ReadRefusal").getDeclaredMethods()) {
                if (Modifier.isStatic(method.getModifiers())) {
                    continue;
                }
                assertTrue(REFUSED.stream().anyMatch(r -> r.format().equals(format)
                        && r.method().equals(method.getName())), format + "." + method.getName());
            }
        }
    }
}
