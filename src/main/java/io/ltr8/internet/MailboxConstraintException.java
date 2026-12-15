package io.ltr8.internet;

/**
 * Thrown by a parse of a text whose length is not one its parser takes, and by nothing else: the text is longer than
 * {@code maxLength}, or shorter than {@code minLength}, which a {@link MailboxParser} with {@code allowDotAtomDomain}
 * alone has. {@link #constraint()} says which, and is the same in every port of this library; the message is for
 * reading, and may change.
 *
 * <p>The length is judged before anything else of the text, so a text refused for it may be no mailbox. A text that is
 * none, of a length the parser takes, is refused with a {@link MailboxSyntaxException}.
 */
public final class MailboxConstraintException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    /**
     * The option that refused a text for its length, which is counted in code points. A minor
     * version may add a constraint; a caller that matches every constraint keeps a default arm.
     */
    public enum Constraint {

        /** The text has fewer code points than {@code minLength}. */
        MIN_LENGTH,

        /** The text has more code points than {@code maxLength}. */
        MAX_LENGTH
    }

    private final Constraint constraint;

    MailboxConstraintException(Constraint constraint, int limit, CharSequence text, int from, int to) {
        super(LengthLimit.refusal(constraint == Constraint.MIN_LENGTH, limit, Octets.quote(text, from, to)));
        this.constraint = constraint;
    }

    /** The option that refused the text. */
    public Constraint constraint() {
        return constraint;
    }
}
