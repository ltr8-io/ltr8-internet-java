package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.CharBuffer;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Every read entry point over a {@link CharSequence} that is not a {@code String}, and every ranged form over a
 * range of a larger buffer: the same outcome as the {@code String}, a refusal's index into the caller's buffer, and
 * no copy and no read outside the range on the paths that need neither.
 */
class CharSequenceInputTest {

    enum Kind { READ, TRY, TEST }

    interface Whole {
        Object apply(CharSequence text);
    }

    interface Ranged {
        Object apply(CharSequence text, int from, int to);
    }

    /** One entry point, the texts it is run over, and its ranged form where it has one. */
    record Entry(String name, Kind kind, List<String> texts, Whole whole, Ranged ranged) {
        @Override
        public String toString() {
            return name;
        }
    }

    /** What a call came to, with a refusal's index and message, so that two calls compare whole. */
    record Outcome(Object value, Class<?> refusal, Object reason, int index, String message, Outcome cause) {

        Outcome shifted(int by) {
            if (refusal == null || index < 0) {
                return this;
            }
            return new Outcome(null, refusal, reason, index + by,
                    message.replace("at index " + index, "at index " + (index + by)),
                    cause == null ? null : cause.shifted(by));
        }
    }

    private static final List<String> IPV4 = List.of("192.0.2.1", "0.0.0.0", "255.255.255.255", "10.1.2.3", "",
            "1.2.3", "01.2.3.4", "256.1.1.1", "1.2.3.4.5", "1.2.3.4/", "a.b.c.d", "1.2.3.4 ", "\u0661.2.3.4",
            "192.0.2.200", "198.51.100.1");

    private static final List<String> IPV6 = List.of("::", "::1", "2001:db8::1", "::ffff:192.0.2.1",
            "1:2:3:4:5:6:7:8", "2001:db8:1::5", "fe80::1", "", ":", ":::", "1::2::3", "12345::", "1:2:3:4:5:6:7:8:9",
            "::ffff:01.2.3.4", "::1%eth0", "1:2:3:4:5:6:7", "1:2:3:4:5:6:7:");

    private static final List<String> CIDR4 = List.of("10.0.0.0/8", "192.0.2.1/32", "0.0.0.0/0", "10.1.0.0/8",
            "10.2.0.0/16", "10.0.0.0/25", "10.0.0.0", "10.0.0.0/8/8", "10.0.0.0/", "10.0.0.0/33", "10.0.0.0/08",
            "10.0.0/8", "/8", "", "1.2.3.4.5/8", "10.0.0.0/123");

    private static final List<String> CIDR6 = List.of("2001:db8::/32", "::/0", "::1/128", "2001:db8::1/32",
            "2001:db8:1::/48", "2001:db8::/129", "2001:db8::", "2001:db8:::/32", "", "x/12", "1::2::3/64");

    private static final List<String> MAC = List.of("00:1A:2b:3C:4d:5E", "00-1a-2b-3c-4d-5e", "", "00:1A:2b:3C:4d",
            "00:1A:2b:3C:4d:5E:", "00:1A-2b:3C:4d:5E", "0g:1A:2b:3C:4d:5E", "00:1A:2b:3C:4d:5E6", "00:1A:2b:3C:4d:5",
            "02:00:5e:10:00:00:00:01");

    private static final List<String> MAC64 = List.of("02:00:5e:10:00:00:00:01", "02-00-5E-10-00-00-00-01", "",
            "00:1A:2b:3C:4d:5E", "02:00:5e:10:00:00:00:01:", "02:00-5e:10:00:00:00:01", "0g:00:5e:10:00:00:00:01",
            "02:00:5e:10:00:00:00:012", "02:00:5e:10:00:00:00:0");

    private static final List<String> HOSTS = List.of("example.com", "B\u00FCcher.example", "xn--bcher-kva.example",
            "-bad.com", "", "a..b", "example.com.", "1.2.3.4", "[::1]", "::1", "fe80::1%eth0", "300.1.1.1", "[::1",
            "B\u00dcCHER.example", "ex%41mple.com");

    private static final List<String> REFERENCES = List.of("http://a/b?c#d", "a:", "http://[::1]:80/",
            "http://\u00FC.example/", "%zz", "http://a:b/", " ", "", "//host/path", "http://[v1.x]/", "http://[::1/",
            "rel/path#frag", "mailto:x@example.com");

