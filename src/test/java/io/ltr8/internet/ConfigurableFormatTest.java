package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.internet.CidrConstraintException.Constraint;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Function;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

/**
 * The formats of addresses and networks: their options, the order they are judged in, and the forms that do not
 * throw.
 */
class ConfigurableFormatTest {

    /** Every text the agreement test runs each format over: each kind of refusal and each kind of acceptance. */
    private static final List<String> TEXTS = List.of("10.2.3.4", "172.16.0.1", "10.1.2.3", "192.168.1.1", "10.0.0",
            "0177.0.0.1", "", "2001:db8::1", "2001:db8:1::5", "fe80::1", "::ffff:10.0.0.1", "1::2::3",
            "10.2.0.0/16", "10.2.0.1/16", "10.0.0.0/8", "10.2.0.0/25", "172.16.0.0/16", "10.1.0.0/16", "10.1.2.0/24",
            "10.0.0.0/33", "10.0.0/8", "2001:db8::/32", "2001:db8:1::/48", "2001:db8:2::/48", "fe80::/10",
            "2001:db8::1/32");

    private static List<CidrInet4Network> v4(String... networks) {
        return Arrays.stream(networks).map(CidrInet4Network::parse).toList();
    }

    private static List<CidrInet6Network> v6(String... networks) {
        return Arrays.stream(networks).map(CidrInet6Network::parse).toList();
    }

    private static final Inet4AddressFormat IPV4 = Inet4AddressFormat.STANDARD;

    private static final Inet6AddressFormat IPV6 = Inet6AddressFormat.STANDARD;

    private static final Inet4AddressFormat PRIVATE_V4 = Inet4AddressFormat.builder()
            .within(v4("10.0.0.0/8", "192.168.0.0/16")).excluding(v4("10.1.0.0/16")).build();

    private static final Inet6AddressFormat DOCUMENTATION_V6 = Inet6AddressFormat.builder()
            .within(v6("2001:db8::/32")).excluding(v6("2001:db8:1::/48")).build();

    private static final CidrInet4NetworkFormat SUBNET_V4 = CidrInet4NetworkFormat.builder()
            .minPrefix(16).maxPrefix(24).within(v4("10.0.0.0/8")).excluding(v4("10.1.0.0/16")).build();

    private static final CidrInet6NetworkFormat SUBNET_V6 = CidrInet6NetworkFormat.builder()
            .minPrefix(32).maxPrefix(64).within(v6("2001:db8::/32")).excluding(v6("2001:db8:1::/48")).build();

    @Test
    void anAddressLiesWithinAndOutsideItsNetworks() {
        assertEquals(IPV4.readInet4Address("10.2.3.4"), PRIVATE_V4.readInet4Address("10.2.3.4"));
        assertEquals(IPV4.readInet4Address("192.168.1.1"), PRIVATE_V4.readInet4Address("192.168.1.1"));
        assertEquals(InternetAddressConstraintException.Constraint.WITHIN, assertThrows(
                InternetAddressConstraintException.class, () -> PRIVATE_V4.readInet4Address("172.16.0.1")).constraint());
        assertEquals(InternetAddressConstraintException.Constraint.EXCLUDING, assertThrows(
                InternetAddressConstraintException.class, () -> PRIVATE_V4.readInet4Address("10.1.2.3")).constraint());
        assertEquals(InternetAddressSyntaxException.Reason.UNEXPECTED_END,
                assertThrows(InternetAddressSyntaxException.class, () -> PRIVATE_V4.readInet4Address("10.0.0")).reason());

        assertEquals(IPV6.readInet6Address("2001:db8::1"), DOCUMENTATION_V6.readInet6Address("2001:db8::1"));
        assertEquals(InternetAddressConstraintException.Constraint.WITHIN, assertThrows(
                InternetAddressConstraintException.class, () -> DOCUMENTATION_V6.readInet6Address("fe80::1")).constraint());
        assertEquals(InternetAddressConstraintException.Constraint.EXCLUDING, assertThrows(
                InternetAddressConstraintException.class, () -> DOCUMENTATION_V6.readInet6Address("2001:db8:1::5"))
                .constraint());
    }

