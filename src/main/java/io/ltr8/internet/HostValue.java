package io.ltr8.internet;

/**
 * Makes the value of a host a read admits: of a host name from the range of the text it spans and its kind, as a
 * {@link HostNameValue} does, and of an address from its numbers, as an {@link Inet4AddressValue} or an
 * {@link Inet6AddressValue} does. Given to {@link HostFormat#readValue(CharSequence, HostValue)} at the read, so that
 * the caller decides what is built; {@link #of} makes one of the three functions.
 *
 * <p>A read calls one of its methods once for a text it admits, and none for a text it refuses. Methods that capture
 * nothing and build nothing make a read that allocates nothing. A value function may not answer null: every read
 * through it, {@code readValue} and {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
 * {@code the value function answered null}.
 *
 * @param <T> the value the read returns
 */
public interface HostValue<T> {

    /** The value of a host name, as {@link HostNameValue#of} makes it. */
    T name(CharSequence text, int from, int to, boolean idn);

    /** The value of an IPv4 address, as {@link Inet4AddressValue#of} makes it. */
    T ipv4(int address);

    /** The value of an IPv6 address, bracketed or bare, as {@link Inet6AddressValue#of} makes it. */
    T ipv6(long high, long low);

    /**
     * The value function of the three: {@code HostValue.of(HostName.value(), ...)} builds the {@link HostName} a
     * read has judged without judging it again.
     *
     * @throws NullPointerException if an argument is null
     */
    static <T> HostValue<T> of(HostNameValue<? extends T> name, Inet4AddressValue<? extends T> ipv4,
            Inet6AddressValue<? extends T> ipv6) {
        return new HostValues<>(name, ipv4, ipv6);
    }
}
