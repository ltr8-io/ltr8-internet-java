package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * The public surface of the formats is exactly the one this branch proposes: one class a type, immutable, made by its
 * builder, with a nested {@code ReadRefusal}, {@code WriteRefusal} and {@code Builder}, and reads and writes named by
 * one rule, so that nothing is added to it unnoticed.
 */
class FormatSurfaceTest {

    /** The formats, each with the reads it names after a type and the writes it takes, beside its accessors. */
    private static final Map<Class<?>, Set<String>> FORMATS = Map.ofEntries(Map.entry(
            EuiFormat.class, Set.of("field STANDARD", "builder()", "width()",
                    "readBytes(CharSequence)", "readBytes(CharSequence,int,int)", "readBytes(byte[],int,int)",
                    "readLong(CharSequence)", "readLong(CharSequence,int,int)", "readLong(byte[],int,int)",
                    "readValue(CharSequence,MacAddressValue)", "readValue(CharSequence,int,int,MacAddressValue)",
                    "readValue(byte[],int,int,MacAddressValue)", "readString(CharSequence)",
                    "readString(CharSequence,int,int)", "readString(byte[],int,int)", "tryReadBytes(CharSequence)",
                    "tryReadBytes(CharSequence,int,int)", "tryReadBytes(byte[],int,int)", "tryReadLong(CharSequence)",
                    "tryReadLong(CharSequence,int,int)", "tryReadLong(byte[],int,int)",
                    "tryReadValue(CharSequence,MacAddressValue)", "tryReadValue(CharSequence,int,int,MacAddressValue)",
                    "tryReadValue(byte[],int,int,MacAddressValue)", "tryReadString(CharSequence)",
                    "tryReadString(CharSequence,int,int)", "tryReadString(byte[],int,int)", "isValid(CharSequence)",
                    "isValid(CharSequence,int,int)",
                    "isValid(byte[],int,int)", "isWritable(CharSequence)", "isWritable(byte[])", "isWritable(long)",
                    "write(StringBuilder,byte[])",
                    "write(StringBuilder,long)", "write(StringBuilder,String)", "write(byte[],int,long)")),
            Map.entry(Ipv4AddressFormat.class, union(reads("Inet4Address", "Inet4AddressValue"), Set.of("within()",
                    "excluding()", "isWritable(Inet4Address)", "isWritable(int)", "write(StringBuilder,Inet4Address)",
                    "write(StringBuilder,int)", "write(StringBuilder,String)", "write(byte[],int,int)"))),
            Map.entry(Ipv6AddressFormat.class, union(reads("Inet6Address", "Inet6AddressValue"), Set.of("within()",
                    "excluding()", "isWritable(Inet6Address)", "isWritable(long,long)",
                    "write(StringBuilder,Inet6Address)", "write(StringBuilder,long,long)", "write(StringBuilder,String)",
                    "write(byte[],int,long,long)"))),
            Map.entry(Ipv4NetworkFormat.class, union(reads("CidrInet4Network", "CidrInet4NetworkValue"), Set.of(
                    "minPrefix()", "maxPrefix()", "within()", "excluding()", "isWritable(CidrInet4Network)",
                    "isWritable(int,int)", "write(StringBuilder,CidrInet4Network)", "write(StringBuilder,int,int)",
                    "write(StringBuilder,String)", "write(byte[],int,int,int)"))),
            Map.entry(Ipv6NetworkFormat.class, union(reads("CidrInet6Network", "CidrInet6NetworkValue"), Set.of(
                    "minPrefix()", "maxPrefix()", "within()", "excluding()", "isWritable(CidrInet6Network)",
                    "isWritable(long,long,int)", "write(StringBuilder,CidrInet6Network)",
                    "write(StringBuilder,long,long,int)", "write(StringBuilder,String)",
                    "write(byte[],int,long,long,int)"))),
            Map.entry(HostNameFormat.class, union(reads("HostName", "HostNameValue"), Set.of("refuseIdn()",
                    "isWritable(HostName)", "write(StringBuilder,HostName)", "write(StringBuilder,String)"))),
            Map.entry(HostFormat.class, union(reads("Host", "HostValue"), Set.of("isWritable(Host)", "isWritable(Address)",
                    "isWritable(int)", "isWritable(long,long)", "write(StringBuilder,Host)",
                    "write(StringBuilder,Address)", "write(StringBuilder,int)", "write(StringBuilder,long,long)",
                    "write(StringBuilder,String)"))),
            Map.entry(HostPortFormat.class, union(reads("HostPort", "HostPortValue"), Set.of("refuseIdn()",
                    "refuseNoPort()", "minPort()", "maxPort()", "isWritable(HostPort)", "isWritable(int,int)",
                    "isWritable(long,long,int)", "write(StringBuilder,HostPort)", "write(StringBuilder,int,int)",
                    "write(StringBuilder,long,long,int)", "write(StringBuilder,String)"))),
            Map.entry(MailboxFormat.class, union(reads("Mailbox", "MailboxValue"), Set.of("allowDotAtomDomain()",
                    "allowInternationalized()", "minLength()", "maxLength()", "maxLengthCeiling()", "isWritable(Mailbox)",
                    "write(StringBuilder,Mailbox)", "write(StringBuilder,String)"))),
            Map.entry(IriFormat.class, union(reads("Iri", "IriValue"), Set.of("grammar()", "minLength()",
                    "maxLength()", "maxLengthCeiling()", "schemes()", "refuseRelative()", "refuseFragment()",
                    "isWritable(Iri)",
                    "write(StringBuilder,Iri)", "write(StringBuilder,String)"))),
            Map.entry(UriTemplateFormat.class, union(characters(reads("UriTemplate", "UriTemplateValue")), Set.of(
                    "minLength()", "maxLength()", "maxLengthCeiling()", "maxLevel()", "isWritable(UriTemplate)",
                    "write(StringBuilder,UriTemplate)", "write(StringBuilder,String)"))));

