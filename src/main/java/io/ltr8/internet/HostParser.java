package io.ltr8.internet;

import java.util.Objects;
import java.util.Optional;

/**
 * Reads a {@link Host} as {@link Host#parse} does, and answers with the value function and the refusal it was built
 * with: from {@link Host#parser()}. Immutable, and safe to share between threads where those two functions are.
 *
 * <p>The caller decides what a parse builds, once, on the builder: {@link Builder#reading} takes a {@link HostValue},
 * which makes the value of a name from its range and of an address from its numbers, and a {@link HostRefusal}, and a
 * parser built without it makes the {@code Host} and throws a refusal. {@code parse} answers through the two;
 * {@code tryParse} makes its value with the value function and answers a refusal itself; {@code isValid} consults
 * neither. A host has no options, so a parser differs from {@link Host}'s own reads only by its two functions.
 *
 * <p>Text is any {@link CharSequence}, read in place as {@link HostName} reads it, taken whole or as a range
 * {@code [from, to)}, or a range of octets in a {@code byte[]}, read as UTF-8. It must not change during a call; a
 * {@link HostName} returned may hold it, and nothing else retains it after the call returns.
 *
 * @param <T> the value a parse returns
 */
final class HostParser<T> {

    /** The parser of {@link Host}'s own reads. */
    static final HostParser<Host> ANY = host().build();

    private final HostValue<T> value;
    private final HostRefusal<T> refusal;
    /** {@code value} under {@code tryParse}, made once here so that a call captures nothing. */
    private final HostValue<Optional<T>> present;

    @SuppressWarnings("unchecked") // HostValues.HOST is a HostValue<Host>, so T is Host
    private HostParser(Builder<T> builder) {
        HostValue<T> value = builder.value;
        this.value = value;
        this.refusal = builder.refusal;
        this.present = value == HostValues.HOST ? (HostValue<Optional<T>>) (Object) HostValues.PRESENT
                : new HostValues<>((text, from, to, idn) -> Optional.ofNullable(value.name(text, from, to, idn)),
                        address -> Optional.ofNullable(value.ipv4(address)),
                        (high, low) -> Optional.ofNullable(value.ipv6(high, low)));
    }

    /**
     * What the value function makes of the host {@code text} names, a bracketed or bare IPv6 address, a dotted-quad or
     * a host name, and otherwise what the refusal answers. Whatever either function returns or throws, null included,
     * is the parse's. With the builder's defaults it is the host, and a refusal throws.
     *
     * @throws HostSyntaxException with the default refusal, if the text is none of them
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
        return HostGrammar.read(text, from, to, value, refusal);
    }

    /**
     * {@link #parse(CharSequence)} of the octets of {@code text} over {@code [from, to)}, read as
     * {@link HostNameParser#parse(byte[], int, int)} reads them.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public T parse(byte[] text, int from, int to) {
        return HostGrammar.read(text, from, to, value, refusal);
    }

    /**
     * What the value function makes of the host {@code text} names, or empty where it is not one. The parser's refusal
     * is never called: a refusal is answered empty. A value function that returns null is answered empty too.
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
        return HostGrammar.read(text, from, to, present, Answer.empty());
    }

    /**
     * Whether {@code text} is a host; neither the value function nor the refusal is called, and it allocates nothing
     * for an address or a name of letters, digits and hyphens.
     */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, AddressGrammar.length(text));
    }

    /** {@link #isValid(CharSequence)} of the text {@code text} holds over {@code [from, to)}. */
    public boolean isValid(CharSequence text, int from, int to) {
        return HostGrammar.read(text, from, to, HostValues.ADMITTED, Answer.REFUSED);
    }

    /** A builder of a parser of hosts that makes a {@code Host} and throws a refusal. */
    static Builder<Host> host() {
        return new Builder<>(HostValues.HOST, HostRefusal.throwing());
    }

    /**
     * The value function and refusal a {@link HostParser} answers with, each at its default until given.
     *
     * @param <T> the value a parse of the parser built returns
     */
    public static final class Builder<T> {

        private final HostValue<T> value;
        private final HostRefusal<T> refusal;

        Builder(HostValue<T> value, HostRefusal<T> refusal) {
            this.value = value;
            this.refusal = refusal;
        }

        /**
         * A builder whose parser makes a value with {@code value} and answers a refusal with {@code refusal}, in place
         * of the {@code Host} and {@link HostRefusal#throwing()}. This builder is left as it was, so that no reference
         * to it holds a parser of another value than its type says.
         *
         * @throws NullPointerException if an argument is null
         */
        public <U> Builder<U> reading(HostValue<U> value, HostRefusal<U> refusal) {
            return new Builder<>(Objects.requireNonNull(value, "value"), Objects.requireNonNull(refusal, "refusal"));
        }

        public HostParser<T> build() {
            return new HostParser<>(this);
        }
    }
}
