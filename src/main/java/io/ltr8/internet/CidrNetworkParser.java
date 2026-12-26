package io.ltr8.internet;

import io.ltr8.internet.CidrConstraintException.Constraint;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;

/**
 * Reads a network of one family, judges it against the options, and answers with the value function and the refusal it
 * was built with: from {@link CidrInet4Network#parser()} or {@link CidrInet6Network#parser()}. Immutable, and safe to
 * share between threads where those two functions are.
 *
 * <p>A network is judged in the order {@link Constraint} declares: its host bits must be zero, always; its prefix
 * length must lie within {@code minPrefix} and {@code maxPrefix} where they are set; it must be a subnet of at least
 * one {@code within} network where that list is set; and it must overlap none of the {@code excluding}
 * networks. Overlap and not containment, so that a network wider than an excluded one cannot carry it in.
 *
 * <p>The caller decides what a parse builds, once, on the builder: {@link Builder#reading} takes the function that
 * makes the value from the network's address and prefix length and the one that answers a refusal, each of the
 * parser's family, and a parser built without it makes the value with the network's constructor and refuses with the
 * family's {@code throwing()}. {@code parse} answers through the two; {@code tryParse} makes its value with the value
 * function and answers a refusal itself; {@code isValid} and {@link #violation} consult neither: they state what the
 * options admit. The network is judged as numbers, so a refused one is never built.
 *
 * <p>Text is any {@link CharSequence}, read in place as {@link InternetAddress} reads it: copied only to build a
 * refusal, and taken whole or as a range {@code [from, to)}, or a range of octets in a {@code byte[]}. It must not
 * change during a call, and nothing retains it after the call returns.
 *
 * @param <N> the family's network type, {@link CidrInet4Network} or {@link CidrInet6Network}
 * @param <T> the value a parse returns
 */
final class CidrNetworkParser<N extends CidrNetwork, T> {

    static final CidrInet4NetworkValue<CidrInet4Network> NEW_CIDR4 = CidrInet4Network::of;
    static final CidrInet6NetworkValue<CidrInet6Network> NEW_CIDR6 = CidrInet6Network::of;
    private static final CidrInet4NetworkValue<Boolean> ADMITTED_CIDR4 = (address, prefixLength) -> Boolean.TRUE;
    private static final CidrInet6NetworkValue<Boolean> ADMITTED_CIDR6 = (high, low, prefixLength) -> Boolean.TRUE;

    // After every static their construction reads, which is null until its own declaration has run.
    /**
     * The parser of every IPv4 network: no option set, so only its host bits are judged, and the value and refusal
     * {@link CidrInet4Network#parse} has.
     */
    public static final CidrNetworkParser<CidrInet4Network, CidrInet4Network> IPV4 = CidrInet4Network.parser().build();

    /** The parser of every IPv6 network, as {@link #IPV4} is of every IPv4 network. */
    public static final CidrNetworkParser<CidrInet6Network, CidrInet6Network> IPV6 = CidrInet6Network.parser().build();

    /** {@link CidrInet4Network#parse}'s reading, which judges nothing, its host bits included. */
    static final CidrNetworkParser<CidrInet4Network, CidrInet4Network> WELL_FORMED_IPV4 =
            new CidrNetworkParser<>(CidrInet4Network.parser(), false);

    /** {@link CidrInet6Network#parse}'s reading, which judges nothing, its host bits included. */
    static final CidrNetworkParser<CidrInet6Network, CidrInet6Network> WELL_FORMED_IPV6 =
            new CidrNetworkParser<>(CidrInet6Network.parser(), false);

    private final AddressFamily family;
    private final boolean judged;
    private final OptionalInt minPrefix;
    private final OptionalInt maxPrefix;
    private final List<N> within;
    private final List<N> excluding;
    private final Networks withinNetworks;
    private final Networks excludingNetworks;
    private final AddressGrammar.Ipv6Reading reading = new Reading();
    /** The family's value function, a {@link CidrInet4NetworkValue} or a {@link CidrInet6NetworkValue}. */
    private final Object value;
    /** The family's refusal, a {@link CidrInet4NetworkRefusal} or a {@link CidrInet6NetworkRefusal}. */
    private final Object refusal;
    /** {@code value} under {@code tryParse}, made once here so that a call captures nothing. */
    private final Object present;

