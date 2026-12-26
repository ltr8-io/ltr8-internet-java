package io.ltr8.internet;

/**
 * Thrown by a read of {@link Inet4AddressFormat} or {@link Inet6AddressFormat} with its default refusal when the text
 * is an address and the format's options refuse it, and by a write that refuses an address: a different type from
 * {@link InternetAddressSyntaxException} so that text not of the format and a value outside the options are told apart.
 * {@link #constraint()} names the option; the message is for reading, and may change.
 */
public final class InternetAddressConstraintException extends InternetAddressParserException {

    /**
     * The option that refused the address. A minor version may add a constraint; a caller that matches every constraint
     * keeps a default arm. A new kind of refusal, a subtype {@link InternetAddressParserException} permits, is a change
     * a caller sees: it breaks a switch over the kinds with no {@code default}.
     */
    public enum Constraint {

        /** The address lies inside none of the {@code within} networks, a list that is not empty. */
        WITHIN,

        /** The address lies inside one of the {@code excluding} networks. */
        EXCLUDING
    }

    private final Constraint constraint;

    InternetAddressConstraintException(Constraint constraint) {
        super(constraint == Constraint.WITHIN ? "the address lies inside none of the networks it must lie within"
                : "the address lies inside an excluded network");
        this.constraint = constraint;
    }

    /** The option that refused the address. */
    public Constraint constraint() {
        return constraint;
    }
}
