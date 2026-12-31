package io.ltr8.internet;

/**
 * Makes the value of an IPv4 address a read admits, from its 32 bits: given to
 * {@link Ipv4AddressFormat#readValue(CharSequence, Inet4AddressValue)} at the read, in place of the JDK's factory, so
 * that the caller decides what is built.
 *
 * <p>A read calls it once for a text it admits, after the text is read and the format's options are judged, and
 * never for a text it refuses. A function that captures nothing and builds nothing makes a read that allocates
 * nothing.
 *
 * @param <T> the value the read returns
 */
@FunctionalInterface
public interface Inet4AddressValue<T> {

    /**
     * The value of the address whose four octets are {@code address}, the first the most significant, as
     * {@code 192.0.2.1} is {@code 0xC0000201}. What it returns is the read's result. A value function may not answer
     * null: every read through it, {@code readValue} and {@code tryReadValue} alike, throws a
     * {@link NullPointerException} whose message is {@code the value function answered null}.
     */
    T of(int address);
}
