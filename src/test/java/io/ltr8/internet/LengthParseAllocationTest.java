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

    private static final MailboxParser DOT_ATOM = Mailbox.parser().allowDotAtomDomain(true).build();
    private static final IriReader<Object> REFERENCE = IriReferenceParser.IRI_REFERENCE.reader(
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
            });
    private static final MailboxReader<Object> MAILBOX = DOT_ATOM.reader((text, from, to, at) -> Boolean.TRUE,
            new MailboxRefusal<>() {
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
            });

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
        ledger.none("a reference reader's .read", () -> sink = REFERENCE.read(LONG));
        ledger.exactly("a reference reader's .read of octets", () -> sink = REFERENCE.read(OCTETS, 0, OCTETS.length), 16);
        ledger.throwsExactly("Iri.parse", IriConstraintException.class, () -> sink = Iri.parse(LONG, Iri.Grammar.URI),
                2888);
        ledger.none("UriTemplate.isValid", () -> sink = UriTemplate.isValid(LONG));
        ledger.none("UriTemplate.tryParse", () -> sink = UriTemplate.tryParse(BUILDER));
        ledger.throwsExactly("UriTemplate.parse", UriTemplateConstraintException.class,
                () -> sink = UriTemplate.parse(LONG), 2888);
        ledger.none("allowDotAtomDomain parser .isValid", () -> sink = DOT_ATOM.isValid(LONG_MAILBOX));
        ledger.none("allowDotAtomDomain parser .tryParse", () -> sink = DOT_ATOM.tryParse(LONG_MAILBOX));
        ledger.none("its reader, .read", () -> sink = MAILBOX.read(LONG_MAILBOX));
        ledger.exactly("its reader, .read of octets", () -> sink = MAILBOX.read(OCTETS, 0, OCTETS.length), 16);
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
