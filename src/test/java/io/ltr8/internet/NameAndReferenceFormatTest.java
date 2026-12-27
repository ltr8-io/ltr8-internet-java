package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

/**
 * The host name and reference formats: their options, the order they are judged in, and, with the other formats'
 * reads, the forms that do not throw. A literal's characters beyond ASCII are escapes.
 */
class NameAndReferenceFormatTest {

    /** Every text the agreement test runs each entry point over: each kind of refusal and each kind of acceptance. */
    private static final List<String> TEXTS = List.of("example.com", "Example.COM", "b\u00FCcher.example",
            "xn--bcher-kva.example", "BU\u0308CHER.example", "example.com.", "a..b", "", "192.0.2.1", "127.0.0.1",
            "::1", "[::1]", "[::1", "fe80::1%eth0", "256.0.0.1", "_dmarc.example", "1abc.\u0645\u062B\u0627\u0644",
            "https://example.com/a?b#c", "HTTPS://example.com/", "ftp://example.com/", "foo/bar", "1a:b",
            "https://example.com/#", "http://a:b/", "https://example.com/caf\u00E9", "http://h/\uE000",
            "http://h/?\uE000", "urn:isbn:0451450523", "00-1B-63-84-45-E6", "00:1B:63:84:45:E6", "00-1B:63-84:45-E6",
            "AA:BB:CC:DD:EE", "02-00-5E-10-00-00-00-01", "02:00:5e:10:00:00:00:01", "02-00-5E:10-00-00-00-01");

    private static final HostNameFormat ASCII_NAMES = HostNameFormat.builder().allowIdn(false).build();

    private static final IriFormat URI_FORMAT = IriFormat.builder().grammar(Iri.Grammar.URI).build();

    private static final IriFormat WEB = IriFormat.builder().grammar(Iri.Grammar.URI)
            .schemes(List.of("http", "HTTPS")).allowRelative(false).allowFragment(false).build();

    private static final IriFormat WEB_REFERENCE = IriFormat.builder().schemes(List.of("https")).build();

    private static HostNameConstraintException.Constraint nameRefused(HostNameFormat format, String text) {
        return assertThrows(HostNameConstraintException.class, () -> format.readHostName(text)).constraint();
    }

    private static IriConstraintException.Constraint refRefused(IriFormat format, String text) {
        return assertThrows(IriConstraintException.class, () -> format.readIri(text)).constraint();
    }

    @Test
    void allowIdnRefusesAnInternationalizedNameInEitherForm() {
        assertEquals(HostNameFormat.STANDARD.readHostName("example.com"), ASCII_NAMES.readHostName("Example.COM"));
        assertEquals(HostNameConstraintException.Constraint.ALLOW_IDN,
                nameRefused(ASCII_NAMES, "b\u00FCcher.example"));
        assertEquals(HostNameConstraintException.Constraint.ALLOW_IDN,
                nameRefused(ASCII_NAMES, "xn--bcher-kva.example"));
        assertEquals(HostSyntaxException.Reason.TRAILING_DOT,
                assertThrows(HostSyntaxException.class, () -> ASCII_NAMES.readHostName("example.com.")).reason());
        assertFalse(ASCII_NAMES.allowIdn());
    }

    /** Whatever the options, and not only where the one that asks of the name is set. */
    @Test
    void noNameIsWritable() {
        for (HostNameFormat format : List.of(HostNameFormat.STANDARD, ASCII_NAMES)) {
            assertFalse(format.isWritable((HostName) null));
        }
    }

    @Test
    void aNameTheFormatRefusesIsNotWritable() {
        HostNameConstraintException thrown = assertThrows(HostNameConstraintException.class,
                () -> ASCII_NAMES.readHostName("xn--bcher-kva.example"));
        assertEquals(HostNameConstraintException.Constraint.ALLOW_IDN, thrown.constraint());
        assertFalse(ASCII_NAMES.isWritable(HostNameFormat.STANDARD.readHostName("b\u00FCcher.example")));
        assertTrue(ASCII_NAMES.isWritable(HostNameFormat.STANDARD.readHostName("example.com")));
        assertFalse(ASCII_NAMES.isWritable((HostName) null));
    }

