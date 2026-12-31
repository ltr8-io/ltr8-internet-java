package io.ltr8.internet;

/**
 * Makes the value of a host name a read admits, from the range of the text it spans and its kind: given to
 * {@link HostNameFormat#readValue(CharSequence, HostNameValue)} at the read, in place of {@link HostName#value()}, so
 * that the caller decides what is built.
 *
 * <p>A read calls it once for a text it admits, after the text is read and the format's options are judged, and
 * never for a text it refuses. A function that captures nothing and builds nothing makes a read of a name of
 * letters, digits and hyphens that allocates nothing. The sequence must not be retained past the call; read from
 * octets, it is the octets, each the character of its value, and the range counts octets of UTF-8.
 *
 * @param <T> the value the read returns
 */
@FunctionalInterface
public interface HostNameValue<T> {

    /**
     * The value of the host name {@code text} spells over {@code [from, to)}. Where {@code idn} is false every label is
     * letters, digits and hyphens, and the name's {@link HostName#ascii()} and {@link HostName#unicode()} are the text
     * with ASCII's letters lowercase; where it is true a label is a U-label or an A-label, and the two forms are
     * IDNA2008's. What it returns is the read's result. A value function may not answer null: every read through it,
     * {@code readValue} and {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}.
     */
    T of(CharSequence text, int from, int to, boolean idn);
}
