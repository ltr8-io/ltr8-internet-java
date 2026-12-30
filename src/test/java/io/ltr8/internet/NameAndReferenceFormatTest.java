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

    private static final HostNameFormat ASCII_NAMES = HostNameFormat.builder().refuseIdn(true).build();

    private static final IriFormat URI_FORMAT = IriFormat.builder().grammar(Iri.Grammar.URI).build();

    private static final IriFormat WEB = IriFormat.builder().grammar(Iri.Grammar.URI)
            .schemes(List.of("http", "HTTPS")).refuseRelative(true).refuseFragment(true).build();

    private static final IriFormat WEB_REFERENCE = IriFormat.builder().schemes(List.of("https")).build();

    private static String nameRefused(HostNameFormat format, String text) {
        HostSyntaxException e = assertThrows(HostSyntaxException.class, () -> format.readHostName(text));
        return e.reason() + " at " + e.index();
    }

    private static String refSyntax(IriFormat format, String text) {
        IriSyntaxException e = assertThrows(IriSyntaxException.class, () -> format.readIri(text));
        return e.reason() + " at " + e.index();
    }

    private static IriConstraintException.Constraint refRefused(IriFormat format, String text) {
        return assertThrows(IriConstraintException.class, () -> format.readIri(text)).constraint();
    }

    @Test
    void refuseIdnRefusesAnInternationalizedNameInEitherForm() {
        assertEquals(HostNameFormat.STANDARD.readHostName("example.com"), ASCII_NAMES.readHostName("Example.COM"));
        assertEquals("INTERNATIONALIZED_LABEL at 0", nameRefused(ASCII_NAMES, "b\u00FCcher.example"));
        assertEquals("INTERNATIONALIZED_LABEL at 0", nameRefused(ASCII_NAMES, "xn--bcher-kva.example"));
        assertEquals("INTERNATIONALIZED_LABEL at 4", nameRefused(ASCII_NAMES, "www.XN--BCHER-KVA.example"));
        assertEquals("TRAILING_DOT at 14", nameRefused(ASCII_NAMES, "b\u00FCcher.example."));
        assertTrue(ASCII_NAMES.refuseIdn());
    }

    /**
     * {@code refuseIdn} is a label's check, after the text's and before IDNA2008's of that label, and after its size
     * where that alone tells; the labels before it are judged first and those after it are not.
     */
    @Test
    void refuseIdnIsJudgedInItsPlaceAmongALabelsChecks() {
        assertEquals("INTERNATIONALIZED_LABEL at 0", nameRefused(ASCII_NAMES, "xn--a.example"));
        assertEquals("INTERNATIONALIZED_LABEL at 0", nameRefused(ASCII_NAMES, "BU\u0308CHER.example"));
        assertEquals("INTERNATIONALIZED_LABEL at 0", nameRefused(ASCII_NAMES, "B\u00DCCHER.example"));
        assertEquals("INTERNATIONALIZED_LABEL at 0", nameRefused(ASCII_NAMES, "a".repeat(58) + "\u00E9.b"));
        assertEquals("LABEL_TOO_LONG at 0", nameRefused(ASCII_NAMES, "\u00E9".repeat(60) + ".b"));
        assertEquals("LABEL_TOO_LONG at 0", nameRefused(ASCII_NAMES, "xn--" + "a".repeat(60) + ".b"));
        assertEquals("RESERVED_HYPHENS at 2", nameRefused(ASCII_NAMES, "ab--c.example"));
        assertEquals("INTERNATIONALIZED_LABEL at 0", nameRefused(ASCII_NAMES, "b\u00FCcher..a"));
        assertEquals("LABEL_CHARACTER at 1", nameRefused(ASCII_NAMES, "a_b.b\u00FCcher.example"));
        assertEquals("PERCENT_ENCODED at 6", nameRefused(ASCII_NAMES, "b\u00FCcher%41"));
        assertEquals("INTERNATIONALIZED_LABEL at 2", nameRefused(ASCII_NAMES, "a.\uD800.b"));
        assertEquals("LABEL_CHARACTER at 1", nameRefused(HostNameFormat.STANDARD, "a_b..c"));
        assertEquals("EMPTY_LABEL at 2", nameRefused(ASCII_NAMES, "a..b\u00FCcher"));
        assertEquals("LAST_LABEL_DIGIT at 8", nameRefused(ASCII_NAMES, "example.1a"));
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
        assertEquals("INTERNATIONALIZED_LABEL at 0", nameRefused(ASCII_NAMES, "xn--bcher-kva.example"));
        assertFalse(ASCII_NAMES.isWritable(HostNameFormat.STANDARD.readHostName("b\u00FCcher.example")));
        assertTrue(ASCII_NAMES.isWritable(HostNameFormat.STANDARD.readHostName("example.com")));
        assertFalse(ASCII_NAMES.isWritable((HostName) null));
    }

    @Test
    void theStandardHostNameFormatSetsNoOption() {
        assertFalse(HostNameFormat.STANDARD.refuseIdn());
        assertEquals(HostNameFormat.STANDARD.readHostName("b\u00FCcher.example"),
                HostNameFormat.STANDARD.readHostName("xn--bcher-kva.example"));
        assertFalse(HostNameFormat.builder().refuseIdn(true).refuseIdn(false).build().refuseIdn());
    }

    /** Each of the four set false is the standard's reading, as unset is: it refuses nothing it would admit. */
    @Test
    void anOptionSetFalseReadsAsUnset() {
        HostNameFormat name = HostNameFormat.builder().refuseIdn(false).build();
        assertFalse(name.refuseIdn());
        String idn = "b\u00FCcher.example";
        assertEquals(HostNameFormat.STANDARD.readHostName(idn), name.readHostName(idn));
        assertTrue(name.isValid("xn--bcher-kva.example"));
        HostPortFormat port = HostPortFormat.builder().refuseIdn(false).refuseNoPort(false).build();
        assertFalse(port.refuseIdn() || port.refuseNoPort());
        assertEquals(HostPortFormat.STANDARD.readHostPort(idn), port.readHostPort(idn));
        assertTrue(port.isValid("example.com:"));
        for (Iri.Grammar grammar : Iri.Grammar.values()) {
            IriFormat reference = IriFormat.builder().grammar(grammar).refuseRelative(false).refuseFragment(false)
                    .build();
            assertFalse(reference.refuseRelative() || reference.refuseFragment());
            for (String text : List.of("#f", "/a#", "//example.com/a?q#f", "")) {
                assertEquals(text, reference.readIri(text).text(), grammar + " " + text);
            }
        }
    }

    /** The two options that narrow the grammar refuse as syntax, before {@code schemes}, a constraint. */
    @Test
    void aReferenceIsJudgedRelativeThenFragmentThenScheme() {
        assertEquals("MISSING_SCHEME at 0", refSyntax(WEB, "foo/bar#x"));
        assertEquals("MISSING_SCHEME at 0", refSyntax(WEB, "#f"));
        assertEquals("MISSING_SCHEME at 0", refSyntax(WEB, ""));
        assertEquals("MISSING_SCHEME at 0", refSyntax(WEB, "ht tp://x"));
        assertEquals("NON_ASCII at 1", refSyntax(WEB, "f\u00E9/bar"));
        assertEquals("FRAGMENT at 18", refSyntax(WEB, "ftp://example.com/#x"));
        assertEquals("FRAGMENT at 20", refSyntax(WEB, "https://example.com/#x"));
        assertEquals("FRAGMENT at 20", refSyntax(WEB, "https://example.com/#"));
        assertEquals("FRAGMENT at 22", refSyntax(WEB, "https://example.com/?a#b#c"));
        assertEquals("CHARACTER at 22", refSyntax(WEB, "https://example.com/?a b#c"));
        assertEquals("FRAGMENT at 20", refSyntax(WEB, "https://example.com/#a b"));
        assertEquals(IriConstraintException.Constraint.SCHEMES, refRefused(WEB, "ftp://example.com/"));
        assertEquals(URI_FORMAT.readIri("https://example.com/a?b"), WEB.readIri("https://example.com/a?b"));
    }

    /** Under the URI grammar {@code NON_ASCII} comes first wherever it stands; the IRI grammar has no such reason. */
    @Test
    void aFragmentIsRefusedAfterNonAsciiUnderTheUriGrammarAlone() {
        IriFormat uri = IriFormat.builder().grammar(Iri.Grammar.URI).refuseFragment(true).build();
        IriFormat iri = IriFormat.builder().refuseFragment(true).build();
        assertEquals("NON_ASCII at 3", refSyntax(uri, "s:#\u00E9"));
        assertEquals("FRAGMENT at 2", refSyntax(iri, "s:#\u00E9"));
        assertEquals("FRAGMENT at 2", refSyntax(iri, "s:#\uE000"));
        assertEquals("NOT_UCSCHAR at 2", refSyntax(iri, "s:\uFFFF#"));
        assertEquals("FRAGMENT at 0", refSyntax(IriFormat.builder().schemes(List.of("http")).refuseFragment(true)
                .build(), "#f"));
        assertEquals("MISSING_SCHEME at 0", refSyntax(IriFormat.builder().refuseRelative(true).refuseFragment(true)
                .build(), "#f"));
        IriFormat relative = IriFormat.builder().grammar(Iri.Grammar.URI).refuseRelative(true).build();
        assertEquals("NON_ASCII at 1", refSyntax(relative, "a\u00E9"));
        assertEquals("MISSING_SCHEME at 0", refSyntax(relative, "//[v1"));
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
        IriSyntaxException written = assertThrows(IriSyntaxException.class,
                () -> WEB.write(new StringBuilder(), relative));
        assertEquals(IriSyntaxException.Reason.MISSING_SCHEME, written.reason());
        assertEquals(0, written.index());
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
            assertFalse(format.refuseRelative() || format.refuseFragment());
            assertTrue(format.isValid("foo/bar#x"));
            assertTrue(format.isValid("ftp://example.com/#"));
        }
        assertSame(Iri.Grammar.URI, URI_FORMAT.grammar());
        assertSame(Iri.Grammar.IRI, IriFormat.STANDARD.grammar());
    }

    @Test
    void anOptionGivenTwiceIsTheSecondAndAnEmptyListAdmitsNoSchemeAndBuildsNoFormat() {
        IriFormat format = IriFormat.builder().grammar(Iri.Grammar.URI).schemes(List.of("ftp"))
                .schemes(List.of("gopher")).refuseRelative(true).refuseRelative(false).build();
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
        EuiFormat eui48 = EuiFormat.STANDARD;
        EuiFormat eui64 = EuiFormat.builder().width(EuiFormat.Width.EUI_64).build();
        List<EntryPoint> points = new ArrayList<>(List.of(
                new EntryPoint("HostNameFormat.STANDARD", names::readHostName, names::tryReadHostName, names::isValid),
                new EntryPoint("HostFormat.STANDARD", hosts::readHost, hosts::tryReadHost, hosts::isValid),
                new EntryPoint("EuiFormat.STANDARD", text -> List.of(eui48.readBytes(text)),
                        text -> eui48.tryReadBytes(text).map(List::of), eui48::isValid),
                new EntryPoint("EuiFormat EUI-64", text -> List.of(eui64.readBytes(text)),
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
