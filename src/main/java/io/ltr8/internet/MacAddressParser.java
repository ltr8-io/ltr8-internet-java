package io.ltr8.internet;

import java.util.Objects;
import java.util.Optional;

/**
 * Reads an EUI-48 or an EUI-64 address as {@link MacAddress} does, and answers with the value function and the refusal
 * it was built with: from {@link MacAddress#eui48Parser()} or {@link MacAddress#eui64Parser()}, each of one width.
 * Immutable, and safe to share between threads where those two functions are.
 *
 * <p>The caller decides what a parse builds, once, on the builder: {@link Builder#reading} takes the function that
 * makes the value from the octets as a number and the one that answers a refusal, and a parser built without it makes
 * the array of octets and throws a refusal. {@code parse} answers through the two; {@code tryParse} makes its value
 * with the value function and answers a refusal itself; {@code isValid} consults neither. An address has no options,
 * so a parser differs from {@link MacAddress}'s own reads only by its width and its two functions.
 *
 * <p>Text is any {@link CharSequence}, read in place as {@link MacAddress} reads it, taken whole or as a range
 * {@code [from, to)}, or a range of octets in a {@code byte[]}. It must not change during a call, and nothing retains it
 * after the call returns.
 *
 * @param <T> the value a parse returns
 */
public final class MacAddressParser<T> {

    private final int octets;
    private final MacAddressValue<T> value;
    private final MacAddressRefusal<T> refusal;
    /** {@code value} under {@code tryParse}, made once here so that a call captures nothing. */
    private final MacAddressValue<Optional<T>> present;

    private MacAddressParser(Builder<T> builder) {
        this.octets = builder.octets;
        MacAddressValue<T> value = builder.value;
        this.value = value;
        this.refusal = builder.refusal;
        this.present = address -> Optional.ofNullable(value.of(address));
    }

    /**
     * What the value function makes of the address {@code text} names, and otherwise what the refusal answers.
     * Whatever either function returns or throws, null included, is the parse's. With the builder's defaults it is
     * the octets, the first the first pair of digits, and a refusal throws.
     *
     * @throws MacAddressSyntaxException with the default refusal, if it is not an address of the parser's width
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
        return MacAddress.read(text, from, to, octets, value, refusal);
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
        return MacAddress.read(text, from, to, octets, value, refusal);
    }

    /**
     * What the value function makes of the address {@code text} names, or empty where it is not one of the parser's
     * width. The parser's refusal is never called: a refusal is answered empty. A value function that returns null is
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
        return MacAddress.read(text, from, to, octets, present, Answer.empty());
    }

    /**
     * Whether {@code text} is an address of the parser's width; neither the value function nor the refusal is called.
     */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, AddressGrammar.length(text));
    }

    /** {@link #isValid(CharSequence)} of the text {@code text} holds over {@code [from, to)}. */
    public boolean isValid(CharSequence text, int from, int to) {
        return MacAddress.read(text, from, to, octets, MacAddress.ADMITTED, Answer.REFUSED);
    }

    /**
     * The value function and refusal a {@link MacAddressParser} answers with, each at its default until given, and the
     * width it reads, which the builder was made for.
     *
     * @param <T> the value a parse of the parser built returns
     */
    public static final class Builder<T> {

        private final int octets;
        private final MacAddressValue<T> value;
        private final MacAddressRefusal<T> refusal;

        Builder(int octets, MacAddressValue<T> value, MacAddressRefusal<T> refusal) {
            this.octets = octets;
            this.value = value;
            this.refusal = refusal;
        }

        /**
         * A builder of this width whose parser makes a value with {@code value} and answers a refusal with
         * {@code refusal}, in place of the array of octets and {@link MacAddressRefusal#throwing()}. This builder is
         * left as it was, so that no reference to it holds a parser of another value than its type says.
         *
         * @throws NullPointerException if an argument is null
         */
        public <U> Builder<U> reading(MacAddressValue<U> value, MacAddressRefusal<U> refusal) {
            return new Builder<>(octets, Objects.requireNonNull(value, "value"),
                    Objects.requireNonNull(refusal, "refusal"));
        }

        public MacAddressParser<T> build() {
            return new MacAddressParser<>(this);
        }
    }
}