    private static final Set<String> REFUSALS = Set.of("readRefusal(ReadRefusal)", "writeRefusal(WriteRefusal)",
            "build()");

    private static final Map<Class<?>, Set<String>> BUILDERS = Map.ofEntries(
            Map.entry(EuiFormat.Builder.class, union(REFUSALS, Set.of("width(Width)"))),
            Map.entry(Ipv4AddressFormat.Builder.class, union(REFUSALS, Set.of("within(List)", "excluding(List)"))),
            Map.entry(Ipv6AddressFormat.Builder.class, union(REFUSALS, Set.of("within(List)", "excluding(List)"))),
            Map.entry(Ipv4NetworkFormat.Builder.class, union(REFUSALS, Set.of("minPrefix(long)",
                    "maxPrefix(long)", "within(List)", "excluding(List)"))),
            Map.entry(Ipv6NetworkFormat.Builder.class, union(REFUSALS, Set.of("minPrefix(long)",
                    "maxPrefix(long)",
                    "within(List)", "excluding(List)"))),
            Map.entry(HostNameFormat.Builder.class, union(REFUSALS, Set.of("refuseIdn(boolean)"))),
            Map.entry(HostFormat.Builder.class, REFUSALS),
            Map.entry(HostPortFormat.Builder.class, union(REFUSALS, Set.of("refuseIdn(boolean)", "refuseNoPort(boolean)",
                    "minPort(int)", "maxPort(int)"))),
            Map.entry(MailboxFormat.Builder.class, union(REFUSALS, Set.of("allowDotAtomDomain(boolean)",
                    "allowInternationalized(boolean)", "minLength(long)", "maxLength(long)"))),
            Map.entry(IriFormat.Builder.class, union(REFUSALS, Set.of("grammar(Grammar)", "minLength(long)",
                    "maxLength(long)", "schemes(Collection)", "refuseRelative(boolean)", "refuseFragment(boolean)"))),
            Map.entry(UriTemplateFormat.Builder.class, union(REFUSALS, Set.of("minLength(long)", "maxLength(long)",
                    "maxLevel(int)"))));

    /**
     * The reads every format of a value read from octets has: of its type, by its value function and as a
     * {@code String}, each whole, ranged and of octets, with a {@code tryRead} of each, and the checks of a text:
     * whether it reads, and whether it writes.
     */
    private static Set<String> reads(String type, String value) {
        Set<String> reads = new TreeSet<>(Set.of("field STANDARD", "builder()", "isValid(CharSequence)",
                "isValid(CharSequence,int,int)", "isValid(byte[],int,int)", "isWritable(CharSequence)"));
        for (String[] each : List.of(new String[] {type, ""}, new String[] {"Value", "," + value},
                new String[] {"String", ""})) {
            String name = each[0].equals(type) ? type : each[0];
            reads.add("read" + name + "(CharSequence" + each[1] + ")");
            reads.add("read" + name + "(CharSequence,int,int" + each[1] + ")");
            reads.add("read" + name + "(byte[],int,int" + each[1] + ")");
            reads.add("tryRead" + name + "(CharSequence" + each[1] + ")");
            reads.add("tryRead" + name + "(CharSequence,int,int" + each[1] + ")");
            reads.add("tryRead" + name + "(byte[],int,int" + each[1] + ")");
        }
        return reads;
    }

