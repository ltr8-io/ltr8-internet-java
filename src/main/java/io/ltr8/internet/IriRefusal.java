package io.ltr8.internet;

import io.ltr8.internet.IriConstraintException.Constraint;
import io.ltr8.internet.IriSyntaxException.Reason;

/**
 * Answers a read's refusal of a reference, given as arguments and not as an exception: what a read calls in place
 * of throwing, so that the caller decides what a refusal is. Each method returns the read's result or throws: the
 * caller's own exception, the value the read would have made, or a replacement. What it returns is not judged again.
 *
 * <p>Each method receives the sequence and the range the read was given, so that a function capturing nothing serves
 * every call and nothing is allocated for a refusal it handles. The sequence must not be retained past the call; read
 * from octets, it is the octets, each the character of its value, and an index counts octets.
 * {@link IriSyntaxException#detail} words a refusal as the exception would. A parser given no option refuses no
 * reference, and refuses a text for its length alone.
 *
 * <p>An engine's internal type, which no caller sees: a format's {@code ReadRefusal} and {@code WriteRefusal} are.
 *
 * @param <T> the value the read returns
 */
interface IriRefusal<T> {

    /**
     * Answers text over {@code [from, to)} of {@code text} that is not a reference under the parser's grammar.
     *
     * @param reason what was wrong, as {@link IriSyntaxException#reason()} says it
     * @param index where, as {@link IriSyntaxException#index()} says it: into {@code text}
     * @return the read's result
     */
    T syntax(CharSequence text, int from, int to, Reason reason, int index);

    /**
     * Answers text over {@code [from, to)} of {@code text} whose length breaks {@code constraint},
     * {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}. It is judged before anything else of the text,
     * which may be no reference.
     *
     * @param bound the parser's {@code minLength} or {@code maxLength}, the one {@code constraint} names, in code points
     * @return the read's result
     */
    T length(CharSequence text, int from, int to, Constraint constraint, int bound);

    /**
     * Answers a reference the parser's options refuse: the text over {@code [from, to)} of {@code text} is one, whose
     * scheme ends at {@code schemeEnd}, -1 where it has none, as {@link IriValue#of} receives it, and it breaks
     * {@code constraint}, the first option in judging order it breaks.
     *
     * @return the read's result
     */
    T constraint(CharSequence text, int from, int to, Constraint constraint, int schemeEnd);
}
