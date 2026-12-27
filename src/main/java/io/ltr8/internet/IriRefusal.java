package io.ltr8.internet;

import io.ltr8.internet.IriConstraintException.Constraint;
import io.ltr8.internet.IriSyntaxException.Reason;
import java.util.Objects;

/**
 * Answers a parse's refusal of a reference, given as arguments and not as an exception: what a parse calls in place
 * of throwing, so that the caller decides what a refusal is. Each method returns the parse's result or throws: the
 * caller's own exception, the value the parse would have made, or a replacement. What it returns is not judged again.
 *
 * <p>Each method receives the sequence and the range the parse was given, so that a function capturing nothing serves
 * every call and nothing is allocated for a refusal it handles. The sequence must not be retained past the call; read
 * from octets, it is the octets, each the character of its value, and an index counts octets.
 * {@link IriSyntaxException#detail} words a refusal as the exception would. A parser given no option refuses no
 * reference, and refuses a text for its length alone. {@link #of} makes a refusal of a function for each method.
 *
 * <p>An engine's internal type, which no caller sees: a format's {@code ReadRefusal} and {@code WriteRefusal} are.
 *
 * @param <T> the value the parse returns
 */
interface IriRefusal<T> {

    /**
     * Answers text over {@code [from, to)} of {@code text} that is not a reference under the parser's grammar.
     *
     * @param reason what was wrong, as {@link IriSyntaxException#reason()} says it
     * @param index where, as {@link IriSyntaxException#index()} says it: into {@code text}
     * @return the parse's result
     */
    T syntax(CharSequence text, int from, int to, Reason reason, int index);

    /**
     * Answers text over {@code [from, to)} of {@code text} whose length breaks {@code constraint},
     * {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}. It is judged before anything else of the text,
     * which may be no reference.
     *
     * @param bound the parser's {@code minLength} or {@code maxLength}, the one {@code constraint} names, in code points
     * @return the parse's result
     */
    T length(CharSequence text, int from, int to, Constraint constraint, int bound);

    /**
     * Answers a reference the parser's options refuse: the text over {@code [from, to)} of {@code text} is one, whose
     * scheme ends at {@code schemeEnd}, -1 where it has none, as {@link IriValue#of} receives it, and it breaks
     * {@code constraint}, the first option in judging order it breaks.
     *
     * @return the parse's result
     */
    T constraint(CharSequence text, int from, int to, Constraint constraint, int schemeEnd);

    /**
     * The refusal each of whose methods calls the function given for it, of the same name.
     *
     * @throws NullPointerException if a function is null
     */
    static <T> IriRefusal<T> of(SyntaxFunction<? extends T> syntax, LengthFunction<? extends T> length,
            ConstraintFunction<? extends T> constraint) {
        Objects.requireNonNull(syntax, "syntax");
        Objects.requireNonNull(length, "length");
        Objects.requireNonNull(constraint, "constraint");
        return new IriRefusal<>() {
            @Override
            public T syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return syntax.syntax(text, from, to, reason, index);
            }
            @Override
            public T length(CharSequence text, int from, int to, Constraint broken, int bound) {
                return length.length(text, from, to, broken, bound);
            }
            @Override
            public T constraint(CharSequence text, int from, int to, Constraint broken, int schemeEnd) {
                return constraint.constraint(text, from, to, broken, schemeEnd);
            }
        };
    }

    /**
     * The refusal {@code parse} uses under {@code grammar}: it throws an {@link IriSyntaxException} for text that is
     * not a reference and an {@link IriConstraintException} for a text of a length the options refuse or a reference
     * they refuse, each with the reason, index, constraint and message {@code parse} gives, and returns nothing, so
     * it serves a parse of any value.
     * The grammar words the refusal, and a refusal of one grammar is no refusal of the other.
     *
     * @throws NullPointerException if {@code grammar} is null
     */
    @SuppressWarnings("unchecked")
    static <T> IriRefusal<T> throwing(Iri.Grammar grammar) {
        return (IriRefusal<T>) (switch (grammar) {
            case URI -> ThrowingRefusal.URI;
            case IRI -> ThrowingRefusal.IRI;
        });
    }

    /**
     * {@link #syntax} as a function of its own, for {@link #of}.
     *
     * @param <T> the value the parse returns
     */
    @FunctionalInterface
    interface SyntaxFunction<T> {
        /** As {@link IriRefusal#syntax}. */
        T syntax(CharSequence text, int from, int to, Reason reason, int index);
    }

    /**
     * {@link #length} as a function of its own, for {@link #of}.
     *
     * @param <T> the value the parse returns
     */
    @FunctionalInterface
    interface LengthFunction<T> {
        /** As {@link IriRefusal#length}. */
        T length(CharSequence text, int from, int to, Constraint constraint, int bound);
    }

    /**
     * {@link #constraint} as a function of its own, for {@link #of}.
     *
     * @param <T> the value the parse returns
     */
    @FunctionalInterface
    interface ConstraintFunction<T> {
        /** As {@link IriRefusal#constraint}. */
        T constraint(CharSequence text, int from, int to, Constraint constraint, int schemeEnd);
    }
}
