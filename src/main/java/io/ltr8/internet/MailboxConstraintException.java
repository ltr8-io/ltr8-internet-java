package io.ltr8.internet;

/**
 * Thrown by a read of a text whose length is not one its {@link MailboxFormat} takes, with the format's default
 * refusal, and by a write of such a text: the text is longer than {@code maxLength}, or shorter than
 * {@code minLength}, which a format with {@code allowDotAtomDomain} alone has. {@link #constraint()} says which, and is
 * the same in every port of this library, and {@link #bound()} the figure the length was held to; the message is for
 * reading, and may change.
 *
 * <p>The length is judged before anything else of the text, so a text refused for it may be no mailbox. A text that is
 * none, of a length the format takes, is refused with a {@link MailboxSyntaxException}.
 */
public final class MailboxConstraintException extends MailboxParserException {

    /**
     * The option that refused a text for its length, which is counted in code points. A minor version may add a
     * constraint; a caller that matches every constraint keeps a default arm. A new kind of refusal, a subtype
     * {@link MailboxParserException} permits, is a change a caller sees: it breaks a switch over the kinds with no
     * {@code default}.
     */
    public enum Constraint {

        /** The text has fewer code points than {@code minLength}. */
        MIN_LENGTH,

        /** The text has more code points than {@code maxLength}. */
        MAX_LENGTH
    }

    private final Constraint constraint;
    private final int bound;

    MailboxConstraintException(Constraint constraint, int bound) {
        super(LengthBound.refusal(constraint == Constraint.MIN_LENGTH, bound));
        this.constraint = constraint;
        this.bound = bound;
    }

    /** The option that refused the text. */
    public Constraint constraint() {
        return constraint;
    }

    /** The format's {@code minLength} or {@code maxLength} in code points, the one {@link #constraint()} names. */
    public int bound() {
        return bound;
    }
}
