package io.ltr8.internet;

/**
 * Thrown by {@link IriReferenceParser#parse} when the parser's options refuse a text for its length, or the reference
 * it is: a different type from {@link IriSyntaxException} so that text not of the format and what is outside the
 * options are told apart. {@link #constraint()} names the option; the message is for reading, and may change.
 */
public final class IriConstraintException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    /**
     * The option that refused the text or the reference, in the order a parser judges them. A minor
     * version may add a constraint; a caller that matches every constraint keeps a default arm.
     */
    public enum Constraint {

        /** The text has fewer code points than {@code minLength}. It may be no reference. */
        MIN_LENGTH,

        /** The text has more code points than {@code maxLength}, which every parser has. It may be no reference. */
        MAX_LENGTH,

        /** The reference is relative, and {@code allowRelative} is false. */
        ALLOW_RELATIVE,

        /** The reference has no scheme, or one outside {@code schemes}, a list that is not empty. */
        SCHEMES,

        /** The reference has a fragment, an empty one included, and {@code allowFragment} is false. */
        ALLOW_FRAGMENT
    }

    private final Constraint constraint;

    /** {@code hasScheme} words {@link Constraint#SCHEMES}, which refuses a reference with no scheme or another. */
    IriConstraintException(Constraint constraint, boolean hasScheme) {
        super("the reference " + switch (constraint) {
            case ALLOW_RELATIVE -> "is a relative reference, and a scheme is required";
            case SCHEMES -> hasScheme ? "has a scheme outside the list admitted"
                    : "has no scheme, and one of a list is required";
            case ALLOW_FRAGMENT -> "has a fragment, which is refused";
            case MIN_LENGTH, MAX_LENGTH -> throw new IllegalArgumentException(constraint + " refuses a text");
        });
        this.constraint = constraint;
    }

    /** {@code constraint} is {@code MIN_LENGTH} or {@code MAX_LENGTH}, which refuses the text and knows no reference. */
    IriConstraintException(Constraint constraint, int limit) {
        super(LengthLimit.refusal(constraint == Constraint.MIN_LENGTH, limit));
        this.constraint = constraint;
    }

    /** The option that refused the text or the reference. */
    public Constraint constraint() {
        return constraint;
    }
}
