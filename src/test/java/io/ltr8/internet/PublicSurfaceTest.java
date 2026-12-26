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
 * The public surface of the package's parsers and caller's functions is exactly the one the project settled,
 * so that nothing is added to it unnoticed; the values and exceptions are pinned by their type names.
 */
class PublicSurfaceTest {

    /** Every parser's reads: through its bound functions, of a text, a range of one and octets, and the two verdicts. */
    private static final Set<String> PARSE = Set.of("parse(CharSequence)", "parse(CharSequence,int,int)",
            "parse(byte[],int,int)", "tryParse(CharSequence)", "tryParse(CharSequence,int,int)",
            "isValid(CharSequence)", "isValid(CharSequence,int,int)");

    private static final List<String> READERS = List.of("InternetAddressReader", "CidrNetworkReader",
            "MacAddressReader", "HostNameReader", "HostReader", "IriReader", "MailboxReader", "HostPortReader");

    /**
     * The builder binds the caller's functions, and nothing else takes them: no public method outside a builder
     * declares a parameter of a value function or a refusal, and no reader type is left to bind them.
     */
    @Test
    void noReadTakesAFunctionAndNoReaderBindsThem() throws Exception {
        for (Class<?> type : exportedTypes()) {
            // A format's read takes its value function, by the owner's word: FormatSurfaceTest holds the formats.
            if (FormatSurfaceTest.isOfAFormat(type)) {
                continue;
            }
            if (type.getSimpleName().equals("Builder") || type.getSimpleName().endsWith("Value")
                    || type.getSimpleName().endsWith("Refusal") || type.getEnclosingClass() != null
                    && (type.getEnclosingClass().getSimpleName().endsWith("Refusal")
                    || type.getEnclosingClass().getSimpleName().endsWith("Value"))) {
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
            if (!FormatSurfaceTest.isOfAFormat(type)) {
                exported.add(type.getName().substring(type.getPackageName().length() + 1));
            }
        }
        assertEquals(new TreeSet<>(List.of(
                "CidrConstraintException", "CidrConstraintException$Constraint", "CidrInet4Network",
                "CidrInet4NetworkRefusal", "CidrInet4NetworkRefusal$ConstraintFunction",
                "CidrInet4NetworkRefusal$SyntaxFunction", "CidrInet4NetworkValue", "CidrInet6Network",
                "CidrInet6NetworkRefusal", "CidrInet6NetworkRefusal$ConstraintFunction",
                "CidrInet6NetworkRefusal$SyntaxFunction", "CidrInet6NetworkValue", "CidrNetwork", "CidrNetworkParser",
                "CidrNetworkParser$Builder", "CidrSyntaxException", "CidrSyntaxException$Reason",
                "Host", "Host$Address", "HostName", "HostNameConstraintException", "HostNameConstraintException$Constraint",
                "HostNameParser", "HostNameParser$Builder", "HostNameRefusal", "HostNameRefusal$ConstraintFunction",
                "HostNameValue", "HostParser", "HostParser$Builder", "HostRefusal", "HostSyntaxException",
                "HostSyntaxException$Reason", "HostValue", "Idna", "Idna$Property", "Idna$Violation", "Idna$Violation$Rule",
                "Inet4AddressRefusal", "Inet4AddressRefusal$ConstraintFunction", "Inet4AddressRefusal$SyntaxFunction",
                "Inet4AddressValue", "Inet6AddressRefusal", "Inet6AddressRefusal$ConstraintFunction",
                "Inet6AddressRefusal$SyntaxFunction", "Inet6AddressValue", "InternetAddress",
                "InternetAddressConstraintException", "InternetAddressConstraintException$Constraint",
                "InternetAddressParser", "InternetAddressParser$Builder", "InternetAddressSyntaxException",
                "InternetAddressSyntaxException$Reason", "Iri", "Iri$Authority",
                "Iri$Grammar", "Iri$Host", "Iri$Host$Kind", "IriConstraintException", "IriConstraintException$Constraint",
                "IriConversionException", "IriReferenceParser", "IriReferenceParser$Builder", "IriRefusal",
                "IriRefusal$ConstraintFunction", "IriRefusal$LengthFunction", "IriRefusal$SyntaxFunction",
                "IriSyntaxException", "IriSyntaxException$Reason", "IriValue", "JavaUriConversionException", "MacAddress",
                "MacAddressParser", "MacAddressParser$Builder", "MacAddressRefusal", "MacAddressSyntaxException",
                "MacAddressSyntaxException$Reason", "MacAddressValue", "Mailbox", "MailboxConstraintException",
                "MailboxConstraintException$Constraint", "MailboxParser", "MailboxParser$Builder", "MailboxRefusal",
                "MailboxRefusal$LengthFunction",
                "MailboxRefusal$SyntaxFunction", "MailboxSyntaxException", "MailboxSyntaxException$Reason", "MailboxValue",
                "HostPort", "HostPortConstraintException", "HostPortConstraintException$Constraint", "HostPortParser",
                "HostPortParser$Builder", "HostPortRefusal", "HostPortRefusal$ConstraintFunction",
                "HostPortRefusal$SyntaxFunction", "HostPortSyntaxException", "HostPortSyntaxException$Reason",
                "HostPortValue", "UriTemplate", "UriTemplate$Value", "UriTemplate$Value$Items", "UriTemplate$Value$Pairs",
                "UriTemplate$Value$Text", "UriTemplateConstraintException", "UriTemplateConstraintException$Constraint",
                "UriTemplateExpansionException", "UriTemplateExpansionException$Reason", "UriTemplateParser",
                "UriTemplateParser$Builder", "UriTemplateRefusal", "UriTemplateRefusal$ConstraintFunction",
                "UriTemplateRefusal$LengthFunction", "UriTemplateRefusal$SyntaxFunction", "UriTemplateSyntaxException",
                "UriTemplateSyntaxException$Reason", "UriTemplateValue", "InternetAddressParserException",
                "CidrNetworkParserException", "HostParserException", "HostPortParserException",
                "IriReferenceParserException", "MailboxParserException", "UriTemplateParserException")),
                exported);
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
        assertEquals(Set.of("inet4Address(int)", "inet6Address(long,long)", "ipv4Parser()", "ipv6Parser()",
                "isIpv4(CharSequence)", "isIpv4(CharSequence,int,int)", "isIpv6(CharSequence)",
                "isIpv6(CharSequence,int,int)", "parseIpv4(CharSequence)", "parseIpv4(CharSequence,int,int)",
                "parseIpv6(CharSequence)", "parseIpv6(CharSequence,int,int)", "text(Inet4Address)", "text(Inet6Address)",
                "tryParseIpv4(CharSequence)", "tryParseIpv4(CharSequence,int,int)", "tryParseIpv6(CharSequence)",
                "tryParseIpv6(CharSequence,int,int)", "writeIpv4(int,StringBuilder)", "writeIpv4(int,byte[],int)",
                "writeIpv6(long,long,byte[],int)"), publicMembers(InternetAddress.class));
        assertEquals(union(PARSE, Set.of("excluding()", "field IPV4", "field IPV6", "violation(InetAddress)",
                "within()")), publicMembers(InternetAddressParser.class));
        assertEquals(Set.of("within(List)", "excluding(List)", "reading(Inet4AddressValue,Inet4AddressRefusal)",
                "reading(Inet6AddressValue,Inet6AddressRefusal)", "build()"),
                publicMembers(InternetAddressParser.Builder.class));
    }

    @Test
    void theNetworksHaveExactlyTheSettledMembers() {
        assertEquals(Set.of("contains(CidrNetwork)", "contains(Inet4Address)", "contains(byte[])", "equals(Object)",
                "familyBits()", "field FAMILY_BITS", "halves()", "hashCode()", "hostBitsAreZero()",
                "isWellFormed(CharSequence)", "isWellFormed(CharSequence,int,int)",
                "new public io.ltr8.internet.CidrInet4Network(byte[],int)", "of(int,int)", "parse(CharSequence)",
                "parse(CharSequence,int,int)", "parser()", "prefix()", "prefixLength()", "text()", "toString()",
                "tryParse(CharSequence)", "tryParse(CharSequence,int,int)", "writeText(int,int,StringBuilder)",
                "writeText(int,int,byte[],int)"), publicMembers(CidrInet4Network.class));
        assertEquals(Set.of("contains(CidrNetwork)", "contains(Inet6Address)", "contains(byte[])", "equals(Object)",
                "familyBits()", "field FAMILY_BITS", "halves()", "hashCode()", "hostBitsAreZero()",
                "isWellFormed(CharSequence)", "isWellFormed(CharSequence,int,int)",
                "new public io.ltr8.internet.CidrInet6Network(byte[],int)", "of(long,long,int)", "parse(CharSequence)",
                "parse(CharSequence,int,int)", "parser()", "prefix()", "prefixLength()", "text()", "toString()",
                "tryParse(CharSequence)", "tryParse(CharSequence,int,int)", "writeText(long,long,int,byte[],int)"),
                publicMembers(CidrInet6Network.class));
        assertEquals(union(PARSE, Set.of("excluding()", "field IPV4", "field IPV6", "maxPrefix()", "minPrefix()",
                "violation(CidrNetwork)", "within()")), publicMembers(CidrNetworkParser.class));
        assertEquals(Set.of("minPrefix(int)", "maxPrefix(int)", "within(List)", "excluding(List)",
                "reading(CidrInet4NetworkValue,CidrInet4NetworkRefusal)",
                "reading(CidrInet6NetworkValue,CidrInet6NetworkRefusal)", "build()"),
                publicMembers(CidrNetworkParser.Builder.class));
    }

    @Test
    void theEuisHaveExactlyTheSettledMembers() {
        assertEquals(Set.of("eui48Parser()", "eui64Parser()", "isEui48(CharSequence)", "isEui48(CharSequence,int,int)",
                "isEui64(CharSequence)", "isEui64(CharSequence,int,int)", "parseEui48(CharSequence)",
                "parseEui48(CharSequence,int,int)", "parseEui64(CharSequence)", "parseEui64(CharSequence,int,int)",
                "tryParseEui48(CharSequence)", "tryParseEui48(CharSequence,int,int)", "tryParseEui64(CharSequence)",
                "tryParseEui64(CharSequence,int,int)", "writeEui48(long,byte[],int)", "writeEui64(long,byte[],int)"),
                publicMembers(MacAddress.class));
        assertEquals(PARSE, publicMembers(MacAddressParser.class));
        assertEquals(Set.of("reading(MacAddressValue,MacAddressRefusal)", "build()"),
                publicMembers(MacAddressParser.Builder.class));
    }

    @Test
    void theFunctionsAreAValueOfThePrimitivesAndARefusalOfTwoKinds() {
        for (Class<?> type : List.of(Inet4AddressValue.class, Inet6AddressValue.class,
                Inet4AddressRefusal.SyntaxFunction.class, Inet4AddressRefusal.ConstraintFunction.class,
                Inet6AddressRefusal.SyntaxFunction.class, Inet6AddressRefusal.ConstraintFunction.class,
                CidrInet4NetworkValue.class, CidrInet6NetworkValue.class, CidrInet4NetworkRefusal.SyntaxFunction.class,
                CidrInet4NetworkRefusal.ConstraintFunction.class, CidrInet6NetworkRefusal.SyntaxFunction.class,
                CidrInet6NetworkRefusal.ConstraintFunction.class, MacAddressValue.class, MacAddressRefusal.class)) {
            assertTrue(type.isAnnotationPresent(FunctionalInterface.class), type::toString);
        }
        for (Class<?> type : List.of(Inet4AddressRefusal.class, Inet6AddressRefusal.class,
                CidrInet4NetworkRefusal.class, CidrInet6NetworkRefusal.class)) {
            assertFalse(type.isAnnotationPresent(FunctionalInterface.class), type::toString);
        }
        assertEquals(Set.of("of(int)"), publicMembers(Inet4AddressValue.class));
        assertEquals(Set.of("of(long,long)"), publicMembers(Inet6AddressValue.class));
        assertEquals(Set.of("constraint(CharSequence,int,int,Constraint,int)", "syntax(CharSequence,int,int,Reason,int)",
                "of(SyntaxFunction,ConstraintFunction)", "throwing()"), publicMembers(Inet4AddressRefusal.class));
        assertEquals(Set.of("constraint(CharSequence,int,int,Constraint,long,long)",
                "syntax(CharSequence,int,int,Reason,int)", "of(SyntaxFunction,ConstraintFunction)", "throwing()"),
                publicMembers(Inet6AddressRefusal.class));
        assertEquals(Set.of("of(int,int)"), publicMembers(CidrInet4NetworkValue.class));
        assertEquals(Set.of("of(long,long,int)"), publicMembers(CidrInet6NetworkValue.class));
        assertEquals(Set.of("constraint(CharSequence,int,int,Constraint,int,int)",
                "syntax(CharSequence,int,int,Reason,int)", "of(SyntaxFunction,ConstraintFunction)", "throwing()"),
                publicMembers(CidrInet4NetworkRefusal.class));
        assertEquals(Set.of("constraint(CharSequence,int,int,Constraint,long,long,int)",
                "syntax(CharSequence,int,int,Reason,int)", "of(SyntaxFunction,ConstraintFunction)", "throwing()"),
                publicMembers(CidrInet6NetworkRefusal.class));
        assertEquals(Set.of("of(long)"), publicMembers(MacAddressValue.class));
        assertEquals(Set.of("syntax(CharSequence,int,int,int,Reason,int)", "throwing()"),
                publicMembers(MacAddressRefusal.class));
    }

    @Test
    void theNamesHaveExactlyTheSettledMembers() {
        Set<String> parse = Set.of("parse(CharSequence)", "parse(CharSequence,int,int)", "tryParse(CharSequence)",
                "tryParse(CharSequence,int,int)", "isValid(CharSequence)", "isValid(CharSequence,int,int)");
        assertEquals(union(parse, Set.of("parser()", "value()", "unicode()", "ascii()", "isIdn()", "text()",
                "equals(Object)", "hashCode()", "toString()")), publicMembers(HostName.class));
        assertEquals(union(PARSE, Set.of("field ANY", "violation(HostName)", "allowIdn()")),
                publicMembers(HostNameParser.class));
        assertEquals(Set.of("allowIdn(boolean)", "reading(HostNameValue,HostNameRefusal)", "build()"),
                publicMembers(HostNameParser.Builder.class));
        assertEquals(Set.of("text()", "parse(CharSequence)", "tryParse(CharSequence)", "isValid(CharSequence)",
                "parser()"), publicMembers(Host.class));
        assertEquals(PARSE, publicMembers(HostParser.class));
        assertEquals(Set.of("reading(HostValue,HostRefusal)", "build()"), publicMembers(HostParser.Builder.class));
        assertEquals(union(PARSE, Set.of("field URI_REFERENCE", "field IRI_REFERENCE", "violation(Iri)",
                "grammar()", "schemes()", "allowRelative()", "allowFragment()", "minLength()", "maxLength()")),
                publicMembers(IriReferenceParser.class));
        assertEquals(union(parse, Set.of("parser()", "value()", "localPart()", "domain()", "toString()",
                "equals(Object)", "hashCode()")), publicMembers(Mailbox.class));
        assertEquals(union(PARSE, Set.of("field SMTP", "allowDotAtomDomain()", "allowInternationalized()",
                "minLength()", "maxLength()")), publicMembers(MailboxParser.class));
    }

    @Test
    void theNamesFunctionsAreTheirComponentsAndARefusal() {
        for (Class<?> type : List.of(HostNameValue.class, HostRefusal.class, HostNameRefusal.ConstraintFunction.class,
                IriValue.class, IriRefusal.SyntaxFunction.class, IriRefusal.LengthFunction.class,
                IriRefusal.ConstraintFunction.class, MailboxValue.class, MailboxRefusal.SyntaxFunction.class,
                MailboxRefusal.LengthFunction.class)) {
            assertTrue(type.isAnnotationPresent(FunctionalInterface.class), type::toString);
        }
        for (Class<?> type : List.of(HostNameRefusal.class, IriRefusal.class, MailboxRefusal.class)) {
            assertFalse(type.isAnnotationPresent(FunctionalInterface.class), type::toString);
        }
        assertEquals(Set.of("of(CharSequence,int,int,boolean)"), publicMembers(HostNameValue.class));
        assertEquals(Set.of("name(CharSequence,int,int,boolean)", "ipv4(int)", "ipv6(long,long)",
                "of(HostNameValue,Inet4AddressValue,Inet6AddressValue)"), publicMembers(HostValue.class));
        assertEquals(Set.of("syntax(CharSequence,int,int,Reason,int)", "throwing()"),
                publicMembers(HostRefusal.class));
        assertEquals(Set.of("constraint(CharSequence,int,int,Constraint)", "of(HostRefusal,ConstraintFunction)",
                "throwing()"), publicMembers(HostNameRefusal.class));
        assertEquals(Set.of("of(CharSequence,int,int,int,int,int,int,Kind,int,int,int,int)"),
                publicMembers(IriValue.class));
        assertEquals(Set.of("syntax(CharSequence,int,int,Reason,int)", "constraint(CharSequence,int,int,Constraint,int)",
                "length(CharSequence,int,int,Constraint,int)", "of(SyntaxFunction,LengthFunction,ConstraintFunction)",
                "throwing(Grammar)"), publicMembers(IriRefusal.class));
        assertEquals(Set.of("of(CharSequence,int,int,int)"), publicMembers(MailboxValue.class));
        assertEquals(Set.of("syntax(CharSequence,int,int,Reason,int)", "length(CharSequence,int,int,Constraint,int)",
                "of(SyntaxFunction,LengthFunction)", "throwing()"), publicMembers(MailboxRefusal.class));
        assertTrue(UriTemplateValue.class.isAnnotationPresent(FunctionalInterface.class));
        assertFalse(UriTemplateRefusal.class.isAnnotationPresent(FunctionalInterface.class));
        assertEquals(Set.of("of(CharSequence,int,int,int)"), publicMembers(UriTemplateValue.class));
        assertEquals(Set.of("syntax(CharSequence,int,int,Reason,int)", "length(CharSequence,int,int,Constraint,int)",
                "constraint(CharSequence,int,int,Constraint,int)", "of(SyntaxFunction,LengthFunction,ConstraintFunction)",
                "throwing()"), publicMembers(UriTemplateRefusal.class));
    }

    @Test
    void theHostPortAndTheUriTemplateHaveExactlyTheSettledMembers() {
        Set<String> parse = Set.of("parse(CharSequence)", "parse(CharSequence,int,int)", "tryParse(CharSequence)",
                "tryParse(CharSequence,int,int)", "isValid(CharSequence)", "isValid(CharSequence,int,int)");
        assertEquals(union(parse, Set.of("parser()", "value()", "of(Host)", "of(Host,int)", "host()", "port()",
                "text()", "equals(Object)", "hashCode()", "toString()",
                "new public io.ltr8.internet.HostPort(io.ltr8.internet.Host,java.util.OptionalInt)")),
                publicMembers(HostPort.class));
        assertEquals(union(PARSE, Set.of("field ANY", "violation(HostPort)", "allowIdn()", "allowNoPort()",
                "minPort()", "maxPort()")), publicMembers(HostPortParser.class));
        assertEquals(Set.of("allowIdn(boolean)", "allowNoPort(boolean)", "minPort(int)", "maxPort(int)",
                "reading(HostPortValue,HostPortRefusal)", "build()"), publicMembers(HostPortParser.Builder.class));
        assertEquals(Set.of("name(CharSequence,int,int,boolean,int)", "ipv4(int,int)", "ipv6(long,long,int)"),
                publicMembers(HostPortValue.class));
        assertFalse(HostPortRefusal.class.isAnnotationPresent(FunctionalInterface.class));
        assertEquals(Set.of("syntax(CharSequence,int,int,Reason,int)", "constraint(CharSequence,int,int,Constraint)",
                "of(SyntaxFunction,ConstraintFunction)", "throwing()"), publicMembers(HostPortRefusal.class));
        assertEquals(union(parse, Set.of("parser()", "text()", "level()", "variables()", "expand(Function)",
                "expand(Map)", "expand(Function,StringBuilder)", "expand(Function,IriReferenceParser)",
                "expand(Map,IriReferenceParser)", "equals(Object)", "hashCode()", "toString()")),
                publicMembers(UriTemplate.class));
        assertEquals(Set.of("of(String)", "of(List)", "of(SequencedMap)"), publicMembers(UriTemplate.Value.class));
        assertEquals(union(parse, Set.of("field ANY", "violation(UriTemplate)", "minLength()", "maxLength()",
                "maxLevel()")), publicMembers(UriTemplateParser.class));
        assertEquals(Set.of("minLength(int)", "maxLength(int)", "maxLevel(int)",
                "reading(UriTemplateValue,UriTemplateRefusal)", "build()"),
                publicMembers(UriTemplateParser.Builder.class));
        assertEquals(Set.of("minLength(int)", "maxLength(int)", "schemes(Collection)", "allowRelative(boolean)",
                "allowFragment(boolean)", "reading(IriValue,IriRefusal)", "build()"),
                publicMembers(IriReferenceParser.Builder.class));
        assertEquals(Set.of("minLength(int)", "maxLength(int)", "allowDotAtomDomain(boolean)",
                "allowInternationalized(boolean)", "reading(MailboxValue,MailboxRefusal)", "build()"),
                publicMembers(MailboxParser.Builder.class));
        for (Class<?> type : List.of(HostPortParser.class, HostPortParser.Builder.class, UriTemplate.class,
                UriTemplateParser.class, UriTemplateParser.Builder.class)) {
            for (Constructor<?> constructor : type.getDeclaredConstructors()) {
                assertFalse(Modifier.isPublic(constructor.getModifiers()) || Modifier.isProtected(
                        constructor.getModifiers()), constructor::toString);
            }
            assertTrue(Modifier.isFinal(type.getModifiers()), type::toString);
        }
    }

    private static Set<String> union(Set<String> a, Set<String> b) {
        Set<String> all = new TreeSet<>(a);
        all.addAll(b);
        return all;
    }

    /** Each family's base permits exactly the kinds its reads throw, and has no member nor constructor of its own. */
    @Test
    void eachBaseIsSealedOverItsKindsAndHasNoMemberOfItsOwn() {
        Map<Class<?>, Set<Class<?>>> kinds = Map.of(
                InternetAddressParserException.class,
                Set.of(InternetAddressSyntaxException.class, InternetAddressConstraintException.class),
                CidrNetworkParserException.class, Set.of(CidrSyntaxException.class, CidrConstraintException.class),
                HostParserException.class, Set.of(HostSyntaxException.class, HostNameConstraintException.class),
                HostPortParserException.class,
                Set.of(HostPortSyntaxException.class, HostPortConstraintException.class),
                IriReferenceParserException.class, Set.of(IriSyntaxException.class, IriConstraintException.class),
                MailboxParserException.class, Set.of(MailboxSyntaxException.class, MailboxConstraintException.class),
                UriTemplateParserException.class,
                Set.of(UriTemplateSyntaxException.class, UriTemplateConstraintException.class));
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
     * Only a length constraint carries its figure, as {@code bound()}, which answers -1 for every other constraint of a
     * reference or a template; the exceptions with no length constraint, a port's and a prefix's among them, have none.
     */
    @Test
    void theConstraintExceptionsHaveExactlyTheSettledMembers() {
        assertEquals(Set.of("constraint()", "bound()"), publicMembers(IriConstraintException.class));
        assertEquals(Set.of("constraint()", "bound()"), publicMembers(MailboxConstraintException.class));
        assertEquals(Set.of("constraint()", "bound()"), publicMembers(UriTemplateConstraintException.class));
        for (Class<?> type : List.of(InternetAddressConstraintException.class, CidrConstraintException.class,
                HostNameConstraintException.class, HostPortConstraintException.class)) {
            assertEquals(Set.of("constraint()"), publicMembers(type), type::toString);
        }
    }

    @Test
    void nothingIsMadeOutsideThePackage() {
        for (Class<?> type : List.of(InternetAddress.class, InternetAddressParser.class,
                InternetAddressParser.Builder.class, CidrNetworkParser.class, CidrNetworkParser.Builder.class,
                MacAddress.class, MacAddressParser.class, MacAddressParser.Builder.class, HostName.class,
                HostNameParser.class, HostNameParser.Builder.class, HostParser.class, HostParser.Builder.class,
                IriReferenceParser.class, IriReferenceParser.Builder.class, Mailbox.class, MailboxParser.class,
                MailboxParser.Builder.class)) {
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
