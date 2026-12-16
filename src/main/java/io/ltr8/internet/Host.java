package io.ltr8.internet;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.util.Optional;

/**
 * A host as RFC 3987's {@code ihost} names one, profiled to DNS: a {@link HostName}, an IPv4 address or an IPv6
 * address -- what a listener binds and what an allowlist names. One value, never both: a name never equals an
 * address.
 *
 * <p><b>Each member keeps its own equality.</b> A name compares by name, an address by its octets, so {@code ::1}
 * and {@code 0:0:0:0:0:0:0:1} are one value; the two address families never equal each other, so
 * {@code 127.0.0.1} and its IPv4-mapped {@code ::ffff:127.0.0.1} are two. {@link #text()} is the member's canonical
 * text: the name's U-labels, a dotted-quad, RFC 5952 text.
 *
 * <p><b>Brackets are a second spelling of an IPv6 address.</b> A URI brackets one so that it can find the port
 * after it, and operators copy {@code [::1]} out of URLs; the address is the value, so {@code [::1]} and
 * {@code ::1} are one, written back unbracketed. A zone identifier ({@code fe80::1%eth0}) is refused, as is any
 * percent-encoding.
 *
 * <p>The caller decides what a parse builds with a {@link HostParser}, from {@link #parser()}, which also reads a
 * range of a text and octets. Text is any {@link CharSequence}, read in place as {@link HostName} reads it. It must
 * not change during a call; a {@link HostName} returned may hold it, and nothing else retains it after the call
 * returns.
 */
public sealed interface Host permits HostName, Host.Address {

    /** The member's canonical text. */
    String text();

    /**
     * The host {@code text} names: a bracketed or bare IPv6 address, a dotted-quad, or a host name.
     *
     * @throws HostSyntaxException if it is none of them
     * @throws NullPointerException if {@code text} is null
     */
    static Host parse(CharSequence text) {
        return HostParser.ANY.parse(text);
    }

    static Optional<Host> tryParse(CharSequence text) {
        return HostParser.ANY.tryParse(text);
    }

    /** Whether {@code text} is a host; allocates nothing for an address or a name of letters, digits and hyphens. */
    static boolean isValid(CharSequence text) {
        return HostParser.ANY.isValid(text);
    }

    /**
     * A builder of a parser of hosts: a parser built from it makes a {@code Host} and throws a refusal, as
     * {@link #parse} does, until {@link HostParser.Builder#reading} is given other functions.
     */
    static HostParser.Builder<Host> parser() {
        return new HostParser.Builder<>(HostValues.HOST, HostRefusal.throwing());
    }

    /** An IPv4 or IPv6 address as a host, compared by its family and octets. */
    record Address(InetAddress address) implements Host {

        public Address {
            if (!(address instanceof Inet4Address) && !(address instanceof Inet6Address)) {
                throw new IllegalArgumentException("not an IPv4 or IPv6 address: " + address);
            }
        }

        @Override
        public String text() {
            return address instanceof Inet4Address v4 ? InternetAddress.text(v4)
                    : InternetAddress.text((Inet6Address) address);
        }

        /** The canonical text, as {@link #text()}. */
        @Override
        public String toString() {
            return text();
        }
    }
}
