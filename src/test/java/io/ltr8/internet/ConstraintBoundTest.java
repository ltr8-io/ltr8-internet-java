package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * Every constant of every constraint exception, read and written: the library's own exception's {@code bound()} is the
 * figure of the option broken, the one a caller's refusal is handed as {@code bound}, or -1 where the constraint has no
 * such figure and the hook is handed none; never a figure of the text. Each format sets its bounds apart from the
 * figures of its texts, so that one is never answered for the other.
 */
class ConstraintBoundTest {

    /** A refusal of any format's interface, which records what it is handed and answers an exception it holds. */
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

        /** The bound the last call was handed: the last argument of {@code bound} and {@code length}, else -1. */
        long bound() {
            return method.equals("bound") || method.equals("length") ? ((Number) handed[handed.length - 1]).longValue()
                    : -1;
        }
    }

    /** A format built twice from one builder's options: with the library's refusals, and with recorded ones. */
    private record Pair<F>(F own, F caller, Recorded read, Recorded write) {
    }

    /**
     * {@code own} throws {@code type} for {@code constraint}, whose {@code bound()} is {@code bound}, and {@code caller},
     * the same call on the format of recorded refusals, hands that bound to its hook.
     */
    private static <E extends RuntimeException> void agrees(Class<E> type, Function<E, Enum<?>> constraint,
            Function<E, Long> accessor, Enum<?> expected, long bound, Executable own, Executable caller,
            Recorded recorded) {
        E thrown = assertThrows(type, own);
        assertEquals(expected, constraint.apply(thrown));
        assertEquals(bound, accessor.apply(thrown), expected + "'s bound()");
        recorded.method = null;
        assertSame(recorded.answer, assertThrows(RuntimeException.class, caller));
        assertEquals(bound, recorded.bound(), expected + "'s bound handed to " + recorded.method);
    }

    @Test
    void aNetworksBoundIsItsPrefixBoundAndMinusOneForTheRest() {
        Set<CidrConstraintException.Constraint> seen = EnumSet.noneOf(CidrConstraintException.Constraint.class);
        for (Object[] row : new Object[][] {
            {"minPrefix", "10.0.0.0/8", CidrConstraintException.Constraint.MIN_PREFIX, 16L},
            {"maxPrefix", "10.0.0.0/28", CidrConstraintException.Constraint.MAX_PREFIX, 24L},
            {"", "10.0.0.1/16", CidrConstraintException.Constraint.ZERO_HOST_BITS, -1L},
            {"", "192.168.0.0/16", CidrConstraintException.Constraint.WITHIN, -1L},
            {"", "10.1.0.0/20", CidrConstraintException.Constraint.EXCLUDING, -1L}}) {
            CidrConstraintException.Constraint expected = (CidrConstraintException.Constraint) row[2];
            Recorded read = new Recorded();
            Recorded write = new Recorded();
            Function<Ipv4NetworkFormat.Builder, Ipv4NetworkFormat.Builder> options = b -> b.minPrefix(16)
                    .maxPrefix(24).within(List.of(CidrInet4Network.parse("10.0.0.0/8")))
                    .excluding(List.of(CidrInet4Network.parse("10.1.0.0/16")));
            Ipv4NetworkFormat own = options.apply(Ipv4NetworkFormat.builder()).build();
            Ipv4NetworkFormat caller = options.apply(Ipv4NetworkFormat.builder())
                    .readRefusal(read.as(Ipv4NetworkFormat.ReadRefusal.class))
                    .writeRefusal(write.as(Ipv4NetworkFormat.WriteRefusal.class)).build();
            String text = (String) row[1];
            long bound = (Long) row[3];
            agrees(CidrConstraintException.class, CidrConstraintException::constraint, CidrConstraintException::bound,
                    expected, bound, () -> own.readString(text), () -> caller.readString(text), read);
            agrees(CidrConstraintException.class, CidrConstraintException::constraint, CidrConstraintException::bound,
                    expected, bound, () -> own.write(new StringBuilder(), text),
                    () -> caller.write(new StringBuilder(), text), write);
            seen.add(expected);
        }
        assertEquals(EnumSet.allOf(CidrConstraintException.Constraint.class), seen);
        Recorded read = new Recorded();
        Ipv6NetworkFormat own = Ipv6NetworkFormat.builder().minPrefix(32).maxPrefix(64).build();
        Ipv6NetworkFormat caller = Ipv6NetworkFormat.builder().minPrefix(32).maxPrefix(64)
                .readRefusal(read.as(Ipv6NetworkFormat.ReadRefusal.class)).build();
        agrees(CidrConstraintException.class, CidrConstraintException::constraint, CidrConstraintException::bound,
                CidrConstraintException.Constraint.MIN_PREFIX, 32, () -> own.readString("2001::/16"),
                () -> caller.readString("2001::/16"), read);
        agrees(CidrConstraintException.class, CidrConstraintException::constraint, CidrConstraintException::bound,
                CidrConstraintException.Constraint.MAX_PREFIX, 64, () -> own.readString("2001:db8::/96"),
                () -> caller.readString("2001:db8::/96"), read);
    }

    @Test
    void aHostAndPortsBoundIsItsPortBound() {
        Set<HostPortConstraintException.Constraint> seen = EnumSet.noneOf(HostPortConstraintException.Constraint.class);
        for (Object[] row : new Object[][] {
            {"example.com:80", HostPortConstraintException.Constraint.MIN_PORT, 1000L},
            {"[::1]:9001", HostPortConstraintException.Constraint.MAX_PORT, 9000L}}) {
            HostPortConstraintException.Constraint expected = (HostPortConstraintException.Constraint) row[1];
            Recorded read = new Recorded();
            Recorded write = new Recorded();
            HostPortFormat own = HostPortFormat.builder().minPort(1000).maxPort(9000).build();
            HostPortFormat caller = HostPortFormat.builder().minPort(1000).maxPort(9000)
                    .readRefusal(read.as(HostPortFormat.ReadRefusal.class))
                    .writeRefusal(write.as(HostPortFormat.WriteRefusal.class)).build();
            String text = (String) row[0];
            long bound = (Long) row[2];
            agrees(HostPortConstraintException.class, HostPortConstraintException::constraint,
                    HostPortConstraintException::bound, expected, bound, () -> own.readString(text),
                    () -> caller.readString(text), read);
            HostPort value = HostPortFormat.STANDARD.readHostPort(text);
            agrees(HostPortConstraintException.class, HostPortConstraintException::constraint,
                    HostPortConstraintException::bound, expected, bound, () -> own.write(new StringBuilder(), value),
                    () -> caller.write(new StringBuilder(), value), write);
            seen.add(expected);
        }
        assertEquals(EnumSet.allOf(HostPortConstraintException.Constraint.class), seen);
    }

    @Test
    void aTemplatesBoundIsItsLengthBoundOrItsMaximumLevel() {
        Set<UriTemplateConstraintException.Constraint> seen =
                EnumSet.noneOf(UriTemplateConstraintException.Constraint.class);
        for (Object[] row : new Object[][] {
            {"{a}", UriTemplateConstraintException.Constraint.MIN_LENGTH, 5L},
            {"/{a}/{b}/{c}", UriTemplateConstraintException.Constraint.MAX_LENGTH, 9L},
            {"{/abc}", UriTemplateConstraintException.Constraint.MAX_LEVEL, 2L}}) {
            UriTemplateConstraintException.Constraint expected = (UriTemplateConstraintException.Constraint) row[1];
            Recorded read = new Recorded();
            Recorded write = new Recorded();
            UriTemplateFormat own = UriTemplateFormat.builder().minLength(5).maxLength(9).maxLevel(2).build();
            UriTemplateFormat caller = UriTemplateFormat.builder().minLength(5).maxLength(9).maxLevel(2)
                    .readRefusal(read.as(UriTemplateFormat.ReadRefusal.class))
                    .writeRefusal(write.as(UriTemplateFormat.WriteRefusal.class)).build();
            String text = (String) row[0];
            long bound = (Long) row[2];
            agrees(UriTemplateConstraintException.class, UriTemplateConstraintException::constraint,
                    UriTemplateConstraintException::bound, expected, bound, () -> own.readUriTemplate(text),
                    () -> caller.readUriTemplate(text), read);
            UriTemplate value = UriTemplateFormat.STANDARD.readUriTemplate(text);
            agrees(UriTemplateConstraintException.class, UriTemplateConstraintException::constraint,
                    UriTemplateConstraintException::bound, expected, bound, () -> own.write(new StringBuilder(), value),
                    () -> caller.write(new StringBuilder(), value), write);
            seen.add(expected);
        }
        assertEquals(EnumSet.allOf(UriTemplateConstraintException.Constraint.class), seen);
    }

    @Test
    void aReferencesBoundIsItsLengthBoundAndMinusOneForItsSchemes() {
        Set<IriConstraintException.Constraint> seen = EnumSet.noneOf(IriConstraintException.Constraint.class);
        for (Object[] row : new Object[][] {
            {"https:", IriConstraintException.Constraint.MIN_LENGTH, 7L},
            {"https://example.com/", IriConstraintException.Constraint.MAX_LENGTH, 12L},
            {"http://a", IriConstraintException.Constraint.SCHEMES, -1L}}) {
            IriConstraintException.Constraint expected = (IriConstraintException.Constraint) row[1];
            Recorded read = new Recorded();
            Recorded write = new Recorded();
            IriFormat own = IriFormat.builder().minLength(7).maxLength(12).schemes(List.of("https")).build();
            IriFormat caller = IriFormat.builder().minLength(7).maxLength(12).schemes(List.of("https"))
                    .readRefusal(read.as(IriFormat.ReadRefusal.class))
                    .writeRefusal(write.as(IriFormat.WriteRefusal.class)).build();
            String text = (String) row[0];
            long bound = (Long) row[2];
            agrees(IriConstraintException.class, IriConstraintException::constraint, IriConstraintException::bound,
                    expected, bound, () -> own.readIri(text), () -> caller.readIri(text), read);
            Iri value = IriFormat.STANDARD.readIri(text);
            agrees(IriConstraintException.class, IriConstraintException::constraint, IriConstraintException::bound,
                    expected, bound, () -> own.write(new StringBuilder(), value),
                    () -> caller.write(new StringBuilder(), value), write);
            seen.add(expected);
        }
        assertEquals(EnumSet.allOf(IriConstraintException.Constraint.class), seen);
    }

    @Test
    void aMailboxsBoundIsItsLengthBound() {
        Set<MailboxConstraintException.Constraint> seen = EnumSet.noneOf(MailboxConstraintException.Constraint.class);
        for (Object[] row : new Object[][] {
            {"a@b.c", MailboxConstraintException.Constraint.MIN_LENGTH, 7L},
            {"abcdef@example.com", MailboxConstraintException.Constraint.MAX_LENGTH, 12L}}) {
            MailboxConstraintException.Constraint expected = (MailboxConstraintException.Constraint) row[1];
            Recorded read = new Recorded();
            Recorded write = new Recorded();
            MailboxFormat own = MailboxFormat.builder().allowDotAtomDomain(true).minLength(7).maxLength(12).build();
            MailboxFormat caller = MailboxFormat.builder().allowDotAtomDomain(true).minLength(7).maxLength(12)
                    .readRefusal(read.as(MailboxFormat.ReadRefusal.class))
                    .writeRefusal(write.as(MailboxFormat.WriteRefusal.class)).build();
            String text = (String) row[0];
            long bound = (Long) row[2];
            agrees(MailboxConstraintException.class, MailboxConstraintException::constraint,
                    MailboxConstraintException::bound, expected, bound, () -> own.readMailbox(text),
                    () -> caller.readMailbox(text), read);
            Mailbox value = MailboxFormat.STANDARD.readMailbox(text);
            agrees(MailboxConstraintException.class, MailboxConstraintException::constraint,
                    MailboxConstraintException::bound, expected, bound, () -> own.write(new StringBuilder(), value),
                    () -> caller.write(new StringBuilder(), value), write);
            seen.add(expected);
        }
        assertEquals(EnumSet.allOf(MailboxConstraintException.Constraint.class), seen);
    }

    /** An address's two constraints are sets, with no figure: its exception has no {@code bound()} at all. */
    @Test
    void anAddressesConstraintsAreSetsAndItsExceptionHasNoBound() {
        assertEquals(EnumSet.of(InternetAddressConstraintException.Constraint.WITHIN,
                InternetAddressConstraintException.Constraint.EXCLUDING),
                EnumSet.allOf(InternetAddressConstraintException.Constraint.class));
        assertThrows(NoSuchMethodException.class, () -> InternetAddressConstraintException.class.getMethod("bound"));
    }

    /** Every constraint exception's {@code bound()} is a {@code long}, as its {@code count()} is. */
    @Test
    void everyBoundIsALong() throws NoSuchMethodException {
        for (Class<?> type : List.of(CidrConstraintException.class, HostPortConstraintException.class,
                UriTemplateConstraintException.class, IriConstraintException.class, MailboxConstraintException.class)) {
            assertEquals(long.class, type.getMethod("bound").getReturnType(), type::toString);
        }
    }
}
