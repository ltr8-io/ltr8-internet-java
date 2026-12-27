package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.internet.MailboxSyntaxException.Reason;
import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** A mailbox's refusals, in the judging order, its value, and what each option widens. */
class MailboxTest {

    private static final MailboxFormat SMTP = MailboxFormat.STANDARD;
    private static final MailboxFormat DOT_ATOM = MailboxFormat.builder().allowDotAtomDomain(true).build();
    private static final MailboxFormat INTERNATIONALIZED = MailboxFormat.builder().allowInternationalized(true)
            .build();
    private static final MailboxFormat BOTH = MailboxFormat.builder().allowDotAtomDomain(true)
            .allowInternationalized(true).build();

    private static void refuses(String text, Reason reason, int index) {
        refuses(SMTP, text, reason, index);
    }

    private static void refuses(MailboxFormat format, String text, Reason reason, int index) {
        MailboxSyntaxException thrown = assertThrows(MailboxSyntaxException.class, () -> format.readMailbox(text));
        assertEquals(List.of(reason, index), List.of(thrown.reason(), thrown.index()), text);
        assertFalse(format.isValid(text), text);
        assertTrue(format.tryReadMailbox(text).isEmpty(), text);
        String buffer = "<<" + text + ">>";
        MailboxSyntaxException ranged = assertThrows(MailboxSyntaxException.class,
                () -> format.readMailbox(buffer, 2, 2 + text.length()));
        assertEquals(List.of(reason, index < 0 ? index : index + 2), List.of(ranged.reason(), ranged.index()),
                buffer);
        assertFalse(format.isValid(buffer, 2, 2 + text.length()), buffer);
        assertTrue(format.tryReadMailbox(buffer, 2, 2 + text.length()).isEmpty(), buffer);
    }

    /** The reason and index of the syntax refusal {@code format} reads the octets {@code [from, to)} with. */
    private static List<Object> refusal(MailboxFormat format, byte[] text, int from, int to) {
        MailboxSyntaxException thrown = assertThrows(MailboxSyntaxException.class,
                () -> format.readMailbox(text, from, to));
        return List.of(thrown.reason(), thrown.index());
    }

    @Test
    void eachReasonWithItsIndex() {
        assertAll(
                () -> refuses("", Reason.MISSING_AT, 0),
                () -> refuses("ada", Reason.MISSING_AT, 3),
                () -> refuses("ada.", Reason.MISSING_AT, 4),
                () -> refuses("a.b.c", Reason.MISSING_AT, 5),
                () -> refuses("a@b@c", Reason.SECOND_AT, 3),
                () -> refuses("a@@b", Reason.SECOND_AT, 2),
                () -> refuses("a@b@", Reason.SECOND_AT, 3),
                () -> refuses("@", Reason.EMPTY_LOCAL_PART, 0),
                () -> refuses("@example.com", Reason.EMPTY_LOCAL_PART, 0),
                () -> refuses("@@", Reason.EMPTY_LOCAL_PART, 0),
                () -> refuses("a@", Reason.EMPTY_DOMAIN, 2),
                () -> refuses("a.b@", Reason.EMPTY_DOMAIN, 4),
                () -> refuses(".", Reason.EMPTY_ATOM, 0),
                () -> refuses(".a@b", Reason.EMPTY_ATOM, 0),
                () -> refuses("a..b@c", Reason.EMPTY_ATOM, 2),
                () -> refuses("a.@b", Reason.EMPTY_ATOM, 2),
                () -> refuses("a@.b", Reason.DOMAIN, 2),
                () -> refuses("a@b..c", Reason.DOMAIN, 4),
                () -> refuses("a@b.", Reason.DOMAIN, 3),
                () -> refuses("a@b.c.", Reason.DOMAIN, 5),
                () -> refuses("a b@c", Reason.CHARACTER, 1),
                () -> refuses("\"a b\"@example.com", Reason.CHARACTER, 0),
                () -> refuses("a@[192.0.2.1]", Reason.DOMAIN, 2),
                () -> refuses("a(note)@b", Reason.CHARACTER, 1),
                () -> refuses("a@b\n", Reason.DOMAIN, 3),
                () -> refuses("j\u00F6rg@example.com", Reason.CHARACTER, 1),
                () -> refuses("a\uD83D\uDE00@b", Reason.CHARACTER, 1),
                () -> refuses("a@b\uDE00", Reason.CHARACTER, 3),
                () -> refuses("a@b\u00FCcher.example", Reason.CHARACTER, 3),
                () -> refuses("a\uFF20b", Reason.CHARACTER, 1),
                () -> refuses("a".repeat(65) + "@b", Reason.LOCAL_PART_TOO_LONG, -1),
                () -> refuses("a@-example.com", Reason.DOMAIN, 2),
                () -> refuses("a@#.com", Reason.DOMAIN, 2),
                () -> refuses("a@192.0.2.1", Reason.DOMAIN, 10),
                () -> refuses("a@" + "b".repeat(64) + ".com", Reason.DOMAIN, 2),
                () -> refuses("a@" + ("b".repeat(63) + ".").repeat(3) + "b".repeat(62), Reason.DOMAIN_TOO_LONG, -1));
    }