    private static final List<String> MAILBOXES = List.of("ada@example.com", "a.b@c", "j\u00F6rg@b\u00FCcher.example",
            "", "a", "@b", "a@", "a@b@c", "a..b@c", "a@-b.com", "a@#", "a b@c", "a".repeat(65) + "@b");

    /** Characters that would continue an address, a network or an EUI if the range were not honoured. */
    private static final List<String[]> PADDING = List.of(new String[] {"", ""}, new String[] {"1", "1"},
            new String[] {"ab:/", "/:5f"}, new String[] {"\u00E9.", "0-"}, new String[] {"[", "]"});

    private static final Inet4AddressFormat V4_WITHIN = Inet4AddressFormat.builder()
            .within(List.of(CidrInet4Network.parse("192.0.2.0/24"), CidrInet4Network.parse("10.0.0.0/8")))
            .excluding(List.of(CidrInet4Network.parse("192.0.2.128/25"))).build();

    private static final Inet6AddressFormat V6_WITHIN = Inet6AddressFormat.builder()
            .within(List.of(CidrInet6Network.parse("2001:db8::/32"))).build();

    private static final CidrInet4NetworkFormat NET4_BOUNDED = CidrInet4NetworkFormat.builder().minPrefix(8)
            .maxPrefix(24).within(List.of(CidrInet4Network.parse("10.0.0.0/8"))).build();

    private static final CidrInet6NetworkFormat NET6_WITHIN = CidrInet6NetworkFormat.builder()
            .within(List.of(CidrInet6Network.parse("2001:db8::/32"))).build();

    private static final MacAddressFormat EUI64 = MacAddressFormat.builder().width(MacAddressFormat.Width.EUI_64)
            .build();

    private static final IriFormat WEB = IriFormat.builder().grammar(Iri.Grammar.URI).schemes(List.of("http"))
            .allowFragment(false).build();

    private static final HostNameFormat ASCII_NAMES = HostNameFormat.builder().allowIdn(false).build();

    private static final MailboxFormat WIDEST = MailboxFormat.builder().allowDotAtomDomain(true)
            .allowInternationalized(true).build();

    /** The entry points of the formats whose value is octets, each with its ranged form. */
    static List<Entry> octetEntries() {
        List<Entry> entries = new ArrayList<>();
        for (Inet4AddressFormat format : List.of(Inet4AddressFormat.STANDARD, V4_WITHIN)) {
            add(entries, format == V4_WITHIN ? "Inet4AddressFormat(within)" : "Inet4AddressFormat.STANDARD", IPV4,
                    format::readInet4Address, format::readInet4Address, format::tryReadInet4Address,
                    format::tryReadInet4Address, format::isValid, format::isValid);
        }
        for (Inet6AddressFormat format : List.of(Inet6AddressFormat.STANDARD, V6_WITHIN)) {
            add(entries, format == V6_WITHIN ? "Inet6AddressFormat(within)" : "Inet6AddressFormat.STANDARD", IPV6,
                    format::readInet6Address, format::readInet6Address, format::tryReadInet6Address,
                    format::tryReadInet6Address, format::isValid, format::isValid);
        }
        entries.add(new Entry("CidrInet4Network.parse", Kind.READ, CIDR4, CidrInet4Network::parse,
                CidrInet4Network::parse));
        entries.add(new Entry("CidrInet4Network.tryParse", Kind.TRY, CIDR4, CidrInet4Network::tryParse,
                CidrInet4Network::tryParse));
        entries.add(new Entry("CidrInet4Network.isWellFormed", Kind.TEST, CIDR4, CidrInet4Network::isWellFormed,
                CidrInet4Network::isWellFormed));
        entries.add(new Entry("CidrInet6Network.parse", Kind.READ, CIDR6, CidrInet6Network::parse,
                CidrInet6Network::parse));
        entries.add(new Entry("CidrInet6Network.tryParse", Kind.TRY, CIDR6, CidrInet6Network::tryParse,
                CidrInet6Network::tryParse));
        entries.add(new Entry("CidrInet6Network.isWellFormed", Kind.TEST, CIDR6, CidrInet6Network::isWellFormed,
                CidrInet6Network::isWellFormed));
        for (CidrInet4NetworkFormat format : List.of(CidrInet4NetworkFormat.STANDARD, NET4_BOUNDED)) {
            add(entries, format == NET4_BOUNDED ? "CidrInet4NetworkFormat(bounded)" : "CidrInet4NetworkFormat.STANDARD",
                    CIDR4, format::readCidrInet4Network, format::readCidrInet4Network, format::tryReadCidrInet4Network,
                    format::tryReadCidrInet4Network, format::isValid, format::isValid);
        }
        for (CidrInet6NetworkFormat format : List.of(CidrInet6NetworkFormat.STANDARD, NET6_WITHIN)) {
            add(entries, format == NET6_WITHIN ? "CidrInet6NetworkFormat(within)" : "CidrInet6NetworkFormat.STANDARD",
                    CIDR6, format::readCidrInet6Network, format::readCidrInet6Network, format::tryReadCidrInet6Network,
                    format::tryReadCidrInet6Network, format::isValid, format::isValid);
        }
        for (MacAddressFormat format : List.of(MacAddressFormat.STANDARD, EUI64)) {
            add(entries, "MacAddressFormat(" + format.width() + ")", format == EUI64 ? MAC64 : MAC,
                    format::readBytes, format::readBytes, format::tryReadBytes, format::tryReadBytes, format::isValid,
                    format::isValid);
        }
        return entries;
    }

