package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * Every figure a {@code bound} or a {@code length} method of a refusal is handed, of each format that has one, read and
 * write: the constraint, the figure of the text or the value, and the bound of that constraint, the format having both
 * bounds set and apart, so that one is never handed for the other. A length is counted in code points, from the start
 * of the text or the range, a surrogate pair or the octets of one character counting one; a range sits inside a longer
 * text, so that a count from its start is seen to be one.
 */
class BoundFiguresHandedTest {

    private static final String PAIR = "\uD83D\uDE00";

    /** A refusal of any of the formats' interfaces, which records the last call and answers an exception it holds. */
    private static final class Recorded implements InvocationHandler {

        final RuntimeException answer = new RuntimeException("held", null, false, false) {
        };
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
         * The call is refused with the held exception through {@code method}, whose last three arguments are
         * {@code constraint}, {@code figure} and {@code bound}.
         */
        void refuses(Executable call, String method, Enum<?> constraint, long figure, long bound) {
            this.method = null;
            assertSame(answer, assertThrows(RuntimeException.class, call));
            assertEquals(method, this.method);
            int n = handed.length;
            assertEquals(constraint, handed[n - 3], method);
            assertEquals(figure, ((Number) handed[n - 2]).longValue(), method + "'s figure of " + constraint);
            assertEquals(bound, ((Number) handed[n - 1]).longValue(), method + "'s bound of " + constraint);
        }
    }

    /** {@code text} inside a longer text, and the same as UTF-8 octets, each read over the range. */
    private static void readsRefuse(Recorded recorded, ReadOf read, String text, String method, Enum<?> constraint,
            long figure, long bound) {
        String buffer = "[" + text + "]";
        byte[] octets = buffer.getBytes(StandardCharsets.UTF_8);
        recorded.refuses(() -> read.of(text, 0, text.length()), method, constraint, figure, bound);
        recorded.refuses(() -> read.of(buffer, 1, buffer.length() - 1), method, constraint, figure, bound);
        if (read.octets() != null) {
            recorded.refuses(() -> read.octets().of(octets, 1, octets.length - 1), method, constraint, figure, bound);
        }
    }

    /** A format's {@code readString} over a range of text, and over a range of octets where the format has one. */
    private record ReadOf(TextRead text, OctetRead octets) {
        Object of(CharSequence sequence, int from, int to) {
            return text.of(sequence, from, to);
        }
    }

    @FunctionalInterface
    private interface TextRead {
        Object of(CharSequence text, int from, int to);
    }

    @FunctionalInterface
    private interface OctetRead {
        Object of(byte[] text, int from, int to);
    }

    @Test
    void anIpv4NetworksPrefixLengthIsHandedWithTheBoundItBreaks() {
        Recorded read = new Recorded();
        Recorded write = new Recorded();
        CidrInet4NetworkFormat format = CidrInet4NetworkFormat.builder().minPrefix(16).maxPrefix(24)
                .readRefusal(read.as(CidrInet4NetworkFormat.ReadRefusal.class))
                .writeRefusal(write.as(CidrInet4NetworkFormat.WriteRefusal.class)).build();
        CidrConstraintException.Constraint min = CidrConstraintException.Constraint.MIN_PREFIX;
        CidrConstraintException.Constraint max = CidrConstraintException.Constraint.MAX_PREFIX;
        ReadOf reads = new ReadOf(format::readString, format::readString);
        readsRefuse(read, reads, "10.0.0.0/8", "bound", min, 8, 16);
        readsRefuse(read, reads, "10.0.0.0/28", "bound", max, 28, 24);
        StringBuilder sink = new StringBuilder();
        for (int[] network : new int[][] {{0x0A000000, 8, 16}, {0x0A000000, 28, 24}}) {
            CidrConstraintException.Constraint broken = network[1] < 16 ? min : max;
            CidrInet4Network value = CidrInet4Network.of(network[0], network[1]);
            write.refuses(() -> format.write(sink, value), "bound", broken, network[1], network[2]);
            write.refuses(() -> format.write(sink, network[0], network[1]), "bound", broken, network[1], network[2]);
            write.refuses(() -> format.write(new byte[32], 0, network[0], network[1]), "bound", broken, network[1],
                    network[2]);
            write.refuses(() -> format.write(sink, value.text()), "bound", broken, network[1], network[2]);
        }
        assertEquals("", sink.toString());
    }