    @SuppressWarnings("unchecked") // the builder holds the family's functions of T
    private CidrNetworkParser(Builder<N, T> builder, boolean judged) {
        this.family = builder.family;
        this.judged = judged;
        this.minPrefix = builder.minPrefix;
        this.maxPrefix = builder.maxPrefix;
        this.within = builder.within == null ? List.of() : builder.within;
        this.excluding = builder.excluding;
        this.withinNetworks = new Networks(family, within);
        this.excludingNetworks = new Networks(family, excluding);
        this.value = builder.value;
        this.refusal = builder.refusal;
        if (family == AddressFamily.IPV4) {
            CidrInet4NetworkValue<T> value4 = (CidrInet4NetworkValue<T>) value;
            this.present = (CidrInet4NetworkValue<Optional<T>>) (address, prefixLength) -> Optional.ofNullable(
                    value4.of(address, prefixLength));
        } else {
            CidrInet6NetworkValue<T> value6 = (CidrInet6NetworkValue<T>) value;
            this.present = (CidrInet6NetworkValue<Optional<T>>) (high, low, prefixLength) -> Optional.ofNullable(
                    value6.of(high, low, prefixLength));
        }
    }

    /**
     * What the value function makes of the network {@code text} names, if the options admit it, and otherwise what the
     * refusal answers. The network is judged before the value function is called, so a refused network is never made,
     * and whatever either function returns or throws, null included, is the parse's. With the builder's defaults it is
     * the network, and a refusal throws.
     *
     * @throws CidrSyntaxException with the default refusal, if the text is not a network of the family
     * @throws CidrConstraintException with the default refusal, if it is one and is refused, its host bits included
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
    public T parse(CharSequence text, int from, int to) {
        return read(text, from, to, value, refusal);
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
     * What the value function makes of the network {@code text} names, or empty where it is not one or is refused.
     * The parser's refusal is never called: a refusal is answered empty. A value function that returns null is
     * answered empty too.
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
     * Whether {@code text} is a network of the family the options admit; neither the value function nor the refusal
     * is called.
     */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, AddressGrammar.length(text));
    }

    /** {@link #isValid(CharSequence)} of the text {@code text} holds over {@code [from, to)}. */
    public boolean isValid(CharSequence text, int from, int to) {
        return family == AddressFamily.IPV4 ? read(text, from, to, ADMITTED_CIDR4, Answer.REFUSED)
                : read(text, from, to, ADMITTED_CIDR6, Answer.REFUSED);
    }

    /** The first constraint {@code network} breaks, or empty where it breaks none. */
    public Optional<Constraint> violation(N network) {
        CidrNetwork value = family.networkClass.cast(Objects.requireNonNull(network));
        byte[] prefix = value.prefix();
        return Optional.ofNullable(judge(Networks.high(prefix), Networks.low(prefix), value.prefixLength()));
    }

    public OptionalInt minPrefix() {
        return minPrefix;
    }

    public OptionalInt maxPrefix() {
        return maxPrefix;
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
     * <p>The prefix length and the address are read in one pass that only admits: anything it does not admit goes to
     * {@link AddressGrammar#cidr}, which alone says why, so a refusal's reason and index are its own.
     */
    @SuppressWarnings("unchecked")
    <R> R read(Object text, int from, int to, Object value, Object refusal) {
        Octets.checkRange(text, from, to);
        int slash = AddressGrammar.slash(text, from, to);
        int prefixLength = slash == to ? -1 : AddressGrammar.admitPrefixLength(text, slash + 1, to, family.bits());
        if (prefixLength < 0) {
            return refuse(text, from, to, refusal);
        }
        if (family == AddressFamily.IPV6) {
            return AddressGrammar.admitIpv6(text, from, slash, to, prefixLength, reading, value, refusal);
        }
        long address = AddressGrammar.admitIpv4(text, from, slash);
        if (address < 0) {
            return refuse(text, from, to, refusal);
        }
        Constraint broken = judge(0, address, prefixLength);
        return broken == null ? ((CidrInet4NetworkValue<R>) value).of((int) address, prefixLength)
                : ((CidrInet4NetworkRefusal<R>) refusal).constraint(Octets.of(text), from, to, broken, (int) address,
                        prefixLength);
    }

    /** Text the read did not admit, refused with the reason and index {@link AddressGrammar#cidr} finds. */
    @SuppressWarnings("unchecked")
    private <R> R refuse(Object text, int from, int to, Object refusal) {
        if (refusal instanceof Answer<?> answer) {
            return (R) answer.answer();
        }
        CharSequence sequence = Octets.of(text);
        long refused = AddressGrammar.cidr(sequence, from, to, family);
        if (refused >= 0) {
            throw new IllegalStateException("the read refused a network its scan accepts");
        }
        CidrSyntaxException.Reason reason = AddressGrammar.cidrReason(refused);
        int index = AddressGrammar.index(refused);
        return family == AddressFamily.IPV4
                ? ((CidrInet4NetworkRefusal<R>) refusal).syntax(sequence, from, to, reason, index)
                : ((CidrInet6NetworkRefusal<R>) refusal).syntax(sequence, from, to, reason, index);
    }

    /** Judged on the network's numbers, so that a network the options refuse is never built to be judged. */
    private Constraint judge(long high, long low, int prefixLength) {
        if (!judged) {
            return null;
        }
        if (Networks.hasHostBits(high, low, prefixLength, family.bits())) {
            return Constraint.ZERO_HOST_BITS;
        }
        if (minPrefix.isPresent() && prefixLength < minPrefix.getAsInt()) {
            return Constraint.MIN_PREFIX;
        }
        if (maxPrefix.isPresent() && prefixLength > maxPrefix.getAsInt()) {
            return Constraint.MAX_PREFIX;
        }
        if (!withinNetworks.isEmpty() && !withinNetworks.anyContains(high, low, prefixLength)) {
            return Constraint.WITHIN;
        }
        return excludingNetworks.anyOverlaps(high, low, prefixLength) ? Constraint.EXCLUDING : null;
    }

    /** Where {@link AddressGrammar#admitIpv6} hands a network's IPv6 address: this parser's judgement and functions. */
    private final class Reading implements AddressGrammar.Ipv6Reading {

        @Override
        @SuppressWarnings("unchecked")
        public <R> R admit(Object text, int from, int to, long high, long low, int prefixLength, Object value,
                Object refusal) {
            Constraint broken = judge(high, low, prefixLength);
            return broken == null ? ((CidrInet6NetworkValue<R>) value).of(high, low, prefixLength)
                    : ((CidrInet6NetworkRefusal<R>) refusal).constraint(Octets.of(text), from, to, broken, high, low,
                            prefixLength);
        }

        @Override
        public <R> R refuse(Object text, int from, int to, int prefixLength, Object value, Object refusal) {
            return CidrNetworkParser.this.refuse(text, from, to, refusal);
        }
    }

    /** {@code within} is null where unset, and empty admits nothing, which no parser is built to do. */
    static void checkWithin(AddressFamily family, List<? extends CidrNetwork> within) {
        if (within == null) {
            return;
        }
        if (within.isEmpty()) {
            throw new IllegalArgumentException("within is empty, so the format would admit nothing");
        }
        checkFamily(family, "within", within);
    }

    static void checkFamily(AddressFamily family, String option, List<? extends CidrNetwork> networks) {
        for (CidrNetwork network : networks) {
            if (!family.networkClass.isInstance(network)) {
                throw new IllegalArgumentException(option + " holds " + network + ", which is not an "
                        + family.label + " network");
            }
        }
    }

    /**
     * The options of a {@link CidrNetworkParser}, and the value function and refusal it answers with, each unset or at
     * its default until given; an option given twice is the second.
     *
     * @param <N> the family's network type
     * @param <T> the value a parse of the parser built returns
     */
    public static final class Builder<N extends CidrNetwork, T> {

        private final AddressFamily family;
        private OptionalInt minPrefix = OptionalInt.empty();
        private OptionalInt maxPrefix = OptionalInt.empty();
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

        /** The shortest prefix length admitted: the widest network. */
        public Builder<N, T> minPrefix(int prefixLength) {
            minPrefix = OptionalInt.of(prefixLength);
            return this;
        }

        /** The longest prefix length admitted: the narrowest network. */
        public Builder<N, T> maxPrefix(int prefixLength) {
            maxPrefix = OptionalInt.of(prefixLength);
            return this;
        }

        /** The networks a network must be a subnet of one of; unset, every network is admitted. */
        public Builder<N, T> within(List<N> networks) {
            within = List.copyOf(networks);
            return this;
        }

        /** The networks a network must overlap none of. */
        public Builder<N, T> excluding(List<N> networks) {
            excluding = List.copyOf(networks);
            return this;
        }

        /**
         * A builder of these options whose parser of IPv4 networks makes a value with {@code value} and answers a
         * refusal with {@code refusal}, in place of the network's constructor and
         * {@link CidrInet4NetworkRefusal#throwing()}. This builder is left as it was, so that no reference to it holds
         * a parser of another value than its type says.
         *
         * @throws IllegalArgumentException if this is a builder of a parser of IPv6 networks
         * @throws NullPointerException if an argument is null
         */
        public <U> Builder<N, U> reading(CidrInet4NetworkValue<U> value, CidrInet4NetworkRefusal<U> refusal) {
            return reading(AddressFamily.IPV4, value, refusal);
        }

        /**
         * A builder of these options whose parser of IPv6 networks makes a value with {@code value} and answers a
         * refusal with {@code refusal}, as {@link #reading(CidrInet4NetworkValue, CidrInet4NetworkRefusal)} binds an
         * IPv4 network's.
         *
         * @throws IllegalArgumentException if this is a builder of a parser of IPv4 networks
         * @throws NullPointerException if an argument is null
         */
        public <U> Builder<N, U> reading(CidrInet6NetworkValue<U> value, CidrInet6NetworkRefusal<U> refusal) {
            return reading(AddressFamily.IPV6, value, refusal);
        }

        /** Refused unless this builder is of {@code family}: a function receives one family's bits. */
        private <U> Builder<N, U> reading(AddressFamily family, Object value, Object refusal) {
            Objects.requireNonNull(value, "value");
            Objects.requireNonNull(refusal, "refusal");
            if (this.family != family) {
                throw new IllegalArgumentException("a parser of " + this.family.label + " networks reads no "
                        + family.label + " network");
            }
            Builder<N, U> reading = new Builder<>(family, value, refusal);
            reading.minPrefix = minPrefix;
            reading.maxPrefix = maxPrefix;
            reading.within = within;
            reading.excluding = excluding;
            return reading;
        }

        /**
         * The parser of these options.
         *
         * @throws IllegalArgumentException naming the option, where a prefix bound is outside 0 to the family's
         *         width, {@code minPrefix} is above {@code maxPrefix}, {@code within} is empty, or a list holds a
         *         network of the other family
         */
        public CidrNetworkParser<N, T> build() {
            checkBound("minPrefix", minPrefix);
            checkBound("maxPrefix", maxPrefix);
            if (minPrefix.isPresent() && maxPrefix.isPresent() && minPrefix.getAsInt() > maxPrefix.getAsInt()) {
                throw new IllegalArgumentException("minPrefix " + minPrefix.getAsInt() + " is above maxPrefix "
                        + maxPrefix.getAsInt());
            }
            checkWithin(family, within);
            checkFamily(family, "excluding", excluding);
            return new CidrNetworkParser<>(this, true);
        }

        private void checkBound(String option, OptionalInt bound) {
            if (bound.isPresent()) {
                checkPrefixBound(family, option, OptionalLong.of(bound.getAsInt()));
            }
        }
    }

    /** Refuses a prefix bound outside 0 to the family's width, naming {@code option}. */
    static void checkPrefixBound(AddressFamily family, String option, OptionalLong bound) {
        if (bound.isPresent() && (bound.getAsLong() < 0 || bound.getAsLong() > family.bits())) {
            throw new IllegalArgumentException(option + " " + bound.getAsLong() + " is outside 0-" + family.bits()
                    + ", the prefix lengths of an " + family.label + " network");
        }
    }
}
