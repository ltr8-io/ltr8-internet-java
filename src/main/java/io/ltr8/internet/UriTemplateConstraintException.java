package io.ltr8.internet;

/**
 * Thrown by a read of {@link UriTemplateFormat} with its default refusal when the format's options refuse a text for
 * its length, or the template it is, and by a write that refuses one: a different type from
 * {@link UriTemplateSyntaxException} so that text not of the format and what is outside the options are told apart.
 * {@link #constraint()} names the option, and {@link #bound()} the figure a length was held to; the message is for
 * reading, and may change.
 */
public final class UriTemplateConstraintException extends UriTemplateParserException {

    /**
     * The option that refused the text or the template, in the order a format judges them. A minor version may add a
     * constraint; a caller that matches every constraint keeps a default arm. A new kind of refusal, a subtype
     * {@link UriTemplateParserException} permits, is a change a caller sees: it breaks a switch over the kinds with no
     * {@code default}.
     */
    public enum Constraint {

        /** The text has fewer code points than {@code minLength}. It may be no template. */
        MIN_LENGTH,

        /** The text has more code points than {@code maxLength}, which every format has. It may be no template. */
        MAX_LENGTH,

        /** The template's {@link UriTemplate#level()} is above {@code maxLevel}. */
        MAX_LEVEL
    }

    private final Constraint constraint;
    private final int bound;

    UriTemplateConstraintException(int maxLevel, int level) {
        super("the template is a Level " + level + " template, above the maximum, " + maxLevel);
        this.constraint = Constraint.MAX_LEVEL;
        this.bound = -1;
    }

    /** {@code constraint} is {@code MIN_LENGTH} or {@code MAX_LENGTH}, which refuses the text and knows no template. */
    UriTemplateConstraintException(Constraint constraint, int bound) {
        super(LengthBound.refusal(constraint == Constraint.MIN_LENGTH, bound));
        this.constraint = constraint;
        this.bound = bound;
    }

    /** The option that refused the text or the template. */
    public Constraint constraint() {
        return constraint;
    }

    /**
     * The format's {@code minLength} or {@code maxLength} in code points, the one {@link #constraint()} names, where it
     * is {@code MIN_LENGTH} or {@code MAX_LENGTH}; -1 for every other constraint, {@code MAX_LEVEL} included, whose
     * figure it does not carry. It is the option's figure and nothing of the text.
     */
    public int bound() {
        return bound;
    }
}