    /** The judging order: the length of the local part before an empty domain, a second {@code @} before either. */
    @Test
    void theJudgingOrder() {
        assertAll(
                () -> refuses("a".repeat(65) + "@", Reason.LOCAL_PART_TOO_LONG, -1),
                () -> refuses("a@b@#", Reason.SECOND_AT, 3),
                () -> refuses("a@#\u00E9@", Reason.SECOND_AT, 4),
                () -> refuses("a@#\u00E9", Reason.CHARACTER, 3),
                () -> refuses("a@b\u00E9#", Reason.CHARACTER, 3),
                () -> refuses(INTERNATIONALIZED, "a@-b\u00FCcher.example", Reason.DOMAIN, 2),
                () -> refuses(DOT_ATOM, "a@b@#", Reason.SECOND_AT, 3),
                () -> refuses(DOT_ATOM, "a@#\u00E9", Reason.CHARACTER, 3));
    }

    @Test
    void theFirstFaultFromTheLeftIsTheOneReported() {
        assertAll(
                () -> refuses(".a@@b", Reason.EMPTY_ATOM, 0),
                () -> refuses("a b@@", Reason.CHARACTER, 1),
                () -> refuses("a@b@.c ", Reason.SECOND_AT, 3),
                () -> refuses("a.@", Reason.EMPTY_ATOM, 2),
                () -> refuses(DOT_ATOM, "a@b. ", Reason.CHARACTER, 4),
                () -> refuses("a@b. ", Reason.DOMAIN, 4));
    }

    @Test
    void theThreeFormsAgree() {
        for (String text : List.of("ada@example.com", "x@y", "a!#$%&'*+/=?^_`{|}~-@example.com",
                "a.b.c@d.e.f", "UPPER@EXAMPLE.COM")) {
            Mailbox read = SMTP.readMailbox(text);
            assertEquals(read, SMTP.tryReadMailbox(text).orElseThrow(), text);
            assertTrue(SMTP.isValid(text), text);
            String buffer = " " + text + " ";
            assertEquals(read, SMTP.readMailbox(buffer, 1, buffer.length() - 1), buffer);
            assertEquals(read, SMTP.tryReadMailbox(buffer, 1, buffer.length() - 1).orElseThrow(), buffer);
            assertTrue(SMTP.isValid(buffer, 1, buffer.length() - 1), buffer);
            assertFalse(SMTP.isValid(buffer), buffer);
        }
    }

    @Test
    void aMailboxIsItsTextAsWritten() {
        String text = "Ada.Lovelace+notes@Example.COM";
        Mailbox mailbox = SMTP.readMailbox(text);
        assertSame(text, mailbox.toString());
        assertEquals("Ada.Lovelace+notes", mailbox.localPart());
        assertEquals("Example.COM", mailbox.domain());
        Mailbox ranged = SMTP.readMailbox("to: " + text + ";", 4, 4 + text.length());
        assertEquals(text, ranged.toString());
        assertEquals("Ada.Lovelace+notes", ranged.localPart());
        assertEquals("Example.COM", ranged.domain());
        assertEquals(text, SMTP.readMailbox(new StringBuilder(text)).toString());
    }

    @Test
    void twoMailboxesAreEqualExactlyWhenTheirTextsAre() {
        Mailbox mailbox = SMTP.readMailbox("ada@example.com");
        assertEquals(mailbox, SMTP.readMailbox(new StringBuilder("ada@example.com")));
        assertEquals(mailbox.hashCode(), SMTP.readMailbox("x ada@example.com", 2, 17).hashCode());
        assertNotEquals(mailbox, SMTP.readMailbox("Ada@example.com"));
        assertNotEquals(mailbox, SMTP.readMailbox("ada@Example.com"));
        assertNotEquals(mailbox, SMTP.readMailbox("ada@example.com.au"));
        assertFalse(mailbox.equals("ada@example.com"));
    }

