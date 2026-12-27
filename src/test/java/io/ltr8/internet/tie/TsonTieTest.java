package io.ltr8.internet.tie;

import static java.lang.invoke.MethodType.methodType;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.internet.CidrConstraintException;
import io.ltr8.internet.CidrInet4Network;
import io.ltr8.internet.CidrInet4NetworkFormat;
import io.ltr8.internet.CidrInet4NetworkValue;
import io.ltr8.internet.CidrInet6Network;
import io.ltr8.internet.CidrInet6NetworkFormat;
import io.ltr8.internet.CidrInet6NetworkValue;
import io.ltr8.internet.Host;
import io.ltr8.internet.HostFormat;
import io.ltr8.internet.HostName;
import io.ltr8.internet.HostNameConstraintException;
import io.ltr8.internet.HostNameFormat;
import io.ltr8.internet.HostPort;
import io.ltr8.internet.HostPortFormat;
import io.ltr8.internet.Inet4AddressFormat;
import io.ltr8.internet.Inet4AddressValue;
import io.ltr8.internet.Inet6AddressFormat;
import io.ltr8.internet.Inet6AddressValue;
import io.ltr8.internet.InternetAddressConstraintException;
import io.ltr8.internet.Iri;
import io.ltr8.internet.IriConstraintException;
import io.ltr8.internet.IriFormat;
import io.ltr8.internet.MacAddressFormat;
import io.ltr8.internet.MacAddressSyntaxException;
import io.ltr8.internet.MacAddressValue;
import io.ltr8.internet.Mailbox;
import io.ltr8.internet.MailboxFormat;
import io.ltr8.internet.UriTemplate;
import io.ltr8.internet.UriTemplateFormat;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * A caller shaped as TSON's tie: a type's facets, as TSON's network records hold them, made into one configured
 * format, and a field's Java type bound to method handles on it, {@code (CharSequence)T} and
 * {@code (StringBuilder,T)void}, by rule and with no table: the read is {@code read} and the type's simple name, so
 * {@code readInet4Address}, {@code readHostName}, {@code readLong} and {@code readString}; the write is {@code write}
 * of the type. The one extension of the rule is an array: {@code byte[]} is {@code readBytes}. A type of the caller's
 * own is read through {@code readValue} with its value function inserted when the tie is made, and written through the
 * write of its parts, the record's components, in order. No part of it is the library's; the records copy the shape
 * of TSON's {@code Ipv4Type}, {@code Ipv6Type}, {@code Cidr4Type}, {@code Cidr6Type}, {@code MacType},
 * {@code HostnameType}, {@code HostType}, {@code UriType}, {@code IriType} and {@code EmailType}, less their type
 * chain, their spec and their text facets, and nothing of TSON is used. TSON has no type of a host and port or of a
 * URI template; {@code HostPortType} and {@code UriTemplateType} are this test's.
 */
class TsonTieTest {

    // The facets, as TSON's records hold them, but for its type chain, its spec and its text facets.

    record Ipv4Type(Optional<List<CidrInet4Network>> within, List<CidrInet4Network> excluding) {
    }

    record Ipv6Type(Optional<List<CidrInet6Network>> within, List<CidrInet6Network> excluding) {
    }

    record Cidr4Type(Optional<Long> minPrefix, Optional<Long> maxPrefix, Optional<List<CidrInet4Network>> within,
            List<CidrInet4Network> excluding) {
    }

    record Cidr6Type(Optional<Long> minPrefix, Optional<Long> maxPrefix, Optional<List<CidrInet6Network>> within,
            List<CidrInet6Network> excluding) {
    }

    record MacType() {
    }

    record HostnameType(boolean allowIdn) {
    }

    record HostType() {
    }

    record HostPortType(boolean allowIdn, boolean allowNoPort, Optional<Long> minPort, Optional<Long> maxPort) {
    }

    record UriType(Optional<Long> minLength, Optional<Long> maxLength, Optional<List<String>> schemes,
            boolean allowRelative, boolean allowFragment) {
    }

    record IriType(Optional<Long> minLength, Optional<Long> maxLength, Optional<List<String>> schemes,
            boolean allowRelative, boolean allowFragment) {
    }

