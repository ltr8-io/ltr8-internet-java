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
    private static final Map<Class<?>, Set<String>> FORMATS = Map.of(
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
                    "write(StringBuilder,long)", "write(StringBuilder,String)", "write(byte[],int,long)"));

    private static final Map<Class<?>, Set<String>> BUILDERS = Map.of(
            MacAddressFormat.Builder.class, Set.of("width(Width)", "readRefusal(ReadRefusal)",
                    "writeRefusal(WriteRefusal)", "build()"));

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
        assertEquals(new TreeSet<>(List.of("MacAddressFormat", "MacAddressFormat$Builder",
                "MacAddressFormat$ReadRefusal", "MacAddressFormat$WriteRefusal", "MacAddressFormat$Width")), formats);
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
