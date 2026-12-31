package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import io.ltr8.internet.HubAnswers.Answer;
import io.ltr8.internet.HubAnswers.Kind;
import io.ltr8.internet.HubKits.Form;
import io.ltr8.internet.HubKits.Kit;
import io.ltr8.internet.HubSuite.Case;
import io.ltr8.internet.HubSuite.Format;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigInteger;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.SequencedMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * The hub's conformance suite, version 3 of the case format, every case asked through every entry point the library
 * has for its format, each by its name ({@link Entries}), and every answer compared whole ({@link HubAnswers}):
 *
 * <ul>
 *   <li>every read, {@code tryRead} and {@code isValid} of the format, of its value, of the caller's value function
 *       and of the text as given, of a {@code String}, a {@code StringBuilder} and a {@code CharBuffer}, of a range
 *       of a larger text of a {@code String} and a {@code CharBuffer}, and of octets, whole and over a range;</li>
 *   <li>of the format of the case's options built with the library's refusals, of the same built with the caller's,
 *       and of {@code STANDARD} where the case sets no option;</li>
 *   <li>every write and check of a value, by the value, by its parts and into octets, of a case's {@code value}, of
 *       the value an accepted case reads, and of the value a case refused for a constraint on the value reads again
 *       without the options that judge the value; and a case's plain writes where it sets no option;</li>
 *   <li>the read back of an accepted case's {@code written}, by each format that wrote it, to the value read;</li>
 *   <li>every write and check of a text, of every case with {@code input}.</li>
 * </ul>
 *
 * <p>A case asks exactly the names its shape requires ({@link #required}), which are found from the classes' public
 * methods and not from the runner's calls. The suite asks each name as often as {@link #ASKED} holds, and makes as many
 * comparisons of each kind as {@link #TALLIES} holds. {@link HubRunnerTest} proves each comparison with a planted wrong
 * answer.
 */
class HubVectorsTest {

    static final String HUB = "ltr8-internet";

    private static final List<String> ADDRESS =
            List.of("UNEXPECTED_CHARACTER", "UNEXPECTED_END", "LEADING_ZERO", "OCTET_ABOVE_255", "OCTET_COUNT");
    private static final List<String> HOST_NAME = List.of("EMPTY", "PERCENT_ENCODED", "TRAILING_DOT", "EMPTY_LABEL",
            "INTERNATIONALIZED_LABEL", "NOT_AN_A_LABEL", "LABEL_CHARACTER", "LABEL_HYPHEN", "RESERVED_HYPHENS",
            "NOT_NFC", "LEADING_COMBINING_MARK", "CHARACTER_NOT_PERMITTED", "LABEL_TOO_LONG", "LAST_LABEL_DIGIT",
            "BIDI_RULE", "NAME_TOO_LONG");
    private static final List<String> REFERENCE = List.of("NON_ASCII", "CHARACTER", "PERCENT_ENCODING",
            "PRIVATE_USE", "NOT_UCSCHAR", "UNCLOSED_IP_LITERAL", "AFTER_IP_LITERAL", "IPV6_ADDRESS", "IP_FUTURE",
            "PORT", "COLON_IN_FIRST_SEGMENT", "MISSING_SCHEME", "FRAGMENT");
    private static final List<String> MAILBOX = List.of("MISSING_AT", "SECOND_AT", "EMPTY_LOCAL_PART",
            "EMPTY_DOMAIN", "EMPTY_ATOM", "CHARACTER", "LOCAL_PART_TOO_LONG", "DOMAIN", "DOMAIN_TOO_LONG");
    private static final Set<String> UNINDEXED =
            Set.of("NAME_TOO_LONG", "LOCAL_PART_TOO_LONG", "DOMAIN_TOO_LONG", "HOST_TOO_LONG");
    private static final Set<String> NETWORK_OPTIONS = Set.of("min_prefix", "max_prefix", "within", "excluding");
    /** The network parser's constraints: its options, and the rule of zero host bits it holds every network to. */
    private static final Set<String> NETWORK_CONSTRAINTS =
            Set.of("zero_host_bits", "min_prefix", "max_prefix", "within", "excluding");
    private static final Set<String> LENGTHS = Set.of("min_length", "max_length");
    private static final Set<String> REFERENCE_OPTIONS =
            Set.of("min_length", "max_length", "schemes", "refuse_relative", "refuse_fragment");
    private static final Set<String> REFERENCE_CONSTRAINTS = Set.of("min_length", "max_length", "schemes");
    private static final Set<String> TEMPLATE_OPTIONS = Set.of("min_length", "max_length", "max_level");
    private static final List<String> PUNYCODE = List.of("NOT_BASIC", "DIGIT", "TRUNCATED", "OVERFLOW", "CODE_POINT",
            "TOO_LONG");
    private static final List<String> TEMPLATE = List.of("LITERAL", "NOT_UCSCHAR", "PERCENT_ENCODING",
            "UNCLOSED_EXPRESSION", "RESERVED_OPERATOR", "VARIABLE_NAME", "MODIFIER");
    private static final List<String> HOST_PORT = List.of("UNCLOSED_IP_LITERAL", "AFTER_IP_LITERAL",
            "UNBRACKETED_IPV6", "HOST", "HOST_TOO_LONG", "MISSING_PORT", "PORT", "PORT_RANGE");
    private static final Set<String> HOST_PORT_OPTIONS =
            Set.of("refuse_idn", "refuse_no_port", "min_port", "max_port");
    private static final Set<String> HOST_PORT_CONSTRAINTS = Set.of("min_port", "max_port");
    /** The constraints that bound the value by an option, whose bound a caller's refusal is handed. */
    private static final Set<String> VALUE_BOUNDS = Set.of("min_prefix", "max_prefix", "min_port", "max_port",
            "max_level");

    static final Map<String, Format> FORMATS = formats();

    /** What the suite holds at {@code SUITE_PIN}: every case run, and none skipped, since the port lacks nothing. */
    static final HubSuite.Counts COUNTS = new HubSuite.Counts(9493, Map.of());

    /** The capabilities the port lacks: none (the hub's {@code docs/differences.md}). */
    static final Set<String> LACKS = Set.of();

    /**
     * The comparisons the suite at the pin makes, of each kind: the cases judged, the answers compared, the counts and
     * the bounds among them, the checks, the writes of a value, the writes of a text, the values written again, the
     * plain writes, and the reads back of {@code written}. A comparison dropped, or one made of nothing, moves a
     * figure.
     */
    static final Map<String, Long> TALLIES = Map.of("cases", 9_493L, "answers", 2_133_517L, "counts", 14_960L,
            "bounds", 20_202L, "checks", 26_713L, "writes", 13_719L, "texts", 16_152L, "again", 1_597L, "plain", 417L,
            "back", 2_579L);

    /** The file of the names the suite asks, and how often each, at the pin, beside this class. */
    static final String ASKED = "hub-asked.txt";

    // Text about a range, so that a refusal's index and a read's end are seen to count from the caller's text's start.
    static final String BEFORE = "1.2/";
    static final String AFTER = "@:]";
    // Octets about a range of octets, with which its first or its last would be a character.
    static final byte[] LEADS = {'a', (byte) 0xC3};
    static final byte[] CONTINUATIONS = {(byte) 0xA0, (byte) 0xA0, (byte) 0xA0};
    /**
     * The characters that continue each format's grammar, each set once on either side of a range of a text and of its
     * octets beside the texts above, which continue none: a read that looks past its range, or before it, takes one into
     * the text and answers otherwise. An address and a network: a digit, the next octet's or group's separator, and the
     * prefix's slash. An EUI: a hex digit and each separator. A host name: a label's characters and the next label's dot.
     * A host and a host with a port: those, the port's colon and an IPv6 literal's bracket. A mailbox: a dot-atom's
     * characters and a second at sign. A reference: a digit, a path's or an authority's slash, a scheme's colon and a
     * percent-encoding's percent sign. A template: a literal's digit, an expression's braces and a path's slash.
     */
    static final Map<String, String> CONTINUING = Map.ofEntries(Map.entry("ipv4", "0."), Map.entry("ipv6", "0:."),
            Map.entry("cidr4", "0./"), Map.entry("cidr4-network", "0./"), Map.entry("cidr6", "0:/"),
            Map.entry("cidr6-network", "0:/"), Map.entry("eui48", "0:-."), Map.entry("eui64", "0:-."),
            Map.entry("host-name", "0.-"), Map.entry("host", "0.:]"), Map.entry("host-port", "0:.]"),
            Map.entry("mailbox", "0.@"), Map.entry("uri-reference", "0/:%"), Map.entry("iri-reference", "0/:%"),
            Map.entry("uri-template", "0{}/"));
    /** What a sink holds before a write, which every write keeps. */
    static final String SINK = "ab";
    /** Where a write into octets begins, after octets it keeps, as it keeps those after the end it answers. */
    static final int OFFSET = 3;

    private static Map<String, Format> formats() {
        List<String> ipv6 = new ArrayList<>(ADDRESS);
        ipv6.addAll(List.of("GROUP_TOO_LONG", "GROUP_COUNT", "SECOND_COMPRESSION"));
        List<String> host = new ArrayList<>(HOST_NAME);
        host.addAll(List.of("ZONE_IDENTIFIER", "NOT_IPV6", "NOT_IPV4"));
        List<String> cidr = List.of("SLASH", "PREFIX_LENGTH", "PREFIX_ABOVE_WIDTH", "ADDRESS");
        Set<String> listed = Set.of("within", "excluding");
        Map<String, Format> formats = new HashMap<>();
        formats.put("ipv4", format(listed, ADDRESS, listed));
        formats.put("ipv6", format(listed, ipv6, listed));
        formats.put("cidr4", format(Set.of(), cidr, Set.of()));
        formats.put("cidr6", format(Set.of(), cidr, Set.of()));
        formats.put("cidr4-network", format(NETWORK_OPTIONS, cidr, NETWORK_CONSTRAINTS));
        formats.put("cidr6-network", format(NETWORK_OPTIONS, cidr, NETWORK_CONSTRAINTS));
        formats.put("eui48", format(Set.of(), List.of("DIGIT", "SEPARATOR", "LENGTH"), Set.of()));
        formats.put("eui64", format(Set.of(), List.of("DIGIT", "SEPARATOR", "LENGTH"), Set.of()));
        formats.put("host-name", format(Set.of("refuse_idn"), HOST_NAME, Set.of()));
        formats.put("host", format(Set.of(), host, Set.of()));
        formats.put("mailbox", format(Set.of("allow_dot_atom_domain", "allow_internationalized", "min_length",
                "max_length"), MAILBOX, LENGTHS).writingNothing());
        formats.put("uri-reference", format(REFERENCE_OPTIONS, REFERENCE, REFERENCE_CONSTRAINTS).writingNothing());
        formats.put("iri-reference", format(REFERENCE_OPTIONS, REFERENCE, REFERENCE_CONSTRAINTS).writingNothing());
        formats.put("punycode", format(Set.of(), PUNYCODE, Set.of()).writer(Set.of("TOO_LONG", "CODE_POINT"),
                Set.of()));
        formats.put("uri-template", format(TEMPLATE_OPTIONS, TEMPLATE, TEMPLATE_OPTIONS).writingNothing());
        formats.put("uri-template-expansion", new Format(Set.of(), Map.of(), Set.of())
                .writer(Set.of("PREFIX_OF_COMPOSITE", "NOT_UNICODE"), Set.of()));
        formats.put("host-port", format(HOST_PORT_OPTIONS, HOST_PORT, HOST_PORT_CONSTRAINTS));
        return Map.copyOf(formats);
    }

    private static Format format(Set<String> options, List<String> reasons, Set<String> constraints) {
        Map<String, Boolean> indexed = new HashMap<>();
        for (String reason : reasons) {
            indexed.put(reason, !UNINDEXED.contains(reason));
        }
        Set<String> bounds = options.contains("max_length") ? Set.of("max_length") : Set.of();
        return new Format(options, indexed, constraints, bounds);
    }

    // The entry point

    @TestFactory
    List<DynamicTest> everyCaseOfTheHubsSuiteHolds() {
        return suite(HubSuite.casesDirectory(HUB), TALLIES, asked());
    }

    /**
     * The suite's tests over the suite in {@code cases}, and after them that the names were asked as often as
     * {@code asked} holds, and the comparisons made as often as {@code tallies} holds.
     */
    static List<DynamicTest> suite(Path cases, Map<String, Long> tallies, Map<String, Integer> asked) {
        Entries.reset();
        Tally.reset();
        List<DynamicTest> tests = new ArrayList<>(HubSuite.tests(cases, HUB, FORMATS, HubVectorsTest::otherFamily,
                LACKS, COUNTS, HubVectorsTest::judge));
        tests.add(dynamicTest("the names the suite asks, each as often as " + ASKED + " holds", () -> {
            record(Entries.counted());
            List<String> differ = differs(asked, Entries.counted());
            if (!differ.isEmpty()) {
                fail("fault of the reader: the names asked differ from " + ASKED + "\n  " + String.join("\n  ",
                        differ.subList(0, Math.min(differ.size(), 60))) + (differ.size() > 60 ? "\n  ..." : ""));
            }
        }));
        tests.add(dynamicTest("every public form of the formats is asked, or named as no form the suite asks", () -> {
            List<String> faults = unasked(Entries.counted().keySet());
            if (!faults.isEmpty()) {
                fail("fault of the reader:\n  " + String.join("\n  ", faults));
            }
        }));
        tests.add(dynamicTest("the comparisons the suite makes", () -> {
            if (!Tally.figures().equals(tallies)) {
                fail("fault of the reader: it made the comparisons " + Tally.figures() + ", and the suite at the pin"
                        + " makes " + new TreeMap<>(tallies));
            }
        }));
        return tests;
    }

    /** The classes whose public methods read and write the suite's formats. */
    static final List<Class<?>> OWNERS = List.of(Ipv4AddressFormat.class, Ipv6AddressFormat.class,
            Ipv4NetworkFormat.class, Ipv6NetworkFormat.class, EuiFormat.class, HostNameFormat.class, HostFormat.class,
            HostPortFormat.class, MailboxFormat.class, IriFormat.class, UriTemplateFormat.class, CidrInet4Network.class,
            CidrInet6Network.class, InternetAddress.class, Idna.class, UriTemplate.class);

    /**
     * The public methods of {@link #OWNERS} that the suite asks nothing of, each with why: a format's builder and its
     * options, of no parameter, and the methods of {@code Object}, are named by rule in {@link #unasked}.
     */
    static final Map<String, String> NOT_ASKED = Map.ofEntries(
            Map.entry("CidrInet4Network.of(int, int)", "a value's factory, which reads no text"),
            Map.entry("CidrInet6Network.of(long, long, int)", "a value's factory, which reads no text"),
            Map.entry("CidrInet4Network.contains(byte[])", "a test of the value, of no format"),
            Map.entry("CidrInet4Network.contains(Inet4Address)", "a test of the value, of no format"),
            Map.entry("CidrInet4Network.contains(CidrNetwork)", "a test of the value, of no format"),
            Map.entry("CidrInet6Network.contains(byte[])", "a test of the value, of no format"),
            Map.entry("CidrInet6Network.contains(Inet6Address)", "a test of the value, of no format"),
            Map.entry("CidrInet6Network.contains(CidrNetwork)", "a test of the value, of no format"),
            Map.entry("InternetAddress.inet4Address(int)", "a value's factory, which reads no text"),
            Map.entry("InternetAddress.inet6Address(long, long)", "a value's factory, which reads no text"),
            Map.entry("Idna.property(int)", "IDNA2008's table of a code point, which no format of the suite is"),
            Map.entry("Idna.permitted(String, int)", "IDNA2008's rule of a label, which no format of the suite is"),
            Map.entry("Idna.characterViolation(String)", "IDNA2008's rule of a label, which the host name's cases ask"),
            Map.entry("Idna.hasRightToLeft(String)", "the Bidi Rule's test, which the host name's cases ask"),
            Map.entry("Idna.bidiViolation(String)", "the Bidi Rule, which the host name's cases ask"),
            Map.entry("UriTemplate.expand(Function, IriFormat)", "the expansion read as a reference: a case states"
                    + " the text alone, and the reference is the caller's format's to judge"),
            Map.entry("UriTemplate.expand(Map, IriFormat)", "the expansion read as a reference: a case states the"
                    + " text alone, and the reference is the caller's format's to judge"));

    /**
     * Where the public methods of {@link #OWNERS} and the names {@code asked} part: a method neither asked nor in
     * {@link #NOT_ASKED}, and one of {@link #NOT_ASKED} that is asked or is no method.
     */
    static List<String> unasked(Set<String> asked) {
        Set<String> forms = new TreeSet<>();
        for (String name : asked) {
            forms.add(name.substring(0, name.lastIndexOf('[')));
        }
        List<String> faults = new ArrayList<>();
        Set<String> methods = new TreeSet<>();
        for (Class<?> owner : OWNERS) {
            for (Method m : Entries.methods(owner).values()) {
                boolean option = m.getParameterCount() == 0 && (owner.getSimpleName().endsWith("Format")
                        || m.getDeclaringClass().isRecord() || owner == UriTemplate.class);
                boolean object = Set.of("equals", "hashCode", "toString").contains(m.getName());
                if (!Modifier.isPublic(m.getModifiers()) || option || object) {
                    continue;
                }
                String name = Entries.name(m);
                methods.add(name);
                if (!forms.contains(name) && !NOT_ASKED.containsKey(name)) {
                    faults.add("the public " + name + " is asked of no case, and named as no form the suite asks");
                }
                if (forms.contains(name) && NOT_ASKED.containsKey(name)) {
                    faults.add(name + " is asked, and named as no form the suite asks");
                }
            }
        }
        for (String name : NOT_ASKED.keySet()) {
            if (!methods.contains(name)) {
                faults.add(name + " is named as no form the suite asks, and is no public method of the formats");
            }
        }
        return faults;
    }

    /** Where two maps of names part, each name with its two figures. */
    static List<String> differs(Map<String, Integer> expected, Map<String, Integer> actual) {
        Set<String> names = new TreeSet<>(expected.keySet());
        names.addAll(actual.keySet());
        List<String> differ = new ArrayList<>();
        for (String name : names) {
            if (!expected.getOrDefault(name, 0).equals(actual.getOrDefault(name, 0))) {
                differ.add(name + ": asked " + actual.getOrDefault(name, 0) + " times, and "
                        + expected.getOrDefault(name, 0) + " at the pin");
            }
        }
        return differ;
    }

    /** {@link #ASKED}, a line of a figure, a tab and a name each. */
    static Map<String, Integer> asked() {
        Map<String, Integer> asked = new TreeMap<>();
        try (InputStream in = HubVectorsTest.class.getResourceAsStream(ASKED)) {
            if (in == null) {
                return asked;
            }
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                if (!line.isEmpty()) {
                    int tab = line.indexOf('\t');
                    asked.put(line.substring(tab + 1), Integer.parseInt(line.substring(0, tab)));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return asked;
    }

    /**
     * Writes the names asked to {@code build/hub-asked.txt}, where its directory is: the file {@link #ASKED} is copied
     * from, once its differences are read and agreed, when the suite's pin moves.
     */
    private static void record(Map<String, Integer> counted) throws IOException {
        Path build = Path.of("build");
        if (Files.isDirectory(build)) {
            StringBuilder lines = new StringBuilder();
            counted.forEach((name, n) -> lines.append(n).append('\t').append(name).append('\n'));
            Files.writeString(build.resolve(ASKED), lines, StandardCharsets.UTF_8);
        }
    }

    /** The hub's capability {@code other_family_network}: an option's network of the other family than the format's. */
    static List<String> otherFamily(Case c) {
        boolean six = c.format().startsWith("ipv6") || c.format().startsWith("cidr6");
        for (String option : List.of("within", "excluding")) {
            if (c.option(option) instanceof List<?> networks
                    && networks.stream().anyMatch(n -> ((String) n).indexOf(':') >= 0 != six)) {
                return List.of("other_family_network");
            }
        }
        return List.of();
    }

    // The tallies

    /** How many comparisons of each kind the suite made, since {@link #reset}. */
    static final class Tally {

        private static final Map<String, Long> FIGURES = new TreeMap<>();
        /** A kind of comparison whose figure is planted one more, for the reader's own tests. */
        static String planted;

        private Tally() {
        }

        static void reset() {
            FIGURES.clear();
        }

        static void add(String kind) {
            FIGURES.merge(kind, kind.equals(planted) ? 2L : 1L, Long::sum);
        }

        static Map<String, Long> figures() {
            return new TreeMap<>(FIGURES);
        }
    }

    // Judging a case

    /** What the case asks, and what differs; and that it asked exactly the names its shape requires. */
    static List<String> judge(Case c) {
        Entries.begin(c.id());
        List<String> differences = new ArrayList<>();
        try {
            judging(c, differences);
        } finally {
            Set<String> asked = Entries.end();
            Set<String> required = required(c);
            if (!asked.equals(required)) {
                Set<String> missing = new TreeSet<>(required);
                missing.removeAll(asked);
                Set<String> more = new TreeSet<>(asked);
                more.removeAll(required);
                differences.add("fault of the reader: " + (missing.isEmpty() ? "" : "it did not ask " + missing)
                        + (missing.isEmpty() || more.isEmpty() ? "" : ", and ")
                        + (more.isEmpty() ? "" : "it asked what the case's shape does not require, " + more));
            }
        }
        Tally.add("cases");
        return differences;
    }

    private static void judging(Case c, List<String> differences) {
        switch (c.format()) {
            case "punycode" -> punycode(c, differences);
            case "uri-template-expansion" -> expansion(c, differences);
            default -> {
                Kit kit = kit(c);
                List<Site> sites = sites(kit, c, differences);
                if (sites == null) {
                    return;
                }
                if (c.value() != null) {
                    value(kit, c, sites, differences);
                } else {
                    text(kit, c, sites, differences);
                }
            }
        }
    }

    /** The kit of the case's format; of octets of a network the statics read, the network format's. */
    static Kit kit(Case c) {
        Kit kit = HubKits.KITS.get(c.format());
        if (kit == null) {
            throw new IllegalStateException("fault of the reader: no kit of " + c.format());
        }
        return c.octets() != null && kit instanceof HubKits.StaticsKit statics ? statics.octetsKit() : kit;
    }

    /** A format a case is asked of: its name in the names asked, and whether its refusals are the caller's. */
    record Site(String name, Object format, boolean caller) {
    }

    /** The names of the formats a case is asked of. */
    static List<String> siteNames(Kit kit, Case c) {
        if (!kit.format()) {
            return List.of("");
        }
        return c.options() == null && kit.standard(c) ? List.of("STANDARD", "built", "caller")
                : List.of("built", "caller");
    }

    /**
     * The formats of the case: {@code STANDARD}, where it sets no option, and the format of its options built with the
     * library's refusals and with the caller's. Null where the case refuses its options, which each build must refuse.
     */
    private static List<Site> sites(Kit kit, Case c, List<String> differences) {
        if (!kit.format()) {
            return List.of(new Site("", kit.owner, false));
        }
        boolean refuses = c.refused() != null && c.refused().options();
        List<Site> sites = new ArrayList<>();
        for (String name : siteNames(kit, c)) {
            Object format;
            try {
                format = switch (name) {
                    case "STANDARD" -> kit.owner.getField("STANDARD").get(null);
                    case "built" -> HubKits.build(kit.owner, kit.fixed(c), c.options(), null, null);
                    default -> HubKits.caller(kit, c);
                };
            } catch (IllegalArgumentException e) {
                if (!refuses) {
                    differences.add("building the format " + name + " refused its options: " + e.getMessage());
                }
                continue;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            if (refuses) {
                differences.add("building the format " + name + " admitted the options the case refuses");
            }
            sites.add(new Site(name, format, name.equals("caller")));
        }
        if (refuses) {
            Tally.add("answers");
            return null;
        }
        return sites;
    }

    /** Where a read is asked: its name in the names asked, the text, the range, and how its index is converted. */
    record Place(String name, Object text, int from, int to, IntUnaryOperator units, boolean whole,
                         String about) {
        Place(String name, Object text, int from, int to, IntUnaryOperator units, boolean whole) {
            this(name, text, from, to, units, whole, "");
        }
    }

    /** The places a case's text or octets are read at. */
    static List<Place> places(Case c, boolean octets) {
        List<Place> places = new ArrayList<>();
        if (c.input() != null) {
            String text = c.input();
            IntUnaryOperator units = i -> Case.codePoints(text, i);
            places.add(new Place("String", text, 0, text.length(), units, true));
            places.add(new Place("StringBuilder", new StringBuilder(text), 0, text.length(), units, true));
            places.add(new Place("CharBuffer", CharBuffer.wrap(text), 0, text.length(), units, true));
            String buffer = BEFORE + text + AFTER;
            int from = BEFORE.length();
            IntUnaryOperator ranged = i -> Case.codePoints(text, i - from);
            places.add(new Place("String", buffer, from, from + text.length(), ranged, false));
            places.add(new Place("CharBuffer", CharBuffer.wrap(buffer), from, from + text.length(), ranged, false));
            IntUnaryOperator inside = i -> Case.codePoints(text, i - 1);
            for (char next : continuing(c).toCharArray()) {
                String around = next + text + next;
                String about = " between '" + next + "'s";
                places.add(new Place("String", around, 1, 1 + text.length(), inside, false, about));
                places.add(new Place("CharBuffer", CharBuffer.wrap(around), 1, 1 + text.length(), inside, false, about));
            }
        }
        byte[] bytes = c.octets() != null ? c.octets() : utf8(c.input());
        if (octets && bytes != null) {
            // An index into octets counts octets in a case of octets, and code points of the text in a case of input.
            IntUnaryOperator units = c.octets() != null ? i -> octetIndex(bytes, i) : i -> codePoints(bytes, i);
            places.add(new Place("octets", bytes, 0, bytes.length, units, true));
            byte[] buffer = new byte[LEADS.length + bytes.length + CONTINUATIONS.length];
            System.arraycopy(LEADS, 0, buffer, 0, LEADS.length);
            System.arraycopy(bytes, 0, buffer, LEADS.length, bytes.length);
            System.arraycopy(CONTINUATIONS, 0, buffer, LEADS.length + bytes.length, CONTINUATIONS.length);
            int from = LEADS.length;
            places.add(new Place("octets ranged", buffer, from, from + bytes.length, i -> units.applyAsInt(i - from),
                    false));
            for (char next : continuing(c).toCharArray()) {
                byte[] around = new byte[bytes.length + 2];
                around[0] = (byte) next;
                System.arraycopy(bytes, 0, around, 1, bytes.length);
                around[around.length - 1] = (byte) next;
                places.add(new Place("octets ranged", around, 1, 1 + bytes.length, i -> units.applyAsInt(i - 1), false,
                        " between '" + next + "'s"));
            }
        }
        return places;
    }

    /** The characters that continue the grammar of the case's format, by {@link #CONTINUING}. */
    static String continuing(Case c) {
        String chars = CONTINUING.get(c.format());
        if (chars == null) {
            throw new IllegalStateException("fault of the reader: no character continues the format " + c.format());
        }
        return chars;
    }

    /**
     * The UTF-8 of {@code text}, or null where it holds a lone surrogate, which no UTF-8 encodes: such a text is asked of
     * no read of octets, as the case format says.
     */
    static byte[] utf8(String text) {
        return text == null || !StandardCharsets.UTF_8.newEncoder().canEncode(text) ? null
                : text.getBytes(StandardCharsets.UTF_8);
    }

    /** An index into octets that are no UTF-8, held to stand within them. */
    private static int octetIndex(byte[] octets, int index) {
        if (index < 0 || index > octets.length) {
            throw new IllegalArgumentException("the index " + index + " is outside " + octets.length + " octets");
        }
        return index;
    }

    /** An index into the UTF-8 of a text, as the code points before it, held to stand before a character. */
    private static int codePoints(byte[] octets, int index) {
        octetIndex(octets, index);
        if (index < octets.length && (octets[index] & 0xC0) == 0x80) {
            throw new IllegalArgumentException("the octet index " + index + " is inside a character");
        }
        return (int) new String(octets, 0, index, StandardCharsets.UTF_8).codePoints().count();
    }

    /** The signature of the read {@code stem} at {@code place}, of a format whose value function is {@code function}. */
    private static String signature(String stem, Place place, String function) {
        String of = place.text() instanceof byte[] ? "byte[], int, int" : place.whole() ? "CharSequence"
                : "CharSequence, int, int";
        return stem + "(" + of + (stem.endsWith("Value") ? ", " + function : "") + ")";
    }

    private static Object[] arguments(String stem, Place place, Kit kit) {
        List<Object> args = new ArrayList<>(List.of(place.text()));
        if (place.text() instanceof byte[] || !place.whole()) {
            args.add(place.from());
            args.add(place.to());
        }
        if (stem.endsWith("Value")) {
            args.add(kit.function());
        }
        return args.toArray();
    }

    /** A case of a text, or of octets: every read, the write of the text, and the writes of the value read. */
    private static void text(Kit kit, Case c, List<Site> sites, List<String> differences) {
        Object read = null;
        for (Site site : sites) {
            for (Place place : places(c, kit.octets())) {
                for (String stem : kit.reads()) {
                    String name = (site.name().isEmpty() ? "" : site.name() + " ") + place.name();
                    Answer expected = expectedRead(kit, c, stem, site.caller());
                    Object raw;
                    Answer actual;
                    try {
                        raw = Entries.ask(name, site.format(), signature(stem, place, kit.function),
                                arguments(stem, place, kit));
                        actual = answer(kit, stem, raw);
                    } catch (RuntimeException e) {
                        raw = null;
                        actual = HubAnswers.refused(e, site.caller(), place.units(),
                                new int[] {place.from(), place.to()});
                    }
                    compare(Entries.typeName(kit.owner) + "." + signature(stem, place, kit.function) + "[" + name + "]"
                            + place.about(), expected, actual, differences);
                    if (read == null && raw != null && !site.caller() && place.whole() && place.text() instanceof String
                            && stem.equals(kit.format() ? "read" + kit.type : "parse")) {
                        read = raw;
                    }
                }
            }
        }
        if (c.input() == null) {
            return;
        }
        if (kit.format()) {
            writeText(kit, c, sites, differences);
        }
        if (c.accepted() != null) {
            if (read == null) {
                differences.add("no read answered the value to write");
                return;
            }
            Answer written = Answer.text(kit.asGiven() ? c.input() : c.written());
            writes(kit, c, sites, read, written, "", differences);
            if (c.written() != null) {
                readBack(kit, c, sites, read, differences);
            }
        } else if (again(kit, c)) {
            Object value;
            try {
                value = kit.reread(c);
            } catch (RuntimeException e) {
                differences.add("the read again without the options that judge the value refused: " + e);
                return;
            }
            Tally.add("again");
            writes(kit, c, sites, value, expectedRefusal(kit, c, false).unindexed(), " again", differences);
        }
    }

    /**
     * The case's {@code written} read back by each format that wrote it, to the value the case's read gave: a write is
     * held to a text its own parser reads as the same value, and {@code written} may be a text no case reads.
     */
    private static void readBack(Kit kit, Case c, List<Site> sites, Object read, List<String> differences) {
        Answer expected = Answer.value(HubKits.seen(kit, read));
        String stem = kit.format() ? "read" + kit.type : "parse";
        for (Site site : sites) {
            String name = back(site.name());
            Answer actual;
            try {
                actual = answer(kit, stem, Entries.ask(name, site.format(), stem + "(CharSequence)", c.written()));
            } catch (RuntimeException e) {
                actual = HubAnswers.refused(e, site.caller(), i -> Case.codePoints(c.written(), i), null);
            }
            Tally.add("back");
            compare(Entries.typeName(kit.owner) + "." + stem + "(CharSequence)[" + name + "]", expected, actual,
                    differences);
        }
    }

    /** The site of a read back of {@code written}, of the format of {@code site}. */
    static String back(String site) {
        return site.isEmpty() ? "back" : site + " back";
    }

    /** Whether the case is refused for a constraint on the value read, whose value is read again and written again. */
    static boolean again(Kit kit, Case c) {
        return c.refused() != null && c.refused().constraint() != null && c.input() != null
                && (kit.onValue.contains(c.refused().constraint())
                        || c.refused().constraint().equals("zero_host_bits"));
    }

    /** The answer a read of the stem should give. */
    private static Answer expectedRead(Kit kit, Case c, String stem, boolean caller) {
        boolean check = stem.startsWith("is");
        if (c.accepted() != null) {
            return check ? Answer.YES : stem.endsWith("String") ? Answer.text(c.input()) : Answer.value(c.accepted());
        }
        return check ? Answer.NO : stem.startsWith("try") ? Answer.NOTHING : expectedRefusal(kit, c, caller);
    }

    /**
     * The refusal the case states, as the library gives it: a reason and its index; or a constraint, as the library
     * names it, with a length's count, and the bound by rule: a length's, the option or its default; of a bound on the
     * value, the option, which a caller's refusal is handed and the library's exception does not carry.
     */
    static Answer expectedRefusal(Kit kit, Case c, boolean caller) {
        HubSuite.Refusal refused = c.refused();
        if (refused.reason() != null) {
            return Answer.syntax(refused.reason(), refused.index());
        }
        String constraint = refused.constraint();
        Long bound = LENGTHS.contains(constraint) ? kit.bound(c, constraint)
                : caller && VALUE_BOUNDS.contains(constraint) ? kit.bound(c, constraint) : null;
        return Answer.constraint(constraint.toUpperCase(Locale.ROOT), refused.count(), bound);
    }

    /** The answer a read gave, as the suite states one. */
    private static Answer answer(Kit kit, String stem, Object raw) {
        try {
            if (stem.startsWith("is")) {
                return Answer.check((Boolean) raw);
            }
            if (stem.startsWith("try")) {
                if (raw instanceof OptionalLong o) {
                    return o.isPresent() ? valueOf(kit, stem, o.getAsLong()) : Answer.NOTHING;
                }
                Optional<?> o = (Optional<?>) raw;
                return o.isPresent() ? valueOf(kit, stem, o.get()) : Answer.NOTHING;
            }
            return valueOf(kit, stem, raw);
        } catch (RuntimeException e) {
            return Answer.raised("an answer the reader cannot see as a value: " + e);
        }
    }

    private static Answer valueOf(Kit kit, String stem, Object value) {
        return stem.endsWith("String") ? Answer.text((String) value) : Answer.value(HubKits.seen(kit, value));
    }

    private static void compare(String entry, Answer expected, Answer actual, List<String> differences) {
        Tally.add("answers");
        if (expected.count() != null) {
            Tally.add("counts");
        }
        if (expected.bound() != null) {
            Tally.add("bounds");
        }
        String differs = HubAnswers.differs(entry, expected, actual);
        if (differs != null) {
            differences.add(differs);
        }
    }

    /** The write of the case's text, as given, and its check, of every format: as the read answers. */
    private static void writeText(Kit kit, Case c, List<Site> sites, List<String> differences) {
        IntUnaryOperator units = i -> Case.codePoints(c.input(), i);
        for (Site site : sites) {
            Answer expected = c.accepted() != null ? Answer.text(c.input()) : expectedRefusal(kit, c, site.caller());
            ask(new Form(site.format(), "write(StringBuilder, String)", HubKits.Way.SINK, null, c.input()), site.name(),
                    site.caller(), expected, units, "texts", differences);
            ask(new Form(site.format(), "isWritable(CharSequence)", HubKits.Way.CHECK, c.input()), site.name(),
                    site.caller(), Answer.check(c.accepted() != null), units, "checks", differences);
        }
    }

    /** A case of a value: made into the library's value, and written by every write. */
    private static void value(Kit kit, Case c, List<Site> sites, List<String> differences) {
        Object value = kit.make(c.value());
        Answer expected = c.written() != null ? Answer.text(c.written()) : expectedRefusal(kit, c, false).unindexed();
        writes(kit, c, sites, value, expected, "", differences);
    }

    /**
     * Every write and check of {@code value}, of each format, each to give {@code expected}, or of a check true exactly
     * where it is a text; and the plain writes where the case sets no option.
     */
    private static void writes(Kit kit, Case c, List<Site> sites, Object value, Answer expected, String again,
            List<String> differences) {
        IntUnaryOperator none = i -> i;
        for (Site site : sites) {
            Answer own = expected.kind() == Kind.CONSTRAINT && !site.caller() && expected.bound() != null
                    && VALUE_BOUNDS.contains(expected.name().toLowerCase(Locale.ROOT))
                    ? Answer.constraint(expected.name(), expected.count(), null) : expected;
            if (site.caller() && expected.kind() == Kind.CONSTRAINT && c.refused() != null) {
                own = expectedRefusal(kit, c, true).unindexed();
            }
            for (Form form : kit.writes(site.format(), value)) {
                ask(form, site.name() + again, site.caller(), form.way() == HubKits.Way.CHECK
                        ? Answer.check(expected.kind() == Kind.TEXT) : own, none, again.isEmpty() ? "writes"
                        : "again", differences);
            }
        }
        if (c.options() == null && again.isEmpty()) {
            for (Form form : kit.plain(value)) {
                ask(form, "", false, expected, none, "plain", differences);
            }
        }
    }

    /**
     * Asks a write or a check, into a sink that holds {@link #SINK} or octets that hold {@code #}, and compares its
     * answer: the text it appended, or wrote between {@link #OFFSET} and the end it answered, or its refusal, after which
     * the sink and the octets hold what they held.
     */
    private static void ask(Form form, String site, boolean caller, Answer expected, IntUnaryOperator units,
            String kind, List<String> differences) {
        Object[] args = form.args().clone();
        StringBuilder sink = new StringBuilder(SINK);
        byte[] octets = new byte[OFFSET + 64 + 4];
        Arrays.fill(octets, (byte) '#');
        if (form.way() == HubKits.Way.SINK) {
            args[args[0] == null ? 0 : args.length - 1] = sink;
        } else if (form.way() == HubKits.Way.ARRAY) {
            int at = args[0] == null ? 0 : args.length - 2;
            args[at] = octets;
            args[at + 1] = OFFSET;
        }
        String entry = Entries.typeName(form.target() instanceof Class<?> type ? type : form.target().getClass()) + "."
                + form.signature() + "[" + site + "]";
        Answer actual;
        try {
            Object answered = Entries.ask(site, form.target(), form.signature(), args);
            actual = switch (form.way()) {
                case CHECK -> Answer.check((Boolean) answered);
                case RETURN -> Answer.text((String) answered);
                case SINK -> sink.length() >= SINK.length() && sink.substring(0, SINK.length()).equals(SINK)
                        ? Answer.text(sink.substring(SINK.length()))
                        : Answer.raised("a write that changed what its sink held, " + HubSuite.describe(sink.toString()));
                case ARRAY -> written(octets, (Integer) answered);
            };
        } catch (RuntimeException e) {
            actual = HubAnswers.refused(e, caller, units, null);
            if (!kind.equals("texts")) {
                // The case format compares no index of a write's refusal of a value.
                actual = actual.unindexed();
            }
            if (!sink.toString().equals(SINK)) {
                differences.add(entry + " refused and left its sink " + HubSuite.describe(sink.toString()));
            }
            for (byte octet : octets) {
                if (octet != '#') {
                    differences.add(entry + " refused and wrote into its octets");
                    break;
                }
            }
        }
        Tally.add(form.way() == HubKits.Way.CHECK ? "checks" : kind);
        compare(entry, expected, actual, differences);
    }

    /** The text a write into octets wrote, from {@link #OFFSET} to {@code end}, where it kept every octet about it. */
    private static Answer written(byte[] octets, int end) {
        if (end < OFFSET || end > octets.length) {
            return Answer.raised("a write into octets that answered the end " + end);
        }
        for (int i = 0; i < octets.length; i++) {
            if ((i < OFFSET || i >= end) && octets[i] != '#') {
                return Answer.raised("a write into octets that wrote outside " + OFFSET + " to its end " + end);
            }
        }
        return Answer.text(new String(octets, OFFSET, end - OFFSET, StandardCharsets.US_ASCII));
    }

    // Punycode and expansions

    /** The figure of the {@code punycode} limit, 256 code points, which the README's The limits gives. */
    private static final long PUNYCODE_BOUND = 256;

    /**
     * A {@code punycode} case, asked of the quiet {@link Idna#decodePunycode} and {@link Idna#encodePunycode}, held to
     * the verdict, and of {@link Idna#readPunycode} and {@link Idna#writePunycode}, which throw, held to the reason or
     * the limit and its figure, and the index: a read's {@code TOO_LONG} at 0, a write's with none. A write's
     * {@code CODE_POINT} is the library's refusal of a text it cannot write.
     */
    private static void punycode(Case c, List<String> differences) {
        String written;
        if (c.value() != null) {
            written = (String) c.value();
        } else {
            Answer expected = c.accepted() != null ? Answer.value(c.accepted()) : Answer.NOTHING;
            Answer actual = optional(Entries.ask("", Idna.class, "decodePunycode(String)", c.input()));
            compare("Idna.decodePunycode(String)[]", expected, actual, differences);
            Answer read = punycodeThrown(() -> Answer.value(Entries.ask("", Idna.class, "readPunycode(String)",
                    c.input())));
            Tally.add("answers");
            compare("Idna.readPunycode(String)[]", c.accepted() != null ? expected
                    : punycodeRefusal(c.refused().reason(), c.refused().index(), false), read, differences);
            if (c.accepted() == null || actual.kind() != Kind.VALUE) {
                return;
            }
            written = (String) actual.value();
        }
        boolean writes = c.written() != null;
        Answer encoded = optional(Entries.ask("", Idna.class, "encodePunycode(String)", written));
        Tally.add("writes");
        compare("Idna.encodePunycode(String)[]", writes ? Answer.value(c.written()) : Answer.NOTHING, encoded,
                differences);
        Answer write = punycodeThrown(() -> Answer.text((String) Entries.ask("", Idna.class, "writePunycode(String)",
                written)));
        Tally.add("writes");
        compare("Idna.writePunycode(String)[]", writes ? Answer.text(c.written())
                : punycodeRefusal(c.refused().reason(), null, true), write, differences);
        if (writes && c.accepted() != null) {
            Answer back = optional(Entries.ask(back(""), Idna.class, "decodePunycode(String)", c.written()));
            Tally.add("back");
            compare("Idna.decodePunycode(String)[" + back("") + "]", Answer.value(written), back, differences);
        }
    }

    /** The answer of a Punycode read or write that throws, or its refusal, held whole with its index. */
    private static Answer punycodeThrown(java.util.function.Supplier<Answer> call) {
        try {
            return call.get();
        } catch (RuntimeException e) {
            return HubAnswers.refused(e, false, i -> i, null);
        }
    }

    /**
     * The refusal a case states, as the port gives it: {@code TOO_LONG} its limit with the figure, read at the index
     * the case states and written at none; a write's {@code CODE_POINT} its refusal of a text it cannot write; and a
     * read's other reasons its syntax refusal.
     */
    private static Answer punycodeRefusal(String reason, Integer index, boolean write) {
        return reason.equals("TOO_LONG") ? Answer.limit(reason, write ? null : index, PUNYCODE_BOUND)
                : write ? Answer.unwritable(reason) : Answer.syntax(reason, index);
    }

    private static Answer optional(Object answer) {
        return answer instanceof Optional<?> o && o.isPresent() ? Answer.value(o.get())
                : answer instanceof Optional<?> ? Answer.NOTHING : Answer.raised("no Optional: " + answer);
    }

    /**
     * An expansion case: its template read with no option and expanded through each of the port's three expansions
     * to text. The two that read the expansion as a reference are asked none: a case states the text alone, and
     * whether it is a reference is the caller's parser's to judge. A refusal's reason is held to the case's; its index,
     * into the template, no case states.
     */
    @SuppressWarnings("unchecked") // a case's value is the object the README gives the format, which the checker holds
    private static void expansion(Case c, List<String> differences) {
        Map<String, Object> value = (Map<String, Object>) c.value();
        UriTemplate template = UriTemplateFormat.STANDARD.readUriTemplate((String) value.get("template"));
        Map<String, UriTemplate.Value> variables = new HashMap<>();
        ((Map<String, Object>) value.get("variables")).forEach((name, v) -> variables.put(name, variable(v)));
        Answer expected = c.written() != null ? Answer.text(c.written()) : Answer.unwritable(c.refused().reason());
        Function<String, UriTemplate.Value> lookup = variables::get;
        for (Form form : List.of(new Form(template, "expand(Map)", HubKits.Way.RETURN, variables),
                new Form(template, "expand(Function)", HubKits.Way.RETURN, lookup),
                new Form(template, "expand(Function, StringBuilder)", HubKits.Way.SINK, lookup, null))) {
            ask(form, "", false, expected, i -> i, "writes", differences);
        }
    }

    /** A variable as the README gives it: a text, an array of texts for a list, or of pairs for a map. */
    private static UriTemplate.Value variable(Object value) {
        if (value instanceof String text) {
            return UriTemplate.Value.of(text);
        }
        List<?> members = (List<?>) value;
        if (members.isEmpty() || members.getFirst() instanceof String) {
            return UriTemplate.Value.of(members.stream().map(String.class::cast).toList());
        }
        SequencedMap<String, String> pairs = new LinkedHashMap<>();
        for (Object pair : members) {
            List<?> nameAndValue = (List<?>) pair;
            pairs.put((String) nameAndValue.get(0), (String) nameAndValue.get(1));
        }
        return UriTemplate.Value.of(pairs);
    }

    // What a case requires

    /** The names a read of each class is asked by: its reads of a value, a text or a check. */
    private static boolean reads(Method m, boolean format) {
        String n = m.getName();
        return format ? n.startsWith("read") || n.startsWith("tryRead") || n.equals("isValid")
                : n.equals("parse") || n.equals("tryParse") || n.equals("isWellFormed");
    }

    /**
     * The names the case's shape requires, found from each class's public methods, not from the runner's calls: every
     * read of the format at every place it reads a text of the case, of each format the case is asked of; the write of
     * a text and its check, of a case of input; and every write and check of a value that takes the value or its parts,
     * of an accepted case, of a case of a value, and of a value read again, with the read again; and the plain writes of
     * a case of no option.
     */
    static Set<String> required(Case c) {
        Set<String> names = new TreeSet<>();
        if (c.format().equals("punycode")) {
            if (c.input() != null) {
                names.add("Idna.decodePunycode(String)[]");
                names.add("Idna.readPunycode(String)[]");
            }
            if (c.value() != null || c.accepted() != null) {
                names.add("Idna.encodePunycode(String)[]");
                names.add("Idna.writePunycode(String)[]");
            }
            if (c.accepted() != null && c.written() != null) {
                names.add("Idna.decodePunycode(String)[" + back("") + "]");
            }
            return names;
        }
        if (c.format().equals("uri-template-expansion")) {
            for (Method m : Entries.methods(UriTemplate.class).values()) {
                if (m.getName().equals("expand") && !Arrays.asList(m.getParameterTypes()).contains(IriFormat.class)) {
                    names.add(Entries.name(m) + "[]");
                }
            }
            return names;
        }
        if (c.refused() != null && c.refused().options()) {
            return names;
        }
        Kit kit = kit(c);
        List<String> sites = siteNames(kit, c);
        if (c.value() == null) {
            boolean octets = c.octets() != null || utf8(c.input()) != null;
            for (Method m : Entries.methods(kit.owner).values()) {
                if (!reads(m, kit.format()) || !Modifier.isPublic(m.getModifiers())) {
                    continue;
                }
                Class<?>[] types = m.getParameterTypes();
                boolean ranged = types.length >= 3 && types[1] == int.class && types[2] == int.class;
                List<String> places = types[0] == byte[].class ? octets ? List.of("octets", "octets ranged") : List.of()
                        : c.input() == null ? List.of() : ranged ? List.of("String", "CharBuffer")
                        : List.of("String", "StringBuilder", "CharBuffer");
                for (String site : sites) {
                    for (String place : places) {
                        names.add(Entries.name(m) + "[" + (site.isEmpty() ? "" : site + " ") + place + "]");
                    }
                }
            }
            if (c.input() != null && kit.format()) {
                for (String site : sites) {
                    names.add(Entries.typeName(kit.owner) + ".write(StringBuilder, String)[" + site + "]");
                    names.add(Entries.typeName(kit.owner) + ".isWritable(CharSequence)[" + site + "]");
                }
            }
        }
        Object value = c.value() != null ? c.value() : c.accepted();
        String again = "";
        if (value == null && again(kit, c)) {
            again = " again";
            value = HubKits.KITS.get(c.format()) instanceof HubKits.StaticsKit ? null : valueOfRead(c);
            names.add(c.format().startsWith("cidr") ? Entries.typeName(c.format().startsWith("cidr4")
                    ? CidrInet4Network.class : CidrInet6Network.class) + ".parse(CharSequence)[again]"
                    : Entries.typeName(kit.owner) + ".read" + kit.type + "(CharSequence)[again]");
        }
        if (value != null) {
            List<Class<?>> parts = parts(c.format(), value);
            Class<?> type = type(c.format(), value);
            if (kit.format()) {
                for (Method m : Entries.methods(kit.owner).values()) {
                    if (writes(m, type, parts)) {
                        for (String site : sites) {
                            names.add(Entries.name(m) + "[" + site + again + "]");
                        }
                    }
                }
            }
            if (c.options() == null && again.isEmpty()) {
                names.addAll(plain(c.format(), type, parts));
            }
        }
        if (c.accepted() != null && c.written() != null && c.input() != null) {
            String read = Entries.typeName(kit.owner) + "." + (kit.format() ? "read" + kit.type : "parse")
                    + "(CharSequence)[";
            for (String site : sites) {
                names.add(read + back(site) + "]");
            }
        }
        return names;
    }

    /**
     * The value a case refused for a constraint on the value holds, as far as its type and parts go: of a network, its
     * text read again shows the family alone; of a host and port, the host's kind; of the others, the type is the
     * format's. The figures are no part of what is required.
     */
    private static Object valueOfRead(Case c) {
        return switch (c.format()) {
            case "host-port" -> {
                String text = c.input();
                boolean six = text.startsWith("[");
                boolean four = !six && text.matches("[0-9.]+(:.*)?");
                yield Map.of("host", Map.of("kind", six ? "ipv6" : four ? "ipv4" : "name"));
            }
            default -> Map.of();
        };
    }

    /** The class of a format's value. */
    private static Class<?> type(String format, Object json) {
        return switch (format) {
            case "ipv4" -> Inet4Address.class;
            case "ipv6" -> Inet6Address.class;
            case "cidr4", "cidr4-network" -> CidrInet4Network.class;
            case "cidr6", "cidr6-network" -> CidrInet6Network.class;
            case "eui48", "eui64" -> byte[].class;
            case "host-name" -> HostName.class;
            case "host" -> ((Map<?, ?>) json).get("kind").equals("name") ? HostName.class : Host.Address.class;
            case "host-port" -> HostPort.class;
            case "mailbox" -> Mailbox.class;
            case "uri-reference", "iri-reference" -> Iri.class;
            case "uri-template" -> UriTemplate.class;
            default -> throw new IllegalStateException("fault of the reader: no value of " + format);
        };
    }

    /** The parts a write by parts takes of a format's value, in their types; empty where it has none. */
    private static List<Class<?>> parts(String format, Object json) {
        return switch (format) {
            case "ipv4" -> List.of(int.class);
            case "ipv6" -> List.of(long.class, long.class);
            case "cidr4", "cidr4-network" -> List.of(int.class, int.class);
            case "cidr6", "cidr6-network" -> List.of(long.class, long.class, int.class);
            case "eui48", "eui64" -> List.of(long.class);
            case "host" -> switch ((String) ((Map<?, ?>) json).get("kind")) {
                case "ipv4" -> List.of(int.class);
                case "ipv6" -> List.of(long.class, long.class);
                default -> List.of();
            };
            case "host-port" -> switch ((String) ((Map<?, ?>) ((Map<?, ?>) json).get("host")).get("kind")) {
                case "ipv4" -> List.of(int.class, int.class);
                case "ipv6" -> List.of(long.class, long.class, int.class);
                default -> List.of();
            };
            default -> List.of();
        };
    }

    /** Whether {@code m} is a write or check of a value of {@code type}, or of {@code parts}: not of a text. */
    private static boolean writes(Method m, Class<?> type, List<Class<?>> parts) {
        if (!Modifier.isPublic(m.getModifiers()) || !(m.getName().equals("write") || m.getName().equals("isWritable"))) {
            return false;
        }
        List<Class<?>> types = new ArrayList<>(Arrays.asList(m.getParameterTypes()));
        if (!types.isEmpty() && types.get(0) == StringBuilder.class) {
            types.remove(0);
        } else if (types.size() >= 2 && types.get(0) == byte[].class && types.get(1) == int.class
                && m.getName().equals("write")) {
            types.remove(0);
            types.remove(0);
        }
        if (types.equals(List.of(String.class)) || types.equals(List.of(CharSequence.class))) {
            return false;
        }
        return types.size() == 1 && types.get(0).isAssignableFrom(type) || !parts.isEmpty() && types.equals(parts);
    }

    /** The plain writes of a format's value, which take no option. */
    private static Set<String> plain(String format, Class<?> type, List<Class<?>> parts) {
        Set<String> names = new TreeSet<>();
        Class<?> owner = switch (format) {
            case "ipv4", "ipv6" -> InternetAddress.class;
            case "cidr4" -> CidrInet4Network.class;
            case "cidr6" -> CidrInet6Network.class;
            default -> null;
        };
        if (owner == null) {
            return names;
        }
        for (Method m : Entries.methods(owner).values()) {
            List<Class<?>> types = Arrays.asList(m.getParameterTypes());
            boolean text = m.getName().equals("text") && types.equals(List.of(type));
            boolean writeText = m.getName().equals("writeText") && types.size() > parts.size()
                    && types.subList(0, parts.size()).equals(parts);
            if (Modifier.isStatic(m.getModifiers()) && (text || writeText)) {
                names.add(Entries.name(m) + "[]");
            }
        }
        return names;
    }

    /** A value as a {@link BigInteger}, for the bounds the suite gives. */
    static long figure(Object value) {
        return ((BigInteger) value).longValueExact();
    }
}