    /** The reads of a type the library reads from no octets. */
    private static Set<String> characters(Set<String> reads) {
        Set<String> characters = new TreeSet<>(reads);
        characters.removeIf(read -> read.contains("(byte[]"));
        return characters;
    }

    private static Set<String> union(Set<String> a, Set<String> b) {
        Set<String> all = new TreeSet<>(a);
        all.addAll(b);
        return all;
    }

    /** A format, or a type nested in one: PublicSurfaceTest leaves them to this test. */
    static boolean isOfAFormat(Class<?> type) {
        Class<?> outer = type;
        while (outer.getEnclosingClass() != null) {
            outer = outer.getEnclosingClass();
        }
        return outer.getSimpleName().endsWith("Format");
    }

    @Test
    void eachFormatHasExactlyTheProposedMembers() {
        FORMATS.forEach((format, members) -> assertEquals(new TreeSet<>(members),
                PublicSurfaceTest.publicMembers(format), format::toString));
        BUILDERS.forEach((builder, members) -> assertEquals(new TreeSet<>(members),
                PublicSurfaceTest.publicMembers(builder), builder::toString));
    }

    @Test
    void theFormatTypesAreTheProposed() throws Exception {
        Set<String> formats = new TreeSet<>();
        for (Class<?> type : PublicSurfaceTest.exportedTypes()) {
            if (isOfAFormat(type)) {
                formats.add(type.getName().substring(type.getPackageName().length() + 1));
            }
        }
        Set<String> expected = new TreeSet<>(Set.of("EuiFormat$Width"));
        for (Class<?> format : FORMATS.keySet()) {
            String name = format.getSimpleName();
            expected.addAll(List.of(name, name + "$Builder", name + "$ReadRefusal", name + "$WriteRefusal"));
        }
        assertEquals(expected, formats);
    }

    /**
     * A format is final and made only by its builder, and a refusal answers an exception: each method of a
     * {@code ReadRefusal} and a {@code WriteRefusal} but {@code throwing()} returns a {@link RuntimeException}.
     */
    @Test
    void aFormatIsMadeByItsBuilderAndARefusalAnswersAnException() {
        for (Class<?> format : FORMATS.keySet()) {
            assertTrue(Modifier.isFinal(format.getModifiers()), format::toString);
            for (Class<?> type : List.of(format, builder(format))) {
                for (Constructor<?> constructor : type.getDeclaredConstructors()) {
                    assertFalse(Modifier.isPublic(constructor.getModifiers()), constructor::toString);
                }
            }
            for (Class<?> nested : format.getDeclaredClasses()) {
                if (!nested.getSimpleName().endsWith("Refusal")) {
                    continue;
                }
                for (Method method : nested.getDeclaredMethods()) {
                    if (Modifier.isStatic(method.getModifiers())) {
                        assertEquals("throwing", method.getName(), method::toString);
                    } else {
                        assertEquals(RuntimeException.class, method.getReturnType(), method::toString);
                        assertTrue(Modifier.isAbstract(method.getModifiers()), method::toString);
                    }
                }
            }
        }
    }

    /**
     * Each type a format reads, and the {@code String} it reads as given, has exactly one read of the whole text, one
     * of a range and one write to a {@link StringBuilder}, in the plain shapes a binder looks for by signature. The
     * shapes bound are of the methods named {@code read}: the checks, {@code isValid} and {@code isWritable}, and the
     * {@code tryRead} forms are left out of them, so that a check of a text, which answers a {@code boolean} of a
     * {@code CharSequence}, is no read of a {@code boolean}.
     */
    @Test
    void eachTypeHasOneReadOfEachShapeAndOneWrite() {
        for (Class<?> format : FORMATS.keySet()) {
            Set<Class<?>> types = new HashSet<>();
            for (Method method : format.getMethods()) {
                if (method.getName().startsWith("read") && !method.getName().equals("readValue")
                        && List.of(method.getParameterTypes()).equals(List.of(CharSequence.class))) {
                    types.add(method.getReturnType());
                }
            }
            assertTrue(types.contains(String.class), format::toString);
            assertTrue(types.size() >= 2, format::toString);
            for (Class<?> type : types) {
                String where = format.getSimpleName() + " of " + type.getSimpleName();
                assertEquals(1, count(format, type, CharSequence.class), where);
                assertEquals(1, count(format, type, CharSequence.class, int.class, int.class), where);
                assertEquals(1, count(format, void.class, StringBuilder.class, type), where);
            }
        }
    }

