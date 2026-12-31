package io.ltr8.internet;

/**
 * Thrown by a read of a text whose length is not one its {@link MailboxFormat} takes, with the format's default
 * refusal, and by a write of such a text: the text is longer than {@code maxLength}, or shorter than
 * {@code minLength}, which a format with {@code allowDotAtomDomain} alone has. {@link #constraint()} says which, and is
 * the same in every port of this library, {@link #bound()} the figure the length was held to and {@link #count()} the
 * text's length; the message is for reading, and may change.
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
    /** Held as an {@code int}, which every option's figure fits. */
    private final int bound;
    private final long count;

    /** {@code count} is the text's code points. */
    MailboxConstraintException(Constraint constraint, long bound, long count) {
        super(LengthBound.refusal(constraint == Constraint.MIN_LENGTH, LengthBound.narrow(bound)));
        this.constraint = constraint;
        this.bound = LengthBound.narrow(bound);
        this.count = count;
    }

    /** The option that refused the text. */
    public Constraint constraint() {
        return constraint;
    }

    /** The format's {@code minLength} or {@code maxLength} in code points, the one {@link #constraint()} names. */
    public long bound() {
        return bound;
    }

    /**
     * The length in code points of the text {@link #constraint()} held to {@link #bound()}: of the text read, or of the
     * text a write would have written. Every constraint is a length, so every refusal has one. It is a count and nothing
     * of the text.
     */
    public long count() {
        return count;
    }
}
