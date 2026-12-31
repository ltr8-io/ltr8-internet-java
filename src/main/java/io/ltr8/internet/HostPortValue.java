package io.ltr8.internet;

/**
 * Makes the value of a host and port a read admits: {@link HostValue}'s three methods, each also handed the port, or
 * -1 where the text has none. Given to {@link HostPortFormat#readValue(CharSequence, HostPortValue)} at the read, so
 * that the caller decides what is built, from a host judged once; {@link HostPort#value()} builds the library's
 * {@link HostPort}.
 *
 * <p>A read calls one of its methods once for a text it admits, after the format's options are judged, and none for a
 * text it refuses. Methods that capture nothing and build nothing make a read that allocates nothing. A value function
 * may not answer null: every read through it, {@code readValue} and {@code tryReadValue} alike, throws a
 * {@link NullPointerException} whose message is {@code the value function answered null}. The sequence must not be
 * retained past the call; read from octets, it is the octets, each the character of its value, and the range counts
 * octets of UTF-8.
 *
 * @param <T> the value the read returns
 */
public interface HostPortValue<T> {

    /** The value of a host name over {@code [from, to)} of {@code text}, as {@link HostNameValue#of} receives it. */
    T name(CharSequence text, int from, int to, boolean idn, int port);

    /** The value of an IPv4 address, as {@link Inet4AddressValue#of} receives it. */
    T ipv4(int address, int port);

    /** The value of a bracketed IPv6 address, as {@link Inet6AddressValue#of} receives it. */
    T ipv6(long high, long low, int port);
}
