package io.ltr8.internet;

import static io.ltr8.internet.AllocationProbe.sink;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What a read of a mailbox allocates: on success, beyond the value it returns; on a refusal, by the throwing form
 * and by the forms that do not throw. The README's table states these figures, and this test holds each.
 *
 * <p>A mailbox's value is its text: a {@code String} taken whole is the value's own, and a range or another
 * {@link CharSequence} is copied once into it, which the value is built over here too. Read from octets, a function is
 * handed them as a {@link CharSequence}, which is the one allocation of that read.
 */
class MailboxParseAllocationTest {

    /** A mailbox's value as the read builds it: its constructor is private, so it is reached by a handle. */
    private static final MethodHandle MAILBOX;

    static {
        try {
            MAILBOX = MethodHandles.privateLookupIn(Mailbox.class, MethodHandles.lookup()).findConstructor(
                    Mailbox.class, MethodType.methodType(void.class, String.class, int.class));
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static final String TEXT = "ada.lovelace@example.com";
    private static final int AT = TEXT.indexOf('@');
    private static final String IN_BUFFER = "To: <ada.lovelace@example.com>";
    private static final int FROM = IN_BUFFER.indexOf('<') + 1;
    private static final int TO = IN_BUFFER.indexOf('>');
    private static final StringBuilder BUILDER = new StringBuilder(TEXT);
    private static final String REFUSED = "ada..lovelace@example.com";
    private static final StringBuilder REFUSED_BUILDER = new StringBuilder(REFUSED);
    private static final byte[] BYTES = TEXT.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    private static final MailboxFormat SMTP = MailboxFormat.STANDARD;
    private static final MailboxFormat DOT_ATOM = MailboxFormat.builder().allowDotAtomDomain(true).build();
    private static final MailboxValue<Boolean> VALID = (text, from, to, at) -> Boolean.TRUE;

    @BeforeAll
    static void measurable() {
        assumeTrue(AllocationProbe.supported(), "needs HotSpot's per-thread allocation counter");
    }

    @BeforeAll
    static void theValueIsBuiltAsTheReadBuildsIt() {
        Mailbox direct = mailbox(TEXT);
        assertEquals(SMTP.readMailbox(TEXT), direct);
        assertEquals(SMTP.readMailbox(IN_BUFFER, FROM, TO), direct);
        assertEquals(direct.localPart(), SMTP.readMailbox(BUILDER).localPart());
    }

    private static Mailbox mailbox(String text) {
        try {
            return (Mailbox) MAILBOX.invokeExact(text, AT);
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void mailbox() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("Mailbox");
        Runnable value = () -> sink = mailbox(TEXT);
        Runnable copied = () -> sink = mailbox(IN_BUFFER.substring(FROM, TO));
        Runnable built = () -> sink = mailbox(BUILDER.toString());
        ledger.noneBeyond("MailboxFormat.STANDARD.readMailbox \"" + TEXT + "\"", () -> sink = SMTP.readMailbox(TEXT),
                value);
        ledger.noneBeyond("readMailbox ranged", () -> sink = SMTP.readMailbox(IN_BUFFER, FROM, TO), copied);
        ledger.noneBeyond("readMailbox StringBuilder", () -> sink = SMTP.readMailbox(BUILDER), built);
        ledger.beyondAtMost("tryReadMailbox", () -> sink = SMTP.tryReadMailbox(TEXT), value, 16);
        ledger.beyondAtMost("tryReadMailbox ranged", () -> sink = SMTP.tryReadMailbox(IN_BUFFER, FROM, TO), copied,
                16);
        ledger.beyondAtMost("tryReadMailbox StringBuilder", () -> sink = SMTP.tryReadMailbox(BUILDER), built, 16);
        ledger.none("isValid", () -> sink = SMTP.isValid(TEXT));
        ledger.none("isValid ranged", () -> sink = SMTP.isValid(IN_BUFFER, FROM, TO));
        ledger.none("isValid StringBuilder", () -> sink = SMTP.isValid(BUILDER));
        ledger.throwsAtMost("readMailbox refused \"" + REFUSED + "\"", MailboxSyntaxException.class,
                () -> sink = SMTP.readMailbox(REFUSED), 2944);
        ledger.none("tryReadMailbox refused", () -> sink = SMTP.tryReadMailbox(REFUSED));
        ledger.none("isValid refused", () -> sink = SMTP.isValid(REFUSED));
        ledger.none("isValid refused StringBuilder", () -> sink = SMTP.isValid(REFUSED_BUILDER));
        ledger.noneBeyond("an allowDotAtomDomain format's readMailbox", () -> sink = DOT_ATOM.readMailbox(TEXT), value);
        ledger.none("an allowDotAtomDomain format's isValid", () -> sink = DOT_ATOM.isValid(TEXT));
        ledger.none("readValue of a Boolean value function", () -> sink = SMTP.readValue(TEXT, VALID));
        ledger.none("the same by tryReadValue, refused", () -> sink = SMTP.tryReadValue(REFUSED, VALID));
        ledger.atMost("the same by readValue, of octets", () -> sink = SMTP.readValue(BYTES, 0, BYTES.length, VALID),
                16);
    }
}