    private static void add(List<Entry> entries, String name, List<String> texts, Whole read, Ranged rangedRead,
            Whole tryRead, Ranged rangedTryRead, Whole isValid, Ranged rangedIsValid) {
        entries.add(new Entry(name + ".read", Kind.READ, texts, read, rangedRead));
        entries.add(new Entry(name + ".tryRead", Kind.TRY, texts, tryRead, rangedTryRead));
        entries.add(new Entry(name + ".isValid", Kind.TEST, texts, isValid, rangedIsValid));
    }

    /**
     * The entry points of the formats whose value is, or is computed from, the text, each with its ranged form.
     */
    static List<Entry> textEntries() {
        List<Entry> entries = new ArrayList<>();
        for (HostNameFormat format : List.of(HostNameFormat.STANDARD, ASCII_NAMES)) {
            add(entries, format == ASCII_NAMES ? "HostNameFormat(ascii)" : "HostNameFormat.STANDARD", HOSTS,
                    format::readHostName, format::readHostName, format::tryReadHostName, format::tryReadHostName,
                    format::isValid, format::isValid);
        }
        HostFormat host = HostFormat.STANDARD;
        add(entries, "HostFormat.STANDARD", HOSTS, host::readHost, host::readHost, host::tryReadHost,
                host::tryReadHost, host::isValid, host::isValid);
        for (IriFormat format : List.of(IriFormat.builder().grammar(Iri.Grammar.URI).build(), IriFormat.STANDARD,
                WEB)) {
            add(entries, "IriFormat(" + format.grammar() + ", " + format.schemes() + ")", REFERENCES,
                    format::readIri, format::readIri, format::tryReadIri, format::tryReadIri, format::isValid,
                    format::isValid);
        }
        for (MailboxFormat format : List.of(MailboxFormat.STANDARD, WIDEST)) {
            add(entries, format == WIDEST ? "MailboxFormat(widest)" : "MailboxFormat.STANDARD", MAILBOXES,
                    format::readMailbox, format::readMailbox, format::tryReadMailbox, format::tryReadMailbox,
                    format::isValid, format::isValid);
        }
        return entries;
    }

    static Stream<Entry> rangedEntries() {
        return allEntries().filter(entry -> entry.ranged != null);
    }

    static Stream<Entry> rangedTests() {
        return textEntries().stream().filter(entry -> entry.ranged != null && entry.kind == Kind.TEST);
    }

    static Stream<Entry> allEntries() {
        return Stream.concat(octetEntries().stream(), textEntries().stream());
    }

    @ParameterizedTest
    @MethodSource("allEntries")
    void aSequenceOtherThanAStringIsReadAsTheString(Entry entry) {
        for (String text : entry.texts) {
            Outcome expected = outcome(() -> entry.whole.apply(text));
            for (CharSequence sequence : List.of(new StringBuilder(text), CharBuffer.wrap(text),
                    CharBuffer.wrap(text.toCharArray()), new Guarded(text, 0, text.length(), true))) {
                assertEquals(expected, outcome(() -> entry.whole.apply(sequence)),
                        entry + " over " + sequence.getClass().getSimpleName() + " of \"" + text + "\"");
            }
        }
    }

