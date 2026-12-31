package io.ltr8.internet;

/**
 * Makes the value of an IPv4 network a read admits, from its address and prefix length: given to
 * {@link Ipv4NetworkFormat#readValue(CharSequence, CidrInet4NetworkValue)} at the read, in place of
 * {@link CidrInet4Network}'s constructor, so that the caller decides what is built. A read calls it once for a text
 * it admits, after the options are judged, and never for one it refuses.
 *
 * @param <T> the value the read returns
 */
@FunctionalInterface
public interface CidrInet4NetworkValue<T> {

    /**
     * The value of the network whose address is {@code address}, as {@link Inet4AddressValue#of} receives one, its bits
     * past the prefix as written, and whose prefix length is {@code prefixLength}, 0 to 32. What it returns is the
     * read's result. A value function may not answer null: every read through it, {@code readValue} and
     * {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}.
     */
    T of(int address, int prefixLength);
}
