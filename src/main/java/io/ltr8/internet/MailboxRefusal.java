package io.ltr8.internet;

import io.ltr8.internet.MailboxConstraintException.Constraint;
import io.ltr8.internet.MailboxSyntaxException.Reason;
import java.util.Objects;

/**
 * Answers a parse's refusal of a mailbox, given as arguments and not as an exception: what a parse calls in place of
 * throwing, so that the caller decides what a refusal is. Each method returns the parse's result or throws: the caller's
 * own exception, the value the parse would have made, or a replacement. What it returns is not judged again.
 *
 * <p>Each receives the sequence and the range the parse was given, so that a function capturing nothing serves every
 * call and nothing is allocated for a refusal it handles. The sequence must not be retained past the call; read from
 * octets, it is the octets, each the character of its value, and an index counts octets. Every refusal is of the text:
 * only a parser with {@code allowDotAtomDomain} refuses a length, and no option refuses a mailbox that was read.
 * {@link #of} makes a refusal of a function for each method.
 *
 * <p>An engine's internal type, which no caller sees: a format's {@code ReadRefusal} and {@code WriteRefusal} are.
 *
 * @param <T> the value the parse returns
 */
interface MailboxRefusal<T> {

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
     * @param bound the parser's {@code minLength} or {@code maxLength}, the one {@code constraint} names, in code points
     * @return the parse's result
     */
    T length(CharSequence text, int from, int to, Constraint constraint, int bound);

    /**
     * The refusal each of whose methods calls the function given for it, of the same name.
     *
     * @throws NullPointerException if a function is null
     */
    static <T> MailboxRefusal<T> of(SyntaxFunction<? extends T> syntax, LengthFunction<? extends T> length) {
        Objects.requireNonNull(syntax, "syntax");
        Objects.requireNonNull(length, "length");
        return new MailboxRefusal<>() {
            @Override
            public T syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return syntax.syntax(text, from, to, reason, index);
            }
            @Override
            public T length(CharSequence text, int from, int to, Constraint broken, int bound) {
                return length.length(text, from, to, broken, bound);
            }
        };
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

    /**
     * {@link #syntax} as a function of its own, for {@link #of}.
     *
     * @param <T> the value the parse returns
     */
    @FunctionalInterface
    interface SyntaxFunction<T> {
        /** As {@link MailboxRefusal#syntax}. */
        T syntax(CharSequence text, int from, int to, Reason reason, int index);
    }

    /**
     * {@link #length} as a function of its own, for {@link #of}.
     *
     * @param <T> the value the parse returns
     */
    @FunctionalInterface
    interface LengthFunction<T> {
        /** As {@link MailboxRefusal#length}. */
        T length(CharSequence text, int from, int to, Constraint constraint, int bound);
    }
}
