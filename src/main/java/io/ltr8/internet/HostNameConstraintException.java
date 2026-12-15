package io.ltr8.internet;

import io.ltr8.unicode.units.Quote;

/**
 * Thrown by {@link HostNameParser#parse} when the text is a host name and the parser's options refuse it: a
 * different type from {@link HostSyntaxException} so that text not of the format and a value outside the options
 * are told apart. {@link #constraint()} names the option and {@link #hostName()} is the name refused; the message is
 * for reading, and may change.
 */
public final class HostNameConstraintException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    /**
     * The option that refused the name. A minor version may add a constraint; a caller that matches
     * every constraint keeps a default arm.
     */
    public enum Constraint {

        /** The name holds an internationalized label, and {@code allowIdn} is false. */
        ALLOW_IDN
    }

    private final Constraint constraint;
    private final transient HostName hostName;

    HostNameConstraintException(Constraint constraint, HostName hostName, String text) {
        super(Quote.of(text) + " is an internationalized host name, and only ASCII labels are admitted");
        this.constraint = constraint;
        this.hostName = hostName;
    }

    /** The option that refused the name. */
    public Constraint constraint() {
        return constraint;
    }

    public HostName hostName() {
        return hostName;
    }
}