    private static long count(Class<?> format, Class<?> returned, Class<?>... parameters) {
        return Arrays.stream(format.getMethods())
                .filter(method -> !Modifier.isStatic(method.getModifiers()) && method.getReturnType() == returned
                        && List.of(method.getParameterTypes()).equals(List.of(parameters)))
                .count();
    }

    /** No format checks a value by {@code violation}: {@code isWritable} answers whether its write would succeed. */
    @Test
    void aValueIsCheckedByIsWritableAndNoneByViolation() {
        for (Class<?> format : FORMATS.keySet()) {
            boolean writable = false;
            for (Method method : format.getMethods()) {
                assertFalse(method.getName().equals("violation"), method::toString);
                if (method.getName().equals("isWritable")) {
                    assertEquals(boolean.class, method.getReturnType(), method::toString);
                    writable = true;
                }
            }
            assertTrue(writable, format::toString);
        }
    }

    /**
     * Every method of a {@code ReadRefusal} and a {@code WriteRefusal} is handed the format that refused, typed as that
     * format, once: after what was read or written and before why, which is the first enum it is handed. A method
     * handed nothing of the text, a write's {@code length} and {@code unwritable}, is handed the format first, and
     * every other method a text first. A network's {@code hostBits} is named for its why, and is handed the prefix
     * length after the format, and no enum.
     */
    @Test
    void eachRefusalMethodIsHandedItsFormatBeforeWhy() {
        for (Class<?> format : FORMATS.keySet()) {
            for (Class<?> nested : format.getDeclaredClasses()) {
                if (!nested.getSimpleName().endsWith("Refusal")) {
                    continue;
                }
                for (Method method : nested.getDeclaredMethods()) {
                    if (Modifier.isStatic(method.getModifiers())) {
                        continue;
                    }
                    List<Class<?>> parameters = List.of(method.getParameterTypes());
                    assertEquals(1, parameters.stream().filter(type -> type == format).count(), method::toString);
                    int at = parameters.indexOf(format);
                    boolean textless = method.getName().equals("unwritable") || nested.getSimpleName()
                            .equals("WriteRefusal") && method.getName().equals("length");
                    assertTrue(textless ? at == 0 : at > 0, method::toString);
                    assertTrue(method.getName().equals("hostBits") ? parameters.subList(at + 1, parameters.size())
                            .equals(List.of(long.class)) : parameters.get(at + 1).isEnum(), method::toString);
                    assertTrue(textless || parameters.get(0) == CharSequence.class, method::toString);
                    assertTrue(parameters.subList(0, at).stream().noneMatch(Class::isEnum), method::toString);
                }
            }
        }
    }

    /**
     * A write refusal's {@code unwritable} is handed the format and an {@link InternetTextException.Reason} alone, the
     * library's one enum for a value no form has text for, and no other refusal method is handed that enum. The formats
     * with an {@code unwritable} are those whose writes take a value a form cannot spell.
     */
    @Test
    void anUnwritableValueHasTheLibrarysOwnReason() {
        Set<Class<?>> unwritable = new HashSet<>();
        for (Class<?> format : FORMATS.keySet()) {
            for (Class<?> nested : format.getDeclaredClasses()) {
                if (!nested.getSimpleName().endsWith("Refusal")) {
                    continue;
                }
                for (Method method : nested.getDeclaredMethods()) {
                    List<Class<?>> parameters = List.of(method.getParameterTypes());
                    if (method.getName().equals("unwritable")) {
                        assertEquals("WriteRefusal", nested.getSimpleName(), method::toString);
                        assertEquals(List.of(format, InternetTextException.Reason.class), parameters,
                                method::toString);
                        assertEquals(RuntimeException.class, method.getReturnType(), method::toString);
                        unwritable.add(format);
                    } else {
                        assertFalse(parameters.contains(InternetTextException.Reason.class), method::toString);
                    }
                }
            }
        }
        assertEquals(Set.of(EuiFormat.class, Ipv6AddressFormat.class, Ipv4NetworkFormat.class,
                Ipv6NetworkFormat.class, HostFormat.class, HostPortFormat.class), unwritable);
    }

    /** No format holds a value of a type: none is generic, and so a read's type is its name's. */
    @Test
    void noFormatIsGeneric() {
        for (Class<?> format : FORMATS.keySet()) {
            assertEquals(0, format.getTypeParameters().length, format::toString);
            assertEquals(0, builder(format).getTypeParameters().length, format::toString);
        }
    }

    private static Class<?> builder(Class<?> format) {
        for (Class<?> nested : format.getDeclaredClasses()) {
            if (nested.getSimpleName().equals("Builder")) {
                return nested;
            }
        }
        throw new AssertionError(format + " has no builder");
    }
}
