package io.ltr8.internet;

import io.ltr8.internet.IriConstraintException.Constraint;
import io.ltr8.internet.IriSyntaxException.Reason;

/**
 * Answers a parse's refusal of a reference, given as arguments and not as an exception: what a parse calls in place
 * of throwing, so that the caller decides what a refusal is. Each method returns the parse's result or throws: the
 * caller's own exception, the value the parse would have made, or a replacement. What it returns is not judged again.
 *
 * <p>Each method receives the sequence and the range the parse was given, so that a function capturing nothing serves
 * every call and nothing is allocated for a refusal it handles. The sequence must not be retained past the call; read
 * from octets, it is the octets, each the character of its value, and an index counts octets.
 * {@link IriSyntaxException#detail} words a refusal as the exception would. A parser given no option refuses no
 * reference, and refuses a text for its length alone; a refusal that is a lambda of {@link #syntax} throws for that.
 *
 * @param <T> the value the parse returns
 */
@FunctionalInterface
public interface IriRefusal<T> {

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
     * @param limit the parser's {@code minLength} or {@code maxLength}, the one {@code constraint} names, in code points
     * @return the parse's result
     * @throws IriConstraintException unless overridden, as {@code parse} throws it
     */
    default T length(CharSequence text, int from, int to, Constraint constraint, int limit) {
        return IriRefusal.<T>throwing(Iri.Grammar.IRI).length(text, from, to, constraint, limit);
    }

    /**
     * Answers a reference the parser's options refuse: the text over {@code [from, to)} of {@code text} is one, whose
     * scheme ends at {@code schemeEnd}, -1 where it has none, as {@link IriValue#of} receives it, and it breaks
     * {@code constraint}, the first option in judging order it breaks. Unless overridden, throws the
     * {@link IriConstraintException} {@code parse} throws.
     *
     * @return the parse's result
     */
    default T constraint(CharSequence text, int from, int to, Constraint constraint, int schemeEnd) {
        return IriRefusal.<T>throwing(Iri.Grammar.IRI).constraint(text, from, to, constraint, schemeEnd);
    }

    /**
     * The refusal {@code parse} uses under {@code grammar}: it throws an {@link IriSyntaxException} for text that is
     * not a reference and an {@link IriConstraintException} for a text of a length the options refuse or a reference
     * they refuse, each with the reason, index, constraint, reference and message {@code parse} gives, and returns
     * nothing, so it serves a parse of any value.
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
}
