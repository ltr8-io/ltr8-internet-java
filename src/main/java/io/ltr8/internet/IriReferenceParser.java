package io.ltr8.internet;

import io.ltr8.internet.IriConstraintException.Constraint;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads a reference under one grammar, judges it against the options, and answers with the value function and the
 * refusal it was built with: from {@link Iri#uriParser()} or {@link Iri#iriParser()}. Immutable, and safe to share
 * between threads where those two functions are.
 *
 * <p>The text's length is judged before anything else of it, {@code minLength} and then {@code maxLength}, in code
 * points: a surrogate standing alone counts one, and so, of octets, does each character and each maximal subpart of an
 * ill-formed sequence. A parser given no {@code maxLength}
 * takes a text of up to 8,192.
 *
 * <p>A reference is then judged in the order {@link Constraint} declares: it must have a scheme where
 * {@code allowRelative} is false; its scheme must be one of {@code schemes} where that list is set, so a
 * reference with no scheme is outside every list; and it must have no fragment where {@code allowFragment} is false,
 * an empty one included. A scheme is compared without ASCII case, as RFC 3986 §3.1 compares one.
 *
 * <p>The caller decides what a parse builds, once, on the builder: {@link Builder#reading} takes the function that
 * makes the value from the boundaries of the reference's components and the one that answers a refusal, and a parser
 * built without it makes the value with {@link Iri#of} and refuses with {@link IriRefusal#throwing} of its grammar.
 * {@code parse} answers through the two; {@code tryParse} makes its value with the value function and answers a
 * refusal itself; {@code isValid} and {@link #violation} consult neither: they state what the grammar and the options
 * admit. A reference's options are judged on the boundaries, so a refused one is never built.
 *
 * <p>Text is any {@link CharSequence}, read in place by {@code charAt}, taken whole or as a range
 * {@code [from, to)}, or a range of octets in a {@code byte[]}, read as UTF-8. It must not change during a call, and
 * only a value built from it outlives the call.
 *
 * @param <T> the value a parse returns
 */
public final class IriReferenceParser<T> {

    static final IriValue<Optional<Iri>> PRESENT = (text, from, to, schemeEnd, userinfoEnd, hostFrom,
            hostTo, hostKind, portAt, pathFrom, queryAt, fragmentAt) -> Optional.of(Iri.of(text, from, to, schemeEnd,
            userinfoEnd, hostFrom, hostTo, hostKind, portAt, pathFrom, queryAt, fragmentAt));
    private static final IriValue<Boolean> ADMITTED = (text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo,
            hostKind, portAt, pathFrom, queryAt, fragmentAt) -> Boolean.TRUE;

    // After every static their construction reads, which is null until its own declaration has run.
    /** The parser of every URI-reference of up to 8,192 code points: no option set, and {@link Iri#of}'s value. */
    public static final IriReferenceParser<Iri> URI_REFERENCE = Iri.uriParser().build();

    /** The parser of every IRI-reference of up to 8,192 code points: no option set, and {@link Iri#of}'s value. */
    public static final IriReferenceParser<Iri> IRI_REFERENCE = Iri.iriParser().build();

    private final Iri.Grammar grammar;
    private final int minLength;
    private final int maxLength;
    private final List<String> schemes;
    private final List<String> foldedSchemes;
    private final boolean allowRelative;
    private final boolean allowFragment;
    private final IriValue<T> value;
    private final IriRefusal<T> refusal;
    /** {@code value} under {@code tryParse}, made once here so that a call captures nothing. */
    private final IriValue<Optional<T>> present;

    private IriReferenceParser(Builder<T> builder) {
        this.grammar = builder.grammar;
        this.minLength = builder.minLength;
        this.maxLength = builder.maxLength;
        this.schemes = builder.schemes == null ? List.of() : builder.schemes;
        this.foldedSchemes = schemes.stream().map(IriReferenceParser::asciiLowercase).toList();
        this.allowRelative = builder.allowRelative;
        this.allowFragment = builder.allowFragment;
        IriValue<T> value = builder.value;
        this.value = value;
        this.refusal = builder.refusal;
        this.present = (text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo, hostKind, portAt, pathFrom, queryAt,
                fragmentAt) -> Optional.ofNullable(value.of(text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo,
                hostKind, portAt, pathFrom, queryAt, fragmentAt));
    }

    /**
     * What the value function makes of the reference {@code text} is, if the grammar and the options admit it, and
     * otherwise what the refusal answers. The options are judged before the value function is called, and whatever
     * either function returns or throws, null included, is the parse's. With the builder's defaults it is the
     * reference, and a refusal throws.
     *
     * @throws IriSyntaxException with the default refusal, if the text is not a reference under the grammar
     * @throws IriConstraintException with the default refusal, if an option refuses its length, or the reference it is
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
     * index or a boundary a function is handed counts octets into {@code text}, and the functions are handed the
     * octets as a {@link CharSequence} whose every character is the octet of its value. Octets that are not
     * well-formed UTF-8 are no {@code ucschar}, and are refused as {@link IriSyntaxException.Reason#NOT_UCSCHAR} under
     * the IRI grammar.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public T parse(byte[] text, int from, int to) {
        return read(text, from, to, value, refusal);
    }

    /**
     * What the value function makes of the reference {@code text} is, or empty where it is not one or an option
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
     * Whether {@code text} is a reference the grammar and the options admit; neither the value function nor the
     * refusal is called, and it allocates nothing.
     */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, AddressGrammar.length(text));
    }

    /** {@link #isValid(CharSequence)} of the text {@code text} holds over {@code [from, to)}. */
    public boolean isValid(CharSequence text, int from, int to) {
        return read(text, from, to, ADMITTED, Answer.REFUSED);
    }

    /**
     * The first option {@code value} breaks, or empty where every one admits it. Neither the grammar nor the length is
     * judged: a length is of a text that is read.
     */
    public Optional<Constraint> violation(Iri value) {
        Objects.requireNonNull(value, "value");
        String scheme = value.scheme().orElse("");
        return Optional.ofNullable(judge(scheme, 0, value.scheme().isPresent() ? scheme.length() : -1,
                value.fragment().isPresent()));
    }

    public Iri.Grammar grammar() {
        return grammar;
    }

    /** The least length of a text, in code points, 0 where the option is not set. */
    public int minLength() {
        return minLength;
    }

    /** The greatest length of a text, in code points, 8,192 where the option is not set. */
    public int maxLength() {
        return maxLength;
    }

    /** The schemes admitted, as given; empty where every scheme is, no parser holding an empty list. */
    public List<String> schemes() {
        return schemes;
    }

    public boolean allowRelative() {
        return allowRelative;
    }

    public boolean allowFragment() {
        return allowFragment;
    }

    /**
     * The read behind every form, of a {@link CharSequence} or a {@code byte[]}: the text's length, and then what
     * {@link IriGrammar#read} reads of it. The length is judged here and not there, where a refusal is worded from a
     * text whose length some parser admitted.
     */
    <R> R read(Object text, int from, int to, Object value, Object refusal) {
        Octets.checkRange(text, from, to);
        if (LengthBound.isShorterThan(text, from, to, minLength)) {
            return refuseLength(text, from, to, refusal, Constraint.MIN_LENGTH, minLength);
        }
        if (LengthBound.isLongerThan(text, from, to, maxLength)) {
            return refuseLength(text, from, to, refusal, Constraint.MAX_LENGTH, maxLength);
        }
        return IriGrammar.read(text, from, to, this, value, refusal);
    }

    /**
     * {@link #read(Object, int, int, Object, Object)} of a window, over its range, with the copy of the scan that reads
     * its type, or with {@code perRead} the one that reads every type through the window's interface.
     */
    <R> R read(Input input, boolean perRead, Object value, Object refusal) {
        if (LengthBound.isShorterThan(input, minLength)) {
            return refuseLength(input.text(), input.from(), input.to(), refusal, Constraint.MIN_LENGTH, minLength);
        }
        if (LengthBound.isLongerThan(input, maxLength)) {
            return refuseLength(input.text(), input.from(), input.to(), refusal, Constraint.MAX_LENGTH, maxLength);
        }
        return perRead ? IriGrammar.readPerRead(input, this, value, refusal)
                : IriGrammar.read(input, this, value, refusal);
    }

    /** {@link #isValid(CharSequence)} of a window. */
    boolean isValid(Input input) {
        return read(input, false, ADMITTED, Answer.REFUSED);
    }

    /** {@link #parse(CharSequence)} of a window. */
    T parse(Input input) {
        return read(input, false, value, refusal);
    }

    /** {@link #isValid(Input)}, every unit read through the window's interface. */
    boolean isValidPerRead(Input input) {
        return read(input, true, ADMITTED, Answer.REFUSED);
    }

    /** {@link #parse(Input)}, every unit read through the window's interface. */
    T parsePerRead(Input input) {
        return read(input, true, value, refusal);
    }

    @SuppressWarnings("unchecked")
    private static <T> T refuseLength(Object text, int from, int to, Object refusal, Constraint broken, int bound) {
        return refusal instanceof Answer<?> answer ? (T) answer.answer()
                : ((IriRefusal<T>) refusal).length(Octets.of(text), from, to, broken, bound);
    }

    /** The first option a reference breaks, its scheme {@code [from, schemeEnd)} of {@code text} or absent at -1. */
    Constraint judge(Object text, int from, int schemeEnd, boolean hasFragment) {
        if (!allowRelative && schemeEnd < 0) {
            return Constraint.ALLOW_RELATIVE;
        }
        if (!foldedSchemes.isEmpty() && (schemeEnd < 0 || !admitsScheme(text, from, schemeEnd))) {
            return Constraint.SCHEMES;
        }
        return !allowFragment && hasFragment ? Constraint.ALLOW_FRAGMENT : null;
    }

    private boolean admitsScheme(Object text, int from, int to) {
        for (int i = 0; i < foldedSchemes.size(); i++) {
            if (foldsTo(text, from, to, foldedSchemes.get(i))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether {@code [from, to)} folds as {@link #asciiLowercase} folds to {@code folded}: {@code equalsIgnoreCase}
     * would also fold beyond ASCII, and admit the scheme {@code s} where {@code ſ} is given.
     */
    private static boolean foldsTo(Object text, int from, int to, String folded) {
        if (to - from != folded.length()) {
            return false;
        }
        for (int i = from; i < to; i++) {
            char c = Octets.at(text, i);
            if ((c >= 'A' && c <= 'Z' ? (char) (c + ('a' - 'A')) : c) != folded.charAt(i - from)) {
                return false;
            }
        }
        return true;
    }

    private static String asciiLowercase(String text) {
        StringBuilder folded = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            folded.append(c >= 'A' && c <= 'Z' ? (char) (c + ('a' - 'A')) : c);
        }
        return folded.toString();
    }

    /**
     * The options of an {@link IriReferenceParser}, and the value function and refusal it answers with, each at its
     * default until given; one given twice is the second.
     *
     * @param <T> the value a parse of the parser built returns
     */
    public static final class Builder<T> {

        private final Iri.Grammar grammar;
        private int minLength;
        private int maxLength = LengthBound.REFERENCE;
        /** Null where unset. */
        private List<String> schemes;
        private boolean allowRelative = true;
        private boolean allowFragment = true;
        private final IriValue<T> value;
        private final IriRefusal<T> refusal;

        Builder(Iri.Grammar grammar, IriValue<T> value, IriRefusal<T> refusal) {
            this.grammar = grammar;
            this.value = value;
            this.refusal = refusal;
        }

        /**
         * A builder of these options and this grammar whose parser makes a value with {@code value} and answers a
         * refusal with {@code refusal}, in place of {@link Iri#of} and {@link IriRefusal#throwing} of the grammar. This
         * builder is left as it was, so that no reference to it holds a parser of another value than its type says.
         *
         * @throws NullPointerException if an argument is null
         */
        public <U> Builder<U> reading(IriValue<U> value, IriRefusal<U> refusal) {
            Builder<U> reading = new Builder<>(grammar, Objects.requireNonNull(value, "value"),
                    Objects.requireNonNull(refusal, "refusal"));
            reading.minLength = minLength;
            reading.maxLength = maxLength;
            reading.schemes = schemes;
            reading.allowRelative = allowRelative;
            reading.allowFragment = allowFragment;
            return reading;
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

        /**
         * The schemes a reference must have one of; unset, every reference is admitted. A list is the set it holds,
         * so an empty one admits none and is refused.
         */
        public Builder<T> schemes(Collection<String> schemes) {
            this.schemes = List.copyOf(schemes);
            return this;
        }

        /** Whether a relative reference (RFC 3986 §4.2), one with no scheme, is admitted; true by default. */
        public Builder<T> allowRelative(boolean allow) {
            allowRelative = allow;
            return this;
        }

        /** Whether a reference with a fragment is admitted; true by default. */
        public Builder<T> allowFragment(boolean allow) {
            allowFragment = allow;
            return this;
        }

        /**
         * The parser of these options.
         *
         * @throws IllegalArgumentException where {@code schemes} is empty, which would admit nothing; or where
         *         {@code minLength} is negative or above {@code maxLength}, or {@code maxLength} is outside 0 to 65,536
         */
        public IriReferenceParser<T> build() {
            LengthBound.check(minLength, maxLength, 0, LengthBound.REFERENCE);
            if (schemes != null && schemes.isEmpty()) {
                throw new IllegalArgumentException("schemes is empty, so the parser would admit nothing");
            }
            return new IriReferenceParser<>(this);
        }
    }
}
