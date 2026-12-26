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

    /** What a quiet read answered, empty where it is {@link #REFUSED} or the caller's function answered null. */
    @SuppressWarnings("unchecked")
    static <T> Optional<T> optional(Object answer) {
        return answer == REFUSED ? Optional.empty() : Optional.ofNullable((T) answer);
    }

    /** The range as a {@code String}: a whole {@code String} is itself, and octets are read as UTF-8. */
    static String string(Object text, int from, int to) {
        return Octets.string(text, from, to);
    }

    static StringBuilder sink(StringBuilder sink) {
        return Objects.requireNonNull(sink, "sink");
    }
}
