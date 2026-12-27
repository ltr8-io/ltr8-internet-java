package io.ltr8.internet;

import io.ltr8.internet.HostSyntaxException.Reason;

/**
 * Answers a read's refusal of a host or a host name, given as arguments and not as an exception: what a read calls
 * in place of throwing, so that the caller decides what a refusal is. Each method returns the read's result or
 * throws: the caller's own exception, the value the read would have made, or a replacement. What it returns is not
 * judged again.
 *
 * <p>Each method receives the sequence and the range the read was given, so that a function capturing nothing serves
 * every call and nothing is allocated for a refusal it handles. The sequence must not be retained past the call; read
 * from octets, it is the octets, each the character of its value, and the index counts octets.
 * {@link HostSyntaxException#detail} words a refusal as the exception would. A {@link HostNameParser} takes a
 * {@link HostNameRefusal}, which also answers a name its options refuse.
 *
 * <p>An engine's internal type, which no caller sees: a format's {@code ReadRefusal} and {@code WriteRefusal} are.
 *
 * @param <T> the value the read returns
 */
@FunctionalInterface
interface HostRefusal<T> {

    /**
     * Answers text over {@code [from, to)} of {@code text} that is not a host, or not a host name.
     *
     * @param reason what was wrong, as {@link HostSyntaxException#reason()} says it
     * @param index where, as {@link HostSyntaxException#index()} says it: into {@code text}, or -1 where the reason
     *        names no index
     * @return the read's result
     */
    T syntax(CharSequence text, int from, int to, Reason reason, int index);
}
