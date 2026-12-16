package io.ltr8.internet;

import static io.ltr8.internet.AllocationProbe.sink;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What a text refused for its length, and a host name refused for a label's, allocates: nothing, but for the exception
 * of a form that throws one. The README states the figures, and {@code parseAllocation} runs this.
 */
class LengthParseAllocationTest {

    private static final String LONG = "a".repeat(8_193);
    private static final String LONG_MAILBOX = "a".repeat(1_025);
    private static final byte[] OCTETS = LONG.getBytes(StandardCharsets.US_ASCII);
    private static final StringBuilder BUILDER = new StringBuilder(LONG);
    private static final String LONG_LABEL = "www." + "a".repeat(64) + ".example";

    private static final MailboxParser<Mailbox> DOT_ATOM = Mailbox.parser().allowDotAtomDomain(true).build();
    private static final IriReferenceParser<Object> REFERENCE = Iri.iriParser().<Object>reading(
            (text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo, kind, portAt, pathFrom, queryAt, fragmentAt)
                    -> Boolean.TRUE, new IriRefusal<>() {
                @Override
                public Object syntax(CharSequence text, int from, int to, IriSyntaxException.Reason reason, int index) {
                    return Boolean.FALSE;
                }

                @Override
                public Object length(CharSequence text, int from, int to,
                        IriConstraintException.Constraint constraint, int limit) {
                    return Boolean.FALSE;
                }

                @Override
                public Object constraint(CharSequence text, int from, int to,
                        IriConstraintException.Constraint constraint, int schemeEnd) {
                    return Boolean.FALSE;
                }
            }).build();
    private static final MailboxParser<Object> MAILBOX = Mailbox.parser().allowDotAtomDomain(true).<Object>reading(
            (text, from, to, at) -> Boolean.TRUE, new MailboxRefusal<>() {
                @Override
                public Object syntax(CharSequence text, int from, int to, MailboxSyntaxException.Reason reason,
                        int index) {
                    return Boolean.FALSE;
                }

                @Override
                public Object length(CharSequence text, int from, int to,
                        MailboxConstraintException.Constraint constraint, int limit) {
                    return Boolean.FALSE;
                }
            }).build();
    private static final UriTemplateParser<Boolean> TEMPLATE = UriTemplate.parser().reading(
            (text, from, to, level) -> Boolean.TRUE, UriTemplateRefusal.of(
                    (text, from, to, reason, index) -> AllocationProbe.refused(reason, index),
                    (text, from, to, constraint, limit) -> AllocationProbe.refused(constraint, limit),
                    (text, from, to, constraint, level) -> AllocationProbe.refused(constraint, level))).build();

    @BeforeAll
    static void measurable() {
        assumeTrue(AllocationProbe.supported(), "needs HotSpot's per-thread allocation counter");
    }

    @Test
    void aTextTooLong() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("A text too long");
        ledger.none("Iri.isValid", () -> sink = Iri.isValid(LONG, Iri.Grammar.URI));
        ledger.none("Iri.isValid StringBuilder", () -> sink = Iri.isValid(BUILDER, Iri.Grammar.IRI));
        ledger.none("Iri.tryParse", () -> sink = Iri.tryParse(LONG, Iri.Grammar.URI));
        ledger.none("a reference parser read with functions that build nothing, .parse",
                () -> sink = REFERENCE.parse(LONG));
        ledger.exactly("the same, of octets", () -> sink = REFERENCE.parse(OCTETS, 0, OCTETS.length), 16);
        ledger.throwsExactly("Iri.parse", IriConstraintException.class, () -> sink = Iri.parse(LONG, Iri.Grammar.URI),
                2888);
        ledger.none("UriTemplate.isValid", () -> sink = UriTemplate.isValid(LONG));
        ledger.none("UriTemplate.tryParse", () -> sink = UriTemplate.tryParse(BUILDER));
        ledger.throwsExactly("UriTemplate.parse", UriTemplateConstraintException.class,
                () -> sink = UriTemplate.parse(LONG), 2888);
        ledger.none("a validating Boolean template parser, .parse", () -> sink = TEMPLATE.parse(LONG));
        ledger.none("allowDotAtomDomain parser .isValid", () -> sink = DOT_ATOM.isValid(LONG_MAILBOX));
        ledger.none("allowDotAtomDomain parser .tryParse", () -> sink = DOT_ATOM.tryParse(LONG_MAILBOX));
        ledger.none("a mailbox parser read with functions that build nothing, .parse",
                () -> sink = MAILBOX.parse(LONG_MAILBOX));
        ledger.exactly("the same, of octets", () -> sink = MAILBOX.parse(OCTETS, 0, OCTETS.length), 16);
        ledger.throwsExactly("allowDotAtomDomain parser .parse", MailboxConstraintException.class,
                () -> sink = DOT_ATOM.parse(LONG_MAILBOX), 2888);
    }

    @Test
    void aLabelTooLong() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("A label too long");
        ledger.none("HostName.isValid", () -> sink = HostName.isValid(LONG_LABEL));
        ledger.none("HostName.tryParse", () -> sink = HostName.tryParse(LONG_LABEL));
    }
}
