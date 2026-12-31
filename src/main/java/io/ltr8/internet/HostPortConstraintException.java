package io.ltr8.internet;

/**
 * Thrown by a read of {@link HostPortFormat} with its default refusal when the text is a host and port and the
 * format's port bounds refuse it, and by a write that refuses one: a different type from
 * {@link HostPortSyntaxException} so that text not of the format and a value outside the options are told apart.
 * {@link #constraint()} names the option and {@link #bound()} its figure; the message is for reading, and may change.
 */
public final class HostPortConstraintException extends HostPortParserException {

    /**
     * The option that refused the value, in the order a format judges them. A minor version may add a constraint; a
     * caller that matches every constraint keeps a default arm. A new kind of refusal, a subtype
     * {@link HostPortParserException} permits, is a change a caller sees: it breaks a switch over the kinds with no
     * {@code default}.
     */
    public enum Constraint {

        /** The port is below {@code minPort}. */
        MIN_PORT,

        /** The port is above {@code maxPort}. */
        MAX_PORT
    }

    private final Constraint constraint;
    /** Held as an {@code int}, which every option's figure fits. */
    private final int bound;

    /** {@code bound} is the format's {@code minPort} or {@code maxPort}, the one {@code constraint} names. */
    HostPortConstraintException(Constraint constraint, long bound) {
        super("the text " + switch (constraint) {
            case MIN_PORT -> "has a port below the minimum";
            case MAX_PORT -> "has a port above the maximum";
        });
        this.constraint = constraint;
        this.bound = LengthBound.narrow(bound);
    }

    /** The option that refused the value. */
    public Constraint constraint() {
        return constraint;
    }

    /**
     * The format's {@code minPort} or {@code maxPort}, the one {@link #constraint()} names, which a read and a write
     * hand a caller's refusal as {@code bound}. It is the option's figure, and nothing of the text: the port read is
     * not carried.
     */
    public long bound() {
        return bound;
    }
}
