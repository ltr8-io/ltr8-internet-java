package io.ltr8.internet;

/**
 * Makes the value of an IPv6 network a read admits, from its address and prefix length: given to
 * {@link CidrInet6NetworkFormat#readValue(CharSequence, CidrInet6NetworkValue)} at the read, in place of
 * {@link CidrInet6Network}'s constructor, so that the caller decides what is built. A read calls it once for a text
 * it admits, after the options are judged, and never for one it refuses.
 *
 * @param <T> the value the read returns
 */
@FunctionalInterface
public interface CidrInet6NetworkValue<T> {

    /**
     * The value of the network whose address's halves are {@code high} and {@code low}, as {@link Inet6AddressValue#of}
     * receives them, its bits past the prefix as written, and whose prefix length is {@code prefixLength}, 0 to 128.
     * What it returns is the read's result, and must not be null: a read throws a {@link NullPointerException} naming
     * the function where it is.
     */
    T of(long high, long low, int prefixLength);
}
