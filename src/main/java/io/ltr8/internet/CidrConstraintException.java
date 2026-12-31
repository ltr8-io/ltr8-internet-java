package io.ltr8.internet;

/**
 * Thrown by a read of {@link Ipv4NetworkFormat} or {@link Ipv6NetworkFormat} with its default refusal when
 * the text is a network and the format's options refuse it, and by a write that refuses a network: a different type
 * from {@link CidrSyntaxException} so that text not of the format and a value outside the options are told apart.
 * {@link #constraint()} names what refused it and {@link #bound()} a prefix bound's figure; the message is for reading,
 * and may change.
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

    private static final Constraint[] CONSTRAINTS = Constraint.values();
    /** A prefix bound, -1 to 128, above the bits of the constraint's ordinal. */
    private static final int SHIFT = 8;

    /**
     * The constraint's ordinal in the low {@link #SHIFT} bits and the bound above them, in one field: a second field
     * would make each refusal eight bytes larger, which the allocation tests hold it to.
     */
    private final int packed;

    /** {@code constraint} has no figure: {@code ZERO_HOST_BITS}, {@code WITHIN} or {@code EXCLUDING}. */
    CidrConstraintException(Constraint constraint) {
        this(constraint, -1);
    }

    /** {@code bound} is the format's {@code minPrefix} or {@code maxPrefix}, the one {@code constraint} names. */
    CidrConstraintException(Constraint constraint, long bound) {
        super("the network " + switch (constraint) {
            case ZERO_HOST_BITS -> "has a bit set past its prefix";
            case MIN_PREFIX -> "has a prefix length below the minimum";
            case MAX_PREFIX -> "has a prefix length above the maximum";
            case WITHIN -> "is a subnet of none of the networks it must lie within";
            case EXCLUDING -> "overlaps an excluded network";
        });
        this.packed = (int) Math.max(-1, Math.min(bound, Integer.MAX_VALUE >> SHIFT)) << SHIFT | constraint.ordinal();
    }

    /** What refused the network. */
    public Constraint constraint() {
        return CONSTRAINTS[packed & (1 << SHIFT) - 1];
    }

    /**
     * The format's {@code minPrefix} or {@code maxPrefix}, the one {@link #constraint()} names, where it is
     * {@code MIN_PREFIX} or {@code MAX_PREFIX}, which a read and a write hand a caller's refusal as {@code bound}; -1
     * for every other constraint, which has no figure: {@code ZERO_HOST_BITS}, {@code WITHIN} and {@code EXCLUDING}. It
     * is the option's figure, and nothing of the text: the prefix length read is not carried.
     */
    public long bound() {
        return packed >> SHIFT;
    }
}
