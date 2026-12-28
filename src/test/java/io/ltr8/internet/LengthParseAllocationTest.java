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

    /** A refusal that throws what it holds, made once, so that a refused read allocates nothing for it. */
    private static final RuntimeException HELD = new RuntimeException(null, null, false, false) {
    };

    private static final IriFormat URI = IriFormat.builder().grammar(Iri.Grammar.URI).build();
    private static final IriValue<Object> REFERENCE_NOTHING =
            (text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo, kind, portAt, pathFrom, queryAt, fragmentAt)
                    -> Boolean.TRUE;
    private static final IriFormat REFERENCE_HELD = IriFormat.builder().readRefusal(new IriFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, IriFormat format,
                IriSyntaxException.Reason reason, int index) {
            return HELD;
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, IriFormat format,
                IriConstraintException.Constraint constraint, long count, long bound) {
            return HELD;
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, IriFormat format,
                IriConstraintException.Constraint constraint, int schemeEnd) {
            return HELD;
        }
    }).build();
    private static final MailboxFormat DOT_ATOM = MailboxFormat.builder().allowDotAtomDomain(true).build();
    private static final MailboxValue<Object> MAILBOX_NOTHING = (text, from, to, at) -> Boolean.TRUE;
    private static final MailboxFormat MAILBOX_HELD = MailboxFormat.builder().allowDotAtomDomain(true)
            .readRefusal(new MailboxFormat.ReadRefusal() {
                @Override
                public RuntimeException syntax(CharSequence text, int from, int to, MailboxFormat format,
                        MailboxSyntaxException.Reason reason, int index) {
                    return HELD;
                }

                @Override
                public RuntimeException length(CharSequence text, int from, int to, MailboxFormat format,
                        MailboxConstraintException.Constraint constraint, long count, long bound) {
                    return HELD;
                }
            }).build();
    private static final UriTemplateValue<Boolean> TEMPLATE_NOTHING = (text, from, to, level) -> Boolean.TRUE;

    @BeforeAll
    static void measurable() {
        assumeTrue(AllocationProbe.supported(), "needs HotSpot's per-thread allocation counter");
    }

    @Test
    void aTextTooLong() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("A text too long");
        ledger.none("IriFormat of URI, isValid", () -> sink = URI.isValid(LONG));
        ledger.none("IriFormat.STANDARD.isValid StringBuilder", () -> sink = IriFormat.STANDARD.isValid(BUILDER));
        ledger.none("IriFormat of URI, tryReadIri", () -> sink = URI.tryReadIri(LONG));
        ledger.none("IriFormat.STANDARD.tryReadValue, a value function that builds nothing",
                () -> sink = IriFormat.STANDARD.tryReadValue(LONG, REFERENCE_NOTHING));
        ledger.throwsAtMost("the same, readValue of octets, a held refusal", RuntimeException.class,
                () -> sink = REFERENCE_HELD.readValue(OCTETS, 0, OCTETS.length, REFERENCE_NOTHING), 16);
        ledger.throwsAtMost("IriFormat of URI, readIri", IriConstraintException.class, () -> sink = URI.readIri(LONG),
                2904);
        ledger.none("UriTemplateFormat.STANDARD.isValid", () -> sink = UriTemplateFormat.STANDARD.isValid(LONG));
        ledger.none("UriTemplateFormat.STANDARD.tryReadUriTemplate StringBuilder",
                () -> sink = UriTemplateFormat.STANDARD.tryReadUriTemplate(BUILDER));
        ledger.throwsAtMost("UriTemplateFormat.STANDARD.readUriTemplate", UriTemplateConstraintException.class,
                () -> sink = UriTemplateFormat.STANDARD.readUriTemplate(LONG), 2904);
        ledger.none("UriTemplateFormat.STANDARD.tryReadValue, a value that builds nothing",
                () -> sink = UriTemplateFormat.STANDARD.tryReadValue(LONG, TEMPLATE_NOTHING));
        ledger.none("allowDotAtomDomain format .isValid", () -> sink = DOT_ATOM.isValid(LONG_MAILBOX));
        ledger.none("allowDotAtomDomain format .tryReadMailbox", () -> sink = DOT_ATOM.tryReadMailbox(LONG_MAILBOX));
        ledger.none("allowDotAtomDomain format .tryReadValue, a value that builds nothing",
                () -> sink = DOT_ATOM.tryReadValue(LONG_MAILBOX, MAILBOX_NOTHING));
        ledger.throwsAtMost("the same, readValue of octets, a held refusal", RuntimeException.class,
                () -> sink = MAILBOX_HELD.readValue(OCTETS, 0, OCTETS.length, MAILBOX_NOTHING), 16);
        ledger.throwsAtMost("allowDotAtomDomain format .readMailbox", MailboxConstraintException.class,
                () -> sink = DOT_ATOM.readMailbox(LONG_MAILBOX), 2904);
    }

    @Test
    void aLabelTooLong() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("A label too long");
        ledger.none("HostNameFormat.STANDARD.isValid", () -> sink = HostNameFormat.STANDARD.isValid(LONG_LABEL));
        ledger.none("HostNameFormat.STANDARD.tryReadHostName",
                () -> sink = HostNameFormat.STANDARD.tryReadHostName(LONG_LABEL));
    }
}
