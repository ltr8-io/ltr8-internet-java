package io.ltr8.internet;

/**
 * Thrown by a read of {@link UriTemplateFormat} with its default refusal when the format's options refuse a text for
 * its length, or the template it is, and by a write that refuses one: a different type from
 * {@link UriTemplateSyntaxException} so that text not of the format and what is outside the options are told apart.
 * {@link #constraint()} names the option, {@link #bound()} its figure, a length's or a level's, and {@link #count()}
 * the text's length; the message is for reading, and may change.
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
    /** Held as an {@code int}, which every option's figure fits. */
    private final int bound;
    /** The code points of the text a length was held to, or -1. */
    private final long count;

    /** Of {@code MAX_LEVEL}: the message states the format's {@code maxLevel} and not the template's level. */
    UriTemplateConstraintException(long maxLevel) {
        super("the template's level is above the maximum, " + LengthBound.narrow(maxLevel));
        this.constraint = Constraint.MAX_LEVEL;
        this.bound = LengthBound.narrow(maxLevel);
        this.count = -1;
    }

    /**
     * {@code constraint} is {@code MIN_LENGTH} or {@code MAX_LENGTH}, which refuses the text and knows no template, and
     * {@code count} the text's code points.
     */
    UriTemplateConstraintException(Constraint constraint, long bound, long count) {
        super(LengthBound.refusal(constraint == Constraint.MIN_LENGTH, LengthBound.narrow(bound)));
        this.constraint = constraint;
        this.bound = LengthBound.narrow(bound);
        this.count = count;
    }

    /** The option that refused the text or the template. */
    public Constraint constraint() {
        return constraint;
    }

    /**
     * The figure of the option {@link #constraint()} names: the format's {@code minLength} or {@code maxLength} in code
     * points, or its {@code maxLevel} for {@code MAX_LEVEL}, which a read and a write hand a caller's refusal as
     * {@code bound}. It is the option's figure and nothing of the text: the template's level is not carried.
     */
    public long bound() {
        return bound;
    }

    /**
     * The length in code points of the text {@link #constraint()} held to {@link #bound()}, where it is
     * {@code MIN_LENGTH} or {@code MAX_LENGTH}: of the text read, or of the text a write would have written; -1 for every
     * other constraint, {@code MAX_LEVEL} included. It is a count and nothing of the text.
     */
    public long count() {
        return count;
    }
}
