package io.ltr8.internet;

import io.ltr8.internet.MailboxConstraintException.Constraint;
import io.ltr8.internet.MailboxSyntaxException.Reason;

/**
 * Answers a read's refusal of a mailbox, given as arguments and not as an exception: what a read calls in place of
 * throwing, so that the caller decides what a refusal is. Each method returns the read's result or throws: the caller's
 * own exception, the value the read would have made, or a replacement. What it returns is not judged again.
 *
 * <p>Each receives the sequence and the range the read was given, so that a function capturing nothing serves every
 * call and nothing is allocated for a refusal it handles. The sequence must not be retained past the call; read from
 * octets, it is the octets, each the character of its value, and an index counts octets. Every refusal is of the text:
 * only a parser with {@code allowDotAtomDomain} refuses a length, and no option refuses a mailbox that was read.
 *
 * <p>An engine's internal type, which no caller sees: a format's {@code ReadRefusal} and {@code WriteRefusal} are.
 *
 * @param <T> the value the read returns
 */
interface MailboxRefusal<T> {

    /**
     * Answers text over {@code [from, to)} of {@code text} that is not a mailbox under the parser's options.
     *
     * @param reason what was wrong, as {@link MailboxSyntaxException#reason()} says it
     * @param index where, as {@link MailboxSyntaxException#index()} says it: into {@code text}, or -1 where the
     *              reason names no index
     * @return the read's result
     */
    T syntax(CharSequence text, int from, int to, Reason reason, int index);

    /**
     * Answers text over {@code [from, to)} of {@code text} whose length breaks {@code constraint}. It is judged before
     * anything else of the text, which may be no mailbox.
     *
     * @param bound the parser's {@code minLength} or {@code maxLength}, the one {@code constraint} names, in code points
     * @return the read's result
     */
    T length(CharSequence text, int from, int to, Constraint constraint, int bound);
}
