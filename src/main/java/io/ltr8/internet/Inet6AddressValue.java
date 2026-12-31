package io.ltr8.internet;

/**
 * Makes the value of an IPv6 address a read admits, from its two 64-bit halves: given to
 * {@link Ipv6AddressFormat#readValue(CharSequence, Inet6AddressValue)} at the read, in place of the JDK's factory, so
 * that the caller decides what is built.
 *
 * <p>A read calls it once for a text it admits, after the text is read and the format's options are judged, and
 * never for a text it refuses. A function that captures nothing and builds nothing makes a read that allocates
 * nothing.
 *
 * @param <T> the value the read returns
 */
@FunctionalInterface
public interface Inet6AddressValue<T> {

    /**
     * The value of the address whose first eight octets are {@code high} and last eight {@code low}, the first octet of
     * each the most significant, as {@code 2001:db8::1} is {@code 0x20010DB800000000} and {@code 1}. What it returns is
     * the read's result. A value function may not answer null: every read through it, {@code readValue} and
     * {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}.
     */
    T of(long high, long low);
}