    @Test
    void withinIsJudgedBeforeExcluding() {
        Inet4AddressFormat format = Inet4AddressFormat.builder().within(v4("192.168.0.0/16"))
                .excluding(v4("10.0.0.0/8")).build();
        assertFalse(format.isWritable(IPV4.readInet4Address("10.0.0.1")));
        assertEquals(InternetAddressConstraintException.Constraint.WITHIN, writeRefused(format,
                IPV4.readInet4Address("10.0.0.1")));
    }

    @Test
    void anUnsetWithinAdmitsEveryAddress() {
        Inet4AddressFormat format = Inet4AddressFormat.builder().excluding(v4("10.0.0.0/8")).build();
        assertTrue(format.isValid("203.0.113.1"));
        assertFalse(format.isValid("10.9.9.9"));
        assertTrue(Inet6AddressFormat.builder().build().isValid("::"));
        assertEquals(Optional.empty(), format.within());
        assertEquals(Optional.of(v4("10.0.0.0/8")), format.excluding());
    }

    @Test
    void isWritableJudgesAnAddressValue() {
        assertTrue(PRIVATE_V4.isWritable(IPV4.readInet4Address("10.2.3.4")));
        assertFalse(PRIVATE_V4.isWritable(IPV4.readInet4Address("8.8.8.8")));
        assertEquals(InternetAddressConstraintException.Constraint.WITHIN, writeRefused(PRIVATE_V4,
                IPV4.readInet4Address("8.8.8.8")));
        assertFalse(PRIVATE_V4.isWritable(IPV4.readInet4Address("10.1.0.0")));
        assertEquals(InternetAddressConstraintException.Constraint.EXCLUDING, writeRefused(PRIVATE_V4,
                IPV4.readInet4Address("10.1.0.0")));
        Inet6Address mapped = IPV6.readInet6Address("::ffff:10.0.0.1");
        assertFalse(DOCUMENTATION_V6.isWritable(mapped));
        assertEquals(InternetAddressConstraintException.Constraint.WITHIN, assertThrows(
                InternetAddressConstraintException.class, () -> DOCUMENTATION_V6.write(new StringBuilder(), mapped))
                .constraint());
    }

    @Test
    void aNetworkIsJudgedInOrder() {
        assertEquals(CidrInet4Network.parse("10.2.0.0/16"), SUBNET_V4.readCidrInet4Network("10.2.0.0/16"));
        assertRefused(SUBNET_V4, "10.2.0.1/16", Constraint.ZERO_HOST_BITS);
        assertRefused(SUBNET_V4, "10.0.0.1/8", Constraint.ZERO_HOST_BITS); // and below minPrefix
        assertRefused(SUBNET_V4, "10.0.0.0/8", Constraint.MIN_PREFIX); // and overlapping 10.1.0.0/16
        assertRefused(SUBNET_V4, "10.2.0.0/25", Constraint.MAX_PREFIX);
        assertRefused(SUBNET_V4, "172.16.0.0/16", Constraint.WITHIN);
        assertRefused(SUBNET_V4, "10.1.0.0/16", Constraint.EXCLUDING);
        assertRefused(SUBNET_V4, "10.1.2.0/24", Constraint.EXCLUDING);
        assertRefused(SUBNET_V6, "2001:db8::1/32", Constraint.ZERO_HOST_BITS);
        assertRefused(SUBNET_V6, "2001::/16", Constraint.MIN_PREFIX);
        assertRefused(SUBNET_V6, "2001:db8::/96", Constraint.MAX_PREFIX);
        assertRefused(SUBNET_V6, "fe80::/32", Constraint.WITHIN);
        assertRefused(SUBNET_V6, "2001:db8:1::/48", Constraint.EXCLUDING);
    }

    /** A network wider than an excluded one holds it, so it overlaps it. */
    @Test
    void excludingRefusesOverlapNotOnlyContainment() {
        CidrInet4NetworkFormat format = CidrInet4NetworkFormat.builder().excluding(v4("10.1.0.0/16")).build();
        assertRefused(format, "10.0.0.0/8", Constraint.EXCLUDING);
        assertTrue(format.isValid("10.2.0.0/16"));
    }

