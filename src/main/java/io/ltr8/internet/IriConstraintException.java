package io.ltr8.internet;

/**
 * Thrown by a read of {@link IriFormat} with its default refusal when the format's options refuse a text for its
 * length, or the reference it is, and by a write that refuses one: a different type from {@link IriSyntaxException} so
 * that text not of the format and what is outside the options are told apart. {@link #constraint()} names the option,
 * {@link #bound()} the figure a length was held to and {@link #count()} the text's length; the message is for reading,
 * and may change.
 */
public final class IriConstraintException extends IriReferenceParserException {

    /**
     * The option that refused the text or the reference, in the order a format judges them. A minor version may add a
     * constraint; a caller that matches every constraint keeps a default arm. A new kind of refusal, a subtype
     * {@link IriReferenceParserException} permits, is a change a caller sees: it breaks a switch over the kinds with no
     * {@code default}.
     */
    public enum Constraint {

        /** The text has fewer code points than {@code minLength}. It may be no reference. */
        MIN_LENGTH,

        /** The text has more code points than {@code maxLength}, which every format has. It may be no reference. */
        MAX_LENGTH,

        /** The reference is relative, and {@code allowRelative} is false. */
        ALLOW_RELATIVE,

        /** The reference has no scheme, or one outside {@code schemes}, a list that is not empty. */
        SCHEMES,

        /** The reference has a fragment, an empty one included, and {@code allowFragment} is false. */
        ALLOW_FRAGMENT
    }

    private final Constraint constraint;
    private final int bound;
    /** The code points of the text a length was held to, or -1. */
    private final long count;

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
        this.bound = -1;
        this.count = -1;
    }

    /**
     * {@code constraint} is {@code MIN_LENGTH} or {@code MAX_LENGTH}, which refuses the text and knows no reference, and
     * {@code count} the text's code points.
     */
    IriConstraintException(Constraint constraint, int bound, long count) {
        super(LengthBound.refusal(constraint == Constraint.MIN_LENGTH, bound));
        this.constraint = constraint;
        this.bound = bound;
        this.count = count;
    }

    /** The option that refused the text or the reference. */
    public Constraint constraint() {
        return constraint;
    }

    /**
     * The format's {@code minLength} or {@code maxLength} in code points, the one {@link #constraint()} names, where it
     * is {@code MIN_LENGTH} or {@code MAX_LENGTH}; -1 for every other constraint. It is the option's figure and nothing
     * of the text.
     */
    public int bound() {
        return bound;
    }

    /**
     * The length in code points of the text {@link #constraint()} held to {@link #bound()}, where it is
     * {@code MIN_LENGTH} or {@code MAX_LENGTH}: of the text read, or of the text a write would have written; -1 for every
     * other constraint. It is a count and nothing of the text.
     */
    public long count() {
        return count;
    }
}
