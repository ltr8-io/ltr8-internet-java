package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import io.ltr8.internet.HubSuite.Case;
import io.ltr8.internet.HubSuite.Format;
import java.math.BigInteger;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.SequencedMap;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * The hub's conformance suite, every case judged through each entry point the port has that reads its format:
 *
 * <ul>
 *   <li>the reads of the format of the case's options, which answer the library's value and throw its refusals:
 *       {@code read}, {@code tryRead} and {@code isValid}, of a {@code String}, of another {@link CharSequence} and
 *       of a range of a larger text, and of a {@code byte[]}, whole and over a range;</li>
 *   <li>the same of that format built with the caller's own refusal, each read given the caller's own value
 *       function at {@code readValue}, which answers what it is handed;</li>
 *   <li>the format's {@code readString}, {@code tryReadString} and its write of a {@code String}.</li>
 * </ul>
 *
 * <p>A network's text with host bits set is read by the value types' statics too, which admit it. What an entry point
 * cannot be asked is said where its format is read: {@link Reads} for octets, and {@link #template},
 * {@link #network}, {@link #punycode} and {@link #expansion}. A constraint is the option's name upper-cased, as the
 * port's constants name it.
 */
class HubVectorsTest {

    private static final List<String> ADDRESS =
            List.of("UNEXPECTED_CHARACTER", "UNEXPECTED_END", "LEADING_ZERO", "OCTET_ABOVE_255", "OCTET_COUNT");
    private static final List<String> HOST_NAME = List.of("EMPTY", "PERCENT_ENCODED", "TRAILING_DOT", "EMPTY_LABEL",
            "NOT_AN_A_LABEL", "LABEL_CHARACTER", "LABEL_HYPHEN", "RESERVED_HYPHENS", "NOT_NFC", "LEADING_COMBINING_MARK",
            "CHARACTER_NOT_PERMITTED", "LABEL_TOO_LONG", "LAST_LABEL_DIGIT", "BIDI_RULE", "NAME_TOO_LONG");
    private static final List<String> REFERENCE = List.of("NON_ASCII", "CHARACTER", "PERCENT_ENCODING",
            "PRIVATE_USE", "NOT_UCSCHAR", "UNCLOSED_IP_LITERAL", "AFTER_IP_LITERAL", "IPV6_ADDRESS", "IP_FUTURE",
            "PORT", "COLON_IN_FIRST_SEGMENT");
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
            Set.of("min_length", "max_length", "schemes", "allow_relative", "allow_fragment");
    private static final Set<String> TEMPLATE_OPTIONS = Set.of("min_length", "max_length", "max_level");
    private static final List<String> PUNYCODE = List.of("NOT_BASIC", "DIGIT", "TRUNCATED", "OVERFLOW", "CODE_POINT",
            "TOO_LONG");
    private static final List<String> TEMPLATE = List.of("LITERAL", "NOT_UCSCHAR", "PERCENT_ENCODING",
            "UNCLOSED_EXPRESSION", "RESERVED_OPERATOR", "VARIABLE_NAME", "MODIFIER");
    private static final List<String> HOST_PORT = List.of("UNCLOSED_IP_LITERAL", "AFTER_IP_LITERAL",
            "UNBRACKETED_IPV6", "HOST", "HOST_TOO_LONG", "PORT", "PORT_RANGE");
    private static final Set<String> HOST_PORT_OPTIONS = Set.of("allow_idn", "allow_no_port", "min_port", "max_port");
    private static final Map<String, Format> FORMATS = formats();

    // Text about a range, so that a refusal's index is seen to count from the start of the caller's text.
    private static final String BEFORE = "1.2/";
    private static final String AFTER = "@:]";
    // Octets about a range of octets that are no UTF-8, with which its first or its last would be a character.
    private static final byte[] LEADS = {'a', (byte) 0xC3};
    private static final byte[] CONTINUATIONS = {(byte) 0xA0, (byte) 0xA0, (byte) 0xA0};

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
        formats.put("host-name", format(Set.of("allow_idn"), HOST_NAME, Set.of("allow_idn")));
        formats.put("host", format(Set.of(), host, Set.of()));
        formats.put("mailbox", format(Set.of("allow_dot_atom_domain", "allow_internationalized", "min_length",
                "max_length"), MAILBOX, LENGTHS).writingNothing());
        formats.put("uri-reference", format(REFERENCE_OPTIONS, REFERENCE, REFERENCE_OPTIONS).writingNothing());
        formats.put("iri-reference", format(REFERENCE_OPTIONS, REFERENCE, REFERENCE_OPTIONS).writingNothing());
        formats.put("punycode", format(Set.of(), PUNYCODE, Set.of()));
        formats.put("uri-template", format(TEMPLATE_OPTIONS, TEMPLATE, TEMPLATE_OPTIONS).writingNothing());
        formats.put("uri-template-expansion", new Format(Set.of(),
                Map.of("PREFIX_OF_COMPOSITE", false, "NOT_UNICODE", false), Set.of()));
        formats.put("host-port", format(HOST_PORT_OPTIONS, HOST_PORT, HOST_PORT_OPTIONS));
        return formats;
    }

    private static Format format(Set<String> options, List<String> reasons, Set<String> constraints) {
        Map<String, Boolean> indexed = new HashMap<>();
        for (String reason : reasons) {
            indexed.put(reason, !UNINDEXED.contains(reason));
        }
        Set<String> bounds = options.contains("max_length") ? Set.of("max_length") : Set.of();
        return new Format(options, indexed, constraints, bounds);
    }

    /** What the suite holds at {@code SUITE_PIN}: every case, and those of octets that are no UTF-8. */
    private static final List<Integer> COUNTS = List.of(8662, 1541);

    /** The suite's tests, and after them that the cases judged are as many as {@link #COUNTS} says. */
    @TestFactory
    List<DynamicTest> everyCaseOfTheHubsSuiteHolds() {
        int[] judged = new int[2];
        List<DynamicTest> tests = new ArrayList<>(HubSuite.tests("ltr8-internet", FORMATS, HubVectorsTest::otherFamily,
                Set.of(), c -> {
                    judged[0]++;
                    judged[1] += c.octets() == null ? 0 : 1;
                    return judge(c);
                }));
        tests.add(dynamicTest("the cases judged, and those of octets", () ->
                assertEquals(COUNTS, List.of(judged[0], judged[1]))));
        return tests;
    }

    /** The hub's capability {@code other_family_network}: an option's network of the other family than the format's. */
    private static List<String> otherFamily(Case c) {
        boolean six = c.format().startsWith("ipv6") || c.format().startsWith("cidr6");
        for (String option : List.of("within", "excluding")) {
            if (c.option(option) instanceof List<?> networks
                    && networks.stream().anyMatch(n -> ((String) n).indexOf(':') >= 0 != six)) {
                return List.of("other_family_network");
            }
        }
        return List.of();
    }

    /** The constraint a case names, as the module's constants spell it. */
    private static String constant(String constraint) {
        return constraint == null ? null : constraint.toUpperCase(Locale.ROOT);
    }

    /**
     * The entry points of one case's format, and how its value is seen, written by the value's own text and by the
     * format where the suite states the text written, judged writable by the format, written by it whatever the text,
     * and read back from that text by it; each null where there is none.
     */
    private record Reader(Reads reads, Function<Object, Object> value, Function<Object, String> writer,
            Function<Object, String> formatWriter, Predicate<Object> writable, Function<Object, String> write,
            Function<String, Object> reread) {
    }

    /** The format's write of a value into a sink, as a {@code String}: {@code write(StringBuilder, value)}. */
    private interface SinkWrite {
        void write(StringBuilder sink, Object value);
    }

    private static Function<Object, String> written(SinkWrite write) {
        return value -> {
            StringBuilder sink = new StringBuilder();
            write.write(sink, value);
            return sink.toString();
        };
    }

    private interface Whole {
        Object read(CharSequence text);
    }

    private interface Ranged {
        Object read(CharSequence text, int from, int to);
    }

    private interface RangedOctets {
        Object read(byte[] text, int from, int to);
    }

    /** One read of the case's text, and the code-point index into that text of an index the read answers. */
    private record Read(String name, Supplier<Object> call, IntUnaryOperator codePoints) {
    }

    /** What the caller's own functions answer: the value they are handed, as the suite writes it. */
    private record Seen(Object value) {
    }

    /** A refusal of the text, thrown or answered by the caller's own function. */
    private record Refused(String reason, int index) {
    }

    /** A refusal by an option, thrown or answered by the caller's own function, neither with the value refused. */
    private record Constrained(String constraint) {
    }

    /** What a format's {@code readString} or its write of a {@code String} answered: whether it was the text given. */
    private record AsGiven(boolean same) {
    }

    /**
     * What a format's refusal of the caller's own answers, to be thrown: a {@link Refused} or a {@link Constrained},
     * made of the arguments it is handed alone. No stack trace, which the suite does not read.
     */
    private static final class Answered extends RuntimeException {

        final transient Object answer;

        Answered(Object answer) {
            super(null, null, false, false);
            this.answer = answer;
        }
    }

    /**
     * The reads of one case's text, each entry point given the text in every form it takes.
     *
     * <p>A text holding a lone surrogate is asked of no read of octets, as the case format says: no UTF-8 encodes it,
     * and {@code getBytes} would give the octets of another text. Octets that are no UTF-8 are no text, and are asked
     * of the reads of octets alone.
     */
    private static final class Reads {

        private final String text;
        private final String buffer;
        private final int from = BEFORE.length();
        private final int to;
        private final byte[] octets;
        private final byte[] octetBuffer;
        private final int octetsFrom;
        private final IntUnaryOperator ofOctet;
        final List<Read> parses = new ArrayList<>();
        final List<Read> tries = new ArrayList<>();
        final List<Read> tests = new ArrayList<>();

        Reads(String text) {
            this.text = text;
            this.buffer = BEFORE + text + AFTER;
            this.to = from + text.length();
            boolean encodes = StandardCharsets.UTF_8.newEncoder().canEncode(text);
            this.octets = encodes ? text.getBytes(StandardCharsets.UTF_8) : null;
            this.octetBuffer = encodes ? buffer.getBytes(StandardCharsets.UTF_8) : null;
            // What stands before the text is ASCII, so it is as many octets as characters.
            this.octetsFrom = from;
            this.ofOctet = this::codePoints;
        }

        /** Octets that are no UTF-8, of which a case's index counts octets. */
        Reads(byte[] octets) {
            this.text = null;
            this.buffer = null;
            this.to = -1;
            this.octets = octets;
            this.octetsFrom = LEADS.length;
            this.octetBuffer = new byte[LEADS.length + octets.length + CONTINUATIONS.length];
            System.arraycopy(LEADS, 0, octetBuffer, 0, LEADS.length);
            System.arraycopy(octets, 0, octetBuffer, octetsFrom, octets.length);
            System.arraycopy(CONTINUATIONS, 0, octetBuffer, octetsFrom + octets.length, CONTINUATIONS.length);
            this.ofOctet = index -> index;
        }

        /** The three reads of a value type's statics, of characters alone. */
        void three(String name, Whole parse, Ranged parseRange, Whole tryParse, Ranged tryRange, Whole isValid,
                Ranged isValidRange) {
            characters(parses, name + " parse", parse, parseRange);
            characters(tries, name + " tryParse", tryParse, tryRange);
            characters(tests, name + " isValid", isValid, isValidRange);
        }

        /**
         * The reads of a format: its read, {@code tryRead} and {@code isValid} of characters, and its read,
         * {@code tryRead} and {@code isValid} of octets, whole and over a range, where it reads octets.
         */
        void format(String name, Whole read, Ranged readRange, RangedOctets readOctets, Whole tryRead,
                Ranged tryRange, RangedOctets tryOctets, Whole isValid, Ranged isValidRange,
                RangedOctets isValidOctets) {
            characters(parses, name + " read", read, readRange);
            characters(tries, name + " tryRead", tryRead, tryRange);
            characters(tests, name + " isValid", isValid, isValidRange);
            if (tryOctets != null && octets != null) {
                tries.add(new Read(name + " tryRead of octets", () -> tryOctets.read(octets, 0, octets.length),
                        ofOctet));
                tries.add(new Read(name + " tryRead of octets, ranged",
                        () -> tryOctets.read(octetBuffer, octetsFrom, octetsFrom + octets.length), ofOctet));
            }
            if (readOctets != null && octets != null) {
                parses.add(new Read(name + " of octets", () -> readOctets.read(octets, 0, octets.length), ofOctet));
                parses.add(new Read(name + " of octets, ranged",
                        () -> readOctets.read(octetBuffer, octetsFrom, octetsFrom + octets.length),
                        i -> ofOctet.applyAsInt(i - octetsFrom)));
            }
            if (isValidOctets != null && octets != null) {
                tests.add(new Read(name + " isValid of octets", () -> isValidOctets.read(octets, 0, octets.length),
                        ofOctet));
                tests.add(new Read(name + " isValid of octets, ranged",
                        () -> isValidOctets.read(octetBuffer, octetsFrom, octetsFrom + octets.length), ofOctet));
            }
        }

        /**
         * A format's {@code readString} and {@code tryReadString}, each answering {@link AsGiven}, and its write of the
         * text as a {@code String}, which refuses as the read does and otherwise appends the text as given.
         */
        void string(String name, Whole read, Ranged readRange, RangedOctets readOctets, Whole tryRead,
                Ranged tryRange, RangedOctets tryOctets, SinkWrite write) {
            if (tryOctets != null && octets != null) {
                tries.add(new Read(name + " tryReadString of octets", () -> ((Optional<?>) tryOctets.read(octets, 0,
                        octets.length)).map(s -> new AsGiven(s.equals(text))), ofOctet));
                tries.add(new Read(name + " tryReadString of octets, ranged", () -> ((Optional<?>) tryOctets.read(
                        octetBuffer, octetsFrom, octetsFrom + octets.length)).map(s -> new AsGiven(s.equals(text))),
                        ofOctet));
            }
            characters(parses, name + " readString", t -> new AsGiven(read.read(t).equals(text)),
                    readRange == null ? null : (t, f, e) -> new AsGiven(readRange.read(t, f, e).equals(text)));
            characters(tries, name + " tryReadString", t -> ((Optional<?>) tryRead.read(t)).map(
                    s -> new AsGiven(s.equals(text))), tryRange == null ? null : (t, f, e) -> ((Optional<?>)
                    tryRange.read(t, f, e)).map(s -> new AsGiven(s.equals(text))));
            if (readOctets != null && octets != null) {
                parses.add(new Read(name + " readString of octets", () -> new AsGiven(readOctets.read(octets, 0,
                        octets.length).equals(text)), ofOctet));
                parses.add(new Read(name + " readString of octets, ranged", () -> new AsGiven(readOctets.read(
                        octetBuffer, octetsFrom, octetsFrom + octets.length).equals(text)),
                        i -> ofOctet.applyAsInt(i - octetsFrom)));
            }
            if (text != null) {
                parses.add(new Read(name + " write of a String", () -> {
                    StringBuilder sink = new StringBuilder("x");
                    try {
                        write.write(sink, text);
                    } catch (RuntimeException e) {
                        if (sink.length() != 1) {
                            throw new AssertionError(name + " appended to the sink and refused", e);
                        }
                        throw e;
                    }
                    return new AsGiven(sink.toString().equals("x" + text));
                }, i -> Case.codePoints(text, i)));
            }
        }

        private void characters(List<Read> reads, String name, Whole whole, Ranged range) {
            if (text == null) {
                return;
            }
            reads.add(new Read(name, () -> whole.read(text), i -> Case.codePoints(text, i)));
            reads.add(new Read(name + " of a StringBuilder", () -> whole.read(new StringBuilder(text)),
                    i -> Case.codePoints(text, i)));
            if (range != null) {
                reads.add(new Read(name + ", ranged", () -> range.read(buffer, from, to),
                        i -> Case.codePoints(text, i - from)));
            }
        }

        /** As {@link Case#codePoints}, of an index into the text's octets, and raising as it does. */
        private int codePoints(int index) {
            if (index < 0 || index > octets.length) {
                throw new IllegalArgumentException("the index " + index + " is outside a text of " + octets.length
                        + " octets");
            }
            if (index < octets.length && (octets[index] & 0xC0) == 0x80) {
                throw new IllegalArgumentException("the octet index " + index + " is inside a character");
            }
            return (int) new String(octets, 0, index, StandardCharsets.UTF_8).codePoints().count();
        }
    }

    private static List<String> judge(Case c) {
        if (c.format().equals("punycode")) {
            return punycode(c);
        }
        if (c.format().equals("uri-template-expansion")) {
            return expansion(c);
        }
        List<String> differences = new ArrayList<>();
        if (c.value() != null) {
            String text = write(c.format(), c.value());
            if (!text.equals(c.written())) {
                differences.add(HubSuite.differs("text", c.written(), text));
            }
            String formatText = formatWrite(c.format(), c.value());
            if (!formatText.equals(c.written())) {
                differences.add(HubSuite.differs("the format's text", c.written(), formatText));
            }
            return differences;
        }
        // A case refusing its options has no text, and its reader is built only to be refused.
        String text = c.input() == null ? "" : c.input();
        Reader reader;
        try {
            reader = reader(c, c.octets() == null ? new Reads(text) : new Reads(c.octets()));
        } catch (IllegalArgumentException e) {
            return c.refused() != null && c.refused().options() ? List.of()
                    : List.of("building the format was refused: " + e.getMessage());
        } catch (UnsupportedOperationException e) {
            return List.of(e.getMessage());
        }
        if (c.refused() != null && c.refused().options()) {
            return List.of("the format was built, and the case refuses its options");
        }
        if (reader.reads().parses.isEmpty()) {
            return List.of("no entry point was asked the case");
        }
        Object read = null;
        for (Read parse : reader.reads().parses) {
            Object value = parse(parse, c, reader, differences);
            read = read == null ? value : read;
        }
        boolean accepts = c.accepted() != null;
        for (Read quiet : reader.reads().tries) {
            Optional<?> answered = (Optional<?>) quiet.call().get();
            if (answered.isPresent() != accepts) {
                differences.add(quiet.name() + (accepts ? " refused" : " accepted") + ", expected " + answer(c));
            } else if (accepts && answered.get() instanceof AsGiven(boolean same)) {
                if (!same) {
                    differences.add(quiet.name() + " answered other than the text given");
                }
            } else if (accepts) {
                Object value = answered.get() instanceof Seen(Object seen) ? seen : reader.value().apply(answered.get());
                if (!Objects.equals(value, c.accepted())) {
                    differences.add(HubSuite.differs(quiet.name() + " read", c.accepted(), value));
                }
            }
        }
        for (Read test : reader.reads().tests) {
            if ((Boolean) test.call().get() != accepts) {
                differences.add(test.name() + " answered " + !accepts);
            }
        }
        if (read == null && c.refused() != null && c.refused().constraint() != null
                && !c.refused().constraint().endsWith("_length")) {
            read = unconstrained(c, text);
        }
        if (read != null && reader.writable() != null && reader.writable().test(read) != accepts) {
            differences.add("the format's isWritable answered " + !accepts + ", expected " + answer(c));
        }
        if (read != null && accepts && reader.write() != null) {
            differences.addAll(writeRule(reader, read));
        }
        if (read != null && accepts && reader.writer() != null) {
            String written = reader.writer().apply(read);
            if (!written.equals(c.written())) {
                differences.add(HubSuite.differs("text", c.written(), written));
            }
        }
        if (read != null && accepts && reader.formatWriter() != null) {
            String written = reader.formatWriter().apply(read);
            if (!written.equals(c.written())) {
                differences.add(HubSuite.differs("the format's text", c.written(), written));
            }
        }
        return differences;
    }

    /**
     * The write rule over a value the format's own read answered: the format writes it, and reads what it wrote back
     * to an equal value.
     */
    private static List<String> writeRule(Reader reader, Object read) {
        String written;
        try {
            written = reader.write().apply(read);
        } catch (RuntimeException e) {
            return List.of("the format refused to write the value it read: " + e);
        }
        Object back;
        try {
            back = reader.reread().apply(written);
        } catch (RuntimeException e) {
            return List.of("the format refused the text it wrote, " + HubSuite.describe(written) + ": " + e);
        }
        Object expected = reader.value().apply(read);
        Object seen = reader.value().apply(back);
        return Objects.equals(expected, seen) ? List.of()
                : List.of(HubSuite.differs("the read of the text written, " + HubSuite.describe(written), expected,
                        seen));
    }

    /**
     * The value one parse reads, its answer held to the case: null where it refused the text, and where the caller's
     * own functions answered, which build none.
     */
    private static Object parse(Read read, Case c, Reader reader, List<String> differences) {
        String name = read.name();
        Object answered;
        try {
            answered = read.call().get();
        } catch (RuntimeException e) {
            answered = refusal(e);
            if (answered == null) {
                differences.add(name + " raised " + e + ", expected " + answer(c));
                return null;
            }
        }
        if (answered instanceof Constrained(String constraint)) {
            if (c.refused() == null || !constraint.equals(constant(c.refused().constraint()))) {
                differences.add(name + " refused the constraint " + constraint + ", expected " + answer(c));
            }
            return null;
        }
        if (answered instanceof Refused(String reason, int at)) {
            Integer index = at < 0 ? null : read.codePoints().applyAsInt(at);
            if (c.refused() == null || !reason.equals(c.refused().reason())
                    || !Objects.equals(index, c.refused().index())) {
                differences.add(name + " refused " + reason + (index == null ? "" : " at " + index)
                        + ", expected " + answer(c));
            }
            return null;
        }
        if (answered instanceof AsGiven(boolean same)) {
            if (c.accepted() == null) {
                differences.add(name + " accepted the text, expected " + answer(c));
            } else if (!same) {
                differences.add(name + " answered other than the text given");
            }
            return null;
        }
        Object value = answered instanceof Seen(Object seen) ? seen : reader.value().apply(answered);
        if (c.accepted() == null) {
            differences.add(name + " accepted " + value + ", expected " + answer(c));
        } else if (!Objects.equals(value, c.accepted())) {
            differences.add(HubSuite.differs(name + " read", c.accepted(), value));
        }
        return answered instanceof Seen ? null : answered;
    }

    /** A refusal the library threw, or null where what was thrown is none. */
    private static Object refusal(RuntimeException e) {
        return switch (e) {
            case InternetAddressSyntaxException x -> new Refused(x.reason().name(), x.index());
            case CidrSyntaxException x -> new Refused(x.reason().name(), x.index());
            case MacAddressSyntaxException x -> new Refused(x.reason().name(), x.index());
            case HostSyntaxException x -> new Refused(x.reason().name(), x.index());
            case MailboxSyntaxException x -> new Refused(x.reason().name(), x.index());
            case IriSyntaxException x -> new Refused(x.reason().name(), x.index());
            case UriTemplateSyntaxException x -> new Refused(x.reason().name(), x.index());
            case HostPortSyntaxException x -> new Refused(x.reason().name(), x.index());
            case InternetAddressConstraintException x -> new Constrained(x.constraint().name());
            case CidrConstraintException x -> new Constrained(x.constraint().name());
            case HostNameConstraintException x -> new Constrained(x.constraint().name());
            case IriConstraintException x -> new Constrained(x.constraint().name());
            case UriTemplateConstraintException x -> new Constrained(x.constraint().name());
            case MailboxConstraintException x -> new Constrained(x.constraint().name());
            case HostPortConstraintException x -> new Constrained(x.constraint().name());
            case Answered x -> x.answer;
            default -> null;
        };
    }

    /**
     * The value a text refused by an option names, read with none, for {@code isWritable} to judge: a refusal holds
     * nothing of the text, and so not the value either. A network is read with host bits admitted, as the value types'
     * statics read it, since zero host bits is a rule the format judges.
     */
    private static Object unconstrained(Case c, String text) {
        return switch (c.format()) {
            case "ipv4" -> Inet4AddressFormat.STANDARD.readInet4Address(text);
            case "ipv6" -> Inet6AddressFormat.STANDARD.readInet6Address(text);
            case "cidr4", "cidr4-network" -> CidrInet4Network.parse(text);
            case "cidr6", "cidr6-network" -> CidrInet6Network.parse(text);
            case "host-name" -> HostNameFormat.STANDARD.readHostName(text);
            case "uri-template" -> UriTemplateFormat.STANDARD.readUriTemplate(text);
            case "host-port" -> HostPortFormat.STANDARD.readHostPort(text);
            case "uri-reference" -> IriFormat.builder().grammar(Iri.Grammar.URI).build().readIri(text);
            case "iri-reference" -> IriFormat.STANDARD.readIri(text);
            default -> null;
        };
    }

    private static String answer(Case c) {
        return c.accepted() != null ? "the value " + c.accepted() : HubSuite.expected(c.refused());
    }

    private static Reader reader(Case c, Reads reads) {
        return switch (c.format()) {
            case "ipv4", "ipv6" -> address(c, reads);
            case "cidr4", "cidr6" -> network(c, reads);
            case "cidr4-network", "cidr6-network" -> networkFormat(c, reads);
            case "eui48", "eui64" -> eui(c, reads);
            case "host-name" -> hostName(c, reads);
            case "host" -> host(reads);
            case "mailbox" -> mailbox(c, reads);
            case "uri-template" -> template(c, reads);
            case "host-port" -> hostPort(c, reads);
            default -> reference(c, reads);
        };
    }

    @SuppressWarnings("unchecked") // a network of the other family is passed, for build() to refuse
    private static Reader address(Case c, Reads reads) {
        boolean four = c.format().equals("ipv4");
        if (four) {
            Inet4AddressFormat.Builder formats = Inet4AddressFormat.builder();
            if (c.option("within") != null) {
                formats.within(networks(c.option("within")));
            }
            if (c.option("excluding") != null) {
                formats.excluding(networks(c.option("excluding")));
            }
            Inet4AddressFormat format = formats.build();
            reads.format("format", format::readInet4Address, format::readInet4Address, format::readInet4Address,
                    format::tryReadInet4Address, format::tryReadInet4Address, format::tryReadInet4Address,
                    format::isValid, format::isValid, format::isValid);
            Inet4AddressFormat own = formats.readRefusal(new Inet4AddressFormat.ReadRefusal() {
                @Override
                public RuntimeException syntax(CharSequence text, int from, int to, Inet4AddressFormat format,
                        InternetAddressSyntaxException.Reason reason, int index) {
                    return new Answered(new Refused(reason.name(), index));
                }

                @Override
                public RuntimeException constraint(CharSequence text, int from, int to, Inet4AddressFormat format,
                        InternetAddressConstraintException.Constraint constraint) {
                    return new Answered(new Constrained(constraint.name()));
                }
            }).build();
            Inet4AddressValue<Object> seen = address -> new Seen(hex(address, 4));
            reads.format("format own", t -> own.readValue(t, seen), (t, f, e) -> own.readValue(t, f, e, seen),
                    (t, f, e) -> own.readValue(t, f, e, seen), t -> own.tryReadValue(t, seen),
                    (t, f, e) -> own.tryReadValue(t, f, e, seen), (t, f, e) -> own.tryReadValue(t, f, e, seen),
                    own::isValid, own::isValid, own::isValid);
            reads.string("format", format::readString, format::readString, format::readString, format::tryReadString,
                    format::tryReadString, format::tryReadString, (sink, text) -> format.write(sink, (String) text));
            return new Reader(reads, v -> hex(((InetAddress) v).getAddress()), HubVectorsTest::addressText,
                    written((sink, v) -> format.write(sink, (Inet4Address) v)),
                    v -> format.isWritable((Inet4Address) v) && format.isWritable(bits((Inet4Address) v)),
                    written((sink, v) -> format.write(sink, (Inet4Address) v)), format::readInet4Address);
        }
        Inet6AddressFormat.Builder formats = Inet6AddressFormat.builder();
        if (c.option("within") != null) {
            formats.within(networks(c.option("within")));
        }
        if (c.option("excluding") != null) {
            formats.excluding(networks(c.option("excluding")));
        }
        Inet6AddressFormat format = formats.build();
        reads.format("format", format::readInet6Address, format::readInet6Address, format::readInet6Address,
                format::tryReadInet6Address, format::tryReadInet6Address, format::tryReadInet6Address, format::isValid,
                format::isValid, format::isValid);
        Inet6AddressFormat own = formats.readRefusal(new Inet6AddressFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, Inet6AddressFormat format,
                    InternetAddressSyntaxException.Reason reason, int index) {
                return new Answered(new Refused(reason.name(), index));
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, Inet6AddressFormat format,
                    InternetAddressConstraintException.Constraint constraint) {
                return new Answered(new Constrained(constraint.name()));
            }
        }).build();
        Inet6AddressValue<Object> seen = (high, low) -> new Seen(hex(high, 8) + hex(low, 8));
        reads.format("format own", t -> own.readValue(t, seen), (t, f, e) -> own.readValue(t, f, e, seen),
                (t, f, e) -> own.readValue(t, f, e, seen), t -> own.tryReadValue(t, seen),
                (t, f, e) -> own.tryReadValue(t, f, e, seen), (t, f, e) -> own.tryReadValue(t, f, e, seen),
                own::isValid, own::isValid, own::isValid);
        reads.string("format", format::readString, format::readString, format::readString, format::tryReadString,
                format::tryReadString, format::tryReadString, (sink, text) -> format.write(sink, (String) text));
        return new Reader(reads, v -> hex(((InetAddress) v).getAddress()), HubVectorsTest::addressText,
                written((sink, v) -> format.write(sink, (Inet6Address) v)), v -> format.isWritable((Inet6Address) v)
                        && format.isWritable(high((InetAddress) v), low((InetAddress) v)),
                written((sink, v) -> format.write(sink, (Inet6Address) v)), format::readInet6Address);
    }

    private static Object networkValue(Object network) {
        CidrNetwork n = (CidrNetwork) network;
        return networkValue(hex(n.prefix()), n.prefixLength());
    }

    private static Object networkValue(String address, int prefixLength) {
        return Map.of("address", address, "prefix_length", BigInteger.valueOf(prefixLength));
    }

    /**
     * A network's text with host bits admitted, which the value types' statics read. A network's format, which alone
     * takes octets and the caller's functions, holds every network to zero host bits as well, and is asked the
     * formats that state that rule ({@link #networkFormat}). It is asked octets that are no UTF-8 here too: they are no
     * network's text, whatever its bits.
     */
    private static Reader network(Case c, Reads reads) {
        if (c.octets() != null) {
            return networkFormat(c, reads);
        }
        if (c.format().equals("cidr4")) {
            reads.three("CidrInet4Network", CidrInet4Network::parse, CidrInet4Network::parse,
                    CidrInet4Network::tryParse, CidrInet4Network::tryParse, CidrInet4Network::isWellFormed,
                    CidrInet4Network::isWellFormed);
        } else {
            reads.three("CidrInet6Network", CidrInet6Network::parse, CidrInet6Network::parse,
                    CidrInet6Network::tryParse, CidrInet6Network::tryParse, CidrInet6Network::isWellFormed,
                    CidrInet6Network::isWellFormed);
        }
        return new Reader(reads, HubVectorsTest::networkValue, v -> ((CidrNetwork) v).text(), null, null, null, null);
    }

    @SuppressWarnings({"unchecked", "rawtypes"}) // as address(): a network of the other family is build()'s to refuse
    private static Reader networkFormat(Case c, Reads reads) {
        boolean four = c.format().startsWith("cidr4");
        if (four) {
            CidrInet4NetworkFormat.Builder formats = CidrInet4NetworkFormat.builder();
            networkOptions(c, formats::minPrefix, formats::maxPrefix, n -> formats.within((List) n),
                    n -> formats.excluding((List) n));
            CidrInet4NetworkFormat format = formats.build();
            reads.format("format", format::readCidrInet4Network, format::readCidrInet4Network,
                    format::readCidrInet4Network, format::tryReadCidrInet4Network, format::tryReadCidrInet4Network,
                    format::tryReadCidrInet4Network, format::isValid, format::isValid, format::isValid);
            CidrInet4NetworkFormat own = formats.readRefusal(new CidrInet4NetworkFormat.ReadRefusal() {
                @Override
                public RuntimeException syntax(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                        CidrSyntaxException.Reason reason, int index) {
                    return new Answered(new Refused(reason.name(), index));
                }

                @Override
                public RuntimeException constraint(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                        CidrConstraintException.Constraint constraint) {
                    return new Answered(new Constrained(constraint.name()));
                }

                @Override
                public RuntimeException hostBits(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                        long prefixLength) {
                    return new Answered(new Constrained(CidrConstraintException.Constraint.ZERO_HOST_BITS.name()));
                }

                @Override
                public RuntimeException bound(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                        CidrConstraintException.Constraint constraint, long prefixLength, long bound) {
                    return new Answered(new Constrained(constraint.name()));
                }
            }).build();
            CidrInet4NetworkValue<Object> seen = (address, prefixLength) ->
                    new Seen(networkValue(hex(address, 4), prefixLength));
            reads.format("format own", t -> own.readValue(t, seen), (t, f, e) -> own.readValue(t, f, e, seen),
                    (t, f, e) -> own.readValue(t, f, e, seen), t -> own.tryReadValue(t, seen),
                    (t, f, e) -> own.tryReadValue(t, f, e, seen), (t, f, e) -> own.tryReadValue(t, f, e, seen),
                    own::isValid, own::isValid, own::isValid);
            reads.string("format", format::readString, format::readString, format::readString, format::tryReadString,
                    format::tryReadString, format::tryReadString, (sink, text) -> format.write(sink, (String) text));
            return new Reader(reads, HubVectorsTest::networkValue, v -> ((CidrNetwork) v).text(),
                    written((sink, v) -> format.write(sink, (CidrInet4Network) v)),
                    v -> format.isWritable((CidrInet4Network) v) && format.isWritable((int) low(((CidrNetwork) v)
                            .prefix()), ((CidrNetwork) v).prefixLength()),
                    written((sink, v) -> format.write(sink, (CidrInet4Network) v)), format::readCidrInet4Network);
        }
        CidrInet6NetworkFormat.Builder formats = CidrInet6NetworkFormat.builder();
        networkOptions(c, formats::minPrefix, formats::maxPrefix, n -> formats.within((List) n),
                n -> formats.excluding((List) n));
        CidrInet6NetworkFormat format = formats.build();
        reads.format("format", format::readCidrInet6Network, format::readCidrInet6Network, format::readCidrInet6Network,
                format::tryReadCidrInet6Network, format::tryReadCidrInet6Network, format::tryReadCidrInet6Network,
                format::isValid, format::isValid, format::isValid);
        CidrInet6NetworkFormat own = formats.readRefusal(new CidrInet6NetworkFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                    CidrSyntaxException.Reason reason, int index) {
                return new Answered(new Refused(reason.name(), index));
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                    CidrConstraintException.Constraint constraint) {
                return new Answered(new Constrained(constraint.name()));
            }

            @Override
            public RuntimeException hostBits(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                    long prefixLength) {
                return new Answered(new Constrained(CidrConstraintException.Constraint.ZERO_HOST_BITS.name()));
            }

            @Override
            public RuntimeException bound(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                    CidrConstraintException.Constraint constraint, long prefixLength, long bound) {
                return new Answered(new Constrained(constraint.name()));
            }
        }).build();
        CidrInet6NetworkValue<Object> seen = (high, low, prefixLength) ->
                new Seen(networkValue(hex(high, 8) + hex(low, 8), prefixLength));
        reads.format("format own", t -> own.readValue(t, seen), (t, f, e) -> own.readValue(t, f, e, seen),
                (t, f, e) -> own.readValue(t, f, e, seen), t -> own.tryReadValue(t, seen),
                (t, f, e) -> own.tryReadValue(t, f, e, seen), (t, f, e) -> own.tryReadValue(t, f, e, seen),
                own::isValid, own::isValid, own::isValid);
        reads.string("format", format::readString, format::readString, format::readString, format::tryReadString,
                format::tryReadString, format::tryReadString, (sink, text) -> format.write(sink, (String) text));
        return new Reader(reads, HubVectorsTest::networkValue, v -> ((CidrNetwork) v).text(),
                written((sink, v) -> format.write(sink, (CidrInet6Network) v)),
                v -> format.isWritable((CidrInet6Network) v) && format.isWritable(high(((CidrNetwork) v).prefix()),
                        low(((CidrNetwork) v).prefix()), ((CidrNetwork) v).prefixLength()),
                written((sink, v) -> format.write(sink, (CidrInet6Network) v)), format::readCidrInet6Network);
    }

    /** The case's network options, given to a format's builder as they are to a parser's. */
    @SuppressWarnings({"unchecked", "rawtypes"}) // as address(): a network of the other family is build()'s to refuse
    private static void networkOptions(Case c, java.util.function.LongConsumer minPrefix,
            java.util.function.LongConsumer maxPrefix, java.util.function.Consumer within,
            java.util.function.Consumer excluding) {
        if (c.option("min_prefix") != null) {
            minPrefix.accept(bound(c.option("min_prefix")));
        }
        if (c.option("max_prefix") != null) {
            maxPrefix.accept(bound(c.option("max_prefix")));
        }
        if (c.option("within") != null) {
            within.accept(networks(c.option("within")));
        }
        if (c.option("excluding") != null) {
            excluding.accept(networks(c.option("excluding")));
        }
    }

    /** A length or prefix bound the suite gives, which a builder takes as a {@code long}. */
    private static long bound(Object bound) {
        return HubSuite.longValue(bound);
    }

    /**
     * A port or a level the suite gives, which a builder takes as an {@code int}: one beyond an {@code int} is outside
     * the range every such option admits.
     */
    private static int intBound(Object bound) {
        long value = HubSuite.longValue(bound);
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, value));
    }

    private static int bits(InetAddress address) {
        return (int) low(address.getAddress());
    }

    private static long high(InetAddress address) {
        return high(address.getAddress());
    }

    private static long low(InetAddress address) {
        return low(address.getAddress());
    }

    /** The first eight of 16 octets as a number; of four, zero. */
    private static long high(byte[] octets) {
        return octets.length == 16 ? new BigInteger(1, octets).shiftRight(64).longValue() : 0;
    }

    /** The last eight octets, or all of fewer, as a number. */
    private static long low(byte[] octets) {
        return new BigInteger(1, octets).longValue();
    }

    @SuppressWarnings("rawtypes")
    private static List networks(Object texts) {
        List<CidrNetwork> networks = new ArrayList<>();
        for (Object text : (List<?>) texts) {
            String network = (String) text;
            networks.add(network.indexOf(':') >= 0 ? CidrInet6Network.parse(network) : CidrInet4Network.parse(network));
        }
        return networks;
    }

    private static Reader eui(Case c, Reads reads) {
        boolean eui48 = c.format().equals("eui48");
        int octets = eui48 ? 6 : 8;
        MacAddressFormat.Builder formats = MacAddressFormat.builder()
                .width(eui48 ? MacAddressFormat.Width.EUI_48 : MacAddressFormat.Width.EUI_64);
        MacAddressFormat format = formats.build();
        reads.format("format", format::readBytes, format::readBytes, format::readBytes, format::tryReadBytes,
                format::tryReadBytes, format::tryReadBytes, format::isValid, format::isValid, format::isValid);
        reads.format("format readLong", t -> new Seen(hex(format.readLong(t), octets)),
                (t, f, e) -> new Seen(hex(format.readLong(t, f, e), octets)),
                (t, f, e) -> new Seen(hex(format.readLong(t, f, e), octets)),
                t -> mapped(format.tryReadLong(t), octets), (t, f, e) -> mapped(format.tryReadLong(t, f, e), octets),
                (t, f, e) -> mapped(format.tryReadLong(t, f, e), octets), format::isValid, format::isValid,
                format::isValid);
        MacAddressFormat ownFormat = formats.readRefusal((text, from, to, refusing, reason, index) ->
                new Answered(new Refused(reason.name(), index))).build();
        MacAddressValue<Object> seen = address -> new Seen(hex(address, octets));
        reads.format("format own", t -> ownFormat.readValue(t, seen), (t, f, e) -> ownFormat.readValue(t, f, e, seen),
                (t, f, e) -> ownFormat.readValue(t, f, e, seen), t -> ownFormat.tryReadValue(t, seen),
                (t, f, e) -> ownFormat.tryReadValue(t, f, e, seen), (t, f, e) -> ownFormat.tryReadValue(t, f, e, seen),
                ownFormat::isValid, ownFormat::isValid, ownFormat::isValid);
        reads.string("format", format::readString, format::readString, format::readString, format::tryReadString,
                format::tryReadString, format::tryReadString, (sink, text) -> format.write(sink, (String) text));
        return new Reader(reads, v -> hex((byte[]) v), null, written((sink, v) -> format.write(sink, (byte[]) v)),
                v -> format.isWritable((byte[]) v) && format.isWritable(low((byte[]) v)),
                written((sink, v) -> format.write(sink, (byte[]) v)), format::readBytes);
    }

    private static Optional<Seen> mapped(java.util.OptionalLong address, int octets) {
        return address.isPresent() ? Optional.of(new Seen(hex(address.getAsLong(), octets))) : Optional.empty();
    }

    /** An EUI as the format of its width writes it into octets, by its length; the octets are the address's. */
    private static String eui(byte[] octets) {
        long address = new BigInteger(1, octets).longValue();
        byte[] text = new byte[octets.length * 3 - 1];
        MacAddressFormat format = octets.length == 6 ? MacAddressFormat.STANDARD
                : MacAddressFormat.builder().width(MacAddressFormat.Width.EUI_64).build();
        int end = format.write(text, 0, address);
        return new String(text, 0, end, StandardCharsets.US_ASCII);
    }

    /**
     * A {@code punycode} case, asked of the two entry points the port gives Punycode, {@link Idna#decodePunycode} and
     * {@link Idna#encodePunycode}. Each takes a whole {@code String}, so no case is asked of a range or of octets; and
     * each answers nothing where it refuses, so a refusal is held to its verdict alone.
     */
    private static List<String> punycode(Case c) {
        List<String> differences = new ArrayList<>();
        if (c.value() != null) {
            Optional<String> written = Idna.encodePunycode((String) c.value());
            if (c.refused() != null ? written.isPresent() : !written.equals(Optional.of(c.written()))) {
                differences.add(HubSuite.differs("Idna.encodePunycode", c.refused() != null ? "nothing"
                        : c.written(), written.orElse(null)));
            }
            return differences;
        }
        Optional<String> read = Idna.decodePunycode(c.input());
        if (c.accepted() == null) {
            if (read.isPresent()) {
                differences.add("Idna.decodePunycode read " + HubSuite.describe(read.get()) + ", expected "
                        + answer(c));
            }
            return differences;
        }
        if (!read.equals(Optional.of(c.accepted()))) {
            differences.add(HubSuite.differs("Idna.decodePunycode read", c.accepted(), read.orElse(null)));
        } else if (!Idna.encodePunycode(read.get()).equals(Optional.of(c.written()))) {
            differences.add(HubSuite.differs("Idna.encodePunycode", c.written(),
                    Idna.encodePunycode(read.get()).orElse(null)));
        }
        return differences;
    }

    private static Reader hostName(Case c, Reads reads) {
        HostNameFormat.Builder formats = HostNameFormat.builder();
        if (c.option("allow_idn") != null) {
            formats.allowIdn((Boolean) c.option("allow_idn"));
        }
        HostNameFormat format = formats.build();
        reads.format("format", format::readHostName, format::readHostName, format::readHostName,
                format::tryReadHostName, format::tryReadHostName, format::tryReadHostName, format::isValid,
                format::isValid, format::isValid);
        HostNameFormat own = formats.readRefusal(new HostNameFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, HostNameFormat format,
                    HostSyntaxException.Reason reason, int index) {
                return new Answered(new Refused(reason.name(), index));
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, HostNameFormat format,
                    HostNameConstraintException.Constraint constraint) {
                return new Answered(new Constrained(constraint.name()));
            }
        }).build();
        HostNameValue<Object> seen = (text, from, to, idn) ->
                new Seen(nameValue(HostName.value().of(text, from, to, idn), false));
        reads.format("format own", t -> own.readValue(t, seen), (t, f, e) -> own.readValue(t, f, e, seen),
                (t, f, e) -> own.readValue(t, f, e, seen), t -> own.tryReadValue(t, seen),
                (t, f, e) -> own.tryReadValue(t, f, e, seen), (t, f, e) -> own.tryReadValue(t, f, e, seen),
                own::isValid, own::isValid, own::isValid);
        reads.string("format", format::readString, format::readString, format::readString, format::tryReadString,
                format::tryReadString, format::tryReadString, (sink, text) -> format.write(sink, (String) text));
        return new Reader(reads, v -> nameValue((HostName) v, false), v -> ((HostName) v).text(),
                written((sink, v) -> format.write(sink, (HostName) v)), v -> format.isWritable((HostName) v),
                written((sink, v) -> format.write(sink, (HostName) v)), format::readHostName);
    }

    private static Reader host(Reads reads) {
        HostFormat format = HostFormat.STANDARD;
        reads.format("format", format::readHost, format::readHost, format::readHost, format::tryReadHost,
                format::tryReadHost, format::tryReadHost, format::isValid, format::isValid, format::isValid);
        HostFormat own = HostFormat.builder().readRefusal((text, from, to, refusing, reason, index) ->
                new Answered(new Refused(reason.name(), index))).build();
        HostValue<Object> seen = HostValue.of(
                (text, from, to, idn) -> new Seen(nameValue(HostName.value().of(text, from, to, idn), true)),
                address -> new Seen(addressValue("ipv4", hex(address, 4))),
                (high, low) -> new Seen(addressValue("ipv6", hex(high, 8) + hex(low, 8))));
        reads.format("format own", t -> own.readValue(t, seen), (t, f, e) -> own.readValue(t, f, e, seen),
                (t, f, e) -> own.readValue(t, f, e, seen), t -> own.tryReadValue(t, seen),
                (t, f, e) -> own.tryReadValue(t, f, e, seen), (t, f, e) -> own.tryReadValue(t, f, e, seen),
                own::isValid, own::isValid, own::isValid);
        reads.string("format", format::readString, format::readString, format::readString, format::tryReadString,
                format::tryReadString, format::tryReadString, (sink, text) -> format.write(sink, (String) text));
        return new Reader(reads, HubVectorsTest::hostValue, v -> ((Host) v).text(),
                written((sink, v) -> format.write(sink, (Host) v)), v -> format.isWritable((Host) v),
                written((sink, v) -> format.write(sink, (Host) v)), format::readHost);
    }

    private static Reader mailbox(Case c, Reads reads) {
        MailboxFormat.Builder formats = MailboxFormat.builder()
                .allowDotAtomDomain(Boolean.TRUE.equals(c.option("allow_dot_atom_domain")))
                .allowInternationalized(Boolean.TRUE.equals(c.option("allow_internationalized")));
        if (c.option("min_length") != null) {
            formats.minLength(bound(c.option("min_length")));
        }
        if (c.option("max_length") != null) {
            formats.maxLength(bound(c.option("max_length")));
        }
        MailboxFormat format = formats.build();
        reads.format("format", format::readMailbox, format::readMailbox, format::readMailbox, format::tryReadMailbox,
                format::tryReadMailbox, format::tryReadMailbox, format::isValid, format::isValid, format::isValid);
        MailboxFormat own = formats.readRefusal(new MailboxFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, MailboxFormat format,
                    MailboxSyntaxException.Reason reason, int index) {
                return new Answered(new Refused(reason.name(), index));
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, MailboxFormat format,
                    MailboxConstraintException.Constraint constraint, long count, long bound) {
                return new Answered(new Constrained(constraint.name()));
            }
        }).build();
        MailboxValue<Object> seen = (text, from, to, at) -> new Seen(mailboxValue(Mailbox.value().of(text, from, to,
                at)));
        reads.format("format own", t -> own.readValue(t, seen), (t, f, e) -> own.readValue(t, f, e, seen),
                (t, f, e) -> own.readValue(t, f, e, seen), t -> own.tryReadValue(t, seen),
                (t, f, e) -> own.tryReadValue(t, f, e, seen), (t, f, e) -> own.tryReadValue(t, f, e, seen),
                own::isValid, own::isValid, own::isValid);
        reads.string("format", format::readString, format::readString, format::readString, format::tryReadString,
                format::tryReadString, format::tryReadString, (sink, text) -> format.write(sink, (String) text));
        // The suite states no written text of a mailbox, which is its text: the write rule holds it to its read.
        return new Reader(reads, v -> mailboxValue((Mailbox) v), null, null, v -> format.isWritable((Mailbox) v),
                written((sink, v) -> format.write(sink, (Mailbox) v)), format::readMailbox);
    }

    private static Object mailboxValue(Mailbox mailbox) {
        return Map.of("domain", mailbox.domain(), "local_part", mailbox.localPart());
    }

    /** A template is parsed once and expanded many times, so it has no read of octets. */
    private static Reader template(Case c, Reads reads) {
        UriTemplateFormat.Builder formats = UriTemplateFormat.builder();
        if (c.option("min_length") != null) {
            formats.minLength(bound(c.option("min_length")));
        }
        if (c.option("max_length") != null) {
            formats.maxLength(bound(c.option("max_length")));
        }
        if (c.option("max_level") != null) {
            formats.maxLevel(intBound(c.option("max_level")));
        }
        UriTemplateFormat format = formats.build();
        reads.format("format", format::readUriTemplate, format::readUriTemplate, null, format::tryReadUriTemplate,
                format::tryReadUriTemplate, null, format::isValid, format::isValid, null);
        UriTemplateFormat own = formats.readRefusal(new UriTemplateFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, UriTemplateFormat format,
                    UriTemplateSyntaxException.Reason reason, int index) {
                return new Answered(new Refused(reason.name(), index));
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, UriTemplateFormat format,
                    UriTemplateConstraintException.Constraint constraint, long count, long bound) {
                return new Answered(new Constrained(constraint.name()));
            }

            @Override
            public RuntimeException bound(CharSequence text, int from, int to, UriTemplateFormat format,
                    UriTemplateConstraintException.Constraint constraint, long level, long bound) {
                return new Answered(new Constrained(constraint.name()));
            }
        }).build();
        UriTemplateValue<Object> seen = (text, from, to, level) -> new Seen(Map.of("level", BigInteger.valueOf(level),
                "variables", UriTemplate.NEW.of(text, from, to, level).variables()));
        reads.format("format own", t -> own.readValue(t, seen), (t, f, e) -> own.readValue(t, f, e, seen), null,
                t -> own.tryReadValue(t, seen), (t, f, e) -> own.tryReadValue(t, f, e, seen), null, own::isValid,
                own::isValid, null);
        reads.string("format", format::readString, format::readString, null, format::tryReadString,
                format::tryReadString, null, (sink, text) -> format.write(sink, (String) text));
        // The suite states no written text of a template, which is its text: the write rule holds it to its read.
        return new Reader(reads, v -> Map.of("level", BigInteger.valueOf(((UriTemplate) v).level()), "variables",
                ((UriTemplate) v).variables()), null, null, v -> format.isWritable((UriTemplate) v),
                written((sink, v) -> format.write(sink, (UriTemplate) v)), format::readUriTemplate);
    }

    /**
     * An expansion case: its template read with no option and expanded through each of the port's three expansions
     * to text. The two that read the expansion as a reference are asked none: a case states the text alone, and
     * whether it is a reference is the caller's parser's to judge. The port's refusal carries its reason, which is held
     * to the case's; its index, into the template, no case states.
     */
    @SuppressWarnings("unchecked") // a case's value is the object the README gives the format, which the checker holds
    private static List<String> expansion(Case c) {
        Map<String, Object> value = (Map<String, Object>) c.value();
        UriTemplate template = UriTemplateFormat.STANDARD.readUriTemplate((String) value.get("template"));
        Map<String, UriTemplate.Value> variables = new HashMap<>();
        ((Map<String, Object>) value.get("variables")).forEach((name, v) -> variables.put(name, variable(v)));
        List<String> differences = new ArrayList<>();
        String before = "prefix:";
        Map<String, Supplier<String>> expansions = new LinkedHashMap<>();
        expansions.put("expand(Map)", () -> template.expand(variables));
        expansions.put("expand(Function)", () -> template.expand(variables::get));
        expansions.put("expand(Function, StringBuilder)", () -> {
            StringBuilder destination = new StringBuilder(before);
            try {
                template.expand(variables::get, destination);
            } catch (UriTemplateExpansionException e) {
                if (!destination.toString().equals(before)) {
                    differences.add("expand(Function, StringBuilder) refused and left " + destination);
                }
                throw e;
            }
            return destination.substring(before.length());
        });
        expansions.forEach((name, expand) -> {
            String written;
            try {
                written = expand.get();
            } catch (UriTemplateExpansionException e) {
                if (c.refused() == null || !e.reason().name().equals(c.refused().reason())) {
                    differences.add(name + " refused " + e.reason() + ", expected " + answer(c));
                }
                return;
            } catch (RuntimeException e) {
                differences.add(name + " raised " + e + ", expected " + answer(c));
                return;
            }
            if (c.refused() != null) {
                differences.add(name + " wrote " + HubSuite.describe(written) + ", expected " + answer(c));
            } else if (!written.equals(c.written())) {
                differences.add(HubSuite.differs(name, c.written(), written));
            }
        });
        return differences;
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

    private static Reader hostPort(Case c, Reads reads) {
        HostPortFormat.Builder formats = HostPortFormat.builder();
        if (c.option("allow_idn") != null) {
            formats.allowIdn((Boolean) c.option("allow_idn"));
        }
        if (c.option("allow_no_port") != null) {
            formats.allowNoPort((Boolean) c.option("allow_no_port"));
        }
        if (c.option("min_port") != null) {
            formats.minPort(intBound(c.option("min_port")));
        }
        if (c.option("max_port") != null) {
            formats.maxPort(intBound(c.option("max_port")));
        }
        HostPortFormat format = formats.build();
        reads.format("format", format::readHostPort, format::readHostPort, format::readHostPort,
                format::tryReadHostPort, format::tryReadHostPort, format::tryReadHostPort, format::isValid,
                format::isValid, format::isValid);
        HostPortFormat own = formats.readRefusal(new HostPortFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, HostPortFormat format,
                    HostPortSyntaxException.Reason reason, int index) {
                return new Answered(new Refused(reason.name(), index));
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, HostPortFormat format,
                    HostPortConstraintException.Constraint constraint) {
                return new Answered(new Constrained(constraint.name()));
            }

            @Override
            public RuntimeException bound(CharSequence text, int from, int to, HostPortFormat format,
                    HostPortConstraintException.Constraint constraint, int port, int bound) {
                return new Answered(new Constrained(constraint.name()));
            }
        }).build();
        reads.format("format own", t -> own.readValue(t, OWN_HOST_PORT_VALUE),
                (t, f, e) -> own.readValue(t, f, e, OWN_HOST_PORT_VALUE),
                (t, f, e) -> own.readValue(t, f, e, OWN_HOST_PORT_VALUE), t -> own.tryReadValue(t, OWN_HOST_PORT_VALUE),
                (t, f, e) -> own.tryReadValue(t, f, e, OWN_HOST_PORT_VALUE),
                (t, f, e) -> own.tryReadValue(t, f, e, OWN_HOST_PORT_VALUE), own::isValid, own::isValid, own::isValid);
        reads.string("format", format::readString, format::readString, format::readString, format::tryReadString,
                format::tryReadString, format::tryReadString, (sink, text) -> format.write(sink, (String) text));
        return new Reader(reads, v -> hostPortValue(hostValue(((HostPort) v).host()), ((HostPort) v).port().orElse(-1)),
                v -> ((HostPort) v).text(), written((sink, v) -> format.write(sink, (HostPort) v)),
                v -> format.isWritable((HostPort) v) && partsWritable(format, (HostPort) v),
                written((sink, v) -> format.write(sink, (HostPort) v)), format::readHostPort);
    }

    /** A host and port as the format's write by parts judges it, where its host is an address; a name has none. */
    private static boolean partsWritable(HostPortFormat format, HostPort hostPort) {
        int port = hostPort.port().orElse(-1);
        return switch (hostPort.host()) {
            case Host.Address(Inet4Address address) -> format.isWritable(bits(address), port);
            case Host.Address(Inet6Address address) -> format.isWritable(high(address), low(address), port);
            default -> true;
        };
    }

    private static Object hostPortValue(Object host, int port) {
        return port < 0 ? Map.of("host", host) : Map.of("host", host, "port", BigInteger.valueOf(port));
    }

    private static final HostPortValue<Object> OWN_HOST_PORT_VALUE = new HostPortValue<>() {
        @Override
        public Object name(CharSequence text, int from, int to, boolean idn, int port) {
            return new Seen(hostPortValue(nameValue(HostName.value().of(text, from, to, idn), true), port));
        }

        @Override
        public Object ipv4(int address, int port) {
            return new Seen(hostPortValue(addressValue("ipv4", hex(address, 4)), port));
        }

        @Override
        public Object ipv6(long high, long low, int port) {
            return new Seen(hostPortValue(addressValue("ipv6", hex(high, 8) + hex(low, 8)), port));
        }
    };

    @SuppressWarnings("unchecked") // the suite's schemes are an array of strings, which the checker holds it to
    private static Reader reference(Case c, Reads reads) {
        boolean uri = c.format().equals("uri-reference");
        Iri.Grammar grammar = uri ? Iri.Grammar.URI : Iri.Grammar.IRI;
        IriFormat.Builder formats = IriFormat.builder().grammar(grammar);
        if (c.option("min_length") != null) {
            formats.minLength(bound(c.option("min_length")));
        }
        if (c.option("max_length") != null) {
            formats.maxLength(bound(c.option("max_length")));
        }
        if (c.option("schemes") != null) {
            formats.schemes((List<String>) c.option("schemes"));
        }
        if (c.option("allow_relative") != null) {
            formats.allowRelative((Boolean) c.option("allow_relative"));
        }
        if (c.option("allow_fragment") != null) {
            formats.allowFragment((Boolean) c.option("allow_fragment"));
        }
        IriFormat format = formats.build();
        reads.format("format", format::readIri, format::readIri, format::readIri, format::tryReadIri,
                format::tryReadIri, format::tryReadIri, format::isValid, format::isValid, format::isValid);
        IriFormat own = formats.readRefusal(new IriFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, IriFormat format,
                    IriSyntaxException.Reason reason, int index) {
                return new Answered(new Refused(reason.name(), index));
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, IriFormat format,
                    IriConstraintException.Constraint constraint, long count, long bound) {
                return new Answered(new Constrained(constraint.name()));
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, IriFormat format,
                    IriConstraintException.Constraint constraint, int schemeEnd) {
                return new Answered(new Constrained(constraint.name()));
            }
        }).build();
        IriValue<Object> seen = (text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo, kind, portAt, pathFrom,
                queryAt, fragmentAt) -> new Seen(referenceValue(Iri.of(text, from, to, schemeEnd, userinfoEnd,
                hostFrom, hostTo, kind, portAt, pathFrom, queryAt, fragmentAt)));
        reads.format("format own", t -> own.readValue(t, seen), (t, f, e) -> own.readValue(t, f, e, seen),
                (t, f, e) -> own.readValue(t, f, e, seen), t -> own.tryReadValue(t, seen),
                (t, f, e) -> own.tryReadValue(t, f, e, seen), (t, f, e) -> own.tryReadValue(t, f, e, seen),
                own::isValid, own::isValid, own::isValid);
        reads.string("format", format::readString, format::readString, format::readString, format::tryReadString,
                format::tryReadString, format::tryReadString, (sink, text) -> format.write(sink, (String) text));
        // The suite states no written text of a reference, which is its text: the write rule holds it to its read.
        return new Reader(reads, v -> referenceValue((Iri) v), null, null, v -> format.isWritable((Iri) v),
                written((sink, v) -> format.write(sink, (Iri) v)), format::readIri);
    }

    private static Object referenceValue(Iri iri) {
        Map<String, Object> value = new LinkedHashMap<>();
        iri.scheme().ifPresent(s -> value.put("scheme", s));
        iri.authority().ifPresent(a -> {
            a.userinfo().ifPresent(u -> value.put("userinfo", u));
            value.put("host", a.host().text());
            value.put("host_kind", a.host().kind().name().toLowerCase(java.util.Locale.ROOT).replace('_', '-'));
            a.port().ifPresent(p -> value.put("port", p));
        });
        value.put("path", iri.path());
        iri.query().ifPresent(q -> value.put("query", q));
        iri.fragment().ifPresent(f -> value.put("fragment", f));
        value.put("relative", iri.isRelative());
        return value;
    }

    private static Object hostValue(Object host) {
        if (host instanceof HostName name) {
            return nameValue(name, true);
        }
        InetAddress address = ((Host.Address) host).address();
        return addressValue(address instanceof Inet4Address ? "ipv4" : "ipv6", hex(address.getAddress()));
    }

    private static Object addressValue(String kind, String octets) {
        return Map.of("kind", kind, "octets", octets);
    }

    private static Object nameValue(HostName name, boolean kind) {
        Map<String, Object> value = new HashMap<>(Map.of("ascii", name.ascii(), "unicode", name.unicode()));
        if (kind) {
            value.put("kind", "name");
        }
        return value;
    }

    private static String addressText(Object address) {
        return address instanceof Inet4Address v4 ? InternetAddress.text(v4) : InternetAddress.text((Inet6Address) address);
    }

    /** The text the format writes for a case's {@code value}. */
    @SuppressWarnings("unchecked") // a network's value is an object, which the checker holds the suite to
    private static String write(String format, Object value) {
        try {
            return switch (format) {
                case "ipv4" -> InternetAddress.text((Inet4Address) InetAddress.getByAddress(octets(value)));
                case "ipv6" -> InternetAddress.text(Inet6Address.getByAddress(null, octets(value), -1));
                case "cidr4", "cidr6" -> {
                    Map<String, Object> network = (Map<String, Object>) value;
                    byte[] prefix = octets(network.get("address"));
                    int length = HubSuite.integer(network.get("prefix_length"));
                    yield format.equals("cidr4") ? new CidrInet4Network(prefix, length).text()
                            : new CidrInet6Network(prefix, length).text();
                }
                case "eui48", "eui64" -> eui(octets(value));
                default -> throw new IllegalStateException("the format " + format + " writes no value");
            };
        } catch (UnknownHostException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * A value case's text as the format writes it, into a sink and, where the format writes octets, into a
     * {@code byte[]} too, whose two texts must agree.
     */
    @SuppressWarnings("unchecked")
    private static String formatWrite(String format, Object value) {
        StringBuilder sink = new StringBuilder();
        switch (format) {
            case "eui48", "eui64" -> {
                byte[] octets = octets(value);
                MacAddressFormat eui = MacAddressFormat.builder().width(octets.length == 6
                        ? MacAddressFormat.Width.EUI_48 : MacAddressFormat.Width.EUI_64).build();
                eui.write(sink, octets);
                byte[] text = new byte[2 + octets.length * 3];
                int end = eui.write(text, 2, new BigInteger(1, octets).longValue());
                String inOctets = new String(text, 2, end - 2, StandardCharsets.US_ASCII);
                return inOctets.equals(sink.toString()) ? inOctets : "the octets " + inOctets + " and " + sink;
            }
            case "ipv4" -> {
                byte[] octets = octets(value);
                Inet4AddressFormat.STANDARD.write(sink, (int) new BigInteger(1, octets).longValue());
                byte[] text = new byte[2 + 15];
                int end = Inet4AddressFormat.STANDARD.write(text, 2, (int) new BigInteger(1, octets).longValue());
                return agreed(sink, text, end);
            }
            case "ipv6" -> {
                byte[] octets = octets(value);
                long high = new BigInteger(1, octets).shiftRight(64).longValue();
                long low = new BigInteger(1, octets).longValue();
                Inet6AddressFormat.STANDARD.write(sink, high, low);
                byte[] text = new byte[2 + 45];
                int end = Inet6AddressFormat.STANDARD.write(text, 2, high, low);
                return agreed(sink, text, end);
            }
            case "cidr4", "cidr6" -> {
                // The suite's cidr4 and cidr6 write a network of host bits set too, which a format refuses as the
                // read of its text refuses, and writes the rest.
                Map<String, Object> network = (Map<String, Object>) value;
                byte[] prefix = octets(network.get("address"));
                int length = HubSuite.integer(network.get("prefix_length"));
                long high = prefix.length == 4 ? 0 : new BigInteger(1, prefix).shiftRight(64).longValue();
                long low = new BigInteger(1, prefix).longValue();
                byte[] text = new byte[2 + 49];
                try {
                    if (prefix.length == 4) {
                        CidrInet4NetworkFormat.STANDARD.write(sink, (int) low, length);
                        return agreed(sink, text, CidrInet4NetworkFormat.STANDARD.write(text, 2, (int) low, length));
                    }
                    CidrInet6NetworkFormat.STANDARD.write(sink, high, low, length);
                    return agreed(sink, text, CidrInet6NetworkFormat.STANDARD.write(text, 2, high, low, length));
                } catch (CidrConstraintException e) {
                    boolean zero = CidrNetwork.of(prefix, length).hostBitsAreZero();
                    return !zero && e.constraint() == CidrConstraintException.Constraint.ZERO_HOST_BITS
                            && sink.isEmpty() ? write(format, value) : "refused " + e.constraint();
                }
            }
            default -> {
                return write(format, value);
            }
        }
    }

    /** The text written into a sink, where the text written into octets from 2 to {@code end} is the same. */
    private static String agreed(StringBuilder sink, byte[] text, int end) {
        String inOctets = new String(text, 2, end - 2, StandardCharsets.US_ASCII);
        return inOctets.equals(sink.toString()) ? inOctets : "the octets " + inOctets + " and " + sink;
    }

    private static byte[] octets(Object hex) {
        return HexFormat.of().parseHex((String) hex);
    }

    private static String hex(byte[] octets) {
        return HexFormat.of().formatHex(octets);
    }

    /** The low {@code octets} octets of {@code bits}, which an address's functions are handed as a number. */
    private static String hex(long bits, int octets) {
        return HexFormat.of().toHexDigits(bits, octets * 2);
    }
}