    record EmailType(Optional<Long> minLength, Optional<Long> maxLength) {
    }

    record UriTemplateType(Optional<Long> minLength, Optional<Long> maxLength, Optional<Long> maxLevel) {
    }

    // The facets made into one configured format.

    static Inet4AddressFormat configure(Ipv4Type facets) {
        Inet4AddressFormat.Builder builder = Inet4AddressFormat.builder().excluding(facets.excluding());
        facets.within().ifPresent(builder::within);
        return builder.build();
    }

    static Inet6AddressFormat configure(Ipv6Type facets) {
        Inet6AddressFormat.Builder builder = Inet6AddressFormat.builder().excluding(facets.excluding());
        facets.within().ifPresent(builder::within);
        return builder.build();
    }

    static CidrInet4NetworkFormat configure(Cidr4Type facets) {
        CidrInet4NetworkFormat.Builder builder = CidrInet4NetworkFormat.builder().excluding(facets.excluding());
        facets.minPrefix().ifPresent(prefix -> builder.minPrefix(Math.toIntExact(prefix)));
        facets.maxPrefix().ifPresent(prefix -> builder.maxPrefix(Math.toIntExact(prefix)));
        facets.within().ifPresent(builder::within);
        return builder.build();
    }

    static CidrInet6NetworkFormat configure(Cidr6Type facets) {
        CidrInet6NetworkFormat.Builder builder = CidrInet6NetworkFormat.builder().excluding(facets.excluding());
        facets.minPrefix().ifPresent(prefix -> builder.minPrefix(Math.toIntExact(prefix)));
        facets.maxPrefix().ifPresent(prefix -> builder.maxPrefix(Math.toIntExact(prefix)));
        facets.within().ifPresent(builder::within);
        return builder.build();
    }

    /** TSON's {@code mac} is an EUI-48, which is the format's default width. */
    static MacAddressFormat configure(MacType facets) {
        return MacAddressFormat.builder().build();
    }

    static HostNameFormat configure(HostnameType facets) {
        return HostNameFormat.builder().allowIdn(facets.allowIdn()).build();
    }

    static HostFormat configure(HostType facets) {
        return HostFormat.builder().build();
    }

    static HostPortFormat configure(HostPortType facets) {
        HostPortFormat.Builder builder = HostPortFormat.builder().allowIdn(facets.allowIdn())
                .allowNoPort(facets.allowNoPort());
        facets.minPort().ifPresent(port -> builder.minPort(Math.toIntExact(port)));
        facets.maxPort().ifPresent(port -> builder.maxPort(Math.toIntExact(port)));
        return builder.build();
    }

    static IriFormat configure(UriType facets) {
        return reference(Iri.Grammar.URI, facets.minLength(), facets.maxLength(), facets.schemes(),
                facets.allowRelative(), facets.allowFragment());
    }

    static IriFormat configure(IriType facets) {
        return reference(Iri.Grammar.IRI, facets.minLength(), facets.maxLength(), facets.schemes(),
                facets.allowRelative(), facets.allowFragment());
    }

    private static IriFormat reference(Iri.Grammar grammar, Optional<Long> minLength, Optional<Long> maxLength,
            Optional<List<String>> schemes, boolean allowRelative, boolean allowFragment) {
        IriFormat.Builder builder = IriFormat.builder().grammar(grammar).allowRelative(allowRelative)
                .allowFragment(allowFragment);
        minLength.ifPresent(length -> builder.minLength(Math.toIntExact(length)));
        maxLength.ifPresent(length -> builder.maxLength(Math.toIntExact(length)));
        schemes.ifPresent(builder::schemes);
        return builder.build();
    }

    /** TSON reads an {@code email} with a dot-atom domain, as its module does today. */
    static MailboxFormat configure(EmailType facets) {
        MailboxFormat.Builder builder = MailboxFormat.builder().allowDotAtomDomain(true);
        facets.minLength().ifPresent(length -> builder.minLength(Math.toIntExact(length)));
        facets.maxLength().ifPresent(length -> builder.maxLength(Math.toIntExact(length)));
        return builder.build();
    }