    @Test
    void aRangeOutsideTheTextOrANullTextIsRefusedAtEntry() {
        assertThrows(IndexOutOfBoundsException.class, () -> SMTP.readMailbox("a@b", 2, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> SMTP.tryReadMailbox("a@b", 0, 4));
        assertThrows(IndexOutOfBoundsException.class, () -> SMTP.isValid("a@b", -1, 3));
        assertThrows(NullPointerException.class, () -> SMTP.readMailbox(null));
        assertThrows(NullPointerException.class, () -> SMTP.tryReadMailbox(null));
        assertThrows(NullPointerException.class, () -> SMTP.isValid(null));
        assertThrows(NullPointerException.class, () -> SMTP.isValid((CharSequence) null, 0, 0));
    }

    @Test
    void aRefusalStatesTheReasonAndTheIndex() {
        MailboxSyntaxException thrown = assertThrows(MailboxSyntaxException.class,
                () -> SMTP.readMailbox("[a..b@c]", 1, 7));
        assertEquals("not a mailbox: expected an atom at index 3", thrown.getMessage());
        assertEquals("not a mailbox: expected a local part of at most 64 octets",
                assertThrows(MailboxSyntaxException.class, () -> SMTP.readMailbox("a".repeat(65) + "@b")).getMessage());
    }

    /** The README's examples of where a mailbox differs from the standards, under each option. */
    @Test
    void theDifferencesTheReadmeListsHold() {
        String longDomain = "b".repeat(253) + ".cd";
        String longLocal = "a".repeat(65) + "@example.com";
        for (String text : List.of("a@-example.com", "a@example-.com", "a@_dmarc.example.com", "a@ex!ample.com",
                "a@#.com", "a@192.0.2.1", "a@" + "b".repeat(64) + ".com", "a@" + longDomain, longLocal)) {
            assertFalse(SMTP.isValid(text), text);
            assertTrue(DOT_ATOM.isValid(text), text);
        }
        for (String text : List.of("a@localhost", "a@xn--bcher-kva.example",
                "a".repeat(64) + "@" + ("b".repeat(63) + ".").repeat(3) + "b".repeat(61))) {
            assertTrue(SMTP.isValid(text), text);
            assertTrue(DOT_ATOM.isValid(text), text);
        }
        assertEquals(256, longDomain.length());
        assertNotEquals(SMTP.readMailbox("ada@Example.COM"), SMTP.readMailbox("ada@example.com"));
        for (String text : List.of("j\u00F6rg@example.com", "\u7528\u6237@example.com", "a@b\u00FCcher.example",
                "\u7528\u6237@\u4F8B\u3048.\u30C6\u30B9\u30C8")) {
            assertFalse(SMTP.isValid(text), text);
            assertFalse(DOT_ATOM.isValid(text), text);
            assertTrue(INTERNATIONALIZED.isValid(text), text);
            assertTrue(BOTH.isValid(text), text);
        }
        assertFalse(INTERNATIONALIZED.isValid("\u00E9@-b\u00FCcher.example"));
        assertTrue(BOTH.isValid("\u00E9@-b\u00FCcher.example"));
        assertFalse(INTERNATIONALIZED.isValid("\u00E9".repeat(33) + "@example.com"));
        assertTrue(INTERNATIONALIZED.isValid("\u00E9".repeat(32) + "@example.com"));
        for (String text : List.of("a@[192.0.2.1]", "a@[IPv6:2001:db8::1]", "\"a b\"@example.com",
                "\"a\\\"b\"@example.com", "a(note)@example.com", "a@example.com (note)", "a@example.com ",
                "a. b@example.com", "\"a\".b@example.com", "a@example .com", "a\uD800@example.com")) {
            for (MailboxFormat format : List.of(SMTP, DOT_ATOM, INTERNATIONALIZED, BOTH)) {
                assertFalse(format.isValid(text), text);
            }
        }
    }

    /** RFC 5321 counts the local part's octets, so a surrogate pair is four, as its character is in UTF-8. */
    @Test
    void theLocalPartsBoundCountsTheOctetsOfASurrogatePair() {
        String octets64 = "\uD83D\uDE00".repeat(16);
        assertEquals(octets64, INTERNATIONALIZED.readMailbox(octets64 + "@example.com").localPart());
        refuses(INTERNATIONALIZED, octets64 + "a@example.com", Reason.LOCAL_PART_TOO_LONG, -1);
        refuses(INTERNATIONALIZED, "\uD83D\uDE00".repeat(17) + "@example.com", Reason.LOCAL_PART_TOO_LONG, -1);
        refuses(INTERNATIONALIZED, "\u4F8B".repeat(21) + "aa@example.com", Reason.LOCAL_PART_TOO_LONG, -1);
        assertTrue(INTERNATIONALIZED.isValid("\u4F8B".repeat(21) + "a@example.com"));
    }

    /** U+1F600 is two {@code char}s and four octets: each index counts its own text's units. */
    @Test
    void anIndexAfterACharacterBeyondTheBmpIsInTheTextsOwnUnits() {
        refuses(INTERNATIONALIZED, "\uD83D\uDE00..a@b", Reason.EMPTY_ATOM, 3);
        refuses(INTERNATIONALIZED, "\uD83D\uDE00@\uD842\uDFB7.a_b", Reason.DOMAIN, 7);
        byte[] octets = "\uD83D\uDE00@\uD842\uDFB7.a_b".getBytes(StandardCharsets.UTF_8);
        assertEquals(List.of(Reason.DOMAIN, 11), refusal(INTERNATIONALIZED, octets, 0, octets.length));
        byte[] admitted = "\uD83D\uDE00@b".getBytes(StandardCharsets.UTF_8);
        Mailbox mailbox = INTERNATIONALIZED.readMailbox(admitted, 0, admitted.length);
        assertEquals(List.of("\uD83D\uDE00", "b"), List.of(mailbox.localPart(), mailbox.domain()));
    }

    @Test
    void theOptionsAreAsBuilt() {
        assertFalse(SMTP.allowDotAtomDomain());
        assertFalse(SMTP.allowInternationalized());
        assertTrue(BOTH.allowDotAtomDomain());
        assertTrue(BOTH.allowInternationalized());
    }

    @Test
    void octetsAreReadAsUtf8AndIndexesCountOctets() {
        byte[] text = "<\u7528\u6237@\u4F8B\u3048.\u30C6\u30B9\u30C8>".getBytes(StandardCharsets.UTF_8);
        Mailbox mailbox = INTERNATIONALIZED.readMailbox(text, 1, text.length - 1);
        assertEquals("\u7528\u6237", mailbox.localPart());
        assertEquals("\u4F8B\u3048.\u30C6\u30B9\u30C8", mailbox.domain());
        assertEquals(7, (int) INTERNATIONALIZED.readValue(text, 1, text.length - 1, (t, from, to, at) -> at));
        assertEquals(List.of(Reason.CHARACTER, 1), refusal(SMTP, text, 1, text.length - 1));
        byte[] illFormed = {'a', (byte) 0xC0, (byte) 0x80, '@', 'b'};
        assertEquals(List.of(Reason.CHARACTER, 1), refusal(BOTH, illFormed, 0, illFormed.length));
        MailboxSyntaxException thrown = assertThrows(MailboxSyntaxException.class, () -> SMTP.readMailbox(
                text, 1, text.length - 1));
        assertEquals("not a mailbox: expected an atext character, '.' or '@' at index 1", thrown.getMessage());
    }

    @Test
    void theValueFunctionCalledDirectlyJudgesItsRange() {
        assertEquals("a@b", Mailbox.value().of("a@b", 0, 3, 1).toString());
        assertThrows(IllegalArgumentException.class, () -> Mailbox.value().of("a@b", 0, 3, 2));
        assertThrows(IllegalArgumentException.class, () -> Mailbox.value().of("a b@c", 0, 5, 3));
    }

    @Test
    void theSurfaceIsExactlyTheSettled() {
        assertEquals(Set.of("static value()", "localPart()", "domain()", "toString()", "equals(Object)", "hashCode()"),
                publicMethods(Mailbox.class));
        assertTrue(Modifier.isFinal(Mailbox.class.getModifiers()));
        for (Constructor<?> constructor : Mailbox.class.getDeclaredConstructors()) {
            assertTrue(Modifier.isPrivate(constructor.getModifiers()), constructor::toString);
        }
        assertEquals(Set.of("reason()", "index()"), publicMethods(MailboxSyntaxException.class));
        assertTrue(Modifier.isFinal(MailboxSyntaxException.class.getModifiers()));
        assertEquals(MailboxParserException.class, MailboxSyntaxException.class.getSuperclass());
        for (Constructor<?> constructor : MailboxSyntaxException.class.getDeclaredConstructors()) {
            assertFalse(Modifier.isPublic(constructor.getModifiers()), constructor::toString);
        }
        assertEquals(List.of("MISSING_AT", "SECOND_AT", "EMPTY_LOCAL_PART", "EMPTY_DOMAIN", "EMPTY_ATOM", "CHARACTER",
                "LOCAL_PART_TOO_LONG", "DOMAIN", "DOMAIN_TOO_LONG"), Arrays.stream(Reason.values()).map(Enum::name)
                .toList());
    }

    private static Set<String> publicMethods(Class<?> type) {
        return Arrays.stream(type.getDeclaredMethods()).filter(m -> Modifier.isPublic(m.getModifiers()))
                .map(MailboxTest::signature).collect(Collectors.toSet());
    }

    private static String signature(Method method) {
        return (Modifier.isStatic(method.getModifiers()) ? "static " : "") + method.getName() + "("
                + Arrays.stream(method.getParameterTypes()).map(Class::getSimpleName).collect(Collectors.joining(","))
                + ")";
    }
}