    @ParameterizedTest
    @MethodSource("rangedEntries")
    void aRangeIsReadAsTheTextItHoldsAndARefusalIndexesTheBuffer(Entry entry) {
        for (String text : entry.texts) {
            Outcome whole = outcome(() -> entry.whole.apply(text));
            for (String[] pad : PADDING) {
                String buffer = pad[0] + text + pad[1];
                int from = pad[0].length();
                int to = from + text.length();
                Outcome ranged = outcome(() -> entry.ranged.apply(new Guarded(buffer, from, to, true), from, to));
                assertEquals(whole.shifted(from), ranged, entry + " over \"" + text + "\" in \"" + buffer + "\"");
            }
        }
    }

    @ParameterizedTest
    @MethodSource("octetEntries")
    void anOctetFormatCopiesNothingItDoesNotRefuse(Entry entry) {
        for (String text : entry.texts) {
            Outcome whole = outcome(() -> entry.whole.apply(text));
            if (entry.kind == Kind.READ && whole.refusal != null) {
                continue;
            }
            Guarded unranged = new Guarded(text, 0, text.length(), false);
            assertEquals(whole, outcome(() -> entry.whole.apply(unranged)), entry + " over \"" + text + "\"");
            assertEquals(whole, outcome(() -> entry.ranged.apply(unranged, 0, text.length())), entry + " ranged over \""
                    + text + "\"");
            String buffer = "::" + text + "/:";
            Guarded padded = new Guarded(buffer, 2, 2 + text.length(), false);
            assertEquals(whole, outcome(() -> entry.ranged.apply(padded, 2, 2 + text.length())),
                    entry + " over \"" + text + "\" in \"" + buffer + "\"");
        }
    }

    /**
     * A test of a name, a reference or a mailbox reads its range in place, and copies nothing where the text is ASCII
     * and holds no A-label, whose Punycode is decoded to judge it.
     */
    @ParameterizedTest
    @MethodSource("rangedTests")
    void aTestOfATextFormatCopiesNothingOfAsciiText(Entry entry) {
        for (String text : entry.texts) {
            if (!text.chars().allMatch(c -> c < 0x80) || text.toLowerCase(java.util.Locale.ROOT).contains("xn--")) {
                continue;
            }
            Outcome whole = outcome(() -> entry.whole.apply(text));
            String buffer = "::" + text + "/:";
            Guarded padded = new Guarded(buffer, 2, 2 + text.length(), false);
            assertEquals(whole, outcome(() -> entry.ranged.apply(padded, 2, 2 + text.length())),
                    entry + " over \"" + text + "\" in \"" + buffer + "\"");
        }
    }

    @ParameterizedTest
    @MethodSource("rangedEntries")
    void anEmptyRangeIsRefusedAsTheEmptyText(Entry entry) {
        Outcome empty = outcome(() -> entry.whole.apply(""));
        for (int at = 0; at <= 3; at++) {
            int from = at;
            assertEquals(empty.shifted(from), outcome(() -> entry.ranged.apply("abc", from, from)),
                    entry + " at " + from);
        }
    }

    /** The half that would complete the character is in the sequence and outside the range, so it is not read. */
    @Test
    void aRangeThatCutsASurrogatePairIsRefusedAtTheHalfItHolds() {
        String text = "_a\uD842\uDFB7";
        Guarded guarded = new Guarded(text, 1, 3, true);
        HostSyntaxException name = assertThrows(HostSyntaxException.class,
                () -> HostNameFormat.STANDARD.readHostName(guarded, 1, 3));
        assertEquals(List.of(HostSyntaxException.Reason.CHARACTER_NOT_PERMITTED, 2), List.of(name.reason(),
                name.index()));
        HostPortSyntaxException hostPort = assertThrows(HostPortSyntaxException.class,
                () -> HostPortFormat.STANDARD.readHostPort(guarded, 1, 3));
        assertEquals(List.of(HostPortSyntaxException.Reason.HOST, 2), List.of(hostPort.reason(), hostPort.index()));
        IriSyntaxException reference = assertThrows(IriSyntaxException.class,
                () -> IriFormat.STANDARD.readIri(guarded, 1, 3));
        assertEquals(List.of(IriSyntaxException.Reason.NOT_UCSCHAR, 2), List.of(reference.reason(),
                reference.index()));
        MailboxSyntaxException mailbox = assertThrows(MailboxSyntaxException.class,
                () -> MailboxFormat.builder().allowInternationalized(true).build().readMailbox(guarded, 1, 3));
        assertEquals(List.of(MailboxSyntaxException.Reason.CHARACTER, 2), List.of(mailbox.reason(), mailbox.index()));
        UriTemplateSyntaxException template = assertThrows(UriTemplateSyntaxException.class,
                () -> UriTemplateFormat.STANDARD.readUriTemplate(guarded, 1, 3));
        assertEquals(List.of(UriTemplateSyntaxException.Reason.NOT_UCSCHAR, 2),
                List.of(template.reason(), template.index()));
    }