    static UriTemplateFormat configure(UriTemplateType facets) {
        UriTemplateFormat.Builder builder = UriTemplateFormat.builder();
        facets.minLength().ifPresent(length -> builder.minLength(Math.toIntExact(length)));
        facets.maxLength().ifPresent(length -> builder.maxLength(Math.toIntExact(length)));
        facets.maxLevel().ifPresent(level -> builder.maxLevel(Math.toIntExact(level)));
        return builder.build();
    }

    // The tie: a Java type to its read and its write, each a method handle bound to the format.

    record Tie(MethodHandle read, MethodHandle readRange, MethodHandle write) {
    }

    private static final MethodHandles.Lookup PUBLIC = MethodHandles.publicLookup();

    /**
     * The one public instance method of {@code of} of the shape {@code returns(parameters)}, found by its signature and
     * never by its name, as TSON's tie finds it, among the methods a tie binds. None is a type the format does not read
     * or write, refused here, at configuration; two are a fault of the format, since the tie cannot choose between
     * them.
     */
    private static Method shaped(Class<?> of, Class<?> returns, Class<?>... parameters) throws NoSuchMethodException {
        Method found = null;
        for (Method method : of.getMethods()) {
            if (bound(method) && method.getReturnType() == returns
                    && Arrays.equals(method.getParameterTypes(), parameters)) {
                if (found != null) {
                    throw new AssertionError(of.getSimpleName() + " has two methods of one shape: " + found + " and "
                            + method);
                }
                found = method;
            }
        }
        if (found == null) {
            throw new NoSuchMethodException(of.getSimpleName() + " has no " + returns.getSimpleName() + "("
                    + Arrays.toString(parameters) + ")");
        }
        return found;
    }

    /** What a check or a {@code tryRead} answers, and no read of a value: no format reads a text as one of them. */
    private static final Set<Class<?>> NO_VALUE = Set.of(boolean.class, Optional.class, OptionalInt.class,
            OptionalLong.class);

    /**
     * Whether a tie binds {@code method}: an instance method that answers a value. The checks, {@code isValid} and
     * {@code isWritable}, answer a {@code boolean} of a text, and a {@code tryRead} an {@code Optional} or an
     * {@code OptionalLong}; a tie reads and writes a value, and calls neither, so they are left out of the shapes it
     * binds by what they answer, never by their names, so that no read is hidden from it by its name.
     */
    private static boolean bound(Method method) {
        return !Modifier.isStatic(method.getModifiers()) && !NO_VALUE.contains(method.getReturnType());
    }

    /** The reads and the write of {@code type} on {@code format}, each found by its shape. */
    static Tie tie(Object format, Class<?> type) throws ReflectiveOperationException {
        Class<?> of = format.getClass();
        MethodHandle read = PUBLIC.unreflect(shaped(of, type, CharSequence.class)).bindTo(format);
        MethodHandle readRange = PUBLIC.unreflect(shaped(of, type, CharSequence.class, int.class, int.class))
                .bindTo(format);
        MethodHandle write = PUBLIC.unreflect(shaped(of, void.class, StringBuilder.class, type)).bindTo(format);
        return new Tie(read, readRange, write);
    }

    /**
     * The read and the write of a record of the caller's own: the read of the shape {@code (CharSequence, V)Object}
     * whose {@code V} the value function {@code value} is, with the function inserted here, and the write of the
     * shape {@code (StringBuilder, parts...)void} of the record's components, in order, as the value function is handed
     * them. Each is found by its shape alone.
     */
    static Tie tieRecord(Object format, Class<? extends Record> type, Object value, MethodHandles.Lookup lookup)
            throws ReflectiveOperationException {
        Class<?> of = format.getClass();
        Class<?> function = null;
        for (Class<?> candidate : value.getClass().getInterfaces()) {
            if (candidate.getPackageName().equals(of.getPackageName())) {
                function = candidate;
            }
        }
        if (function == null) {
            throw new NoSuchMethodException(value + " is no value function of " + of.getSimpleName());
        }
        MethodHandle read = MethodHandles.insertArguments(PUBLIC.unreflect(shaped(of, Object.class,
                CharSequence.class, function)).bindTo(format), 1, value).asType(methodType(type, CharSequence.class));
        MethodHandle readRange = MethodHandles.insertArguments(PUBLIC.unreflect(shaped(of, Object.class,
                CharSequence.class, int.class, int.class, function)).bindTo(format), 3, value)
                .asType(methodType(type, CharSequence.class, int.class, int.class));
        RecordComponent[] components = type.getRecordComponents();
        Class<?>[] parts = new Class<?>[components.length + 1];
        parts[0] = StringBuilder.class;
        MethodHandle[] accessors = new MethodHandle[components.length];
        int[] reorder = new int[components.length + 1];
        for (int i = 0; i < components.length; i++) {
            parts[i + 1] = components[i].getType();
            accessors[i] = lookup.unreflect(components[i].getAccessor());
            reorder[i + 1] = 1;
        }
        MethodHandle byParts = PUBLIC.unreflect(shaped(of, void.class, parts)).bindTo(format);
        MethodHandle write = MethodHandles.permuteArguments(MethodHandles.filterArguments(byParts, 1, accessors),
                methodType(void.class, StringBuilder.class, type), reorder);
        return new Tie(read, readRange, write);
    }

