package io.ltr8.internet;

/**
 * Makes the value of a URI Template a read admits, from the range of the text it spans and its level: given to
 * {@link UriTemplateFormat#readValue(CharSequence, UriTemplateValue)} at the read, in place of the
 * {@link UriTemplate} it would build, so that the caller decides what is built.
 *
 * <p>A read calls it once for a text it admits, and never for a text it refuses. A function that captures nothing
 * and builds nothing makes a read that allocates nothing. The sequence must not be retained past the call.
 *
 * @param <T> the value the read returns
 */
@FunctionalInterface
public interface UriTemplateValue<T> {

    /**
     * The value of the template {@code text} holds over {@code [from, to)}, of {@code level}, as
     * {@link UriTemplate#level()} says it. What it returns is the read's result. A value function may not answer null:
     * every read through it, {@code readValue} and {@code tryReadValue} alike, throws a {@link NullPointerException}
     * whose message is {@code the value function answered null}.
     */
    T of(CharSequence text, int from, int to, int level);
}