    @Test
    void aFormatOfNoOptionsIsReadyToUse() {
        assertEquals(InternetAddress.inet4Address(0xC0000201), IPV4.readInet4Address("192.0.2.1"));
        assertEquals(InternetAddress.inet6Address(0L, 0xFFFFC0000201L), IPV6.readInet6Address("::ffff:192.0.2.1"));
        assertEquals(CidrInet4Network.parse("10.0.0.0/8"), CidrInet4NetworkFormat.STANDARD.readCidrInet4Network(
                "10.0.0.0/8"));
        assertEquals(CidrInet6Network.parse("2001:db8::/32"), CidrInet6NetworkFormat.STANDARD.readCidrInet6Network(
                "2001:db8::/32"));
        assertEquals(Optional.empty(), IPV4.within());
        assertEquals(Optional.empty(), IPV6.excluding());
        assertEquals(OptionalLong.empty(), CidrInet6NetworkFormat.STANDARD.maxPrefix());
        assertRefused(CidrInet6NetworkFormat.STANDARD, "2001:db8::1/32", Constraint.ZERO_HOST_BITS);
    }

    @Test
    void hostBitsAreAlwaysJudged() {
        CidrInet4NetworkFormat unconstrained = CidrInet4NetworkFormat.builder().build();
        assertRefused(unconstrained, "10.1.0.0/8", Constraint.ZERO_HOST_BITS);
        assertTrue(CidrInet4Network.isWellFormed("10.1.0.0/8"));
        assertEquals(OptionalLong.empty(), unconstrained.minPrefix());
        assertEquals(OptionalLong.empty(), unconstrained.maxPrefix());
        assertEquals(Optional.empty(), unconstrained.within());
        assertEquals(OptionalLong.of(16), SUBNET_V4.minPrefix());
        assertEquals(OptionalLong.of(24), SUBNET_V4.maxPrefix());
    }

    @Test
    void isWritableJudgesANetworkValue() {
        assertTrue(SUBNET_V4.isWritable(CidrInet4Network.parse("10.2.3.0/24")));
        CidrInet4Network hostBits = CidrInet4Network.parse("10.2.3.1/24");
        assertFalse(SUBNET_V4.isWritable(hostBits));
        assertEquals(Constraint.ZERO_HOST_BITS, assertThrows(CidrConstraintException.class,
                () -> SUBNET_V4.write(new StringBuilder(), hostBits)).constraint());
        CidrInet6Network outside = CidrInet6Network.parse("fd00::/48");
        assertFalse(SUBNET_V6.isWritable(outside));
        assertEquals(Constraint.WITHIN, assertThrows(CidrConstraintException.class,
                () -> SUBNET_V6.write(new StringBuilder(), outside)).constraint());
    }

    @Test
    void syntaxIsJudgedBeforeTheOptions() {
        assertEquals(CidrSyntaxException.Reason.PREFIX_ABOVE_WIDTH,
                assertThrows(CidrSyntaxException.class, () -> SUBNET_V4.readCidrInet4Network("10.0.0.0/33")).reason());
        assertEquals(CidrSyntaxException.Reason.ADDRESS,
                assertThrows(CidrSyntaxException.class, () -> SUBNET_V4.readCidrInet4Network("10.0.0/8")).reason());
    }

    @Test
    void buildRefusesIncoherentOptions() {
        assertBuildRefused("minPrefix", () -> CidrInet4NetworkFormat.builder().minPrefix(-1).build());
        assertBuildRefused("maxPrefix", () -> CidrInet4NetworkFormat.builder().maxPrefix(33).build());
        assertBuildRefused("maxPrefix", () -> CidrInet6NetworkFormat.builder().maxPrefix(129).build());
        assertBuildRefused("minPrefix", () -> CidrInet4NetworkFormat.builder().minPrefix(20).maxPrefix(10).build());
        assertEquals(OptionalLong.of(128), CidrInet6NetworkFormat.builder().minPrefix(0).maxPrefix(128).build()
                .maxPrefix());
        assertEquals(OptionalLong.of(7), CidrInet4NetworkFormat.builder().minPrefix(7).maxPrefix(7).build()
                .minPrefix());
    }

