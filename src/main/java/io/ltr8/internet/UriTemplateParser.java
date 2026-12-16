package io.ltr8.internet;

import io.ltr8.internet.UriTemplateConstraintException.Constraint;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads a {@link UriTemplate}, judges it against the options, and answers with the value function and the refusal it
 * was built with: from {@link UriTemplate#parser()}. Immutable, and safe to share between threads where those two
 * functions are.
 *
 * <p>The text's length is judged before anything else of it, {@code minLength} and then {@code maxLength}, in code
 * points: a surrogate standing alone counts one, and so, of octets, does each character and each maximal subpart of an
 * ill-formed sequence. A parser given no {@code maxLength}
 * takes a text of up to 8,192. What a template expands to is not bounded.
 *
 * <p>Every template is read by RFC 6570 §2's Level 4 grammar, as §2 recommends of a processor of any level, so that a
 * template above the level a caller expands is refused as that, by {@code maxLevel}, and not as text that is no
 * template.
 *
 * <p>The caller decides what a parse builds, once, on the builder: {@link Builder#reading} takes the function that
 * makes the value from the template's range and level and the one that answers a refusal, and a parser built without
 * it makes the {@code UriTemplate} and refuses with {@link UriTemplateRefusal#throwing()}. {@code parse} answers through
 * the two; {@code tryParse} makes its value with the value function and answers a refusal itself; {@code isValid} and
 * {@link #violation} consult neither: they state what the options admit, and catch nothing.
 *
 * <p>Text is any {@link CharSequence}, taken whole or as a range {@code [from, to)}, read by {@code charAt} within the
 * range and copied once, into the value. A template is parsed once and expanded many times, so no form takes octets.
 *
 * @param <T> the value a parse returns
 */
public final class UriTemplateParser<T> {

    private static final UriTemplateValue<Boolean> ADMITTED = (text, from, to, level) -> Boolean.TRUE;

    // After every static their construction reads, which is null until its own declaration has run.
    /** The parser of every template of up to 8,192 code points: no option set, and {@link UriTemplate#parse}'s value. */
    public static final UriTemplateParser<UriTemplate> ANY = UriTemplate.parser().build();

    private final int minLength;
    private final int maxLength;
    private final int maxLevel;
    private final UriTemplateValue<T> value;
    private final UriTemplateRefusal<T> refusal;
    /** {@code value} under {@code tryParse}, made once here so that a call captures nothing. */
    private final UriTemplateValue<Optional<T>> present;

    @SuppressWarnings("unchecked") // the library's refusal returns nothing, so it serves a parse of T
    private UriTemplateParser(Builder<T> builder) {
        this.minLength = builder.minLength;
        this.maxLength = builder.maxLength;
        this.maxLevel = builder.maxLevel;
        UriTemplateValue<T> value = builder.value;
        this.value = value;
        this.refusal = builder.refusal == ThrowingRefusal.TEMPLATE
                ? (UriTemplateRefusal<T>) ThrowingRefusal.template(maxLevel) : builder.refusal;
        this.present = (text, from, to, level) -> Optional.ofNullable(value.of(text, from, to, level));
    }

    /**
     * What the value function makes of the template {@code text} holds, if the options admit it, and otherwise what
     * the refusal answers. Whatever either function returns or throws, null included, is the parse's. With the
     * builder's defaults it is the template, and a refusal throws.
     *
     * @throws UriTemplateSyntaxException with the default refusal, if the text is not a URI Template
     * @throws UriTemplateConstraintException with the default refusal, if an option refuses its length, or the
     *         template it is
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
     * What the value function makes of the template {@code text} holds, or empty where it is not one or an option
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
     * Whether {@code text} is a template the options admit; neither the value function nor the refusal is called, and
     * it allocates nothing.
     */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, AddressGrammar.length(text));
    }

    /** {@link #isValid(CharSequence)} of the text {@code text} holds over {@code [from, to)}. */
    public boolean isValid(CharSequence text, int from, int to) {
        return read(text, from, to, ADMITTED, Answer.REFUSED);
    }

    /**
     * The first option {@code template} breaks, or empty where every one admits it. Its length is not judged: a length
     * is of a text that is read.
     */
    public Optional<Constraint> violation(UriTemplate template) {
        return Optional.ofNullable(Objects.requireNonNull(template, "template").level() > maxLevel
                ? Constraint.MAX_LEVEL : null);
    }

    /** The least length of a text, in code points, 0 where the option is not set. */
    public int minLength() {
        return minLength;
    }

    /** The greatest length of a text, in code points, 8,192 where the option is not set. */
    public int maxLength() {
        return maxLength;
    }

    /** The highest level admitted, 4 where the option is not set. */
    public int maxLevel() {
        return maxLevel;
    }

    /**
     * The read behind every form. {@code tryParse} and {@code isValid} pass an {@link Answer}, which builds no refusal,
     * so that they catch nothing.
     */
    private <R> R read(CharSequence text, int from, int to, UriTemplateValue<R> value, UriTemplateRefusal<R> refusal) {
        Octets.checkRange(text, from, to);
        if (LengthBound.isShorterThan(text, from, to, minLength)) {
            return refusal.length(text, from, to, Constraint.MIN_LENGTH, minLength);
        }
        if (LengthBound.isLongerThan(text, from, to, maxLength)) {
            return refusal.length(text, from, to, Constraint.MAX_LENGTH, maxLength);
        }
        long scanned = UriTemplateGrammar.scan(text, from, to);
        if (scanned < 0) {
            return refusal instanceof Answer<R> answer ? answer.answer() : refusal.syntax(text, from, to,
                    UriTemplateGrammar.reason(scanned), UriTemplateGrammar.index(scanned));
        }
        return scanned > maxLevel ? refusal.constraint(text, from, to, Constraint.MAX_LEVEL, (int) scanned)
                : value.of(text, from, to, (int) scanned);
    }

    /**
     * The options of a {@link UriTemplateParser}, and the value function and refusal it answers with, each at its
     * default until given; one given twice is the second.
     *
     * @param <T> the value a parse of the parser built returns
     */
    public static final class Builder<T> {

        private int minLength;
        private int maxLength = LengthBound.TEMPLATE;
        private int maxLevel = 4;
        private final UriTemplateValue<T> value;
        private final UriTemplateRefusal<T> refusal;

        Builder(UriTemplateValue<T> value, UriTemplateRefusal<T> refusal) {
            this.value = value;
            this.refusal = refusal;
        }

        /** The least length of a text, in code points; 0, which is none, by default. */
        public Builder<T> minLength(int minLength) {
            this.minLength = minLength;
            return this;
        }

        /** The greatest length of a text, in code points, 0 to 65,536; 8,192 by default. */
        public Builder<T> maxLength(int maxLength) {
            this.maxLength = maxLength;
            return this;
        }

        /** The highest of RFC 6570 §1.2's levels admitted, 1 to 4; 4, the default, admits every template. */
        public Builder<T> maxLevel(int level) {
            maxLevel = level;
            return this;
        }

        /**
         * A builder of these options whose parser makes a value with {@code value} and answers a refusal with
         * {@code refusal}, in place of the {@code UriTemplate} and {@link UriTemplateRefusal#throwing()}. This builder
         * is left as it was, so that no reference to it holds a parser of another value than its type says.
         *
         * @throws NullPointerException if an argument is null
         */
        public <U> Builder<U> reading(UriTemplateValue<U> value, UriTemplateRefusal<U> refusal) {
            Builder<U> reading = new Builder<>(Objects.requireNonNull(value, "value"),
                    Objects.requireNonNull(refusal, "refusal"));
            reading.minLength = minLength;
            reading.maxLength = maxLength;
            reading.maxLevel = maxLevel;
            return reading;
        }

        /**
         * The parser of these options.
         *
         * @throws IllegalArgumentException where {@code maxLevel} is outside 1 to 4, {@code minLength} is negative or
         *         above {@code maxLength}, or {@code maxLength} is outside 0 to 65,536
         */
        public UriTemplateParser<T> build() {
            LengthBound.check(minLength, maxLength, 0, LengthBound.TEMPLATE);
            if (maxLevel < 1 || maxLevel > 4) {
                throw new IllegalArgumentException("maxLevel " + maxLevel + " is outside 1-4, the levels RFC 6570 "
                        + "§1.2 defines");
            }
            return new UriTemplateParser<>(this);
        }
    }
}
