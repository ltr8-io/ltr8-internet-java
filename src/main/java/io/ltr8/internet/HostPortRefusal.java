package io.ltr8.internet;

import io.ltr8.internet.HostPortConstraintException.Constraint;
import io.ltr8.internet.HostPortSyntaxException.Reason;
import java.util.Objects;

/**
 * Answers a parse's refusal of a host and port, given as arguments and not as an exception: what a parse calls in
 * place of throwing, so that the caller decides what a refusal is. Each method returns the parse's result or throws:
 * the caller's own exception, the value the parse would have made, or a replacement. What it returns is not judged
 * again.
 *
 * <p>Each method receives the sequence and the range the parse was given, so that a function capturing nothing serves
 * every call and nothing is allocated for a refusal it handles. The sequence must not be retained past the call; read
 * from octets, it is the octets, each the character of its value, and the index counts octets.
 * {@link HostPortSyntaxException#detail} words a refusal as the exception would. {@link #of} makes a refusal of a
 * function for each method.
 *
 * <p>An engine's internal type, which no caller sees: a format's {@code ReadRefusal} and {@code WriteRefusal} are.
 *
 * @param <T> the value the parse returns
 */
interface HostPortRefusal<T> {

    /**
     * Answers text over {@code [from, to)} of {@code text} that is not a host and port.
     *
     * @param reason what was wrong, as {@link HostPortSyntaxException#reason()} says it
     * @param index where, as {@link HostPortSyntaxException#index()} says it: into {@code text}, or -1 where the
     *        reason names no index
     * @return the parse's result
     */
    T syntax(CharSequence text, int from, int to, Reason reason, int index);

    /**
     * Answers a host and port the parser's options refuse: the text over {@code [from, to)} of {@code text} is one,
     * and it breaks {@code constraint}.
     *
     * @param port the port, 0 to 65535, or -1 where there is none
     * @return the parse's result
     */
    T constraint(CharSequence text, int from, int to, Constraint constraint, int port);

    /**
     * The refusal each of whose methods calls the function given for it, of the same name.
     *
     * @throws NullPointerException if a function is null
     */
    static <T> HostPortRefusal<T> of(SyntaxFunction<? extends T> syntax,
            ConstraintFunction<? extends T> constraint) {
        Objects.requireNonNull(syntax, "syntax");
        Objects.requireNonNull(constraint, "constraint");
        return new HostPortRefusal<>() {
            @Override
            public T syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return syntax.syntax(text, from, to, reason, index);
            }
            @Override
            public T constraint(CharSequence text, int from, int to, Constraint broken, int port) {
                return constraint.constraint(text, from, to, broken, port);
            }
        };
    }

    /**
     * The refusal {@link HostPortParser#parse(CharSequence)} uses: it throws a {@link HostPortSyntaxException} for
     * text that is not a host and port and a {@link HostPortConstraintException} for one the options refuse, each as
     * {@code parse} throws it, and returns nothing, so it serves a parse of any value.
     */
    @SuppressWarnings("unchecked")
    static <T> HostPortRefusal<T> throwing() {
        return (HostPortRefusal<T>) ThrowingRefusal.HOST_PORT;
    }

    /**
     * {@link #syntax} as a function of its own, for {@link #of}.
     *
     * @param <T> the value the parse returns
     */
    @FunctionalInterface
    interface SyntaxFunction<T> {
        /** As {@link HostPortRefusal#syntax}. */
        T syntax(CharSequence text, int from, int to, Reason reason, int index);
    }

    /**
     * {@link #constraint} as a function of its own, for {@link #of}.
     *
     * @param <T> the value the parse returns
     */
    @FunctionalInterface
    interface ConstraintFunction<T> {
        /** As {@link HostPortRefusal#constraint}. */
        T constraint(CharSequence text, int from, int to, Constraint constraint, int port);
    }
}
