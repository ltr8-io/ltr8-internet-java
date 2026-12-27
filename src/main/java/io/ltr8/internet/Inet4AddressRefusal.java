package io.ltr8.internet;

import io.ltr8.internet.InternetAddressConstraintException.Constraint;
import io.ltr8.internet.InternetAddressSyntaxException.Reason;

/**
 * Answers a read's refusal of an IPv4 address, given as arguments and not as an exception: what a read calls in
 * place of throwing, so that the caller decides what a refusal is. Each method returns the read's result or throws:
 * the caller's own exception, the value the read would have made, or a replacement. What it returns is not judged
 * again.
 *
 * <p>Each method receives the sequence and the range the read was given, so that a function capturing nothing serves
 * every call and nothing is allocated for a refusal it handles. The sequence must not be retained past the call.
 *
 * <p>An engine's internal type, which no caller sees: a format's {@code ReadRefusal} and {@code WriteRefusal} are.
 *
 * @param <T> the value the read returns
 */
interface Inet4AddressRefusal<T> {

    /**
     * Answers text over {@code [from, to)} of {@code text} that is not an IPv4 address.
     *
     * @param reason what was wrong, as {@link InternetAddressSyntaxException#reason()} says it
     * @param index where, as {@link InternetAddressSyntaxException#index()} says it: into {@code text}
     * @return the read's result
     */
    T syntax(CharSequence text, int from, int to, Reason reason, int index);

    /**
     * Answers an address the parser's options refuse: the text over {@code [from, to)} of {@code text} names the
     * address, as {@link Inet4AddressValue#of} receives it, and it breaks {@code constraint}, the first option in
     * judging order it breaks.
     *
     * @return the read's result
     */
    T constraint(CharSequence text, int from, int to, Constraint constraint, int address);
}
