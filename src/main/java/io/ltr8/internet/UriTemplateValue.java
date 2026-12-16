package io.ltr8.internet;

/**
 * Makes the value of a URI Template a parse admits, from the range of the text it spans and its level: bound to a
 * parser by {@link UriTemplateParser.Builder#reading}, in place of the {@link UriTemplate} it would build, so that the
 * caller decides what is built.
 *
 * <p>A parse calls it once for a text it admits, and never for a text it refuses. A function that captures nothing
 * and builds nothing makes a parse that allocates nothing. The sequence must not be retained past the call.
 *
 * @param <T> the value the parse returns
 */
@FunctionalInterface
public interface UriTemplateValue<T> {

    /**
     * The value of the template {@code text} holds over {@code [from, to)}, of {@code level}, as
     * {@link UriTemplate#level()} says it. What it returns, null included, is the parse's result.
     */
    T of(CharSequence text, int from, int to, int level);
}
