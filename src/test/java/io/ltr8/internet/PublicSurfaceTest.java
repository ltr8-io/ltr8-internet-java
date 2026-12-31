package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.module.ModuleDescriptor;
import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * The public surface of the package's value types and caller's functions is exactly the one the project settled, so
 * that nothing is added to it unnoticed; the values and exceptions are pinned by their type names, and the formats
 * among them, whose members {@link FormatSurfaceTest} holds. Each type is read and written by its format alone: no
 * parser, no refusal of a parser and no static read of a value type is public.
 */
class PublicSurfaceTest {

    private static final List<String> READERS = List.of("InternetAddressReader", "CidrNetworkReader",
            "MacAddressReader", "HostNameReader", "HostReader", "IriReader", "MailboxReader", "HostPortReader");

    /** The formats, each a public type with its builder and its two refusals, whose members FormatSurfaceTest holds. */
    private static final List<String> FORMATS = List.of("EuiFormat", "Ipv4AddressFormat", "Ipv6AddressFormat",
            "Ipv4NetworkFormat", "Ipv6NetworkFormat", "HostNameFormat", "HostFormat", "HostPortFormat",
            "MailboxFormat", "IriFormat", "UriTemplateFormat");

    /**
     * A format takes the caller's functions, its read the value function and its builder the refusal, and nothing else
     * takes them: no public method outside a format declares a parameter of a value function or a refusal, and no
     * reader type is left to bind them.
     */
    @Test
    void noReadOutsideAFormatTakesAFunctionAndNoReaderBindsThem() throws Exception {
        for (Class<?> type : exportedTypes()) {
            // A format's read takes its value function, by the owner's word: FormatSurfaceTest holds the formats.
            if (FormatSurfaceTest.isOfAFormat(type)) {
                continue;
            }
            // HostValue is made of the three value functions of its members.
            if (type.getSimpleName().endsWith("Value") || type.getEnclosingClass() != null
                    && type.getEnclosingClass().getSimpleName().endsWith("Value")) {
                continue;
            }
            for (Method method : type.getDeclaredMethods()) {
                if (!Modifier.isPublic(method.getModifiers())) {
                    continue;
                }
                for (Class<?> parameter : method.getParameterTypes()) {
                    String name = parameter.getSimpleName();
                    assertFalse(parameter.getPackageName().equals(type.getPackageName())
                            && (name.endsWith("Value") || name.endsWith("Refusal")), () -> method.toString());
                }
                assertFalse(method.getName().endsWith("eader"), method::toString);
            }
        }
        for (String reader : READERS) {
            assertThrows(ClassNotFoundException.class, () -> Class.forName("io.ltr8.internet." + reader));
        }
    }