    @ParameterizedTest
    @MethodSource("rangedEntries")
    void aRangeOutsideTheTextIsRefusedAtEntry(Entry entry) {
        assertThrows(IndexOutOfBoundsException.class, () -> entry.ranged.apply("1.2.3.4", 3, 2));
        assertThrows(IndexOutOfBoundsException.class, () -> entry.ranged.apply("1.2.3.4", 0, 8));
        assertThrows(IndexOutOfBoundsException.class, () -> entry.ranged.apply("1.2.3.4", -1, 4));
        assertThrows(NullPointerException.class, () -> entry.ranged.apply(null, 0, 0));
        assertThrows(NullPointerException.class, () -> entry.whole.apply(null));
    }

    @ParameterizedTest
    @MethodSource("textEntries")
    void aNullTextIsRefusedAtEntry(Entry entry) {
        assertThrows(NullPointerException.class, () -> entry.whole.apply(null));
    }

    @ParameterizedTest
    @MethodSource("allEntries")
    void everyTableHoldsBothAnAcceptedAndARefusedText(Entry entry) {
        List<Outcome> outcomes = entry.texts.stream().map(text -> outcome(() -> entry.whole.apply(text))).toList();
        assertTrue(outcomes.stream().anyMatch(o -> o.refusal == null && !Boolean.FALSE.equals(o.value)
                && !Optional.empty().equals(o.value)), entry.name);
        assertTrue(outcomes.stream().anyMatch(o -> o.refusal != null || Boolean.FALSE.equals(o.value)
                || Optional.empty().equals(o.value)), entry.name);
    }

    private static Outcome outcome(Supplier<Object> call) {
        try {
            return new Outcome(value(call.get()), null, null, -1, null, null);
        } catch (IllegalArgumentException e) {
            return refused(e);
        }
    }

    private static Object value(Object value) {
        if (value instanceof byte[] octets) {
            return HexFormat.of().formatHex(octets);
        }
        if (value instanceof Optional<?> optional && optional.isPresent() && optional.get() instanceof byte[]) {
            return optional.map(CharSequenceInputTest::value);
        }
        return value;
    }

    private static Outcome refused(Throwable e) {
        Object reason;
        int index = -1;
        switch (e) {
            case InternetAddressSyntaxException x -> {
                reason = x.reason();
                index = x.index();
            }
            case CidrSyntaxException x -> {
                reason = x.reason();
                index = x.index();
            }
            case MacAddressSyntaxException x -> {
                reason = x.reason();
                index = x.index();
            }
            case HostSyntaxException x -> {
                reason = x.reason();
                index = x.index();
            }
            case IriSyntaxException x -> {
                reason = x.reason();
                index = x.index();
            }
            case MailboxSyntaxException x -> {
                reason = x.reason();
                index = x.index();
            }
            case InternetAddressConstraintException x -> reason = x.constraint();
            case CidrConstraintException x -> reason = x.constraint();
            case HostNameConstraintException x -> reason = x.constraint();
            case IriConstraintException x -> reason = x.constraint();
            default -> throw new AssertionError("unexpected " + e, e);
        }
        return new Outcome(null, e.getClass(), reason, index, e.getMessage(),
                e.getCause() == null ? null : refused(e.getCause()));
    }

    /**
     * A sequence that fails the test where it is read outside {@code [from, to)}, or, unless {@code copyable},
     * copied by {@code toString()} or {@code subSequence()}.
     */
    private record Guarded(String backing, int from, int to, boolean copyable) implements CharSequence {

        @Override
        public int length() {
            return backing.length();
        }

        @Override
        public char charAt(int index) {
            if (index < from || index >= to) {
                throw new AssertionError("read index " + index + " outside [" + from + ", " + to + ")");
            }
            return backing.charAt(index);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            if (!copyable) {
                throw new AssertionError("subSequence(" + start + ", " + end + ")");
            }
            return new Guarded(backing.substring(start, end), Math.max(from - start, 0),
                    Math.min(to, end) - start, true);
        }

        @Override
        public String toString() {
            if (!copyable) {
                throw new AssertionError("toString()");
            }
            return backing;
        }
    }
}
