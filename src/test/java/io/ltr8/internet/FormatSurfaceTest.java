package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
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
            MacAddressFormat.class, Set.of("field STANDARD", "builder()", "width()",
                    "readBytes(CharSequence)", "readBytes(CharSequence,int,int)", "readBytes(byte[],int,int)",
                    "readLong(CharSequence)", "readLong(CharSequence,int,int)", "readLong(byte[],int,int)",
                    "readValue(CharSequence,MacAddressValue)", "readValue(CharSequence,int,int,MacAddressValue)",
                    "readValue(byte[],int,int,MacAddressValue)", "readString(CharSequence)",
                    "readString(CharSequence,int,int)", "readString(byte[],int,int)", "tryReadBytes(CharSequence)",
                    "tryReadBytes(CharSequence,int,int)", "tryReadLong(CharSequence)", "tryReadLong(CharSequence,int,int)",
                    "tryReadValue(CharSequence,MacAddressValue)", "tryReadValue(CharSequence,int,int,MacAddressValue)",
                    "tryReadString(CharSequence)", "tryReadString(CharSequence,int,int)", "isValid(CharSequence)",
                    "isValid(CharSequence,int,int)", "isValid(byte[],int,int)", "write(StringBuilder,byte[])",
                    "write(StringBuilder,long)", "write(StringBuilder,String)", "write(byte[],int,long)")),
            Map.entry(Inet4AddressFormat.class, union(reads("Inet4Address", "Inet4AddressValue"), Set.of("within()",
                    "excluding()", "violation(Inet4Address)", "violation(int)", "write(StringBuilder,Inet4Address)",
                    "write(StringBuilder,int)", "write(StringBuilder,String)", "write(byte[],int,int)"))),
            Map.entry(Inet6AddressFormat.class, union(reads("Inet6Address", "Inet6AddressValue"), Set.of("within()",
                    "excluding()", "violation(Inet6Address)", "violation(long,long)",
                    "write(StringBuilder,Inet6Address)", "write(StringBuilder,long,long)", "write(StringBuilder,String)",
                    "write(byte[],int,long,long)"))),
            Map.entry(CidrInet4NetworkFormat.class, union(reads("CidrInet4Network", "CidrInet4NetworkValue"), Set.of(
                    "minPrefix()", "maxPrefix()", "within()", "excluding()", "violation(CidrInet4Network)",
                    "violation(int,int)", "write(StringBuilder,CidrInet4Network)", "write(StringBuilder,int,int)",
                    "write(StringBuilder,String)", "write(byte[],int,int,int)"))),
            Map.entry(CidrInet6NetworkFormat.class, union(reads("CidrInet6Network", "CidrInet6NetworkValue"), Set.of(
                    "minPrefix()", "maxPrefix()", "within()", "excluding()", "violation(CidrInet6Network)",
                    "violation(long,long,int)", "write(StringBuilder,CidrInet6Network)",
                    "write(StringBuilder,long,long,int)", "write(StringBuilder,String)",
                    "write(byte[],int,long,long,int)"))),
            Map.entry(HostNameFormat.class, union(reads("HostName", "HostNameValue"), Set.of("allowIdn()",
                    "violation(HostName)", "write(StringBuilder,HostName)", "write(StringBuilder,String)"))),
            Map.entry(HostFormat.class, union(reads("Host", "HostValue"), Set.of("write(StringBuilder,Host)",
                    "write(StringBuilder,int)", "write(StringBuilder,long,long)", "write(StringBuilder,String)"))),
            Map.entry(HostPortFormat.class, union(reads("HostPort", "HostPortValue"), Set.of("allowIdn()",
                    "allowNoPort()", "minPort()", "maxPort()", "violation(HostPort)", "write(StringBuilder,HostPort)",
                    "write(StringBuilder,int,int)", "write(StringBuilder,long,long,int)",
                    "write(StringBuilder,String)"))),
            Map.entry(MailboxFormat.class, union(reads("Mailbox", "MailboxValue"), Set.of("allowDotAtomDomain()",
                    "allowInternationalized()", "minLength()", "maxLength()", "write(StringBuilder,Mailbox)",
                    "write(StringBuilder,String)"))),
            Map.entry(IriFormat.class, union(reads("Iri", "IriValue"), Set.of("grammar()", "minLength()",
                    "maxLength()", "schemes()", "allowRelative()", "allowFragment()", "violation(Iri)",
                    "write(StringBuilder,Iri)", "write(StringBuilder,String)"))),
            Map.entry(UriTemplateFormat.class, union(characters(reads("UriTemplate", "UriTemplateValue")), Set.of(
                    "minLength()", "maxLength()", "maxLevel()", "violation(UriTemplate)",
                    "write(StringBuilder,UriTemplate)", "write(StringBuilder,String)"))));

    private static final Set<String> REFUSALS = Set.of("readRefusal(ReadRefusal)", "writeRefusal(WriteRefusal)",
            "build()");

    private static final Map<Class<?>, Set<String>> BUILDERS = Map.ofEntries(
            Map.entry(MacAddressFormat.Builder.class, union(REFUSALS, Set.of("width(Width)"))),
            Map.entry(Inet4AddressFormat.Builder.class, union(REFUSALS, Set.of("within(List)", "excluding(List)"))),
            Map.entry(Inet6AddressFormat.Builder.class, union(REFUSALS, Set.of("within(List)", "excluding(List)"))),
            Map.entry(CidrInet4NetworkFormat.Builder.class, union(REFUSALS, Set.of("minPrefix(int)", "maxPrefix(int)",
                    "within(List)", "excluding(List)"))),
            Map.entry(CidrInet6NetworkFormat.Builder.class, union(REFUSALS, Set.of("minPrefix(int)", "maxPrefix(int)",
                    "within(List)", "excluding(List)"))),
            Map.entry(HostNameFormat.Builder.class, union(REFUSALS, Set.of("allowIdn(boolean)"))),
            Map.entry(HostFormat.Builder.class, REFUSALS),
            Map.entry(HostPortFormat.Builder.class, union(REFUSALS, Set.of("allowIdn(boolean)", "allowNoPort(boolean)",
                    "minPort(int)", "maxPort(int)"))),
            Map.entry(MailboxFormat.Builder.class, union(REFUSALS, Set.of("allowDotAtomDomain(boolean)",
                    "allowInternationalized(boolean)", "minLength(int)", "maxLength(int)"))),
            Map.entry(IriFormat.Builder.class, union(REFUSALS, Set.of("grammar(Grammar)", "minLength(int)",
                    "maxLength(int)", "schemes(Collection)", "allowRelative(boolean)", "allowFragment(boolean)"))),
            Map.entry(UriTemplateFormat.Builder.class, union(REFUSALS, Set.of("minLength(int)", "maxLength(int)",
                    "maxLevel(int)"))));

    /**
     * The reads every format of a value read from octets has: of its type, by its value function and as a
     * {@code String}, each whole, ranged and of octets, with a {@code tryRead} of the first two, and the check.
     */
    private static Set<String> reads(String type, String value) {
        Set<String> reads = new TreeSet<>(Set.of("field STANDARD", "builder()", "isValid(CharSequence)",
                "isValid(CharSequence,int,int)", "isValid(byte[],int,int)"));
        for (String[] each : List.of(new String[] {type, ""}, new String[] {"Value", "," + value},
                new String[] {"String", ""})) {
            String name = each[0].equals(type) ? type : each[0];
            reads.add("read" + name + "(CharSequence" + each[1] + ")");
            reads.add("read" + name + "(CharSequence,int,int" + each[1] + ")");
            reads.add("read" + name + "(byte[],int,int" + each[1] + ")");
            reads.add("tryRead" + name + "(CharSequence" + each[1] + ")");
            reads.add("tryRead" + name + "(CharSequence,int,int" + each[1] + ")");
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
        Set<String> expected = new TreeSet<>(Set.of("MacAddressFormat$Width"));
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