    @Test
    void anEmptyWithinAdmitsNothingAndBuildsNoFormatWhereAnEmptyExcludingExcludesNothing() {
        assertBuildRefused("within is empty", () -> Inet4AddressFormat.builder().within(List.of()).build());
        assertBuildRefused("within is empty", () -> Inet6AddressFormat.builder().within(List.of()).build());
        assertBuildRefused("within is empty", () -> CidrInet4NetworkFormat.builder().within(List.of()).build());
        assertBuildRefused("within is empty", () -> CidrInet6NetworkFormat.builder().within(List.of()).build());
        assertTrue(Inet4AddressFormat.builder().excluding(List.of()).build().isValid("10.0.0.1"));
        assertTrue(CidrInet6NetworkFormat.builder().excluding(List.of()).build().isValid("2001:db8::/32"));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void buildRefusesANetworkOfTheOtherFamily() {
        List otherFamily6 = v6("::/0");
        assertBuildRefused("within", () -> CidrInet4NetworkFormat.builder().within(otherFamily6).build());
        List otherFamily4 = v4("10.0.0.0/8");
        assertBuildRefused("excluding", () -> Inet6AddressFormat.builder().excluding(otherFamily4).build());
    }

    @Test
    void theNonThrowingFormsAgreeWithTheRead() {
        for (String text : TEXTS) {
            agree(text, PRIVATE_V4::readInet4Address, PRIVATE_V4::tryReadInet4Address, PRIVATE_V4::isValid);
            agree(text, DOCUMENTATION_V6::readInet6Address, DOCUMENTATION_V6::tryReadInet6Address,
                    DOCUMENTATION_V6::isValid);
            agree(text, SUBNET_V4::readCidrInet4Network, SUBNET_V4::tryReadCidrInet4Network, SUBNET_V4::isValid);
            agree(text, SUBNET_V6::readCidrInet6Network, SUBNET_V6::tryReadCidrInet6Network, SUBNET_V6::isValid);
            agree(text, IPV4::readInet4Address, IPV4::tryReadInet4Address, IPV4::isValid);
            agree(text, IPV6::readInet6Address, IPV6::tryReadInet6Address, IPV6::isValid);
            agree(text, CidrInet4Network::parse, CidrInet4Network::tryParse, CidrInet4Network::isWellFormed);
            agree(text, CidrInet6Network::parse, CidrInet6Network::tryParse, CidrInet6Network::isWellFormed);
        }
    }

    private static <T> void agree(String text, Function<String, T> parse, Function<String, Optional<T>> tryParse,
            Predicate<String> isValid) {
        T parsed;
        try {
            parsed = parse.apply(text);
        } catch (InternetAddressSyntaxException | InternetAddressConstraintException | CidrSyntaxException
                 | CidrConstraintException refused) {
            parsed = null;
        }
        assertEquals(Optional.ofNullable(parsed), tryParse.apply(text), text);
        assertEquals(parsed != null, isValid.test(text), text);
    }

    private static InternetAddressConstraintException.Constraint writeRefused(Inet4AddressFormat format,
            Inet4Address address) {
        StringBuilder sink = new StringBuilder();
        InternetAddressConstraintException.Constraint refused = assertThrows(InternetAddressConstraintException.class,
                () -> format.write(sink, address)).constraint();
        assertEquals("", sink.toString());
        return refused;
    }

    private static void assertRefused(CidrInet4NetworkFormat format, String text, Constraint constraint) {
        assertEquals(constraint, assertThrows(CidrConstraintException.class,
                () -> format.readCidrInet4Network(text)).constraint(), text);
        assertTrue(format.tryReadCidrInet4Network(text).isEmpty(), text);
        assertFalse(format.isValid(text), text);
    }

    private static void assertRefused(CidrInet6NetworkFormat format, String text, Constraint constraint) {
        assertEquals(constraint, assertThrows(CidrConstraintException.class,
                () -> format.readCidrInet6Network(text)).constraint(), text);
        assertTrue(format.tryReadCidrInet6Network(text).isEmpty(), text);
        assertFalse(format.isValid(text), text);
    }

    private static void assertBuildRefused(String option, Runnable build) {
        String message = assertThrows(IllegalArgumentException.class, build::run).getMessage();
        assertTrue(message.startsWith(option), message);
    }
}
