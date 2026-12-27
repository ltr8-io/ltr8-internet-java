package io.ltr8.internet;

import io.ltr8.internet.HostNameConstraintException.Constraint;

/**
 * A {@link HostRefusal} that also answers a host name a {@link HostNameParser}'s options refuse.
 *
 * <p>An engine's internal type, which no caller sees: a format's {@code ReadRefusal} and {@code WriteRefusal} are.
 *
 * @param <T> the value the read returns
 */
interface HostNameRefusal<T> extends HostRefusal<T> {

    /**
     * Answers a host name the parser's options refuse: the text over {@code [from, to)} of {@code text} is a name, as
     * {@link HostNameValue#of} receives it, and it breaks {@code constraint}.
     *
     * @return the read's result
     */
    T constraint(CharSequence text, int from, int to, Constraint constraint);
}
