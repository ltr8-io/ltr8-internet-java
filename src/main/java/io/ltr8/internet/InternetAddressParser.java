package io.ltr8.internet;

import io.ltr8.internet.InternetAddressConstraintException.Constraint;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads an address of one family, judges it against the networks it must lie within and those it must not, and answers
 * with the value function and the refusal it was built with: from {@link InternetAddress#ipv4Parser()} or
 * {@link InternetAddress#ipv6Parser()}. Immutable, and safe to share between threads where those two functions are.
 *
 * <p>An address must lie inside at least one {@code within} network where that list is set, and inside none
 * of the {@code excluding} networks, which carve holes out of {@code within}. {@code within} is judged first.
 *
 * <p>The caller decides what a parse builds, once, on the builder: {@link Builder#reading} takes the function that
 * makes the value from the address's bits and the one that answers a refusal, each of the parser's family, and a
 * parser built without it makes the value with the JDK's factory and refuses with the family's {@code throwing()}.
 * {@code parse} answers through the two; {@code tryParse} makes its value with the value function and answers a
 * refusal itself; {@code isValid} and {@link #violation} consult neither: they state what the options admit. The
 * address is judged as bits, so a refused one is never built.
 *
 * <p>Text is any {@link CharSequence}, read in place as {@link InternetAddress} reads it: copied only to build a
 * refusal, and taken whole or as a range {@code [from, to)}, or a range of octets in a {@code byte[]}. It must not
 * change during a call, and nothing retains it after the call returns.
 *
 * @param <A> the family's address type, {@link Inet4Address} or {@link Inet6Address}
 * @param <N> the family's network type, {@link CidrInet4Network} or {@link CidrInet6Network}
 * @param <T> the value a parse returns
 */
public final class InternetAddressParser<A extends InetAddress, N extends CidrNetwork, T> {

    /** Read once: {@code values()} copies the array on every call. */
    private static final InternetAddressSyntaxException.Reason[] REASONS = InternetAddressSyntaxException.Reason.values();

    static final Inet4AddressValue<Inet4Address> NEW_INET4 = InternetAddress::inet4Address;
    static final Inet6AddressValue<Inet6Address> NEW_INET6 = InternetAddress::inet6Address;
    private static final Inet4AddressValue<Boolean> ADMITTED_INET4 = address -> Boolean.TRUE;
    private static final Inet6AddressValue<Boolean> ADMITTED_INET6 = (high, low) -> Boolean.TRUE;

    // After every static their construction reads, which is null until its own declaration has run.
    /** The parser of every IPv4 address: no option set, and the value and refusal {@link InternetAddress} has. */
    public static final InternetAddressParser<Inet4Address, CidrInet4Network, Inet4Address> IPV4 =
            InternetAddress.ipv4Parser().build();

    /** The parser of every IPv6 address: no option set, and the value and refusal {@link InternetAddress} has. */
    public static final InternetAddressParser<Inet6Address, CidrInet6Network, Inet6Address> IPV6 =
            InternetAddress.ipv6Parser().build();

    private final AddressFamily family;
    private final List<N> within;
    private final List<N> excluding;
    private final Networks withinNetworks;
    private final Networks excludingNetworks;
    private final AddressGrammar.Ipv6Reading reading = new Reading();
    /** The family's value function, an {@link Inet4AddressValue} or an {@link Inet6AddressValue}. */
    private final Object value;
    /** The family's refusal, an {@link Inet4AddressRefusal} or an {@link Inet6AddressRefusal}. */
    private final Object refusal;
    /** {@code value} under {@code tryParse}, made once here so that a call captures nothing. */
    private final Object present;

    @SuppressWarnings("unchecked") // the builder holds the family's functions of T
    private InternetAddressParser(Builder<A, N, T> builder) {
        this.family = builder.family;
        this.within = builder.within == null ? List.of() : builder.within;
        this.excluding = builder.excluding;
        this.withinNetworks = new Networks(family, within);
        this.excludingNetworks = new Networks(family, excluding);
        this.value = builder.value;
        this.refusal = builder.refusal;
        if (family == AddressFamily.IPV4) {
            Inet4AddressValue<T> value4 = (Inet4AddressValue<T>) value;
            this.present = (Inet4AddressValue<Optional<T>>) address -> Optional.ofNullable(value4.of(address));
        } else {
            Inet6AddressValue<T> value6 = (Inet6AddressValue<T>) value;
            this.present = (Inet6AddressValue<Optional<T>>) (high, low) -> Optional.ofNullable(value6.of(high, low));
        }
    }

    /**
     * What the value function makes of the address {@code text} names, if the options admit it, and otherwise what the
     * refusal answers. The options are judged before the value function is called, so a refused address is never made,
     * and whatever either function returns or throws, null included, is the parse's. With the builder's defaults it is
     * the address, and a refusal throws.
     *
     * @throws InternetAddressSyntaxException with the default refusal, if the text is not an address of the family
     * @throws InternetAddressConstraintException with the default refusal, if it is one and an option refuses it
     * @throws NullPointerException if {@code text} is null
     */
    public T parse(CharSequence text) {
        return parse(text, 0, AddressGrammar.length(text));
    }

    /**
     * {@link #parse(CharSequence)} of the text {@code text} holds over {@code [from, to)}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    @SuppressWarnings("unchecked") // NEW_INET6 is an Inet6AddressValue<Inet6Address>, so T is Inet6Address
    public T parse(CharSequence text, int from, int to) {
        return value == NEW_INET6 ? (T) inet6(text, from, to, (Inet6AddressRefusal<Inet6Address>) refusal)
                : read(text, from, to, value, refusal);
    }

    /**
     * {@link #parse(CharSequence)} of the octets of {@code text} over {@code [from, to)}, as ASCII or UTF-8, read in
     * place. A refusal's index counts octets into {@code text}; every octet before it is an ASCII character, so it
     * counts characters too. A refusal function is handed the octets as a {@link CharSequence} whose every character is
     * the octet of its value.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public T parse(byte[] text, int from, int to) {
        return read(text, from, to, value, refusal);
    }

    /**
     * The JDK's value of an IPv6 address, read by the scan that writes its octets as it goes: it builds the value
     * sooner than {@link AddressGrammar#admitIpv6}'s two halves do, and it is the judge of a refusal besides.
     */
    private Inet6Address inet6(CharSequence text, int from, int to, Inet6AddressRefusal<Inet6Address> refusal) {
        AddressGrammar.checkRange(text, from, to);
        byte[] octets = new byte[16];
        long scanned = AddressGrammar.ipv6(text, from, to, octets);
        if (scanned != AddressGrammar.ACCEPTED) {
            return refusal.syntax(text, from, to, REASONS[AddressGrammar.reason(scanned)],
                    AddressGrammar.index(scanned));
        }
        long high = Networks.high(octets);
        long low = Networks.low(octets);
        Constraint broken = judge(high, low);
        return broken == null ? (Inet6Address) family.address(octets)
                : refusal.constraint(text, from, to, broken, high, low);
    }

    /**
     * What the value function makes of the address {@code text} names, or empty where it is not one or an option
     * refuses it. The parser's refusal is never called: a refusal is answered empty. A value function that returns
     * null is answered empty too.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<T> tryParse(CharSequence text) {
        return tryParse(text, 0, AddressGrammar.length(text));
    }

    /**
     * {@link #tryParse(CharSequence)} of the text {@code text} holds over {@code [from, to)}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<T> tryParse(CharSequence text, int from, int to) {
        return read(text, from, to, present, Answer.empty());
    }

    /**
     * Whether {@code text} is an address of the family the options admit; neither the value function nor the refusal
     * is called.
     */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, AddressGrammar.length(text));
    }

    /** {@link #isValid(CharSequence)} of the text {@code text} holds over {@code [from, to)}. */
    public boolean isValid(CharSequence text, int from, int to) {
        return family == AddressFamily.IPV4 ? read(text, from, to, ADMITTED_INET4, Answer.REFUSED)
                : read(text, from, to, ADMITTED_INET6, Answer.REFUSED);
    }

    /** The first option {@code address} breaks, or empty where every one admits it. */
    public Optional<Constraint> violation(A address) {
        byte[] octets = family.addressClass.cast(Objects.requireNonNull(address)).getAddress();
        return Optional.ofNullable(judge(Networks.high(octets), Networks.low(octets)));
    }

    /** The networks given for {@code within}; empty where it is unset, no parser holding an empty list. */
    public List<N> within() {
        return within;
    }

    public List<N> excluding() {
        return excluding;
    }

    /**
     * The read behind every form, of a {@link CharSequence} or a {@code byte[]}, with the family's functions.
     * {@code tryParse} and {@code isValid} pass an {@link Answer}, which builds no refusal, so that they catch nothing.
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
        return broken == null ? ((Inet4AddressValue<R>) value).of((int) address)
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
            return broken == null ? ((Inet6AddressValue<R>) value).of(high, low)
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
     * The options of an {@link InternetAddressParser}, and the value function and refusal it answers with, each unset or
     * at its default until given; a list given twice is the second. A list is the set it holds: an empty
     * {@code within} admits no address and is refused, and an empty {@code excluding} excludes none.
     *
     * @param <A> the family's address type
     * @param <N> the family's network type
     * @param <T> the value a parse of the parser built returns
     */
    public static final class Builder<A extends InetAddress, N extends CidrNetwork, T> {

        private final AddressFamily family;
        /** Null where unset. */
        private List<N> within;
        private List<N> excluding = List.of();
        /** The family's value function and refusal, of {@code T}. */
        private final Object value;
        private final Object refusal;

        Builder(AddressFamily family, Object value, Object refusal) {
            this.family = family;
            this.value = value;
            this.refusal = refusal;
        }

        /** The networks an address must lie inside one of; unset, every address is admitted. */
        public Builder<A, N, T> within(List<N> networks) {
            within = List.copyOf(networks);
            return this;
        }

        /** The networks an address must lie inside none of. */
        public Builder<A, N, T> excluding(List<N> networks) {
            excluding = List.copyOf(networks);
            return this;
        }

        /**
         * A builder of these options whose parser of IPv4 addresses makes a value with {@code value} and answers a
         * refusal with {@code refusal}, in place of the JDK's factory and {@link Inet4AddressRefusal#throwing()}. This
         * builder is left as it was, so that no reference to it holds a parser of another value than its type says.
         *
         * @throws IllegalArgumentException if this is a builder of a parser of IPv6 addresses
         * @throws NullPointerException if an argument is null
         */
        public <U> Builder<A, N, U> reading(Inet4AddressValue<U> value, Inet4AddressRefusal<U> refusal) {
            return reading(AddressFamily.IPV4, value, refusal);
        }

        /**
         * A builder of these options whose parser of IPv6 addresses makes a value with {@code value} and answers a
         * refusal with {@code refusal}, as {@link #reading(Inet4AddressValue, Inet4AddressRefusal)} binds an IPv4
         * address's.
         *
         * @throws IllegalArgumentException if this is a builder of a parser of IPv4 addresses
         * @throws NullPointerException if an argument is null
         */
        public <U> Builder<A, N, U> reading(Inet6AddressValue<U> value, Inet6AddressRefusal<U> refusal) {
            return reading(AddressFamily.IPV6, value, refusal);
        }

        /** Refused unless this builder is of {@code family}: a function receives one family's bits. */
        private <U> Builder<A, N, U> reading(AddressFamily family, Object value, Object refusal) {
            Objects.requireNonNull(value, "value");
            Objects.requireNonNull(refusal, "refusal");
            if (this.family != family) {
                throw new IllegalArgumentException("a parser of " + this.family.label + " addresses reads no "
                        + family.label + " address");
            }
            Builder<A, N, U> reading = new Builder<>(family, value, refusal);
            reading.within = within;
            reading.excluding = excluding;
            return reading;
        }

        /**
         * The parser of these options.
         *
         * @throws IllegalArgumentException naming the option, where {@code within} is empty or a list holds a network
         *         of the other family
         */
        public InternetAddressParser<A, N, T> build() {
            CidrNetworkParser.checkWithin(family, within);
            CidrNetworkParser.checkFamily(family, "excluding", excluding);
            return new InternetAddressParser<>(this);
        }
    }
}
