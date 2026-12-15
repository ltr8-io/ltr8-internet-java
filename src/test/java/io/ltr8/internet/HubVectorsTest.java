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
import java.util.function.Supplier;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * The hub's conformance suite, every case judged through each entry point the port has that reads its format:
 *
 * <ul>
 *   <li>the static reads and the parser's, of the case's options and, where it sets none, of the constant parser:
 *       {@code parse}, {@code tryParse} and {@code isValid}, of a {@code String}, of another {@link CharSequence} and
 *       of a range of a larger text;</li>
 *   <li>the {@code parse} that takes the caller's functions, and the reader they are bound to, each of those and of a
 *       {@code byte[]}, whole and over a range: once with functions that build the value and the format's
 *       {@code throwing()}, and once with functions that answer what they are handed and throw nothing.</li>
 * </ul>
 *
 * <p>What an entry point cannot be asked is said where its format is read: {@link Reads} for octets, and
 * {@link #host}, {@link #reference}, {@link #template}, {@link #network}, {@link #punycode} and {@link #expansion}. A
 * constraint is the option's name upper-cased, as the port's constants name it.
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
        Set<String> limits = options.contains("max_length") ? Set.of("max_length") : Set.of();
        return new Format(options, indexed, constraints, limits);
    }

    /** What the suite holds at {@code SUITE_PIN}: every case, and those of octets that are no UTF-8. */
    private static final List<Integer> COUNTS = List.of(8602, 1511);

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

    /** The entry points of one case's format, and how its value is seen, written and judged by the options. */
    private record Reader(Reads reads, Function<Object, Object> value, Function<Object, String> writer,
            Function<Object, Optional<? extends Enum<?>>> violation) {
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

        /** The three reads of a type or a parser, its ranged forms null where it has none. */
        void three(String name, Whole parse, Ranged parseRange, Whole tryParse, Ranged tryRange, Whole isValid,
                Ranged isValidRange) {
            characters(parses, name + " parse", parse, parseRange);
            characters(tries, name + " tryParse", tryParse, tryRange);
            characters(tests, name + " isValid", isValid, isValidRange);
        }

        /** The {@code parse} that takes two functions, or a reader's {@code read} with the two bound to it. */
        void functions(String name, Whole read, Ranged range, RangedOctets octetRange) {
            characters(parses, name, read, range);
            if (octets != null) {
                parses.add(new Read(name + " of octets", () -> octetRange.read(octets, 0, octets.length),
                        ofOctet));
                parses.add(new Read(name + " of octets, ranged",
                        () -> octetRange.read(octetBuffer, octetsFrom, octetsFrom + octets.length),
                        i -> ofOctet.applyAsInt(i - octetsFrom)));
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
            return differences;
        }
        // A case refusing its options has no text, and its reader is built only to be refused.
        String text = c.input() == null ? "" : c.input();
        Reader reader;
        try {
            reader = reader(c, c.octets() == null ? new Reads(text) : new Reads(c.octets()));
        } catch (IllegalArgumentException e) {
            return c.refused() != null && c.refused().options() ? List.of()
                    : List.of("building the parser was refused: " + e.getMessage());
        } catch (UnsupportedOperationException e) {
            return List.of(e.getMessage());
        }
        if (c.refused() != null && c.refused().options()) {
            return List.of("the parser was built, and the case refuses its options");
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
            } else if (accepts && !Objects.equals(reader.value().apply(answered.get()), c.accepted())) {
                differences.add(HubSuite.differs(quiet.name() + " read", c.accepted(),
                        reader.value().apply(answered.get())));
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
        if (read != null && reader.violation() != null) {
            Optional<String> broken = reader.violation().apply(read).map(Enum::name);
            String expected = c.refused() == null ? null : constant(c.refused().constraint());
            if (!Objects.equals(broken.orElse(null), expected)) {
                differences.add(HubSuite.differs("violation", expected, broken));
            }
        }
        if (read != null && accepts && reader.writer() != null) {
            String written = reader.writer().apply(read);
            if (!written.equals(c.written())) {
                differences.add(HubSuite.differs("text", c.written(), written));
            }
        }
        return differences;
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
            default -> null;
        };
    }

    /**
     * The value a text refused by an option names, read with none, for {@code violation()} to judge: a refusal holds
     * nothing of the text, and so not the value either.
     */
    private static Object unconstrained(Case c, String text) {
        return switch (c.format()) {
            case "ipv4" -> InternetAddress.parseIpv4(text);
            case "ipv6" -> InternetAddress.parseIpv6(text);
            case "cidr4", "cidr4-network" -> CidrNetworkParser.WELL_FORMED_IPV4.parse(text);
            case "cidr6", "cidr6-network" -> CidrNetworkParser.WELL_FORMED_IPV6.parse(text);
            case "host-name" -> HostName.parse(text);
            case "uri-template" -> UriTemplate.parse(text);
            case "host-port" -> HostPort.parse(text);
            case "uri-reference" -> Iri.parse(text, Iri.Grammar.URI);
            case "iri-reference" -> Iri.parse(text, Iri.Grammar.IRI);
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
            case "cidr4-network", "cidr6-network" -> networkParser(c, reads);
            case "eui48", "eui64" -> eui(c, reads);
            case "host-name" -> hostName(c, reads);
            case "host" -> host(reads);
            case "mailbox" -> mailbox(c, reads);
            case "uri-template" -> template(c, reads);
            case "host-port" -> hostPort(c, reads);
            default -> reference(c, reads);
        };
    }

    /** The parser of the case's options, and the port's constant beside it where the case sets none. */
    private static <P> Map<String, P> parsers(Case c, P built, String name, P constant) {
        Map<String, P> parsers = new LinkedHashMap<>(Map.of("parser", built));
        if (c.options() == null) {
            parsers.put(name, constant);
        }
        return parsers;
    }

    @SuppressWarnings({"unchecked", "rawtypes"}) // a network of the other family is passed, for build() to refuse
    private static Reader address(Case c, Reads reads) {
        boolean four = c.format().equals("ipv4");
        InternetAddressParser.Builder builder = four ? InternetAddress.ipv4Parser() : InternetAddress.ipv6Parser();
        if (c.option("within") != null) {
            builder.within(networks(c.option("within")));
        }
        if (c.option("excluding") != null) {
            builder.excluding(networks(c.option("excluding")));
        }
        InternetAddressParser<InetAddress, ?> built = builder.build();
        parsers(c, built, four ? "IPV4" : "IPV6", four ? InternetAddressParser.IPV4 : InternetAddressParser.IPV6)
                .forEach((name, parser) -> {
                    reads.three(name, parser::parse, parser::parse, parser::tryParse, parser::tryParse,
                            parser::isValid, parser::isValid);
                    if (four) {
                        functions(reads, name, parser, InternetAddress::inet4Address, Inet4AddressRefusal.throwing());
                        functions(reads, name + " own", parser, address -> new Seen(hex(address, 4)), OWN_IPV4);
                    } else {
                        functions(reads, name, parser, InternetAddress::inet6Address, Inet6AddressRefusal.throwing());
                        functions(reads, name + " own", parser,
                                (high, low) -> new Seen(hex(high, 8) + hex(low, 8)), OWN_IPV6);
                    }
                });
        if (c.options() == null && four) {
            reads.three("InternetAddress IPv4", InternetAddress::parseIpv4, InternetAddress::parseIpv4,
                    InternetAddress::tryParseIpv4, InternetAddress::tryParseIpv4, InternetAddress::isIpv4,
                    InternetAddress::isIpv4);
        } else if (c.options() == null) {
            reads.three("InternetAddress IPv6", InternetAddress::parseIpv6, InternetAddress::parseIpv6,
                    InternetAddress::tryParseIpv6, InternetAddress::tryParseIpv6, InternetAddress::isIpv6,
                    InternetAddress::isIpv6);
        }
        return new Reader(reads, v -> hex(((InetAddress) v).getAddress()), HubVectorsTest::addressText,
                v -> built.violation((InetAddress) v));
    }

    private static final Inet4AddressRefusal<Object> OWN_IPV4 = new Inet4AddressRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, InternetAddressSyntaxException.Reason reason,
                int index) {
            return new Refused(reason.name(), index);
        }

        @Override
        public Object constraint(CharSequence text, int from, int to,
                InternetAddressConstraintException.Constraint constraint, int address) {
            return new Constrained(constraint.name());
        }
    };

    private static final Inet6AddressRefusal<Object> OWN_IPV6 = new Inet6AddressRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, InternetAddressSyntaxException.Reason reason,
                int index) {
            return new Refused(reason.name(), index);
        }

        @Override
        public Object constraint(CharSequence text, int from, int to,
                InternetAddressConstraintException.Constraint constraint, long high, long low) {
            return new Constrained(constraint.name());
        }
    };

    private static <T> void functions(Reads reads, String name, InternetAddressParser<?, ?> parser,
            Inet4AddressValue<T> value, Inet4AddressRefusal<T> refusal) {
        reads.functions(name + " parse(value, refusal)", t -> parser.parse(t, value, refusal),
                (t, from, to) -> parser.parse(t, from, to, value, refusal),
                (t, from, to) -> parser.parse(t, from, to, value, refusal));
        InternetAddressReader<T> reader = parser.reader(value, refusal);
        reads.functions(name + " reader", reader::read, reader::read, reader::read);
    }

    private static <T> void functions(Reads reads, String name, InternetAddressParser<?, ?> parser,
            Inet6AddressValue<T> value, Inet6AddressRefusal<T> refusal) {
        reads.functions(name + " parse(value, refusal)", t -> parser.parse(t, value, refusal),
                (t, from, to) -> parser.parse(t, from, to, value, refusal),
                (t, from, to) -> parser.parse(t, from, to, value, refusal));
        InternetAddressReader<T> reader = parser.reader(value, refusal);
        reads.functions(name + " reader", reader::read, reader::read, reader::read);
    }

    private static Object networkValue(Object network) {
        CidrNetwork n = (CidrNetwork) network;
        return networkValue(hex(n.prefix()), n.prefixLength());
    }

    private static Object networkValue(String address, int prefixLength) {
        return Map.of("address", address, "prefix_length", BigInteger.valueOf(prefixLength));
    }

    /**
     * A network's text with host bits admitted, which the value types' statics read. {@link CidrNetworkParser}, which
     * alone takes octets and the caller's functions, holds every network to zero host bits as well, and is asked the
     * formats that state that rule ({@link #networkParser}). It is asked octets that are no UTF-8 here too: they are no
     * network's text, whatever its bits.
     */
    private static Reader network(Case c, Reads reads) {
        if (c.octets() != null) {
            return networkParser(c, reads);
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
        return new Reader(reads, HubVectorsTest::networkValue, v -> ((CidrNetwork) v).text(), null);
    }

    @SuppressWarnings({"unchecked", "rawtypes"}) // as address(): a network of the other family is build()'s to refuse
    private static Reader networkParser(Case c, Reads reads) {
        boolean four = c.format().startsWith("cidr4");
        CidrNetworkParser.Builder builder = four ? CidrInet4Network.parser() : CidrInet6Network.parser();
        if (c.option("min_prefix") != null) {
            builder.minPrefix(bound(c.option("min_prefix")));
        }
        if (c.option("max_prefix") != null) {
            builder.maxPrefix(bound(c.option("max_prefix")));
        }
        if (c.option("within") != null) {
            builder.within(networks(c.option("within")));
        }
        if (c.option("excluding") != null) {
            builder.excluding(networks(c.option("excluding")));
        }
        CidrNetworkParser<CidrNetwork> built = builder.build();
        parsers(c, built, four ? "IPV4" : "IPV6", four ? CidrNetworkParser.IPV4 : CidrNetworkParser.IPV6)
                .forEach((name, parser) -> {
                    reads.three(name, parser::parse, parser::parse, parser::tryParse, parser::tryParse,
                            parser::isValid, parser::isValid);
                    if (four) {
                        functions(reads, name, parser, CidrInet4Network::of, CidrInet4NetworkRefusal.throwing());
                        functions(reads, name + " own", parser, (address, prefixLength) ->
                                new Seen(networkValue(hex(address, 4), prefixLength)), OWN_CIDR4);
                    } else {
                        functions(reads, name, parser, CidrInet6Network::of, CidrInet6NetworkRefusal.throwing());
                        functions(reads, name + " own", parser, (high, low, prefixLength) ->
                                new Seen(networkValue(hex(high, 8) + hex(low, 8), prefixLength)), OWN_CIDR6);
                    }
                });
        return new Reader(reads, HubVectorsTest::networkValue, v -> ((CidrNetwork) v).text(),
                v -> built.violation((CidrNetwork) v));
    }

    private static final CidrInet4NetworkRefusal<Object> OWN_CIDR4 = new CidrInet4NetworkRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, CidrSyntaxException.Reason reason, int index) {
            return new Refused(reason.name(), index);
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, CidrConstraintException.Constraint constraint,
                int address, int prefixLength) {
            return new Constrained(constraint.name());
        }
    };

    private static final CidrInet6NetworkRefusal<Object> OWN_CIDR6 = new CidrInet6NetworkRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, CidrSyntaxException.Reason reason, int index) {
            return new Refused(reason.name(), index);
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, CidrConstraintException.Constraint constraint,
                long high, long low, int prefixLength) {
            return new Constrained(constraint.name());
        }
    };

    private static <T> void functions(Reads reads, String name, CidrNetworkParser<?> parser,
            CidrInet4NetworkValue<T> value, CidrInet4NetworkRefusal<T> refusal) {
        reads.functions(name + " parse(value, refusal)", t -> parser.parse(t, value, refusal),
                (t, from, to) -> parser.parse(t, from, to, value, refusal),
                (t, from, to) -> parser.parse(t, from, to, value, refusal));
        CidrNetworkReader<T> reader = parser.reader(value, refusal);
        reads.functions(name + " reader", reader::read, reader::read, reader::read);
    }

    private static <T> void functions(Reads reads, String name, CidrNetworkParser<?> parser,
            CidrInet6NetworkValue<T> value, CidrInet6NetworkRefusal<T> refusal) {
        reads.functions(name + " parse(value, refusal)", t -> parser.parse(t, value, refusal),
                (t, from, to) -> parser.parse(t, from, to, value, refusal),
                (t, from, to) -> parser.parse(t, from, to, value, refusal));
        CidrNetworkReader<T> reader = parser.reader(value, refusal);
        reads.functions(name + " reader", reader::read, reader::read, reader::read);
    }

    /** A bound the suite gives may be beyond an {@code int}; any such is outside the range every option admits. */
    private static int bound(Object bound) {
        long value = HubSuite.longValue(bound);
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, value));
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
        MacAddressRefusal<Object> own = (text, from, to, bits, reason, index) -> new Refused(reason.name(), index);
        if (c.format().equals("eui48")) {
            reads.three("EUI-48", MacAddress::parseEui48, MacAddress::parseEui48, MacAddress::tryParseEui48,
                    MacAddress::tryParseEui48, MacAddress::isEui48, MacAddress::isEui48);
            eui48(reads, "EUI-48", address -> octets(hex(address, 6)), MacAddressRefusal.throwing());
            eui48(reads, "EUI-48 own", address -> new Seen(hex(address, 6)), own);
        } else {
            reads.three("EUI-64", MacAddress::parseEui64, MacAddress::parseEui64, MacAddress::tryParseEui64,
                    MacAddress::tryParseEui64, MacAddress::isEui64, MacAddress::isEui64);
            eui64(reads, "EUI-64", address -> octets(hex(address, 8)), MacAddressRefusal.throwing());
            eui64(reads, "EUI-64 own", address -> new Seen(hex(address, 8)), own);
        }
        return new Reader(reads, v -> hex((byte[]) v), v -> eui((byte[]) v), null);
    }

    private static <T> void eui48(Reads reads, String name, MacAddressValue<T> value, MacAddressRefusal<T> refusal) {
        reads.functions(name + " parse(value, refusal)", t -> MacAddress.parseEui48(t, value, refusal),
                (t, from, to) -> MacAddress.parseEui48(t, from, to, value, refusal),
                (t, from, to) -> MacAddress.parseEui48(t, from, to, value, refusal));
        MacAddressReader<T> reader = MacAddress.eui48Reader(value, refusal);
        reads.functions(name + " reader", reader::read, reader::read, reader::read);
    }

    private static <T> void eui64(Reads reads, String name, MacAddressValue<T> value, MacAddressRefusal<T> refusal) {
        reads.functions(name + " parse(value, refusal)", t -> MacAddress.parseEui64(t, value, refusal),
                (t, from, to) -> MacAddress.parseEui64(t, from, to, value, refusal),
                (t, from, to) -> MacAddress.parseEui64(t, from, to, value, refusal));
        MacAddressReader<T> reader = MacAddress.eui64Reader(value, refusal);
        reads.functions(name + " reader", reader::read, reader::read, reader::read);
    }

    /** An EUI as {@code writeEui48} or {@code writeEui64} writes it, by its length; the octets are the address's. */
    private static String eui(byte[] octets) {
        long address = new BigInteger(1, octets).longValue();
        byte[] text = new byte[octets.length * 3 - 1];
        int end = octets.length == 6 ? MacAddress.writeEui48(address, text, 0) : MacAddress.writeEui64(address, text, 0);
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
        HostNameParser.Builder builder = HostName.parser();
        if (c.option("allow_idn") != null) {
            builder.allowIdn((Boolean) c.option("allow_idn"));
        }
        HostNameParser built = builder.build();
        parsers(c, built, "ANY", HostNameParser.ANY).forEach((name, parser) -> {
            reads.three(name, parser::parse, parser::parse, parser::tryParse, parser::tryParse, parser::isValid,
                    parser::isValid);
            functions(reads, name, parser, HostName.value(), HostNameRefusal.throwing());
            functions(reads, name + " own", parser, (text, from, to, idn) ->
                    new Seen(nameValue(HostName.value().of(text, from, to, idn), false)), OWN_NAME);
        });
        if (c.options() == null) {
            reads.three("HostName", HostName::parse, HostName::parse, HostName::tryParse, HostName::tryParse,
                    HostName::isValid, HostName::isValid);
        }
        return new Reader(reads, v -> nameValue((HostName) v, false), v -> ((HostName) v).text(),
                v -> built.violation((HostName) v));
    }

    private static final HostNameRefusal<Object> OWN_NAME = new HostNameRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, HostSyntaxException.Reason reason, int index) {
            return new Refused(reason.name(), index);
        }

        @Override
        public Object constraint(CharSequence text, int from, int to,
                HostNameConstraintException.Constraint constraint) {
            return new Constrained(constraint.name());
        }
    };

    private static <T> void functions(Reads reads, String name, HostNameParser parser, HostNameValue<T> value,
            HostNameRefusal<T> refusal) {
        reads.functions(name + " parse(value, refusal)", t -> parser.parse(t, value, refusal),
                (t, from, to) -> parser.parse(t, from, to, value, refusal),
                (t, from, to) -> parser.parse(t, from, to, value, refusal));
        HostNameReader<T> reader = parser.reader(value, refusal);
        reads.functions(name + " reader", reader::read, reader::read, reader::read);
    }

    /** {@link Host}'s three reads take a text whole: a range of one is read through the caller's functions alone. */
    private static Reader host(Reads reads) {
        reads.three("Host", Host::parse, null, Host::tryParse, null, Host::isValid, null);
        functions(reads, "Host", HostValue.<Host>of(HostName.value(),
                address -> new Host.Address(InternetAddress.inet4Address(address)),
                (high, low) -> new Host.Address(InternetAddress.inet6Address(high, low))), HostRefusal.throwing());
        functions(reads, "Host own", HostValue.<Object>of(
                (text, from, to, idn) -> new Seen(nameValue(HostName.value().of(text, from, to, idn), true)),
                address -> new Seen(addressValue("ipv4", hex(address, 4))),
                (high, low) -> new Seen(addressValue("ipv6", hex(high, 8) + hex(low, 8)))),
                (text, from, to, reason, index) -> new Refused(reason.name(), index));
        return new Reader(reads, HubVectorsTest::hostValue, v -> ((Host) v).text(), null);
    }

    private static <T> void functions(Reads reads, String name, HostValue<T> value, HostRefusal<T> refusal) {
        reads.functions(name + " parse(value, refusal)", t -> Host.parse(t, value, refusal),
                (t, from, to) -> Host.parse(t, from, to, value, refusal),
                (t, from, to) -> Host.parse(t, from, to, value, refusal));
        HostReader<T> reader = Host.reader(value, refusal);
        reads.functions(name + " reader", reader::read, reader::read, reader::read);
    }

    private static Reader mailbox(Case c, Reads reads) {
        MailboxParser.Builder builder = Mailbox.parser()
                .allowDotAtomDomain(Boolean.TRUE.equals(c.option("allow_dot_atom_domain")))
                .allowInternationalized(Boolean.TRUE.equals(c.option("allow_internationalized")));
        if (c.option("min_length") != null) {
            builder.minLength(bound(c.option("min_length")));
        }
        if (c.option("max_length") != null) {
            builder.maxLength(bound(c.option("max_length")));
        }
        MailboxParser built = builder.build();
        parsers(c, built, "SMTP", MailboxParser.SMTP).forEach((name, parser) -> {
            reads.three(name, parser::parse, parser::parse, parser::tryParse, parser::tryParse, parser::isValid,
                    parser::isValid);
            functions(reads, name, parser, Mailbox.value(), MailboxRefusal.throwing());
            functions(reads, name + " own", parser,
                    (text, from, to, at) -> new Seen(mailboxValue(Mailbox.value().of(text, from, to, at))), OWN_MAILBOX);
        });
        if (c.options() == null) {
            reads.three("Mailbox", Mailbox::parse, Mailbox::parse, Mailbox::tryParse, Mailbox::tryParse,
                    Mailbox::isValid, Mailbox::isValid);
        }
        return new Reader(reads, v -> mailboxValue((Mailbox) v), null, null);
    }

    private static final MailboxRefusal<Object> OWN_MAILBOX = new MailboxRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, MailboxSyntaxException.Reason reason, int index) {
            return new Refused(reason.name(), index);
        }

        @Override
        public Object length(CharSequence text, int from, int to, MailboxConstraintException.Constraint constraint,
                int limit) {
            return new Constrained(constraint.name());
        }
    };

    private static Object mailboxValue(Mailbox mailbox) {
        return Map.of("domain", mailbox.domain(), "local_part", mailbox.localPart());
    }

    private static <T> void functions(Reads reads, String name, MailboxParser parser, MailboxValue<T> value,
            MailboxRefusal<T> refusal) {
        reads.functions(name + " parse(value, refusal)", t -> parser.parse(t, value, refusal),
                (t, from, to) -> parser.parse(t, from, to, value, refusal),
                (t, from, to) -> parser.parse(t, from, to, value, refusal));
        MailboxReader<T> reader = parser.reader(value, refusal);
        reads.functions(name + " reader", reader::read, reader::read, reader::read);
    }

    /** A template is parsed once and expanded many times, so it has no read of octets and takes no functions. */
    private static Reader template(Case c, Reads reads) {
        UriTemplateParser.Builder builder = UriTemplate.parser();
        if (c.option("min_length") != null) {
            builder.minLength(bound(c.option("min_length")));
        }
        if (c.option("max_length") != null) {
            builder.maxLength(bound(c.option("max_length")));
        }
        if (c.option("max_level") != null) {
            builder.maxLevel(bound(c.option("max_level")));
        }
        UriTemplateParser built = builder.build();
        parsers(c, built, "ANY", UriTemplateParser.ANY).forEach((name, parser) -> reads.three(name, parser::parse,
                parser::parse, parser::tryParse, parser::tryParse, parser::isValid, parser::isValid));
        if (c.options() == null) {
            reads.three("UriTemplate", UriTemplate::parse, UriTemplate::parse, UriTemplate::tryParse,
                    UriTemplate::tryParse, UriTemplate::isValid, UriTemplate::isValid);
        }
        return new Reader(reads, v -> Map.of("level", BigInteger.valueOf(((UriTemplate) v).level()), "variables",
                ((UriTemplate) v).variables()), null, v -> built.violation((UriTemplate) v));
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
        UriTemplate template = UriTemplate.parse((String) value.get("template"));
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
        HostPortParser.Builder builder = HostPort.parser();
        if (c.option("allow_idn") != null) {
            builder.allowIdn((Boolean) c.option("allow_idn"));
        }
        if (c.option("allow_no_port") != null) {
            builder.allowNoPort((Boolean) c.option("allow_no_port"));
        }
        if (c.option("min_port") != null) {
            builder.minPort(bound(c.option("min_port")));
        }
        if (c.option("max_port") != null) {
            builder.maxPort(bound(c.option("max_port")));
        }
        HostPortParser built = builder.build();
        parsers(c, built, "ANY", HostPortParser.ANY).forEach((name, parser) -> {
            reads.three(name, parser::parse, parser::parse, parser::tryParse, parser::tryParse, parser::isValid,
                    parser::isValid);
            functions(reads, name, parser, HostPort.value(), HostPortRefusal.throwing());
            functions(reads, name + " own", parser, OWN_HOST_PORT_VALUE, OWN_HOST_PORT);
        });
        if (c.options() == null) {
            reads.three("HostPort", HostPort::parse, HostPort::parse, HostPort::tryParse, HostPort::tryParse,
                    HostPort::isValid, HostPort::isValid);
        }
        return new Reader(reads, v -> hostPortValue(hostValue(((HostPort) v).host()), ((HostPort) v).port().orElse(-1)),
                v -> ((HostPort) v).text(), v -> built.violation((HostPort) v));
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

    private static final HostPortRefusal<Object> OWN_HOST_PORT = new HostPortRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, HostPortSyntaxException.Reason reason, int index) {
            return new Refused(reason.name(), index);
        }

        @Override
        public Object constraint(CharSequence text, int from, int to,
                HostPortConstraintException.Constraint constraint) {
            return new Constrained(constraint.name());
        }
    };

    private static <T> void functions(Reads reads, String name, HostPortParser parser, HostPortValue<T> value,
            HostPortRefusal<T> refusal) {
        reads.functions(name + " parse(value, refusal)", t -> parser.parse(t, value, refusal),
                (t, from, to) -> parser.parse(t, from, to, value, refusal),
                (t, from, to) -> parser.parse(t, from, to, value, refusal));
        HostPortReader<T> reader = parser.reader(value, refusal);
        reads.functions(name + " reader", reader::read, reader::read, reader::read);
    }

    /** {@link Iri}'s three reads take a text whole: a range of one is read through an {@link IriReferenceParser}. */
    @SuppressWarnings("unchecked") // the suite's schemes are an array of strings, which the checker holds it to
    private static Reader reference(Case c, Reads reads) {
        boolean uri = c.format().equals("uri-reference");
        Iri.Grammar grammar = uri ? Iri.Grammar.URI : Iri.Grammar.IRI;
        IriReferenceParser.Builder builder = uri ? Iri.uriParser() : Iri.iriParser();
        if (c.option("min_length") != null) {
            builder.minLength(bound(c.option("min_length")));
        }
        if (c.option("max_length") != null) {
            builder.maxLength(bound(c.option("max_length")));
        }
        if (c.option("schemes") != null) {
            builder.schemes((List<String>) c.option("schemes"));
        }
        if (c.option("allow_relative") != null) {
            builder.allowRelative((Boolean) c.option("allow_relative"));
        }
        if (c.option("allow_fragment") != null) {
            builder.allowFragment((Boolean) c.option("allow_fragment"));
        }
        IriReferenceParser built = builder.build();
        parsers(c, built, uri ? "URI_REFERENCE" : "IRI_REFERENCE",
                uri ? IriReferenceParser.URI_REFERENCE : IriReferenceParser.IRI_REFERENCE).forEach((name, parser) -> {
                    reads.three(name, parser::parse, parser::parse, parser::tryParse, parser::tryParse,
                            parser::isValid, parser::isValid);
                    functions(reads, name, parser, Iri::of, IriRefusal.throwing(grammar));
                    functions(reads, name + " own", parser, (text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo,
                            kind, portAt, pathFrom, queryAt, fragmentAt) -> new Seen(referenceValue(Iri.of(text, from,
                                    to, schemeEnd, userinfoEnd, hostFrom, hostTo, kind, portAt, pathFrom, queryAt,
                                    fragmentAt))), OWN_REFERENCE);
                });
        if (c.options() == null) {
            reads.three("Iri", t -> Iri.parse(t, grammar), null, t -> Iri.tryParse(t, grammar), null,
                    t -> Iri.isValid(t, grammar), null);
        }
        return new Reader(reads, v -> referenceValue((Iri) v), null, v -> built.violation((Iri) v));
    }

    private static final IriRefusal<Object> OWN_REFERENCE = new IriRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, IriSyntaxException.Reason reason, int index) {
            return new Refused(reason.name(), index);
        }

        @Override
        public Object length(CharSequence text, int from, int to, IriConstraintException.Constraint constraint,
                int limit) {
            return new Constrained(constraint.name());
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, IriConstraintException.Constraint constraint,
                int schemeEnd) {
            return new Constrained(constraint.name());
        }
    };

    private static <T> void functions(Reads reads, String name, IriReferenceParser parser, IriValue<T> value,
            IriRefusal<T> refusal) {
        reads.functions(name + " parse(value, refusal)", t -> parser.parse(t, value, refusal),
                (t, from, to) -> parser.parse(t, from, to, value, refusal),
                (t, from, to) -> parser.parse(t, from, to, value, refusal));
        IriReader<T> reader = parser.reader(value, refusal);
        reads.functions(name + " reader", reader::read, reader::read, reader::read);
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