    @Test
    void anIpv6NetworksPrefixLengthIsHandedWithTheBoundItBreaks() {
        Recorded read = new Recorded();
        Recorded write = new Recorded();
        CidrInet6NetworkFormat format = CidrInet6NetworkFormat.builder().minPrefix(32).maxPrefix(64)
                .readRefusal(read.as(CidrInet6NetworkFormat.ReadRefusal.class))
                .writeRefusal(write.as(CidrInet6NetworkFormat.WriteRefusal.class)).build();
        CidrConstraintException.Constraint min = CidrConstraintException.Constraint.MIN_PREFIX;
        CidrConstraintException.Constraint max = CidrConstraintException.Constraint.MAX_PREFIX;
        ReadOf reads = new ReadOf(format::readString, format::readString);
        readsRefuse(read, reads, "2001::/16", "bound", min, 16, 32);
        readsRefuse(read, reads, "2001:db8::/96", "bound", max, 96, 64);
        StringBuilder sink = new StringBuilder();
        for (int[] network : new int[][] {{16, 32}, {96, 64}}) {
            CidrConstraintException.Constraint broken = network[0] < 32 ? min : max;
            long high = network[0] < 32 ? 0x2001000000000000L : 0x20010DB800000000L;
            CidrInet6Network value = CidrInet6Network.of(high, 0L, network[0]);
            write.refuses(() -> format.write(sink, value), "bound", broken, network[0], network[1]);
            write.refuses(() -> format.write(sink, high, 0L, network[0]), "bound", broken, network[0], network[1]);
            write.refuses(() -> format.write(new byte[64], 0, high, 0L, network[0]), "bound", broken, network[0],
                    network[1]);
            write.refuses(() -> format.write(sink, value.text()), "bound", broken, network[0], network[1]);
        }
        assertEquals("", sink.toString());
    }

    @Test
    void aPortIsHandedWithTheBoundItBreaks() {
        Recorded read = new Recorded();
        Recorded write = new Recorded();
        HostPortFormat format = HostPortFormat.builder().minPort(1000).maxPort(9000)
                .readRefusal(read.as(HostPortFormat.ReadRefusal.class))
                .writeRefusal(write.as(HostPortFormat.WriteRefusal.class)).build();
        HostPortConstraintException.Constraint min = HostPortConstraintException.Constraint.MIN_PORT;
        HostPortConstraintException.Constraint max = HostPortConstraintException.Constraint.MAX_PORT;
        ReadOf reads = new ReadOf(format::readString, format::readString);
        readsRefuse(read, reads, "example.com:80", "bound", min, 80, 1000);
        readsRefuse(read, reads, "[::1]:9001", "bound", max, 9001, 9000);
        readsRefuse(read, reads, "192.0.2.1:0999", "bound", min, 999, 1000);
        StringBuilder sink = new StringBuilder();
        for (int[] port : new int[][] {{80, 1000}, {9001, 9000}}) {
            HostPortConstraintException.Constraint broken = port[0] < 1000 ? min : max;
            HostPort value = HostPortFormat.STANDARD.readHostPort("example.com:" + port[0]);
            write.refuses(() -> format.write(sink, value), "bound", broken, port[0], port[1]);
            write.refuses(() -> format.write(sink, 0xC0000201, port[0]), "bound", broken, port[0], port[1]);
            write.refuses(() -> format.write(sink, 0L, 1L, port[0]), "bound", broken, port[0], port[1]);
            write.refuses(() -> format.write(sink, value.text()), "bound", broken, port[0], port[1]);
        }
        assertEquals("", sink.toString());
    }

    @Test
    void aTemplatesLevelIsHandedWithTheBoundItBreaks() {
        Recorded read = new Recorded();
        Recorded write = new Recorded();
        UriTemplateFormat format = UriTemplateFormat.builder().maxLevel(2)
                .readRefusal(read.as(UriTemplateFormat.ReadRefusal.class))
                .writeRefusal(write.as(UriTemplateFormat.WriteRefusal.class)).build();
        UriTemplateConstraintException.Constraint level = UriTemplateConstraintException.Constraint.MAX_LEVEL;
        readsRefuse(read, new ReadOf(format::readString, null), "{/a}", "bound", level, 3, 2);
        readsRefuse(read, new ReadOf(format::readString, null), "{a,b}", "bound", level, 3, 2);
        UriTemplate four = UriTemplateFormat.STANDARD.readUriTemplate("{a*}");
        write.refuses(() -> format.write(new StringBuilder(), four), "bound", level, 4, 2);
        write.refuses(() -> format.write(new StringBuilder(), "{a:3}"), "bound", level, 4, 2);
    }

