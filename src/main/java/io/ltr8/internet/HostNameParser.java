package io.ltr8.internet;

import io.ltr8.internet.HostNameConstraintException.Constraint;

/**
 * Reads a host name and judges it against the options: the engine of {@link HostNameFormat}, from
 * {@link HostName#parser()}. Immutable, and safe to share between threads.
 *
 * <p>{@link #read} is handed the value function and the refusal of each call: the format's read passes its own, and its
 * {@code tryRead} and {@code isValid} pass an {@link Answer}, which builds no refusal. A name the options refuse is
 * never built.
 *
 * <p>Text is any {@link CharSequence}, read as {@link HostName} reads it, as a range {@code [from, to)}, or a range of
 * octets in a {@code byte[]}, read as UTF-8: each maximal subpart of octets that are not well-formed UTF-8 is read as
 * one U+FFFD, which no host name holds. It must not change during a call, and only a value built from it may hold it
 * after the call returns.
 */
final class HostNameParser {

    private final boolean allowIdn;

    private HostNameParser(Builder builder) {
        this.allowIdn = builder.allowIdn;
    }

    public boolean allowIdn() {
        return allowIdn;
    }

    /**
     * The read behind every form of the format, of a {@link CharSequence} or a {@code byte[]}. A quiet read passes
     * an {@link Answer}, which builds no refusal, so that it catches nothing; {@link HostName#NEW} is built from the
     * judgement without judging the text again.
     */
    @SuppressWarnings("unchecked")
    <R> R read(Object text, int from, int to, Object value, Object refusal) {
        Octets.checkRange(text, from, to);
        if (value == HostName.NEW) {
            int plain = HostName.plainLdh(text, from, to);
            if (plain != HostName.NOT_PLAIN) {
                return (R) HostName.plain(text, from, to, plain);
            }
        }
        long judged = HostName.judgeAny(text, from, to, null);
        if (judged >= 0) {
            return refusal instanceof Answer<?> answer ? (R) answer.answer() : ((HostRefusal<R>) refusal).syntax(
                    Octets.of(text), from, to, HostName.REASONS[HostName.reason(judged)], HostName.index(judged));
        }
        boolean idn = judged == HostName.IDN;
        if (idn && !allowIdn) {
            return refusal instanceof Answer<?> answer ? (R) answer.answer()
                    : ((HostNameRefusal<R>) refusal).constraint(Octets.of(text), from, to, Constraint.ALLOW_IDN);
        }
        return value == HostName.NEW ? (R) HostName.build(text, from, to, idn)
                : ((HostNameValue<R>) value).of(Octets.of(text), from, to, idn);
    }

    /** The options of a {@link HostNameParser}, each at its default until given; an option given twice is the second. */
    public static final class Builder {

        private boolean allowIdn = true;

        Builder() {
        }

        /**
         * Whether a name may hold an internationalized label, written as a U-label or an A-label alike; true, the
         * default, admits one.
         */
        public Builder allowIdn(boolean allow) {
            allowIdn = allow;
            return this;
        }

        /** The parser of these options, which no combination of makes incoherent. */
        public HostNameParser build() {
            return new HostNameParser(this);
        }
    }
}
