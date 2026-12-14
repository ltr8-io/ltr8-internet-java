package io.ltr8.internet;

import io.ltr8.internet.MailboxConstraintException.Constraint;
import io.ltr8.internet.MailboxSyntaxException.Reason;

/**
 * Answers a parse's refusal of a mailbox, given as arguments and not as an exception: what a parse calls in place of
 * throwing, so that the caller decides what a refusal is. Each method returns the parse's result or throws: the caller's
 * own exception, the value the parse would have made, or a replacement. What it returns is not judged again.
 *
 * <p>Each receives the sequence and the range the parse was given, so that a function capturing nothing serves every
 * call and nothing is allocated for a refusal it handles. The sequence must not be retained past the call; read from
 * octets, it is the octets, each the character of its value, and an index counts octets. Every refusal is of the text:
 * only a parser with {@code allowDotAtomDomain} refuses a length, and no option refuses a mailbox that was read.
 *
 * @param <T> the value the parse returns
 */
@FunctionalInterface
public interface MailboxRefusal<T> {

    /**
     * Answers text over {@code [from, to)} of {@code text} that is not a mailbox under the parser's options.
     *
     * @param reason what was wrong, as {@link MailboxSyntaxException#reason()} says it
     * @param index where, as {@link MailboxSyntaxException#index()} says it: into {@code text}, or -1 where the
     *              reason names no index
     * @return the parse's result
     */
    T syntax(CharSequence text, int from, int to, Reason reason, int index);

    /**
     * Answers text over {@code [from, to)} of {@code text} whose length breaks {@code constraint}. It is judged before
     * anything else of the text, which may be no mailbox.
     *
     * @param limit the parser's {@code minLength} or {@code maxLength}, the one {@code constraint} names, in UTF-8 bytes
     * @return the parse's result
     * @throws MailboxConstraintException unless overridden, as {@code parse} throws it
     */
    default T length(CharSequence text, int from, int to, Constraint constraint, int limit) {
        return MailboxRefusal.<T>throwing().length(text, from, to, constraint, limit);
    }

    /**
     * The refusal {@code parse} uses: it throws the {@link MailboxSyntaxException} or the
     * {@link MailboxConstraintException} {@code parse} throws, with its reason, index, constraint and message, and
     * returns nothing, so it serves a parse of any value.
     */
    @SuppressWarnings("unchecked")
    static <T> MailboxRefusal<T> throwing() {
        return (MailboxRefusal<T>) ThrowingRefusal.MAILBOX;
    }
}
