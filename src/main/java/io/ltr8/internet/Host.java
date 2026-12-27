package io.ltr8.internet;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;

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
 * <p>{@link HostFormat} reads a host and writes it: {@link HostFormat#STANDARD} reads every host, and a read's
 * {@link HostValue}, given at the read, makes the caller's value in place of a {@code Host}. A read takes a text, a
 * range of one or octets. Text is any {@link CharSequence}, read in place as {@link HostNameFormat} reads it. It must
 * not change during a call; a {@link HostName} returned may hold it, and nothing else retains it after the call
 * returns.
 */
public sealed interface Host permits HostName, Host.Address {

    /** The member's canonical text. */
    String text();

    /** An IPv4 or IPv6 address as a host, compared by its family and octets. */
    record Address(InetAddress address) implements Host {

        public Address {
            if (!(address instanceof Inet4Address) && !(address instanceof Inet6Address)) {
                throw new IllegalArgumentException("not an IPv4 or IPv6 address: " + address);
            }
        }

        /**
         * The canonical text: a dotted quad, or RFC 5952's text. An IPv6 address with a scope is written without it,
         * as the text has no place for one: {@code fe80::1} of {@code fe80::1%3}, which no format writes, since a
         * read of the text gives an address with no scope, another value.
         */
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