    /** The text read whole, and read again as a range of it within other text, which answers an equal value. */
    private static Object read(Tie tie, String text) throws Throwable {
        Object whole = tie.read().invoke((CharSequence) text);
        String about = "<<" + text + ">>";
        Object ranged = tie.readRange().invoke((CharSequence) about, 2, 2 + text.length());
        if (whole instanceof byte[] octets) {
            assertArrayEquals(octets, (byte[]) ranged);
        } else {
            assertEquals(whole, ranged);
        }
        return whole;
    }

    private static String write(Tie tie, Object value) throws Throwable {
        StringBuilder sink = new StringBuilder();
        tie.write().invoke(sink, value);
        return sink.toString();
    }

    // The caller's own records, and the value functions that make them.

    record Eui48(long bits) {
    }

    record V4(int address) {
    }

    record V6(long high, long low) {
    }

    record Net4(int address, int prefixLength) {
    }

    record Net6(long high, long low, int prefixLength) {
    }

    @Test
    void eachHostTypeIsTiedByRuleAndRoundTrips() throws Throwable {
        List<CidrInet4Network> ten = List.of(CidrInet4Network.parse("10.0.0.0/8"));
        Tie ipv4 = tie(configure(new Ipv4Type(Optional.of(ten), List.of())), Inet4Address.class);
        Object address = read(ipv4, "10.1.2.3");
        assertEquals("10.1.2.3", write(ipv4, address));
        assertThrows(InternetAddressConstraintException.class, () -> read(ipv4, "192.0.2.1"));

        Tie ipv6 = tie(configure(new Ipv6Type(Optional.empty(), List.of(CidrInet6Network.parse("fe80::/10")))),
                Inet6Address.class);
        assertEquals("2001:db8::1", write(ipv6, read(ipv6, "2001:DB8:0:0::1")));
        assertThrows(InternetAddressConstraintException.class, () -> read(ipv6, "fe80::1"));

        Tie cidr4 = tie(configure(new Cidr4Type(Optional.of(8L), Optional.of(24L), Optional.empty(), List.of())),
                CidrInet4Network.class);
        assertEquals("10.0.0.0/8", write(cidr4, read(cidr4, "10.0.0.0/8")));
        assertThrows(CidrConstraintException.class, () -> read(cidr4, "10.0.0.0/25"));

        Tie cidr6 = tie(configure(new Cidr6Type(Optional.empty(), Optional.of(64L), Optional.empty(), List.of())),
                CidrInet6Network.class);
        assertEquals("2001:db8::/32", write(cidr6, read(cidr6, "2001:DB8::/32")));

        MacAddressFormat mac = configure(new MacType());
        Tie macBytes = tie(mac, byte[].class);
        assertEquals("00-1A-2B-3C-4D-5E", write(macBytes, read(macBytes, "00:1a:2b:3c:4d:5e")));
        Tie macLong = tie(mac, long.class);
        assertEquals(0x001A2B3C4D5EL, (long) macLong.read().invokeExact((CharSequence) "00-1A-2B-3C-4D-5E"));
        assertThrows(MacAddressSyntaxException.class, () -> read(macLong, "00-1A-2B-3C-4D"));

        Tie name = tie(configure(new HostnameType(false)), HostName.class);
        assertEquals("example.com", write(name, read(name, "Example.COM")));
        assertThrows(HostNameConstraintException.class, () -> read(name, "bücher.example"));

        Tie host = tie(configure(new HostType()), Host.class);
        assertEquals("2001:db8::1", write(host, read(host, "[2001:db8::1]")));

        Tie hostPort = tie(configure(new HostPortType(true, false, Optional.empty(), Optional.of(1023L))),
                HostPort.class);
        assertEquals("[::1]:443", write(hostPort, read(hostPort, "[::1]:0443")));

        Tie uri = tie(configure(new UriType(Optional.empty(), Optional.empty(), Optional.of(List.of("https")),
                false, true)), Iri.class);
        assertEquals("HTTPS://example.com/a", write(uri, read(uri, "HTTPS://example.com/a")));
        assertThrows(IriConstraintException.class, () -> read(uri, "/a"));

        Tie iri = tie(configure(new IriType(Optional.empty(), Optional.of(64L), Optional.empty(), true, true)),
                Iri.class);
        assertEquals("/bücher", write(iri, read(iri, "/bücher")));

        Tie email = tie(configure(new EmailType(Optional.empty(), Optional.of(64L))), Mailbox.class);
        assertEquals("User@a_b", write(email, read(email, "User@a_b")));

        Tie template = tie(configure(new UriTemplateType(Optional.empty(), Optional.empty(), Optional.of(3L))),
                UriTemplate.class);
        assertEquals("/a{/b}", write(template, read(template, "/a{/b}")));
    }