    @Test
    void aTemplatesLengthIsCountedInCodePointsAndHandedWithTheBoundItBreaks() {
        Recorded read = new Recorded();
        Recorded write = new Recorded();
        UriTemplateFormat format = UriTemplateFormat.builder().minLength(4).maxLength(6)
                .readRefusal(read.as(UriTemplateFormat.ReadRefusal.class))
                .writeRefusal(write.as(UriTemplateFormat.WriteRefusal.class)).build();
        UriTemplateConstraintException.Constraint min = UriTemplateConstraintException.Constraint.MIN_LENGTH;
        UriTemplateConstraintException.Constraint max = UriTemplateConstraintException.Constraint.MAX_LENGTH;
        lengths(read, write, new ReadOf(format::readString, null), text -> format.write(new StringBuilder(), text),
                template -> format.write(new StringBuilder(), UriTemplateFormat.STANDARD.readUriTemplate(template)),
                min, max);
    }

    @Test
    void aReferencesLengthIsCountedInCodePointsAndHandedWithTheBoundItBreaks() {
        Recorded read = new Recorded();
        Recorded write = new Recorded();
        IriFormat format = IriFormat.builder().minLength(4).maxLength(6)
                .readRefusal(read.as(IriFormat.ReadRefusal.class))
                .writeRefusal(write.as(IriFormat.WriteRefusal.class)).build();
        lengths(read, write, new ReadOf(format::readString, format::readString),
                text -> format.write(new StringBuilder(), text),
                text -> format.write(new StringBuilder(), IriFormat.STANDARD.readIri(text)),
                IriConstraintException.Constraint.MIN_LENGTH, IriConstraintException.Constraint.MAX_LENGTH);
    }

    @Test
    void aMailboxsLengthIsCountedInCodePointsAndHandedWithTheBoundItBreaks() {
        Recorded read = new Recorded();
        Recorded write = new Recorded();
        MailboxFormat wide = MailboxFormat.builder().allowDotAtomDomain(true).allowInternationalized(true).build();
        MailboxFormat format = MailboxFormat.builder().allowDotAtomDomain(true).allowInternationalized(true)
                .minLength(5).maxLength(8).readRefusal(read.as(MailboxFormat.ReadRefusal.class))
                .writeRefusal(write.as(MailboxFormat.WriteRefusal.class)).build();
        MailboxConstraintException.Constraint min = MailboxConstraintException.Constraint.MIN_LENGTH;
        MailboxConstraintException.Constraint max = MailboxConstraintException.Constraint.MAX_LENGTH;
        ReadOf reads = new ReadOf(format::readString, format::readString);
        for (String[] refused : new String[][] {{"a@b", "3"}, {"a" + PAIR + "@b", "4"}, {"ab" + PAIR + "cdef@g", "9"},
            {"a" + PAIR + PAIR + PAIR + "bcde@f", "10"}}) {
            String text = refused[0];
            long count = Long.parseLong(refused[1]);
            assertEquals(count, text.codePointCount(0, text.length()), text);
            MailboxConstraintException.Constraint broken = count < 5 ? min : max;
            long bound = count < 5 ? 5 : 8;
            readsRefuse(read, reads, text, "length", broken, count, bound);
            write.refuses(() -> format.write(new StringBuilder(), text), "length", broken, count, bound);
            Mailbox value = wide.readMailbox(text);
            write.refuses(() -> format.write(new StringBuilder(), value), "length", broken, count, bound);
        }
    }

    /**
     * A text of each length either side of the bounds of 4 and 6, of ASCII and with a surrogate pair, at its start and
     * after an ASCII character, read and written, as a text and as the value read from it.
     */
    private static void lengths(Recorded read, Recorded write, ReadOf reads, TextWrite text, TextWrite value,
            Enum<?> min, Enum<?> max) {
        for (String refused : new String[] {"abc", "a" + PAIR + "b", PAIR + PAIR + "a", "abcdefg", "a" + PAIR
                + "bcdef", PAIR + "abcdef", "ab" + PAIR + PAIR + PAIR + PAIR + PAIR}) {
            long count = refused.codePointCount(0, refused.length());
            Enum<?> broken = count < 4 ? min : max;
            long bound = count < 4 ? 4 : 6;
            readsRefuse(read, reads, refused, "length", broken, count, bound);
            write.refuses(() -> text.write(refused), "length", broken, count, bound);
            write.refuses(() -> value.write(refused), "length", broken, count, bound);
        }
    }

    @FunctionalInterface
    private interface TextWrite {
        void write(String text);
    }
}
