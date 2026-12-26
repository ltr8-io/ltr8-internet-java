package io.ltr8.internet;

/**
 * Thrown by a read of {@link CidrInet4NetworkFormat} or {@link CidrInet6NetworkFormat} with its default refusal when
 * the text is a network and the format's options refuse it, and by a write that refuses a network: a different type
 * from {@link CidrSyntaxException} so that text not of the format and a value outside the options are told apart.
 * {@link #constraint()} names what refused it; the message is for reading, and may change.
 */
public final class CidrConstraintException extends CidrNetworkParserException {

    /**
     * What refused the network, in the order a format judges them. A minor version may add a constraint; a caller that
     * matches every constraint keeps a default arm. A new kind of refusal, a subtype {@link CidrNetworkParserException}
     * permits, is a change a caller sees: it breaks a switch over the kinds with no {@code default}.
     */
    public enum Constraint {

        /** A bit past the prefix is set, so the value is an address inside a network rather than the network. */
        ZERO_HOST_BITS,

        /** The prefix length is below {@code minPrefix}. */
        MIN_PREFIX,

        /** The prefix length is above {@code maxPrefix}. */
        MAX_PREFIX,

        /** The network is a subnet of none of the {@code within} networks, a list that is not empty. */
        WITHIN,

        /** The network overlaps one of the {@code excluding} networks: lies inside it, or holds it. */
        EXCLUDING
    }

    private final Constraint constraint;

    CidrConstraintException(Constraint constraint) {
        super("the network " + switch (constraint) {
            case ZERO_HOST_BITS -> "has a bit set past its prefix";
            case MIN_PREFIX -> "has a prefix length below the minimum";
            case MAX_PREFIX -> "has a prefix length above the maximum";
            case WITHIN -> "is a subnet of none of the networks it must lie within";
            case EXCLUDING -> "overlaps an excluded network";
        });
        this.constraint = constraint;
    }

    /** What refused the network. */
    public Constraint constraint() {
        return constraint;
    }
}