    @Test
    void theOnlyPublicTypesAreTheSettled() throws Exception {
        Set<String> exported = new TreeSet<>();
        for (Class<?> type : exportedTypes()) {
            exported.add(type.getName().substring(type.getPackageName().length() + 1));
        }
        Set<String> settled = new TreeSet<>();
        for (String format : FORMATS) {
            settled.addAll(List.of(format, format + "$Builder", format + "$ReadRefusal", format + "$WriteRefusal"));
        }
        settled.addAll(List.of(
                "CidrConstraintException", "CidrConstraintException$Constraint", "CidrInet4Network",
                "CidrInet4NetworkValue", "CidrInet6Network", "CidrInet6NetworkValue", "CidrNetwork",
                "CidrSyntaxException", "CidrSyntaxException$Reason", "Host", "Host$Address", "HostName",
                "HostNameValue",
                "HostSyntaxException", "HostSyntaxException$Reason", "HostValue", "Idna", "Idna$Property",
                "Idna$Violation", "Idna$Violation$Rule", "Inet4AddressValue", "Inet6AddressValue", "InternetAddress",
                "InternetAddressConstraintException", "InternetAddressConstraintException$Constraint",
                "InternetAddressSyntaxException", "InternetAddressSyntaxException$Reason", "InternetTextException",
                "InternetTextException$Reason", "Iri", "Iri$Authority",
                "Iri$Grammar", "Iri$Host", "Iri$Host$Kind", "IriConstraintException", "IriConstraintException$Constraint",
                "IriSyntaxException", "IriSyntaxException$Reason", "IriValue",
                "JavaUriConversionException", "MacAddress", "MacAddressSyntaxException",
                "MacAddressSyntaxException$Reason", "MacAddressValue", "Mailbox", "MailboxConstraintException",
                "MailboxConstraintException$Constraint", "MailboxSyntaxException", "MailboxSyntaxException$Reason",
                "MailboxValue", "HostPort", "HostPortConstraintException", "HostPortConstraintException$Constraint",
                "HostPortSyntaxException", "HostPortSyntaxException$Reason", "HostPortValue", "UriTemplate",
                "UriTemplate$Value", "UriTemplate$Value$Items", "UriTemplate$Value$Pairs", "UriTemplate$Value$Text",
                "UriTemplateConstraintException", "UriTemplateConstraintException$Constraint",
                "UriTemplateExpansionException", "UriTemplateExpansionException$Reason", "UriTemplateSyntaxException",
                "UriTemplateSyntaxException$Reason", "UriTemplateValue", "InternetAddressParserException",
                "CidrNetworkParserException", "HostParserException", "HostPortParserException",
                "IriReferenceParserException", "MailboxParserException", "UriTemplateParserException",
                "EuiFormat$Width", "PunycodeParserException", "PunycodeSyntaxException",
                "PunycodeSyntaxException$Reason", "PunycodeLimitException", "PunycodeLimitException$Limit"));
        assertEquals(settled, exported);
    }