    @Test
    void aStringIsTiedForEveryFormatAndIsKeptAsWritten() throws Throwable {
        List<Object> formats = List.of(configure(new Ipv4Type(Optional.empty(), List.of())), configure(new Ipv6Type(
                Optional.empty(), List.of())), configure(new Cidr4Type(Optional.empty(), Optional.empty(),
                Optional.empty(), List.of())), configure(new Cidr6Type(Optional.empty(), Optional.empty(),
                Optional.empty(), List.of())), configure(new MacType()), configure(new HostnameType(true)),
                configure(new HostType()), configure(new HostPortType(true, true, Optional.empty(), Optional.empty())),
                configure(new IriType(Optional.empty(), Optional.empty(), Optional.empty(), true, true)),
                configure(new EmailType(Optional.empty(), Optional.empty())), configure(new UriTemplateType(
                        Optional.empty(), Optional.empty(), Optional.empty())));
        List<String> texts = List.of("192.0.2.1", "2001:DB8::1", "192.0.2.0/24", "2001:DB8::/32", "00:1a:2b:3c:4d:5e",
                "Example.COM", "[::1]", "Example.COM:080", "HTTP://x/%7e", "User@Example.COM", "{x}");
        for (int i = 0; i < formats.size(); i++) {
            Tie text = tie(formats.get(i), String.class);
            assertEquals(texts.get(i), read(text, texts.get(i)), "a String is read as given");
            assertEquals(texts.get(i), write(text, texts.get(i)), "a String is written as given");
        }
    }

