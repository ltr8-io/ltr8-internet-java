package io.ltr8.internet;

import io.ltr8.internet.InternetAddressConstraintException.Constraint;
import io.ltr8.internet.InternetAddressSyntaxException.Reason;
import java.util.Objects;

/**
 * Answers a parse's refusal of an IPv6 address, as {@link Inet4AddressRefusal} answers one of an IPv4 address: given
 * as arguments, returning the parse's result or throwing, nothing it returns judged again, and the sequence not
 * retained past the call. {@link #throwing()} is the refusal {@code parse} uses, and {@link #of} makes one of a
 * function for each method.
 *
 * <p>An engine's internal type, which no caller sees: a format's {@code ReadRefusal} and {@code WriteRefusal} are.
 *
 * @param <T> the value the parse returns
 */
interface Inet6AddressRefusal<T> {

    /**
     * Answers text over {@code [from, to)} of {@code text} that is not an IPv6 address.
     *
     * @param reason what was wrong, as {@link InternetAddressSyntaxException#reason()} says it
     * @param index where, as {@link InternetAddressSyntaxException#index()} says it: into {@code text}
     * @return the parse's result
     */
    T syntax(CharSequence text, int from, int to, Reason reason, int index);

    /**
     * Answers an address the parser's options refuse: the text over {@code [from, to)} of {@code text} names the
     * address whose halves are {@code high} and {@code low}, as {@link Inet6AddressValue#of} receives them, and it
     * breaks {@code constraint}, the first option in judging order it breaks.
     *
     * @return the parse's result
     */
    T constraint(CharSequence text, int from, int to, Constraint constraint, long high, long low);

    /**
     * The refusal each of whose methods calls the function given for it, of the same name.
     *
     * @throws NullPointerException if a function is null
     */
    static <T> Inet6AddressRefusal<T> of(SyntaxFunction<? extends T> syntax,
            ConstraintFunction<? extends T> constraint) {
        Objects.requireNonNull(syntax, "syntax");
        Objects.requireNonNull(constraint, "constraint");
        return new Inet6AddressRefusal<>() {
            @Override
            public T syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return syntax.syntax(text, from, to, reason, index);
            }
            @Override
            public T constraint(CharSequence text, int from, int to, Constraint broken, long high, long low) {
                return constraint.constraint(text, from, to, broken, high, low);
            }
        };
    }

    /**
     * The refusal {@link InternetAddressParser#parse(CharSequence)} uses: it throws an
     * {@link InternetAddressSyntaxException} for text that is not an address and an
     * {@link InternetAddressConstraintException} for one the options refuse, each with the reason, index, constraint
     * and message {@code parse} gives, and returns nothing, so it serves a parse of any value.
     */
    @SuppressWarnings("unchecked")
    static <T> Inet6AddressRefusal<T> throwing() {
        return (Inet6AddressRefusal<T>) ThrowingRefusal.INET6;
    }

    /**
     * {@link #syntax} as a function of its own, for {@link #of}.
     *
     * @param <T> the value the parse returns
     */
    @FunctionalInterface
    interface SyntaxFunction<T> {
        /** As {@link Inet6AddressRefusal#syntax}. */
        T syntax(CharSequence text, int from, int to, Reason reason, int index);
    }

    /**
     * {@link #constraint} as a function of its own, for {@link #of}.
     *
     * @param <T> the value the parse returns
     */
    @FunctionalInterface
    interface ConstraintFunction<T> {
        /** As {@link Inet6AddressRefusal#constraint}. */
        T constraint(CharSequence text, int from, int to, Constraint constraint, long high, long low);
    }
}
