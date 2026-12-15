package io.ltr8.internet;

import java.util.Optional;

/**
 * Thrown by {@link IriReferenceParser#parse} when the parser's options refuse a text for its length, or the reference
 * it is: a different type from {@link IriSyntaxException} so that text not of the format and what is outside the
 * options are told apart. {@link #constraint()} names the option and {@link #iri()} is the reference refused; the
 * message is for reading, and may change.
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
    private final transient Iri iri;

    IriConstraintException(Constraint constraint, Iri iri) {
        super(Userinfo.quote(iri.text(), 0, iri.text().length()) + switch (constraint) {
            case ALLOW_RELATIVE -> " is a relative reference, and a scheme is required";
            case SCHEMES -> iri.isRelative() ? " has no scheme, and one of a list is required"
                    : " has a scheme outside the list admitted";
            case ALLOW_FRAGMENT -> " has a fragment, which is refused";
            case MIN_LENGTH, MAX_LENGTH -> throw new IllegalArgumentException(constraint + " refuses a text");
        });
        this.constraint = constraint;
        this.iri = iri;
    }

    /** {@code constraint} is {@code MIN_LENGTH} or {@code MAX_LENGTH}, which refuses the text and knows no reference. */
    IriConstraintException(Constraint constraint, int limit, CharSequence text, int from, int to) {
        super(LengthLimit.refusal(constraint == Constraint.MIN_LENGTH, limit, Userinfo.quote(text, from, to)));
        this.constraint = constraint;
        this.iri = null;
    }

    /** The option that refused the text or the reference. */
    public Constraint constraint() {
        return constraint;
    }

    /**
     * The reference refused, or empty where {@link #constraint()} is {@link Constraint#MIN_LENGTH} or
     * {@link Constraint#MAX_LENGTH}: a text refused for its length is not read.
     */
    public Optional<Iri> iri() {
        return Optional.ofNullable(iri);
    }
}
