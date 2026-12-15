package io.ltr8.internet;

/**
 * Thrown by {@link UriTemplateParser#parse} when the parser's options refuse a text for its length, or the template it
 * is: a different type from {@link UriTemplateSyntaxException} so that text not of the format and what is outside the
 * options are told apart. {@link #constraint()} names the option; the message is for reading, and may change.
 */
public final class UriTemplateConstraintException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    /**
     * The option that refused the text or the template, in the order a parser judges them. A minor
     * version may add a constraint; a caller that matches every constraint keeps a default arm.
     */
    public enum Constraint {

        /** The text has fewer code points than {@code minLength}. It may be no template. */
        MIN_LENGTH,

        /** The text has more code points than {@code maxLength}, which every parser has. It may be no template. */
        MAX_LENGTH,

        /** The template's {@link UriTemplate#level()} is above {@code maxLevel}. */
        MAX_LEVEL
    }

    private final Constraint constraint;

    UriTemplateConstraintException(int maxLevel, int level) {
        super("the template is a Level " + level + " template, above the maximum, " + maxLevel);
        this.constraint = Constraint.MAX_LEVEL;
    }

    /** {@code constraint} is {@code MIN_LENGTH} or {@code MAX_LENGTH}, which refuses the text and knows no template. */
    UriTemplateConstraintException(Constraint constraint, int limit) {
        super(LengthLimit.refusal(constraint == Constraint.MIN_LENGTH, limit));
        this.constraint = constraint;
    }

    /** The option that refused the text or the template. */
    public Constraint constraint() {
        return constraint;
    }
}
