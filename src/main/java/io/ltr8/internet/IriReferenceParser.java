package io.ltr8.internet;

import io.ltr8.internet.IriConstraintException.Constraint;
import java.util.Collection;
import java.util.List;

/**
 * Reads a reference under one grammar and judges it against the options: the engine of {@link IriFormat}, from
 * {@link Iri#uriParser()} or {@link Iri#iriParser()}. Immutable, and safe to share between threads.
 *
 * <p>The text's length is judged before anything else of it, {@code minLength} and then {@code maxLength}, in code
 * points: a surrogate standing alone counts one, and so, of octets, does each character and each maximal subpart of an
 * ill-formed sequence. A parser given no {@code maxLength}
 * takes a text of up to 8,192.
 *
 * <p>{@code refuseRelative} and {@code refuseFragment} narrow what the grammar reads, and {@link IriGrammar} refuses as
 * syntax what they refuse: a reference with no scheme, and one with a fragment, an empty one included. A reference read
 * is then judged by {@code schemes}, where that list is set: its scheme must be one of them, so a reference with no
 * scheme is outside every list. A scheme is compared without ASCII case, as RFC 3986 §3.1 compares one.
 *
 * <p>{@link #read} is handed the value function and the refusal of each call: the format's read passes its own, and its
 * {@code tryRead} and {@code isValid} pass an {@link Answer}, which builds no refusal. A reference's options are
 * judged on the boundaries of its components, so a refused one is never built.
 *
 * <p>Text is any {@link CharSequence}, read in place by {@code charAt}, taken as a range {@code [from, to)}, or a range
 * of octets in a {@code byte[]}, read as UTF-8: octets that are not well-formed UTF-8 are no {@code ucschar}, and are
 * refused as {@link IriSyntaxException.Reason#NOT_UCSCHAR} under the IRI grammar. It must not change during a call,
 * and only a value built from it outlives the call.
 */
final class IriReferenceParser {

    // After every static their construction reads, which is null until its own declaration has run.
    /** The parser of every URI-reference of up to 8,192 code points: no option set, and {@link Iri#of}'s value. */
    public static final IriReferenceParser URI_REFERENCE = Iri.uriParser().build();

    /** The parser of every IRI-reference of up to 8,192 code points: no option set, and {@link Iri#of}'s value. */
    public static final IriReferenceParser IRI_REFERENCE = Iri.iriParser().build();

    /** The parsers of each grammar with each option that narrows the read, which a refusal is worded by reading with. */
    static final IriReferenceParser URI_REFUSE_RELATIVE = Iri.uriParser().refuseRelative(true).build();
    static final IriReferenceParser IRI_REFUSE_RELATIVE = Iri.iriParser().refuseRelative(true).build();
    static final IriReferenceParser URI_REFUSE_FRAGMENT = Iri.uriParser().refuseFragment(true).build();
    static final IriReferenceParser IRI_REFUSE_FRAGMENT = Iri.iriParser().refuseFragment(true).build();

    private final Iri.Grammar grammar;
    private final int minLength;
    private final int maxLength;
    private final List<String> schemes;
    private final List<String> foldedSchemes;
    private final boolean refuseRelative;
    private final boolean refuseFragment;

    private IriReferenceParser(Builder builder) {
        this.grammar = builder.grammar;
        this.minLength = builder.minLength;
        this.maxLength = builder.maxLength;
        this.schemes = builder.schemes == null ? List.of() : builder.schemes;
        this.foldedSchemes = schemes.stream().map(IriReferenceParser::asciiLowercase).toList();
        this.refuseRelative = builder.refuseRelative;
        this.refuseFragment = builder.refuseFragment;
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

    public boolean refuseRelative() {
        return refuseRelative;
    }

    public boolean refuseFragment() {
        return refuseFragment;
    }

    /**
     * The read behind every form of the format, of a {@link CharSequence} or a {@code byte[]}: the text's length, and
     * then what {@link IriGrammar#read} reads of it. The length is judged here and not there, where a refusal is worded
     * from a text whose length some format admitted.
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

    @SuppressWarnings("unchecked")
    private static <T> T refuseLength(Object text, int from, int to, Object refusal, Constraint broken, int bound) {
        return refusal instanceof Answer<?> answer ? (T) answer.answer()
                : ((IriRefusal<T>) refusal).length(Octets.of(text), from, to, broken, bound);
    }

    /** The option a reference breaks, its scheme {@code [from, schemeEnd)} of {@code text} or absent at -1. */
    Constraint judge(Object text, int from, int schemeEnd) {
        return !foldedSchemes.isEmpty() && (schemeEnd < 0 || !admitsScheme(text, from, schemeEnd)) ? Constraint.SCHEMES
                : null;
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

    /** The options of an {@link IriReferenceParser}, each at its default until given; one given twice is the second. */
    public static final class Builder {

        private final Iri.Grammar grammar;
        private int minLength;
        private int maxLength = LengthBound.REFERENCE;
        /** Null where unset. */
        private List<String> schemes;
        private boolean refuseRelative;
        private boolean refuseFragment;

        Builder(Iri.Grammar grammar) {
            this.grammar = grammar;
        }

        /** The least length of a text, in code points; 0, which is none, by default. */
        public Builder minLength(int minLength) {
            this.minLength = minLength;
            return this;
        }

        /** The greatest length of a text, in code points, 0 to 65,536; 8,192 by default. */
        public Builder maxLength(int maxLength) {
            this.maxLength = maxLength;
            return this;
        }

        /**
         * The schemes a reference must have one of; unset, every reference is admitted. A list is the set it holds,
         * so an empty one admits none and is refused.
         */
        public Builder schemes(Collection<String> schemes) {
            this.schemes = List.copyOf(schemes);
            return this;
        }

        /**
         * Whether a relative reference (RFC 3986 §4.2), one with no scheme, is refused, for
         * {@link IriSyntaxException.Reason#MISSING_SCHEME}; false by default.
         */
        public Builder refuseRelative(boolean refuse) {
            refuseRelative = refuse;
            return this;
        }

        /**
         * Whether a reference with a fragment, an empty one included, is refused, for
         * {@link IriSyntaxException.Reason#FRAGMENT}; false by default.
         */
        public Builder refuseFragment(boolean refuse) {
            refuseFragment = refuse;
            return this;
        }

        /**
         * The parser of these options.
         *
         * @throws IllegalArgumentException where {@code schemes} is empty, which would admit nothing; or where
         *         {@code minLength} is negative or above {@code maxLength}, or {@code maxLength} is outside 0 to 65,536
         */
        public IriReferenceParser build() {
            LengthBound.check(minLength, maxLength, 0, LengthBound.REFERENCE);
            if (schemes != null && schemes.isEmpty()) {
                throw new IllegalArgumentException("schemes is empty, so the format would admit nothing");
            }
            return new IriReferenceParser(this);
        }
    }
}
