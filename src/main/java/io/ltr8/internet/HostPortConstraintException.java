package io.ltr8.internet;

/**
 * Thrown by a read of {@link HostPortFormat} with its default refusal when the text is a host and port and the
 * format's options refuse it, and by a write that refuses one: a different type from {@link HostPortSyntaxException} so
 * that text not of the format and a value outside the options are told apart. {@link #constraint()} names the option;
 * the message is for reading, and may change.
 */
public final class HostPortConstraintException extends HostPortParserException {

    /**
     * The option that refused the value, in the order a format judges them. A minor version may add a constraint; a
     * caller that matches every constraint keeps a default arm. A new kind of refusal, a subtype
     * {@link HostPortParserException} permits, is a change a caller sees: it breaks a switch over the kinds with no
     * {@code default}.
     */
    public enum Constraint {

        /** The host is a name holding an internationalized label, and {@code allowIdn} is false. */
        ALLOW_IDN,

        /** The text has no port, or an empty one, and {@code allowNoPort} is false. */
        ALLOW_NO_PORT,

        /** The port is below {@code minPort}. */
        MIN_PORT,

        /** The port is above {@code maxPort}. */
        MAX_PORT
    }

    private final Constraint constraint;

    HostPortConstraintException(Constraint constraint) {
        super("the text " + switch (constraint) {
            case ALLOW_IDN -> "has an internationalized host name, and only ASCII labels are admitted";
            case ALLOW_NO_PORT -> "has no port, and a port is required";
            case MIN_PORT -> "has a port below the minimum";
            case MAX_PORT -> "has a port above the maximum";
        });
        this.constraint = constraint;
    }

    /** The option that refused the value. */
    public Constraint constraint() {
        return constraint;
    }
}
