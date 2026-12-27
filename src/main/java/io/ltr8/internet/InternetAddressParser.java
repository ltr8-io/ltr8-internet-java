package io.ltr8.internet;

import io.ltr8.internet.InternetAddressConstraintException.Constraint;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.util.List;

/**
 * Reads an address of one family and judges it against the networks it must lie within and those it must not: the
 * engine of {@link Inet4AddressFormat} and {@link Inet6AddressFormat}, from {@link InternetAddress#ipv4Parser()} or
 * {@link InternetAddress#ipv6Parser()}. Immutable, and safe to share between threads.
 *
 * <p>An address must lie inside at least one {@code within} network where that list is set, and inside none
 * of the {@code excluding} networks, which carve holes out of {@code within}. {@code within} is judged first.
 *
 * <p>{@link #read} is handed the value function and the refusal of each call: the format's read passes its own, and its
 * {@code tryRead} and {@code isValid} pass an {@link Answer}, which builds no refusal. The address is judged as bits,
 * so a refused one is never built.
 *
 * <p>Text is any {@link CharSequence}, read in place as {@link InternetAddress} reads it: copied only to build a
 * refusal, and taken as a range {@code [from, to)}, or a range of octets in a {@code byte[]}. It must not change during
 * a call, and nothing retains it after the call returns.
 *
 * @param <N> the family's network type, {@link CidrInet4Network} or {@link CidrInet6Network}
 */
final class InternetAddressParser<N extends CidrNetwork> {

    /** Read once: {@code values()} copies the array on every call. */
    private static final InternetAddressSyntaxException.Reason[] REASONS = InternetAddressSyntaxException.Reason.values();

    static final Inet4AddressValue<Inet4Address> NEW_INET4 = InternetAddress::inet4Address;
    static final Inet6AddressValue<Inet6Address> NEW_INET6 = InternetAddress::inet6Address;

    private final AddressFamily family;
    private final List<N> within;
    private final List<N> excluding;
    private final Networks withinNetworks;
    private final Networks excludingNetworks;
    private final AddressGrammar.Ipv6Reading reading = new Reading();

    private InternetAddressParser(Builder<N> builder) {
        this.family = builder.family;
        this.within = builder.within == null ? List.of() : builder.within;
        this.excluding = builder.excluding;
        this.withinNetworks = new Networks(family, within);
        this.excludingNetworks = new Networks(family, excluding);
    }

    /** The networks given for {@code within}; empty where it is unset, no parser holding an empty list. */
    public List<N> within() {
        return within;
    }

    public List<N> excluding() {
        return excluding;
    }

    /**
     * The read behind every form of the format, of a {@link CharSequence} or a {@code byte[]}, with the family's
     * functions. A quiet read passes an {@link Answer}, which builds no refusal, so that it catches nothing.
     *
     * <p>{@link AddressGrammar#admitIpv4} and {@link AddressGrammar#admitIpv6} read in one pass and only admit:
     * anything they do not admit goes to the family's scan, which alone says why, so a refusal's reason and index are
     * the scan's.
     */
    @SuppressWarnings("unchecked")
    <R> R read(Object text, int from, int to, Object value, Object refusal) {
        Octets.checkRange(text, from, to);
        if (family == AddressFamily.IPV6) {
            return AddressGrammar.admitIpv6(text, from, to, to, -1, reading, value, refusal);
        }
        long address = AddressGrammar.admitIpv4(text, from, to);
        Inet4AddressRefusal<R> refusal4 = (Inet4AddressRefusal<R>) refusal;
        if (address < 0) {
            return refusal4 instanceof Answer<R> answer ? answer.answer() : refuse(text, from, to, refusal4);
        }
        Constraint broken = judge(0, address);
        if (broken == null) {
            return ((Inet4AddressValue<R>) value).of((int) address);
        }
        return refusal4 instanceof Answer<R> answer ? answer.answer()
                : refusal4.constraint(Octets.of(text), from, to, broken, (int) address);
    }

    private static <R> R refuse(Object text, int from, int to, Inet4AddressRefusal<R> refusal) {
        CharSequence sequence = Octets.of(text);
        long refused = AddressGrammar.ipv4(sequence, from, to, null, 0);
        return refusal.syntax(sequence, from, to, reason(refused), AddressGrammar.index(refused));
    }

    /** The judge's reason for text the read did not admit, which it refuses: the two are proved to agree. */
    private static InternetAddressSyntaxException.Reason reason(long refused) {
        if (refused == AddressGrammar.ACCEPTED) {
            throw new IllegalStateException("the read refused an address its scan accepts");
        }
        return REASONS[AddressGrammar.reason(refused)];
    }

    /** Judged on the address's bits, so that an address the options refuse is never built to be judged. */
    private Constraint judge(long high, long low) {
        if (!withinNetworks.isEmpty() && !withinNetworks.anyContains(high, low)) {
            return Constraint.WITHIN;
        }
        return excludingNetworks.anyContains(high, low) ? Constraint.EXCLUDING : null;
    }

    /** Where {@link AddressGrammar#admitIpv6} hands an IPv6 address: this parser's judgement and functions. */
    private final class Reading implements AddressGrammar.Ipv6Reading {

        @Override
        @SuppressWarnings("unchecked")
        public <R> R admit(Object text, int from, int to, long high, long low, int prefixLength, Object value,
                Object refusal) {
            Constraint broken = judge(high, low);
            if (broken == null) {
                return ((Inet6AddressValue<R>) value).of(high, low);
            }
            return refusal instanceof Answer<?> answer ? (R) answer.answer()
                    : ((Inet6AddressRefusal<R>) refusal).constraint(Octets.of(text), from, to, broken, high, low);
        }

        @Override
        @SuppressWarnings("unchecked")
        public <R> R refuse(Object text, int from, int to, int prefixLength, Object value, Object refusal) {
            if (refusal instanceof Answer<?> answer) {
                return (R) answer.answer();
            }
            CharSequence sequence = Octets.of(text);
            long refused = AddressGrammar.ipv6(sequence, from, to, null);
            return ((Inet6AddressRefusal<R>) refusal).syntax(sequence, from, to, reason(refused),
                    AddressGrammar.index(refused));
        }
    }

    /**
     * The options of an {@link InternetAddressParser}, each unset until given; a list given twice is the second. A list
     * is the set it holds: an empty {@code within} admits no address and is refused, and an empty {@code excluding}
     * excludes none.
     *
     * @param <N> the family's network type
     */
    public static final class Builder<N extends CidrNetwork> {

        private final AddressFamily family;
        /** Null where unset. */
        private List<N> within;
        private List<N> excluding = List.of();

        Builder(AddressFamily family) {
            this.family = family;
        }

        /** The networks an address must lie inside one of; unset, every address is admitted. */
        public Builder<N> within(List<N> networks) {
            within = List.copyOf(networks);
            return this;
        }

        /** The networks an address must lie inside none of. */
        public Builder<N> excluding(List<N> networks) {
            excluding = List.copyOf(networks);
            return this;
        }

        /**
         * The parser of these options.
         *
         * @throws IllegalArgumentException naming the option, where {@code within} is empty or a list holds a network
         *         of the other family
         */
        public InternetAddressParser<N> build() {
            CidrNetworkParser.checkWithin(family, within);
            CidrNetworkParser.checkFamily(family, "excluding", excluding);
            return new InternetAddressParser<>(this);
        }
    }
}
