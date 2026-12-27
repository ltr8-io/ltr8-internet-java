package io.ltr8.internet;

import io.ltr8.internet.CidrConstraintException.Constraint;
import io.ltr8.internet.CidrSyntaxException.Reason;
import java.util.Objects;

/**
 * Answers a parse's refusal of an IPv4 network, given as arguments and not as an exception: what a parse calls in
 * place of throwing, so that the caller decides what a refusal is. Each method returns the parse's result or throws:
 * the caller's own exception, the value the parse would have made, or a replacement. What it returns is not judged
 * again.
 *
 * <p>Each method receives the sequence and the range the parse was given, so that a function capturing nothing serves
 * every call and nothing is allocated for a refusal it handles. The sequence must not be retained past the call.
 * {@link #throwing()} is the refusal {@code parse} uses, and {@link #of} makes one of a function for each method.
 *
 * <p>An engine's internal type, which no caller sees: a format's {@code ReadRefusal} and {@code WriteRefusal} are.
 *
 * @param <T> the value the parse returns
 */
interface CidrInet4NetworkRefusal<T> {

    /**
     * Answers text over {@code [from, to)} of {@code text} that is not an IPv4 network.
     *
     * @param reason what was wrong, as {@link CidrSyntaxException#reason()} says it
     * @param index where, as {@link CidrSyntaxException#index()} says it: into {@code text}
     * @return the parse's result
     */
    T syntax(CharSequence text, int from, int to, Reason reason, int index);

    /**
     * Answers a network the parser refuses, its host bits included: the text over {@code [from, to)} of {@code text}
     * names the network, as {@link CidrInet4NetworkValue#of} receives it, and it breaks {@code constraint}, the first
     * in judging order it breaks.
     *
     * @return the parse's result
     */
    T constraint(CharSequence text, int from, int to, Constraint constraint, int address, int prefixLength);

    /**
     * The refusal each of whose methods calls the function given for it, of the same name.
     *
     * @throws NullPointerException if a function is null
     */
    static <T> CidrInet4NetworkRefusal<T> of(SyntaxFunction<? extends T> syntax,
            ConstraintFunction<? extends T> constraint) {
        Objects.requireNonNull(syntax, "syntax");
        Objects.requireNonNull(constraint, "constraint");
        return new CidrInet4NetworkRefusal<>() {
            @Override
            public T syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return syntax.syntax(text, from, to, reason, index);
            }
            @Override
            public T constraint(CharSequence text, int from, int to, Constraint broken, int address, int prefixLength) {
                return constraint.constraint(text, from, to, broken, address, prefixLength);
            }
        };
    }

    /**
     * The refusal {@link CidrNetworkParser#parse(CharSequence)} uses: it throws a {@link CidrSyntaxException} for text
     * that is not a network and a {@link CidrConstraintException} for one refused, each with the reason, index, cause,
     * constraint and message {@code parse} gives, and returns nothing, so it serves a parse of any value.
     */
    @SuppressWarnings("unchecked")
    static <T> CidrInet4NetworkRefusal<T> throwing() {
        return (CidrInet4NetworkRefusal<T>) ThrowingRefusal.CIDR4;
    }

    /**
     * {@link #syntax} as a function of its own, for {@link #of}.
     *
     * @param <T> the value the parse returns
     */
    @FunctionalInterface
    interface SyntaxFunction<T> {
        /** As {@link CidrInet4NetworkRefusal#syntax}. */
        T syntax(CharSequence text, int from, int to, Reason reason, int index);
    }

    /**
     * {@link #constraint} as a function of its own, for {@link #of}.
     *
     * @param <T> the value the parse returns
     */
    @FunctionalInterface
    interface ConstraintFunction<T> {
        /** As {@link CidrInet4NetworkRefusal#constraint}. */
        T constraint(CharSequence text, int from, int to, Constraint constraint, int address, int prefixLength);
    }
}