    @Test
    void aRecordOfTheCallersOwnIsReadThroughItsValueFunctionAndWrittenByItsParts() throws Throwable {
        MethodHandles.Lookup lookup = MethodHandles.lookup();
        Tie eui = tieRecord(configure(new MacType()), Eui48.class, (MacAddressValue<Eui48>) Eui48::new, lookup);
        Eui48 bits = (Eui48) read(eui, "00-1a-2b-3c-4d-5e");
        assertEquals(new Eui48(0x001A2B3C4D5EL), bits);
        assertEquals("00-1A-2B-3C-4D-5E", write(eui, bits));

        Tie v4 = tieRecord(configure(new Ipv4Type(Optional.empty(), List.of())), V4.class,
                (Inet4AddressValue<V4>) V4::new, lookup);
        assertEquals("192.0.2.1", write(v4, read(v4, "192.0.2.1")));

        Tie v6 = tieRecord(configure(new Ipv6Type(Optional.empty(), List.of())), V6.class,
                (Inet6AddressValue<V6>) V6::new, lookup);
        assertEquals(new V6(0x20010DB800000000L, 1), read(v6, "2001:DB8::1"));
        assertEquals("2001:db8::1", write(v6, new V6(0x20010DB800000000L, 1)));

        Tie net4 = tieRecord(configure(new Cidr4Type(Optional.empty(), Optional.empty(), Optional.empty(),
                List.of())), Net4.class, (CidrInet4NetworkValue<Net4>) Net4::new, lookup);
        assertEquals("192.0.2.0/24", write(net4, read(net4, "192.0.2.0/24")));
        assertThrows(CidrConstraintException.class, () -> write(net4, new Net4(0xC0000201, 24)), "host bits set");

        Tie net6 = tieRecord(configure(new Cidr6Type(Optional.empty(), Optional.of(64L), Optional.empty(),
                List.of())), Net6.class, (CidrInet6NetworkValue<Net6>) Net6::new, lookup);
        assertEquals("2001:db8::/32", write(net6, read(net6, "2001:db8::/32")));
        assertThrows(CidrConstraintException.class, () -> write(net6, new Net6(0, 0, 96)), "above maxPrefix");
    }

    /**
     * No format has two reads of one shape or two writes of one shape for one type, which a tie by signature could not
     * choose between: an address of either family is two formats, and a {@code String} has one read, the text as given.
     * The shapes are those a tie binds: the checks and the {@code tryRead} forms are left out of them (see
     * {@link #bound}). Each type a format reads whole has exactly one read of each shape and one write:
     * {@code (CharSequence)T}, {@code (CharSequence, int, int)T} and {@code (StringBuilder, T)void}.
     */
    @Test
    void noFormatHasTwoMethodsOfOneShape() throws NoSuchMethodException {
        for (Class<?> of : List.of(MacAddressFormat.class, Inet4AddressFormat.class, Inet6AddressFormat.class,
                CidrInet4NetworkFormat.class, CidrInet6NetworkFormat.class, HostNameFormat.class, HostFormat.class,
                HostPortFormat.class, MailboxFormat.class, IriFormat.class, UriTemplateFormat.class)) {
            Map<String, Method> shapes = new HashMap<>();
            for (Method method : of.getMethods()) {
                Class<?>[] parameters = method.getParameterTypes();
                boolean read = parameters.length >= 1 && parameters[0] == CharSequence.class;
                boolean write = parameters.length >= 2 && parameters[0] == StringBuilder.class
                        && method.getReturnType() == void.class;
                if (!bound(method) || !(read || write)) {
                    continue;
                }
                String shape = method.getGenericReturnType().getTypeName() + Arrays.toString(parameters);
                Method other = shapes.put(shape, method);
                assertNull(other, () -> of.getSimpleName() + ": " + other + " and " + method);
            }
            List<Class<?>> types = new ArrayList<>();
            for (Method method : of.getMethods()) {
                if (bound(method) && Arrays.equals(method.getParameterTypes(), new Class<?>[] {CharSequence.class})
                        && method.getReturnType() != Object.class) {
                    types.add(method.getReturnType());
                }
            }
            assertTrue(types.contains(String.class), of::getSimpleName);
            assertTrue(types.size() >= 2, of::getSimpleName);
            for (Class<?> type : types) {
                shaped(of, type, CharSequence.class);
                shaped(of, type, CharSequence.class, int.class, int.class);
                shaped(of, void.class, StringBuilder.class, type);
            }
        }
    }

    @Test
    void aTypeAFormatDoesNotReadIsRefusedWhenTheTieIsMade() {
        assertThrows(NoSuchMethodException.class, () -> tie(configure(new HostType()), HostName.class));
        assertThrows(NoSuchMethodException.class, () -> tie(configure(new MacType()), int.class));
        assertThrows(NoSuchMethodException.class, () -> tie(configure(new Ipv4Type(Optional.empty(), List.of())),
                int.class), "the bits are written, and read only through a value function");
        assertThrows(NoSuchMethodException.class, () -> tie(configure(new MacType()), boolean.class),
                "the checks answer a boolean of a text, and are left out of the shapes a tie binds");
    }
}
