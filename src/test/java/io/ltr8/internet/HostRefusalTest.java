package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.internet.HostSyntaxException.Reason;
import io.ltr8.internet.Idna.Violation.Rule;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * Every reason a host name or a host is refused for, with its index and the IDNA2008 rule where there is one, a name
 * of an internationalized label read under {@code refuseIdn}.
 */
class HostRefusalTest {

    private static final HostNameFormat NO_IDN = HostNameFormat.builder().refuseIdn(true).build();

    private record Refusal(String text, boolean host, Reason reason, int index, Rule rule) {

        boolean refuseIdn() {
            return reason == Reason.INTERNATIONALIZED_LABEL;
        }
    }

    private static Refusal name(String text, Reason reason, int index) {
        return new Refusal(text, false, reason, index, null);
    }

    private static Refusal name(String text, Reason reason, int index, Rule rule) {
        return new Refusal(text, false, reason, index, rule);
    }

    private static Refusal host(String text, Reason reason, int index) {
        return new Refusal(text, true, reason, index, null);
    }

    private static final List<Refusal> REFUSALS = List.of(
            name("", Reason.EMPTY, 0),
            name("a%41.b", Reason.PERCENT_ENCODED, 1),
            name("example.com.", Reason.TRAILING_DOT, 11),
            name("a..b", Reason.EMPTY_LABEL, 2),
            name(".a", Reason.EMPTY_LABEL, 0),
            name("a.b\u00FCcher", Reason.INTERNATIONALIZED_LABEL, 2),
            name("a.XN--bcher-kva", Reason.INTERNATIONALIZED_LABEL, 2),
            name("a.xn--example-.b", Reason.NOT_AN_A_LABEL, 2),
            name("ok.a_b", Reason.LABEL_CHARACTER, 4),
            name("ok.a b", Reason.LABEL_CHARACTER, 4),
            name("x.-a", Reason.LABEL_HYPHEN, 2),
            name("x.a-", Reason.LABEL_HYPHEN, 3),
            name("x.\u00E9-", Reason.LABEL_HYPHEN, 3),
            name("x.xn----9fa", Reason.LABEL_HYPHEN, 2),
            name("x.ab--cd", Reason.RESERVED_HYPHENS, 4),
            name("x.ab--\u00E9", Reason.RESERVED_HYPHENS, 4),
            name("x.bu\u0308cher", Reason.NOT_NFC, 2),
            name("x.\u0308a", Reason.LEADING_COMBINING_MARK, 2),
            name("x.ab\u00DC", Reason.CHARACTER_NOT_PERMITTED, 4, Rule.DISALLOWED_CHARACTER),
            name("x.xn--wca", Reason.CHARACTER_NOT_PERMITTED, 2, Rule.DISALLOWED_CHARACTER),
            name("a\u200Db.example", Reason.CHARACTER_NOT_PERMITTED, 1, Rule.CHARACTER_OUT_OF_CONTEXT),
            name("a\u0378.example", Reason.CHARACTER_NOT_PERMITTED, 1, Rule.UNASSIGNED_CHARACTER),
            name("x." + "a".repeat(64), Reason.LABEL_TOO_LONG, 2),
            name("a.1b", Reason.LAST_LABEL_DIGIT, 2),
            name("192.0.2.1", Reason.LAST_LABEL_DIGIT, 8),
            name("x.1abc.\u0645\u062B\u0627\u0644", Reason.BIDI_RULE, 2, Rule.BIDI_RULE_1),
            name(("a".repeat(63) + ".").repeat(3) + "a".repeat(62), Reason.NAME_TOO_LONG, -1),
            host("fe80::1%eth0", Reason.ZONE_IDENTIFIER, 7),
            host("[fe80::1%25eth0]", Reason.ZONE_IDENTIFIER, 8),
            host("1::2::3", Reason.NOT_IPV6, 5),
            host("[1::2::3]", Reason.NOT_IPV6, 6),
            host("[::1", Reason.NOT_IPV6, 4),
            host("[::1]x", Reason.NOT_IPV6, 5),
            host("::1]", Reason.NOT_IPV6, 3),
            host("256.0.0.1", Reason.NOT_IPV4, 2),
            host("1.2.3", Reason.NOT_IPV4, 5),
            host("_bad.example", Reason.LABEL_CHARACTER, 0));

    @Test
    void eachRefusalHasItsReasonIndexAndRule() {
        assertAll(REFUSALS.stream().map(refusal -> () -> {
            HostSyntaxException thrown = assertThrows(HostSyntaxException.class,
                    () -> {
                        if (refusal.host()) {
                            HostFormat.STANDARD.readHost(refusal.text());
                        } else if (refusal.refuseIdn()) {
                            NO_IDN.readHostName(refusal.text());
                        } else {
                            HostNameFormat.STANDARD.readHostName(refusal.text());
                        }
                    });
            assertEquals(List.of(refusal.reason(), refusal.index(), Optional.ofNullable(refusal.rule())),
                    List.of(thrown.reason(), thrown.index(), thrown.idnaViolation().map(Idna.Violation::rule)),
                    refusal.text());
            assertEquals("the text " + thrown.detail() + (refusal.index() < 0 ? ""
                    : ", refused at index " + refusal.index()), thrown.getMessage());
        }));
    }

    @Test
    void everyReasonIsReached() {
        Set<Reason> reached = REFUSALS.stream().map(Refusal::reason).collect(Collectors.toSet());
        assertEquals(EnumSet.allOf(Reason.class), EnumSet.copyOf(reached));
    }

    /** A host name's refusal is the same read as a host, the host's own forms judged first. */
    @Test
    void aHostRefusesAsAHostNameDoes() {
        for (Refusal refusal : REFUSALS) {
            if (!refusal.host() && !refusal.refuseIdn() && refusal.text().indexOf(':') < 0
                    && !refusal.text().matches("[0-9.]+")) {
                assertEquals(refusal.reason(), assertThrows(HostSyntaxException.class,
                        () -> HostFormat.STANDARD.readHost(refusal.text())).reason(), refusal.text());
            }
        }
    }

    /** A refusal function's caller hands the two back, so a pair no parse answers is a defect and is not worded. */
    @Test
    void aDetailIsOfTheRefusalAParseMakesAndOfNoOther() {
        assertEquals(assertThrows(HostSyntaxException.class, () -> HostNameFormat.STANDARD.readHostName("a..b")).detail(),
                HostSyntaxException.detail("a..b", 0, 4, Reason.EMPTY_LABEL, 2));
        assertThrows(IllegalArgumentException.class,
                () -> HostSyntaxException.detail("a..b", 0, 4, Reason.EMPTY_LABEL, 1));
        assertThrows(IllegalArgumentException.class,
                () -> HostSyntaxException.detail("a..b", 0, 4, Reason.LABEL_CHARACTER, 2));
        assertThrows(IllegalArgumentException.class,
                () -> HostSyntaxException.detail("a.b", 0, 3, Reason.EMPTY_LABEL, 2));
    }

    @Test
    void theIdnaViolationIndexesTheULabel() {
        Idna.Violation violation = assertThrows(HostSyntaxException.class,
                () -> HostNameFormat.STANDARD.readHostName("x.xn--wca"))
                .idnaViolation().orElseThrow();
        assertEquals(0, violation.index());
    }
}