    @Test
    void theStandardHostNameFormatSetsNoOption() {
        assertTrue(HostNameFormat.STANDARD.allowIdn());
        assertEquals(HostNameFormat.STANDARD.readHostName("b\u00FCcher.example"),
                HostNameFormat.STANDARD.readHostName("xn--bcher-kva.example"));
        assertTrue(HostNameFormat.builder().allowIdn(false).allowIdn(true).build().allowIdn());
    }

    @Test
    void aReferenceIsJudgedRelativeThenSchemeThenFragment() {
        assertEquals(IriConstraintException.Constraint.ALLOW_RELATIVE, refRefused(WEB, "foo/bar#x"));
        assertEquals(IriConstraintException.Constraint.SCHEMES, refRefused(WEB, "ftp://example.com/#x"));
        assertEquals(IriConstraintException.Constraint.ALLOW_FRAGMENT, refRefused(WEB, "https://example.com/#x"));
        assertEquals(IriConstraintException.Constraint.ALLOW_FRAGMENT, refRefused(WEB, "https://example.com/#"));
        assertEquals(URI_FORMAT.readIri("https://example.com/a?b"), WEB.readIri("https://example.com/a?b"));
    }

    /** RFC 3986 §3.1: a scheme is compared without ASCII case, and a reference with no scheme is outside a list. */
    @Test
    void aSchemeIsComparedWithoutCaseAndNoSchemeIsOutsideTheList() {
        assertTrue(WEB.isValid("HTTP://example.com/"));
        assertTrue(WEB.isValid("https://example.com/"));
        assertTrue(WEB.isValid("hTtPs://example.com/"));
        assertEquals(IriConstraintException.Constraint.SCHEMES, refRefused(WEB_REFERENCE, "foo/bar"));
        assertEquals(IriConstraintException.Constraint.SCHEMES, refRefused(WEB_REFERENCE, "http://a.example/"));
        assertEquals(Optional.of(List.of("http", "HTTPS")), WEB.schemes());
    }

    @Test
    void aReferenceTheFormatRefusesIsNotWritable() {
        IriConstraintException thrown = assertThrows(IriConstraintException.class,
                () -> WEB.readIri("ftp://example.com/"));
        assertEquals(IriConstraintException.Constraint.SCHEMES, thrown.constraint());
        Iri relative = URI_FORMAT.readIri("foo");
        assertFalse(WEB.isWritable(relative));
        assertEquals(IriConstraintException.Constraint.ALLOW_RELATIVE, assertThrows(IriConstraintException.class,
                () -> WEB.write(new StringBuilder(), relative)).constraint());
        assertTrue(WEB.isWritable(URI_FORMAT.readIri("http://h/")));
        assertFalse(WEB.isWritable((Iri) null));
    }

    @Test
    void aReferenceIsReadUnderItsFormatsGrammar() {
        assertEquals(Iri.Grammar.URI, WEB.grammar());
        assertEquals(Iri.Grammar.IRI, WEB_REFERENCE.grammar());
        assertEquals(IriSyntaxException.Reason.NON_ASCII, assertThrows(IriSyntaxException.class,
                () -> URI_FORMAT.readIri("https://example.com/caf\u00E9")).reason());
        assertEquals("https://example.com/caf\u00E9",
                IriFormat.STANDARD.readIri("https://example.com/caf\u00E9").text());
    }

    @Test
    void theReferenceFormatsOfAGrammarAloneSetNoOption() {
        for (IriFormat format : List.of(URI_FORMAT, IriFormat.STANDARD)) {
            assertEquals(Optional.empty(), format.schemes());
            assertTrue(format.allowRelative() && format.allowFragment());
            assertTrue(format.isValid("foo/bar#x"));
            assertTrue(format.isValid("ftp://example.com/#"));
        }
        assertSame(Iri.Grammar.URI, URI_FORMAT.grammar());
        assertSame(Iri.Grammar.IRI, IriFormat.STANDARD.grammar());
    }