    static List<Class<?>> exportedTypes() throws Exception {
        Path root = Path.of(InternetAddress.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        String packageName = InternetAddress.class.getPackageName();
        Path dir = root.resolve(packageName.replace('.', '/'));
        List<Class<?>> exported = new ArrayList<>();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : (Iterable<Path>) files::iterator) {
                String name = file.getFileName().toString();
                if (!name.endsWith(".class") || name.equals("package-info.class")) {
                    continue;
                }
                String binary = packageName + "." + name.substring(0, name.length() - ".class".length());
                if (accessible(Class.forName(binary))) {
                    exported.add(Class.forName(binary));
                }
            }
        }
        return exported;
    }

    /** A signature that named a type of the dependency would put it on a caller's compile path. */
    @Test
    void noPublicSignatureNamesATypeOfTheDependency() throws Exception {
        for (Class<?> type : exportedTypes()) {
            List<Object> signatures = new ArrayList<>(List.of(type.getGenericInterfaces()));
            signatures.add(type.getGenericSuperclass());
            Stream.of(type.getDeclaredMethods(), type.getDeclaredConstructors(), type.getDeclaredFields())
                    .flatMap(Stream::of).filter(member -> (((Member) member).getModifiers()
                            & (Modifier.PUBLIC | Modifier.PROTECTED)) != 0)
                    .forEach(member -> signatures.add(member instanceof Executable executable
                            ? executable.toGenericString() : ((Field) member).toGenericString()));
            for (Object signature : signatures) {
                assertFalse(String.valueOf(signature).contains("io.ltr8.unicode"), () -> type + ": " + signature);
            }
        }
    }

    @Test
    void theModuleExportsTheOnePackageAndRequiresTheBaseAndTheTwoUnicodeLibrariesAlone() throws Exception {
        ModuleDescriptor module;
        Path classes = Path.of(Iri.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        try (InputStream in = Files.newInputStream(classes.resolve("module-info.class"))) {
            module = ModuleDescriptor.read(in);
        }
        assertEquals("io.ltr8.internet", module.name());
        assertEquals(Set.of("io.ltr8.internet"),
                module.exports().stream().map(ModuleDescriptor.Exports::source).collect(Collectors.toSet()));
        assertEquals(Set.of("java.base", "io.ltr8.unicode.identifier", "io.ltr8.unicode.units"),
                module.requires().stream().map(ModuleDescriptor.Requires::name).collect(Collectors.toSet()));
        // No type of either library is in this surface, so a caller is not handed its module.
        assertTrue(module.requires().stream().noneMatch(r -> r.modifiers().contains(ModuleDescriptor.Requires.Modifier
                .TRANSITIVE)));
    }

    @Test
    void theAddressesHaveExactlyTheSettledMembers() {
        assertEquals(Set.of("inet4Address(int)", "inet6Address(long,long)", "text(Inet4Address)", "text(Inet6Address)"),
                publicMembers(InternetAddress.class));
    }

    @Test
    void theNetworksHaveExactlyTheSettledMembers() {
        assertEquals(Set.of("contains(CidrNetwork)", "contains(Inet4Address)", "contains(byte[])", "equals(Object)",
                "familyBits()", "field FAMILY_BITS", "halves()", "hashCode()", "hostBitsAreZero()",
                "isWellFormed(CharSequence)", "isWellFormed(CharSequence,int,int)",
                "new public io.ltr8.internet.CidrInet4Network(byte[],int)", "of(int,int)", "parse(CharSequence)",
                "parse(CharSequence,int,int)", "prefix()", "prefixLength()", "text()", "toString()",
                "tryParse(CharSequence)", "tryParse(CharSequence,int,int)", "writeText(int,int,StringBuilder)",
                "writeText(int,int,byte[],int)"), publicMembers(CidrInet4Network.class));
        assertEquals(Set.of("contains(CidrNetwork)", "contains(Inet6Address)", "contains(byte[])", "equals(Object)",
                "familyBits()", "field FAMILY_BITS", "halves()", "hashCode()", "hostBitsAreZero()",
                "isWellFormed(CharSequence)", "isWellFormed(CharSequence,int,int)",
                "new public io.ltr8.internet.CidrInet6Network(byte[],int)", "of(long,long,int)", "parse(CharSequence)",
                "parse(CharSequence,int,int)", "prefix()", "prefixLength()", "text()", "toString()",
                "tryParse(CharSequence)", "tryParse(CharSequence,int,int)", "writeText(long,long,int,byte[],int)"),
                publicMembers(CidrInet6Network.class));
    }

    /** An EUI is read and written by its format alone: the class names the family, and holds nothing. */
    @Test
    void theEuisHaveNoMemberOutsideTheirFormat() {
        assertEquals(Set.of(), publicMembers(MacAddress.class));
    }

    @Test
    void theFunctionsAreAValueOfThePrimitives() {
        for (Class<?> type : List.of(Inet4AddressValue.class, Inet6AddressValue.class, CidrInet4NetworkValue.class,
                CidrInet6NetworkValue.class, MacAddressValue.class)) {
            assertTrue(type.isAnnotationPresent(FunctionalInterface.class), type::toString);
        }
        assertEquals(Set.of("of(int)"), publicMembers(Inet4AddressValue.class));
        assertEquals(Set.of("of(long,long)"), publicMembers(Inet6AddressValue.class));
        assertEquals(Set.of("of(int,int)"), publicMembers(CidrInet4NetworkValue.class));
        assertEquals(Set.of("of(long,long,int)"), publicMembers(CidrInet6NetworkValue.class));
        assertEquals(Set.of("of(long)"), publicMembers(MacAddressValue.class));
    }

    @Test
    void theNamesHaveExactlyTheSettledMembers() {
        assertEquals(Set.of("value()", "unicode()", "ascii()", "isIdn()", "text()", "equals(Object)", "hashCode()",
                "toString()"), publicMembers(HostName.class));
        assertEquals(Set.of("text()"), publicMembers(Host.class));
        assertEquals(Set.of("value()", "localPart()", "domain()", "toString()", "equals(Object)", "hashCode()"),
                publicMembers(Mailbox.class));
        // A reference is read by its format: Iri's own statics make one of its parts or convert a java.net.URI.
        for (String member : publicMembers(Iri.class)) {
            assertFalse(member.startsWith("parse(") || member.startsWith("tryParse(") || member.startsWith("isValid(")
                    || member.endsWith("Parser()"), member);
        }
    }

    @Test
    void theNamesFunctionsAreTheirComponents() {
        for (Class<?> type : List.of(HostNameValue.class, IriValue.class, MailboxValue.class, UriTemplateValue.class)) {
            assertTrue(type.isAnnotationPresent(FunctionalInterface.class), type::toString);
        }
        assertEquals(Set.of("of(CharSequence,int,int,boolean)"), publicMembers(HostNameValue.class));
        assertEquals(Set.of("name(CharSequence,int,int,boolean)", "ipv4(int)", "ipv6(long,long)",
                "of(HostNameValue,Inet4AddressValue,Inet6AddressValue)"), publicMembers(HostValue.class));
        assertEquals(Set.of("of(CharSequence,int,int,int,int,int,int,Kind,int,int,int,int)"),
                publicMembers(IriValue.class));
        assertEquals(Set.of("of(CharSequence,int,int,int)"), publicMembers(MailboxValue.class));
        assertEquals(Set.of("of(CharSequence,int,int,int)"), publicMembers(UriTemplateValue.class));
    }

    @Test
    void theHostPortAndTheUriTemplateHaveExactlyTheSettledMembers() {
        assertEquals(Set.of("value()", "of(Host)", "of(Host,int)", "host()", "port()", "text()", "equals(Object)",
                "hashCode()", "toString()",
                "new public io.ltr8.internet.HostPort(io.ltr8.internet.Host,java.util.OptionalInt)"),
                publicMembers(HostPort.class));
        assertEquals(Set.of("name(CharSequence,int,int,boolean,int)", "ipv4(int,int)", "ipv6(long,long,int)"),
                publicMembers(HostPortValue.class));
        assertEquals(Set.of("text()", "level()", "variables()", "expand(Function)", "expand(Map)",
                "expand(Function,StringBuilder)", "expand(Function,IriFormat)", "expand(Map,IriFormat)",
                "equals(Object)", "hashCode()", "toString()"), publicMembers(UriTemplate.class));
        assertEquals(Set.of("of(String)", "of(List)", "of(SequencedMap)"), publicMembers(UriTemplate.Value.class));
    }

    /** Each family's base permits exactly the kinds its reads throw, and has no member nor constructor of its own. */
    @Test
    void eachBaseIsSealedOverItsKindsAndHasNoMemberOfItsOwn() {
        Map<Class<?>, Set<Class<?>>> kinds = Map.of(
                InternetAddressParserException.class,
                Set.of(InternetAddressSyntaxException.class, InternetAddressConstraintException.class),
                CidrNetworkParserException.class, Set.of(CidrSyntaxException.class, CidrConstraintException.class),
                HostParserException.class, Set.of(HostSyntaxException.class),
                HostPortParserException.class,
                Set.of(HostPortSyntaxException.class, HostPortConstraintException.class),
                IriReferenceParserException.class, Set.of(IriSyntaxException.class, IriConstraintException.class),
                MailboxParserException.class, Set.of(MailboxSyntaxException.class, MailboxConstraintException.class),
                UriTemplateParserException.class,
                Set.of(UriTemplateSyntaxException.class, UriTemplateConstraintException.class),
                PunycodeParserException.class, Set.of(PunycodeSyntaxException.class, PunycodeLimitException.class));
        kinds.forEach((base, permitted) -> {
            assertTrue(base.isSealed(), base::toString);
            assertTrue(Modifier.isAbstract(base.getModifiers()), base::toString);
            assertEquals(IllegalArgumentException.class, base.getSuperclass(), base::toString);
            assertEquals(permitted, Set.of(base.getPermittedSubclasses()), base::toString);
            assertEquals(Set.of(), publicMembers(base), base::toString);
            for (Constructor<?> constructor : base.getDeclaredConstructors()) {
                assertFalse(Modifier.isPublic(constructor.getModifiers())
                        || Modifier.isProtected(constructor.getModifiers()), constructor::toString);
            }
            for (Class<?> kind : permitted) {
                assertTrue(Modifier.isFinal(kind.getModifiers()), kind::toString);
            }
        });
    }

    /**
     * A constraint with a figure carries it, as {@code bound()}, and a length the text's length, as {@code count()},
     * which answers -1 for every other constraint; a port's and a prefix's exceptions have a bound and no count, and an
     * address's, whose constraints are sets, neither.
     */
    @Test
    void theConstraintExceptionsHaveExactlyTheSettledMembers() {
        assertEquals(Set.of("constraint()", "bound()", "count()"), publicMembers(IriConstraintException.class));
        assertEquals(Set.of("constraint()", "bound()", "count()"), publicMembers(MailboxConstraintException.class));
        assertEquals(Set.of("constraint()", "bound()", "count()"), publicMembers(UriTemplateConstraintException.class));
        for (Class<?> type : List.of(CidrConstraintException.class, HostPortConstraintException.class)) {
            assertEquals(Set.of("constraint()", "bound()"), publicMembers(type), type::toString);
        }
        assertEquals(Set.of("constraint()"), publicMembers(InternetAddressConstraintException.class));
    }

    /** A limit carries its figure, as {@code bound()}, and its index, -1 where it names none; a syntax refusal its own. */
    @Test
    void thePunycodeRefusalsHaveExactlyTheSettledMembers() {
        assertEquals(Set.of("limit()", "bound()", "index()"), publicMembers(PunycodeLimitException.class));
        assertEquals(Set.of("reason()", "index()"), publicMembers(PunycodeSyntaxException.class));
        for (Class<?> type : List.of(PunycodeLimitException.class, PunycodeSyntaxException.class)) {
            for (Constructor<?> constructor : type.getDeclaredConstructors()) {
                assertFalse(Modifier.isPublic(constructor.getModifiers()), constructor::toString);
            }
        }
    }

    @Test
    void nothingIsMadeOutsideThePackage() {
        for (Class<?> type : List.of(InternetAddress.class, MacAddress.class, HostName.class, Mailbox.class,
                UriTemplate.class)) {
            for (Constructor<?> constructor : type.getDeclaredConstructors()) {
                assertFalse(Modifier.isPublic(constructor.getModifiers()) || Modifier.isProtected(
                        constructor.getModifiers()), constructor::toString);
            }
            assertTrue(Modifier.isFinal(type.getModifiers()), type::toString);
        }
    }

    /** Public, and public all the way out, so that code outside the package can name it. */
    private static boolean accessible(Class<?> type) {
        for (Class<?> c = type; c != null; c = c.getEnclosingClass()) {
            if (!Modifier.isPublic(c.getModifiers())) {
                return false;
            }
        }
        return true;
    }

    /** The public members {@code type} declares, constructors and fields included, as name and parameter types. */
    static Set<String> publicMembers(Class<?> type) {
        Set<String> members = new TreeSet<>();
        for (Method method : type.getDeclaredMethods()) {
            if (Modifier.isPublic(method.getModifiers()) && !method.isSynthetic() && !method.isBridge()) {
                StringJoiner parameters = new StringJoiner(",", method.getName() + "(", ")");
                for (Class<?> parameter : method.getParameterTypes()) {
                    parameters.add(parameter.getSimpleName());
                }
                members.add(parameters.toString());
            }
        }
        for (Constructor<?> constructor : type.getDeclaredConstructors()) {
            if (Modifier.isPublic(constructor.getModifiers())) {
                members.add("new " + constructor);
            }
        }
        for (Field field : type.getDeclaredFields()) {
            if (Modifier.isPublic(field.getModifiers())) {
                members.add("field " + field.getName());
            }
        }
        return members;
    }
}
