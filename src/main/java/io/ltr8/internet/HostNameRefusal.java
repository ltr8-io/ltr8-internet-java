package io.ltr8.internet;

import io.ltr8.internet.HostNameConstraintException.Constraint;
import java.util.Objects;

/**
 * A {@link HostRefusal} that also answers a host name a {@link HostNameParser}'s options refuse. {@link #of} makes one
 * of a function for each method.
 *
 * <p>An engine's internal type, which no caller sees: a format's {@code ReadRefusal} and {@code WriteRefusal} are.
 *
 * @param <T> the value the parse returns
 */
interface HostNameRefusal<T> extends HostRefusal<T> {

    /**
     * Answers a host name the parser's options refuse: the text over {@code [from, to)} of {@code text} is a name, as
     * {@link HostNameValue#of} receives it, and it breaks {@code constraint}.
     *
     * @return the parse's result
     */
    T constraint(CharSequence text, int from, int to, Constraint constraint);

    /**
     * The refusal whose {@code syntax} is {@code syntax}'s and whose {@code constraint} calls {@code constraint}.
     *
     * @throws NullPointerException if a function is null
     */
    static <T> HostNameRefusal<T> of(HostRefusal<? extends T> syntax, ConstraintFunction<? extends T> constraint) {
        Objects.requireNonNull(syntax, "syntax");
        Objects.requireNonNull(constraint, "constraint");
        return new HostNameRefusal<>() {
            @Override
            public T syntax(CharSequence text, int from, int to, HostSyntaxException.Reason reason, int index) {
                return syntax.syntax(text, from, to, reason, index);
            }
            @Override
            public T constraint(CharSequence text, int from, int to, Constraint broken) {
                return constraint.constraint(text, from, to, broken);
            }
        };
    }

    /**
     * The refusal {@link HostNameParser#parse(CharSequence)} uses: it throws a {@link HostSyntaxException} for text
     * that is not a host name and a {@link HostNameConstraintException} for one the options refuse, each with the
     * reason, index, constraint and message {@code parse} gives, and returns nothing, so it serves a parse of any
     * value.
     */
    @SuppressWarnings("unchecked")
    static <T> HostNameRefusal<T> throwing() {
        return (HostNameRefusal<T>) ThrowingRefusal.HOST_NAME;
    }

    /**
     * {@link #constraint} as a function of its own, for {@link #of}.
     *
     * @param <T> the value the parse returns
     */
    @FunctionalInterface
    interface ConstraintFunction<T> {
        /** As {@link HostNameRefusal#constraint}. */
        T constraint(CharSequence text, int from, int to, Constraint constraint);
    }
}