    @Test
    void anOptionGivenTwiceIsTheSecondAndAnEmptyListAdmitsNoSchemeAndBuildsNoFormat() {
        IriFormat format = IriFormat.builder().grammar(Iri.Grammar.URI).schemes(List.of("ftp"))
                .schemes(List.of("gopher")).allowRelative(false).allowRelative(true).build();
        assertEquals(Optional.of(List.of("gopher")), format.schemes());
        assertTrue(format.isValid("gopher://h/") && !format.isValid("ftp://h/"));
        assertEquals(Optional.empty(), IriFormat.builder().build().schemes());
        assertEquals("schemes is empty, so the format would admit nothing", assertThrows(
                IllegalArgumentException.class, () -> IriFormat.builder().schemes(List.of()).build()).getMessage());
        assertEquals("schemes holds null, at index 1", assertThrows(NullPointerException.class,
                () -> IriFormat.builder().schemes(Arrays.asList("http", null))).getMessage());
        assertEquals("schemes", assertThrows(NullPointerException.class,
                () -> IriFormat.builder().schemes(null)).getMessage());
    }

    /** A member of {@code schemes} that is no RFC 3986 scheme would admit nothing, and builds no format. */
    @Test
    void aSchemesMemberThatIsNoSchemeBuildsAFormatThatAdmitsNoReferenceOfIt() {
        // The hub's suite builds a format of such a member, U+017F and U+212A among them, and refuses each reference.
        for (String bad : List.of("", "1http", "+a", "ht tp", "http:", "h_t", "\u00E9", "\u017F", "\u212A", "-")) {
            IriFormat format = IriFormat.builder().schemes(List.of(bad)).build();
            assertEquals(Optional.of(List.of(bad)), format.schemes(), bad);
            assertFalse(format.isValid(bad + ":a"), bad);
        }
        assertFalse(IriFormat.builder().schemes(List.of("\u017F")).build().isValid("s:a"));
        assertTrue(IriFormat.builder().schemes(List.of("SVN+SSH")).build().isValid("svn+ssh://h/"));
    }

    /** Each throwing read beside its two forms that do not throw, over every text. */
    private record EntryPoint(String name, Function<String, ?> read, Function<String, Optional<?>> tryRead,
            Predicate<String> isValid) {
    }

    private static List<EntryPoint> entryPoints() {
        HostNameFormat names = HostNameFormat.STANDARD;
        HostFormat hosts = HostFormat.STANDARD;
        MacAddressFormat eui48 = MacAddressFormat.STANDARD;
        MacAddressFormat eui64 = MacAddressFormat.builder().width(MacAddressFormat.Width.EUI_64).build();
        List<EntryPoint> points = new ArrayList<>(List.of(
                new EntryPoint("HostNameFormat.STANDARD", names::readHostName, names::tryReadHostName, names::isValid),
                new EntryPoint("HostFormat.STANDARD", hosts::readHost, hosts::tryReadHost, hosts::isValid),
                new EntryPoint("MacAddressFormat.STANDARD", text -> List.of(eui48.readBytes(text)),
                        text -> eui48.tryReadBytes(text).map(List::of), eui48::isValid),
                new EntryPoint("MacAddressFormat EUI-64", text -> List.of(eui64.readBytes(text)),
                        text -> eui64.tryReadBytes(text).map(List::of), eui64::isValid),
                new EntryPoint("ASCII_NAMES", ASCII_NAMES::readHostName, ASCII_NAMES::tryReadHostName,
                        ASCII_NAMES::isValid)));
        for (IriFormat format : List.of(URI_FORMAT, IriFormat.STANDARD, WEB, WEB_REFERENCE)) {
            points.add(new EntryPoint("IriFormat " + format.grammar() + " " + format.schemes(), format::readIri,
                    format::tryReadIri, format::isValid));
        }
        return points;
    }

    @Test
    void theFormsThatDoNotThrowAgreeWithTheRead() {
        for (EntryPoint point : entryPoints()) {
            for (String text : TEXTS) {
                String context = point.name() + " " + text;
                Object read;
                try {
                    read = point.read().apply(text);
                } catch (IllegalArgumentException refused) {
                    assertEquals(Optional.empty(), point.tryRead().apply(text), context);
                    assertFalse(point.isValid().test(text), context);
                    continue;
                }
                Object tried = point.tryRead().apply(text).orElseThrow();
                if (read instanceof List<?> octets) {
                    assertTrue(Arrays.equals((byte[]) octets.getFirst(), (byte[]) ((List<?>) tried).getFirst()),
                            context);
                } else {
                    assertEquals(read, tried, context);
                }
                assertTrue(point.isValid().test(text), context);
            }
        }
    }
}
