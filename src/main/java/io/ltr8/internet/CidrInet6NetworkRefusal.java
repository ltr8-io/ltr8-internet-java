package io.ltr8.internet;

import io.ltr8.internet.CidrConstraintException.Constraint;
import io.ltr8.internet.CidrSyntaxException.Reason;
import java.util.Objects;

/**
 * Answers a parse's refusal of an IPv6 network, as {@link CidrInet4NetworkRefusal} answers one of an IPv4 network:
 * given as arguments, returning the parse's result or throwing, nothing it returns judged again, and the sequence not
 * retained past the call. {@link #throwing()} is the refusal {@code parse} uses, and {@link #of} makes one of a
 * function for each method.
 *
 * <p>An engine's internal type, which no caller sees: a format's {@code ReadRefusal} and {@code WriteRefusal} are.
 *
 * @param <T> the value the parse returns
 */
interface CidrInet6NetworkRefusal<T> {

    /**
     * Answers text over {@code [from, to)} of {@code text} that is not an IPv6 network.
     *
     * @param reason what was wrong, as {@link CidrSyntaxException#reason()} says it
     * @param index where, as {@link CidrSyntaxException#index()} says it: into {@code text}
     * @return the parse's result
     */
    T syntax(CharSequence text, int from, int to, Reason reason, int index);

    /**
     * Answers a network the parser refuses, its host bits included: the text over {@code [from, to)} of {@code text}
     * names the network whose address's halves are {@code high} and {@code low} and whose prefix length is
     * {@code prefixLength}, as {@link CidrInet6NetworkValue#of} receives them, and it breaks {@code constraint}, the
     * first in judging order it breaks.
     *
     * @return the parse's result
     */
    T constraint(CharSequence text, int from, int to, Constraint constraint, long high, long low,
            int prefixLength);

    /**
     * The refusal each of whose methods calls the function given for it, of the same name.
     *
     * @throws NullPointerException if a function is null
     */
    static <T> CidrInet6NetworkRefusal<T> of(SyntaxFunction<? extends T> syntax,
            ConstraintFunction<? extends T> constraint) {
        Objects.requireNonNull(syntax, "syntax");
        Objects.requireNonNull(constraint, "constraint");
        return new CidrInet6NetworkRefusal<>() {
            @Override
            public T syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return syntax.syntax(text, from, to, reason, index);
            }
            @Override
            public T constraint(CharSequence text, int from, int to, Constraint broken, long high, long low,
                    int prefixLength) {
                return constraint.constraint(text, from, to, broken, high, low, prefixLength);
            }
        };
    }

    /**
     * The refusal {@link CidrNetworkParser#parse(CharSequence)} uses: it throws a {@link CidrSyntaxException} for text
     * that is not a network and a {@link CidrConstraintException} for one refused, each with the reason, index, cause,
     * constraint and message {@code parse} gives, and returns nothing, so it serves a parse of any value.
     */
    @SuppressWarnings("unchecked")
    static <T> CidrInet6NetworkRefusal<T> throwing() {
        return (CidrInet6NetworkRefusal<T>) ThrowingRefusal.CIDR6;
    }

    /**
     * {@link #syntax} as a function of its own, for {@link #of}.
     *
     * @param <T> the value the parse returns
     */
    @FunctionalInterface
    interface SyntaxFunction<T> {
        /** As {@link CidrInet6NetworkRefusal#syntax}. */
        T syntax(CharSequence text, int from, int to, Reason reason, int index);
    }

    /**
     * {@link #constraint} as a function of its own, for {@link #of}.
     *
     * @param <T> the value the parse returns
     */
    @FunctionalInterface
    interface ConstraintFunction<T> {
        /** As {@link CidrInet6NetworkRefusal#constraint}. */
        T constraint(CharSequence text, int from, int to, Constraint constraint, long high, long low,
                int prefixLength);
    }
}
