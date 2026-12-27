package io.ltr8.internet;

/**
 * Makes the value of an IPv6 address a read admits, from its two 64-bit halves: given to
 * {@link Inet6AddressFormat#readValue(CharSequence, Inet6AddressValue)} at the read, in place of the JDK's factory, so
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
     * the read's result, and must not be null: a read throws a {@link NullPointerException} naming the function where
     * it is.
     */
    T of(long high, long low);
}
