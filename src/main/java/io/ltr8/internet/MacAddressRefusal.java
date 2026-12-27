package io.ltr8.internet;

import io.ltr8.internet.MacAddressSyntaxException.Reason;

/**
 * Answers a read's refusal of an EUI-48 or EUI-64 address, given as arguments and not as an exception: what a parse
 * calls in place of throwing, so that the caller decides what a refusal is. It returns the read's result or throws:
 * the caller's own exception or a replacement. What it returns is not judged again.
 *
 * <p>It receives the sequence and the range the read was given, so that a function capturing nothing serves every
 * call and nothing is allocated for a refusal it handles. The sequence must not be retained past the call.
 *
 * <p>An engine's internal type, which no caller sees: a format's {@code ReadRefusal} and {@code WriteRefusal} are.
 *
 * @param <T> the value the read returns
 */
@FunctionalInterface
interface MacAddressRefusal<T> {

    /**
     * Answers text over {@code [from, to)} of {@code text} that is not an address of the width read.
     *
     * @param bits the width read, 48 or 64, so that one function serves both
     * @param reason what was wrong, as {@link MacAddressSyntaxException#reason()} says it
     * @param index where, as {@link MacAddressSyntaxException#index()} says it: into {@code text}
     * @return the read's result
     */
    T syntax(CharSequence text, int from, int to, int bits, Reason reason, int index);
}
