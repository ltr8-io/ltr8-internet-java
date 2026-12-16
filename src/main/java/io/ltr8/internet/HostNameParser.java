package io.ltr8.internet;

import io.ltr8.internet.HostNameConstraintException.Constraint;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads a host name, judges it against the options, and answers with the value function and the refusal it was built
 * with: from {@link HostName#parser()}. Immutable, and safe to share between threads where those two functions are.
 *
 * <p>The caller decides what a parse builds, once, on the builder: {@link Builder#reading} takes the function that
 * makes the value from the name's range and kind and the one that answers a refusal, and a parser built without it
 * makes the value with {@link HostName#value()} and refuses with {@link HostNameRefusal#throwing()}. {@code parse}
 * answers through the two; {@code tryParse} makes its value with the value function and answers a refusal itself;
 * {@code isValid} and {@link #violation} consult neither: they state what the options admit. A name the options refuse
 * is never built.
 *
 * <p>Text is any {@link CharSequence}, read as {@link HostName} reads it, taken whole or as a range
 * {@code [from, to)}, or a range of octets in a {@code byte[]}, read as UTF-8. It must not change during a call, and
 * only a value built from it may hold it after the call returns.
 *
 * @param <T> the value a parse returns
 */
public final class HostNameParser<T> {

    private static final HostNameValue<Optional<HostName>> PRESENT = (text, from, to, idn) ->
            Optional.of(HostName.build(Octets.source(text), from, to, idn));
    private static final HostNameValue<Boolean> ADMITTED = (text, from, to, idn) -> Boolean.TRUE;

    // After every static their construction reads, which is null until its own declaration has run.
    /** The parser of every host name: no option set, and the value and refusal {@link HostName#parse} has. */
    public static final HostNameParser<HostName> ANY = HostName.parser().build();

    private final boolean allowIdn;
    private final HostNameValue<T> value;
    private final HostNameRefusal<T> refusal;
    /** {@code value} under {@code tryParse}, made once here so that a call captures nothing. */
    private final HostNameValue<Optional<T>> present;

    @SuppressWarnings("unchecked") // HostName.NEW is a HostNameValue<HostName>, so T is HostName
    private HostNameParser(Builder<T> builder) {
        this.allowIdn = builder.allowIdn;
        HostNameValue<T> value = builder.value;
        this.value = value;
        this.refusal = builder.refusal;
        this.present = value == HostName.NEW ? (HostNameValue<Optional<T>>) (Object) PRESENT
                : (text, from, to, idn) -> Optional.ofNullable(value.of(text, from, to, idn));
    }

    /**
     * What the value function makes of the host name {@code text} spells, if the options admit it, and otherwise what
     * the refusal answers. The options are judged before the value function is called, and whatever either function
     * returns or throws, null included, is the parse's. With the builder's defaults it is the host name, and a refusal
     * throws.
     *
     * @throws HostSyntaxException with the default refusal, if the text is not a host name
     * @throws HostNameConstraintException with the default refusal, if it is one and an option refuses it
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
     * {@link #parse(CharSequence)} of the octets of {@code text} over {@code [from, to)}, read in place as UTF-8. An
     * index or a range a function is handed counts octets into {@code text}, and the functions are handed the octets
     * as a {@link CharSequence} whose every character is the octet of its value. Each maximal subpart of octets that
     * are not well-formed UTF-8 is read as one U+FFFD, which no host name holds.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public T parse(byte[] text, int from, int to) {
        return read(text, from, to, value, refusal);
    }

    /**
     * What the value function makes of the host name {@code text} spells, or empty where it is not one or an option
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

    /** Whether {@code text} is a host name the options admit; neither the value function nor the refusal is called. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, AddressGrammar.length(text));
    }

    /** {@link #isValid(CharSequence)} of the text {@code text} holds over {@code [from, to)}. */
    public boolean isValid(CharSequence text, int from, int to) {
        return read(text, from, to, ADMITTED, Answer.REFUSED);
    }

    /** The first option {@code name} breaks, or empty where every one admits it. */
    public Optional<Constraint> violation(HostName name) {
        boolean idn = Objects.requireNonNull(name, "name").isIdn();
        return Optional.ofNullable(idn && !allowIdn ? Constraint.ALLOW_IDN : null);
    }

    public boolean allowIdn() {
        return allowIdn;
    }

    /**
     * The read behind every form, of a {@link CharSequence} or a {@code byte[]}. {@code tryParse} and
     * {@code isValid} pass an {@link Answer}, which builds no refusal, so that they catch nothing; {@link HostName#NEW}
     * is built from the judgement without judging the text again.
     */
    @SuppressWarnings("unchecked")
    <R> R read(Object text, int from, int to, Object value, Object refusal) {
        Octets.checkRange(text, from, to);
        if (value == HostName.NEW) {
            int plain = HostName.plainLdh(text, from, to);
            if (plain != HostName.NOT_PLAIN) {
                return (R) HostName.plain(text, from, to, plain);
            }
        }
        long judged = HostName.judgeAny(text, from, to, null);
        if (judged >= 0) {
            return refusal instanceof Answer<?> answer ? (R) answer.answer() : ((HostRefusal<R>) refusal).syntax(
                    Octets.of(text), from, to, HostName.REASONS[HostName.reason(judged)], HostName.index(judged));
        }
        boolean idn = judged == HostName.IDN;
        if (idn && !allowIdn) {
            return refusal instanceof Answer<?> answer ? (R) answer.answer()
                    : ((HostNameRefusal<R>) refusal).constraint(Octets.of(text), from, to, Constraint.ALLOW_IDN);
        }
        return value == HostName.NEW ? (R) HostName.build(text, from, to, idn)
                : ((HostNameValue<R>) value).of(Octets.of(text), from, to, idn);
    }

    /**
     * The options of a {@link HostNameParser}, and the value function and refusal it answers with, each at its default
     * until given; an option given twice is the second.
     *
     * @param <T> the value a parse of the parser built returns
     */
    public static final class Builder<T> {

        private boolean allowIdn = true;
        private final HostNameValue<T> value;
        private final HostNameRefusal<T> refusal;

        Builder(HostNameValue<T> value, HostNameRefusal<T> refusal) {
            this.value = value;
            this.refusal = refusal;
        }

        /**
         * Whether a name may hold an internationalized label, written as a U-label or an A-label alike; true, the
         * default, admits one.
         */
        public Builder<T> allowIdn(boolean allow) {
            allowIdn = allow;
            return this;
        }

        /**
         * A builder of these options whose parser makes a value with {@code value} and answers a refusal with
         * {@code refusal}, in place of {@link HostName#value()} and {@link HostNameRefusal#throwing()}. This builder is
         * left as it was, so that no reference to it holds a parser of another value than its type says.
         *
         * @throws NullPointerException if an argument is null
         */
        public <U> Builder<U> reading(HostNameValue<U> value, HostNameRefusal<U> refusal) {
            Builder<U> reading = new Builder<>(Objects.requireNonNull(value, "value"),
                    Objects.requireNonNull(refusal, "refusal"));
            reading.allowIdn = allowIdn;
            return reading;
        }

        /** The parser of these options, which no combination of makes incoherent. */
        public HostNameParser<T> build() {
            return new HostNameParser<>(this);
        }
    }
}
