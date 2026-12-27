package io.ltr8.internet;

import java.util.Objects;
import java.util.Optional;

/** What the formats share: the checks a read makes of its arguments, and the text and the empty a read answers. */
final class Formats {

    /** What a quiet read answers for a refusal: no value function answers it, since none is handed it. */
    static final Object REFUSED = new Object();

    /** The refusal of a quiet read: it answers {@link #REFUSED} without asking why, and builds nothing. */
    static final Answer<Object> QUIET = new Answer<>(REFUSED);

    private Formats() {
    }

    static int length(CharSequence text) {
        return Objects.requireNonNull(text, "text").length();
    }

    static <T> T value(T value) {
        return Objects.requireNonNull(value, "value");
    }

    /** What a quiet read of the library's own value answered, empty where it is {@link #REFUSED}. */
    @SuppressWarnings("unchecked")
    static <T> Optional<T> optional(Object answer) {
        return answer == REFUSED ? Optional.empty() : Optional.of((T) answer);
    }

    /**
     * What a quiet read of a caller's value answered, empty where it is {@link #REFUSED}.
     *
     * @throws NullPointerException naming {@code function}, where the caller's value function answered null
     */
    @SuppressWarnings("unchecked")
    static <T> Optional<T> optional(Object answer, String function) {
        return answer == REFUSED ? Optional.empty() : Optional.of((T) answered(answer, function));
    }

    /**
     * What a caller's value function answered, which must not be null.
     *
     * @throws NullPointerException naming {@code function}, where it answered null
     */
    static <T> T answered(T answer, String function) {
        if (answer == null) {
            throw new NullPointerException(function + " answered null, which no read answers");
        }
        return answer;
    }

    /** The range as a {@code String}: a whole {@code String} is itself, and octets are read as UTF-8. */
    static String string(Object text, int from, int to) {
        return Octets.string(text, from, to);
    }

    /**
     * What a write throws where the read of the spelling of a value it refused admitted the spelling: never, since a
     * write refuses only what its read refuses. The message holds nothing of the value.
     */
    static IllegalStateException admitted() {
        return new IllegalStateException("the read admitted the spelling of a value the write refused");
    }

    static StringBuilder sink(StringBuilder sink) {
        return Objects.requireNonNull(sink, "sink");
    }
}
