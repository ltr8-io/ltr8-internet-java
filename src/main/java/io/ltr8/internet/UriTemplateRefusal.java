package io.ltr8.internet;

import io.ltr8.internet.UriTemplateConstraintException.Constraint;
import io.ltr8.internet.UriTemplateSyntaxException.Reason;
import java.util.Objects;

/**
 * Answers a parse's refusal of a URI Template, given as arguments and not as an exception: what a parse calls in place
 * of throwing, so that the caller decides what a refusal is. Each method returns the parse's result or throws: the
 * caller's own exception, the value the parse would have made, or a replacement. What it returns is not judged again.
 *
 * <p>Each receives the sequence and the range the parse was given, so that a function capturing nothing serves every
 * call and nothing is allocated for a refusal it handles. The sequence must not be retained past the call.
 * {@link #of} makes a refusal of a function for each method.
 *
 * @param <T> the value the parse returns
 */
public interface UriTemplateRefusal<T> {

    /**
     * Answers text over {@code [from, to)} of {@code text} that is not a URI Template.
     *
     * @param reason what was wrong, as {@link UriTemplateSyntaxException#reason()} says it
     * @param index where, as {@link UriTemplateSyntaxException#index()} says it: into {@code text}
     * @return the parse's result
     */
    T syntax(CharSequence text, int from, int to, Reason reason, int index);

    /**
     * Answers text over {@code [from, to)} of {@code text} whose length breaks {@code constraint}. It is judged before
     * anything else of the text, which may be no template.
     *
     * @param limit the parser's {@code minLength} or {@code maxLength}, the one {@code constraint} names, in code points
     * @return the parse's result
     */
    T length(CharSequence text, int from, int to, Constraint constraint, int limit);

    /**
     * Answers a template over {@code [from, to)} of {@code text} that breaks {@code constraint}, an option of the
     * template and not of the text's length.
     *
     * @param level the template's level, as {@link UriTemplate#level()} says it
     * @return the parse's result
     */
    T constraint(CharSequence text, int from, int to, Constraint constraint, int level);

    /**
     * The refusal each of whose methods calls the function given for it, of the same name.
     *
     * @throws NullPointerException if a function is null
     */
    static <T> UriTemplateRefusal<T> of(SyntaxFunction<? extends T> syntax, LengthFunction<? extends T> length,
            ConstraintFunction<? extends T> constraint) {
        Objects.requireNonNull(syntax, "syntax");
        Objects.requireNonNull(length, "length");
        Objects.requireNonNull(constraint, "constraint");
        return new UriTemplateRefusal<>() {
            @Override
            public T syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return syntax.syntax(text, from, to, reason, index);
            }
            @Override
            public T length(CharSequence text, int from, int to, Constraint broken, int limit) {
                return length.length(text, from, to, broken, limit);
            }
            @Override
            public T constraint(CharSequence text, int from, int to, Constraint broken, int level) {
                return constraint.constraint(text, from, to, broken, level);
            }
        };
    }

    /**
     * The refusal {@link UriTemplateParser#parse(CharSequence)} uses: it throws the
     * {@link UriTemplateSyntaxException} or the {@link UriTemplateConstraintException} {@code parse} throws, with its
     * reason, index, constraint and message, and returns nothing, so it serves a parse of any value.
     */
    @SuppressWarnings("unchecked")
    static <T> UriTemplateRefusal<T> throwing() {
        return (UriTemplateRefusal<T>) ThrowingRefusal.TEMPLATE;
    }

    /**
     * {@link #syntax} as a function of its own, for {@link #of}.
     *
     * @param <T> the value the parse returns
     */
    @FunctionalInterface
    interface SyntaxFunction<T> {
        /** As {@link UriTemplateRefusal#syntax}. */
        T syntax(CharSequence text, int from, int to, Reason reason, int index);
    }

    /**
     * {@link #length} as a function of its own, for {@link #of}.
     *
     * @param <T> the value the parse returns
     */
    @FunctionalInterface
    interface LengthFunction<T> {
        /** As {@link UriTemplateRefusal#length}. */
        T length(CharSequence text, int from, int to, Constraint constraint, int limit);
    }

    /**
     * {@link #constraint} as a function of its own, for {@link #of}.
     *
     * @param <T> the value the parse returns
     */
    @FunctionalInterface
    interface ConstraintFunction<T> {
        /** As {@link UriTemplateRefusal#constraint}. */
        T constraint(CharSequence text, int from, int to, Constraint constraint, int level);
    }
}
