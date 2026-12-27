package io.ltr8.internet;

import io.ltr8.internet.InternetAddressConstraintException.Constraint;
import io.ltr8.internet.InternetAddressSyntaxException.Reason;

/**
 * Answers a read's refusal of an IPv6 address, as {@link Inet4AddressRefusal} answers one of an IPv4 address: given
 * as arguments, returning the read's result or throwing, nothing it returns judged again, and the sequence not
 * retained past the call.
 *
 * <p>An engine's internal type, which no caller sees: a format's {@code ReadRefusal} and {@code WriteRefusal} are.
 *
 * @param <T> the value the read returns
 */
interface Inet6AddressRefusal<T> {

    /**
     * Answers text over {@code [from, to)} of {@code text} that is not an IPv6 address.
     *
     * @param reason what was wrong, as {@link InternetAddressSyntaxException#reason()} says it
     * @param index where, as {@link InternetAddressSyntaxException#index()} says it: into {@code text}
     * @return the read's result
     */
    T syntax(CharSequence text, int from, int to, Reason reason, int index);

    /**
     * Answers an address the parser's options refuse: the text over {@code [from, to)} of {@code text} names the
     * address whose halves are {@code high} and {@code low}, as {@link Inet6AddressValue#of} receives them, and it
     * breaks {@code constraint}, the first option in judging order it breaks.
     *
     * @return the read's result
     */
    T constraint(CharSequence text, int from, int to, Constraint constraint, long high, long low);
}
