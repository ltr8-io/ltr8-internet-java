package io.ltr8.internet;

import io.ltr8.internet.UriTemplateConstraintException.Constraint;
import io.ltr8.internet.UriTemplateSyntaxException.Reason;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads a URI Template and writes it, under one set of options: from {@link #builder()}. Immutable, and as safe to
 * share between threads as the refusals it is built with; safe where it is given none.
 *
 * <p>A template is a pattern, and its expansion is no write of its text: {@link UriTemplate#expand} stays on the
 * template. What a format reads and writes is the template's text. A read takes a whole text or a range
 * {@code [from, to)} of one; the library reads no template from octets. It judges the text's length in code points,
 * {@code minLength} and {@code maxLength}, before anything else, then reads RFC 6570's grammar, and then judges the
 * template's level against {@code maxLevel}, 4 until set. Each read is named for what it answers:
 * {@link #readUriTemplate}, the library's value; {@link #readString}, the text as given; and
 * {@link #readValue(CharSequence, UriTemplateValue)}, what the caller's value function makes of the template's range
 * and level, given at the read. A refused read throws what the format's {@link ReadRefusal} answers. {@code tryRead}
 * and its siblings answer empty in place of refusing, and {@link #isValid} a boolean; neither calls the refusal, and
 * neither makes an exception.
 *
 * <p>A template is its text as written, and two are equal exactly when their texts are. So a template has one
 * spelling, and a write appends its text, {@link UriTemplate#text()}, where this format's read would admit it, and
 * refuses it through the format's {@link WriteRefusal} where the read would refuse it, as a template of a higher
 * level may be. The sink is then as it was. A write of a {@code String} is judged and appended the same way.
 *
 * <p>A value this format's read answers is a value its write writes, under every option. A bound on the text's length
 * is the one option under which that could fail, where a write chose another spelling than the one read, a shorter or a
 * longer one; a template is written as the text it was read from, so its length is the one judged at the read, and the
 * write rule holds here without exception.
 *
 * <p>Text must not change during a call, and nothing retains it after the call returns but a value built from it.
 */
public final class UriTemplateFormat {

    private static final UriTemplateValue<Object> ADMITTED = (text, from, to, level) -> Boolean.TRUE;

    /** The format of every template of up to 8,192 code points: no option set, and the library's refusals. */
    public static final UriTemplateFormat STANDARD = builder().build();

    private final int minLength;
    private final int maxLength;
    private final int maxLevel;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;

    private UriTemplateFormat(Builder builder) {
        long min = builder.minLength != null ? builder.minLength : 0;
        long max = builder.maxLength != null ? builder.maxLength : LengthBound.TEMPLATE;
        LengthBound.check(min, max, 0, LengthBound.TEMPLATE);
        // The engine's builder judges the level, so that the format refuses what it always has.
        UriTemplateParser options = UriTemplate.parser().minLength(LengthBound.narrow(min))
                .maxLength(LengthBound.narrow(max)).maxLevel(builder.maxLevel).build();
        this.minLength = options.minLength();
        this.maxLength = options.maxLength();
        this.maxLevel = options.maxLevel();
        this.readRefusal = builder.readRefusal != null ? builder.readRefusal : ReadRefusal.throwing();
        this.writeRefusal = builder.writeRefusal != null ? builder.writeRefusal : WriteRefusal.throwing();
    }

    /** A builder of every template of up to 8,192 code points, no option set, and the library's refusals. */
    public static Builder builder() {
        return new Builder();
    }

    /** The shortest text admitted, in code points: what was given, else 0. */
    public long minLength() {
        return minLength;
    }

    /** The longest text admitted, in code points: what was given, else 8,192. */
    public long maxLength() {
        return maxLength;
    }

    /**
     * The greatest {@code maxLength} the builder takes, in code points: 65,536, eight times the default. A
     * {@code MAX_LENGTH} refusal whose {@code bound()} is the format's {@code maxLengthCeiling()} cannot be moved by
     * raising the option.
     */
    public long maxLengthCeiling() {
        return LengthBound.ceiling(LengthBound.TEMPLATE);
    }

    /** The highest of RFC 6570's levels admitted: what was given, else 4. */
    public int maxLevel() {
        return maxLevel;
    }

    /** As {@link #readUriTemplate(CharSequence, int, int)}, of the whole of {@code text}. */
    public UriTemplate readUriTemplate(CharSequence text) {
        return readUriTemplate(text, 0, Formats.length(text));
    }

    /**
     * The template {@code [from, to)} of {@code text} holds, if the options admit it.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link UriTemplateSyntaxException} or a {@link UriTemplateConstraintException}, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public UriTemplate readUriTemplate(CharSequence text, int from, int to) {
        return read(text, from, to, UriTemplate.NEW, true);
    }

    /** As {@link #readValue(CharSequence, int, int, UriTemplateValue)}, of the whole of {@code text}. */
    public <T> T readValue(CharSequence text, UriTemplateValue<T> value) {
        return readValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@code value} makes of the range and level of the template {@code [from, to)} of {@code text} holds, if the
     * options admit it. It is called once for a text admitted and never for one refused; what it returns or throws is
     * the read's. A value function may not answer null: every read through it, {@code readValue} and
     * {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null
     */
    public <T> T readValue(CharSequence text, int from, int to, UriTemplateValue<T> value) {
        return Formats.made(read(text, from, to, Formats.value(value), true));
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, Formats.length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as given, where {@link #readUriTemplate(CharSequence, int, int)}
     * would read it, and refused as that read refuses it.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public String readString(CharSequence text, int from, int to) {
        read(text, from, to, ADMITTED, true);
        return Formats.string(text, from, to);
    }

    /** As {@link #tryReadUriTemplate(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<UriTemplate> tryReadUriTemplate(CharSequence text) {
        return tryReadUriTemplate(text, 0, Formats.length(text));
    }

    /** What {@link #readUriTemplate(CharSequence, int, int)} would answer, or empty; the refusal is not called. */
    public Optional<UriTemplate> tryReadUriTemplate(CharSequence text, int from, int to) {
        return Formats.optional(read(text, from, to, UriTemplate.NEW, false));
    }

    /** As {@link #tryReadValue(CharSequence, int, int, UriTemplateValue)}, of the whole of {@code text}. */
    public <T> Optional<T> tryReadValue(CharSequence text, UriTemplateValue<T> value) {
        return tryReadValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, UriTemplateValue)} would answer, or empty where it would refuse
     * the text. A value function may not answer null: every read through it, {@code readValue} and {@code tryReadValue}
     * alike, throws a {@link NullPointerException} whose message is {@code the value function answered null}. The
     * refusal is not called.
     */
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, UriTemplateValue<T> value) {
        return Formats.optionalMade(read(text, from, to, Formats.value(value), false));
    }

    /** As {@link #tryReadString(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<String> tryReadString(CharSequence text) {
        return tryReadString(text, 0, Formats.length(text));
    }

    /** What {@link #readString(CharSequence, int, int)} would answer, or empty; the refusal is not called. */
    public Optional<String> tryReadString(CharSequence text, int from, int to) {
        return isValid(text, from, to) ? Optional.of(Formats.string(text, from, to)) : Optional.empty();
    }

    /** As {@link #isValid(CharSequence, int, int)}, of the whole of {@code text}. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, Formats.length(text));
    }

    /** Whether a read of {@code [from, to)} of {@code text} would succeed: no refusal is called, and no exception made. */
    public boolean isValid(CharSequence text, int from, int to) {
        return read(text, from, to, ADMITTED, false) != Formats.REFUSED;
    }

    /**
     * Whether {@link #write(StringBuilder, UriTemplate)} would write {@code template}: true exactly where this format's
     * read admits its text, as a template of a higher level or a longer text may not be. It never throws, and answers
     * false for null; it calls neither refusal, and allocates nothing.
     */
    public boolean isWritable(UriTemplate template) {
        return template != null && isValid(template.text());
    }

    /**
     * Whether {@link #write(StringBuilder, String)} would write {@code text}: as {@link #isValid(CharSequence)}
     * answers, but false for null. It never throws, and calls neither refusal.
     */
    public boolean isWritable(CharSequence text) {
        return text != null && isValid(text);
    }

    /**
     * Appends {@code template}'s text, which {@link #readUriTemplate} reads back to an equal template, where this
     * format's read admits it.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers where the read would refuse the text, as
     *         a template of a higher level or a longer text may be refused
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, UriTemplate template) {
        write(sink, Objects.requireNonNull(template, "template").text());
    }

    /**
     * Appends {@code text} to {@code sink} as given, where {@link #readString} reads it: a template's parts are its
     * text, so this is its write by parts too.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers where the read would refuse the text,
     *         with what the read gives
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, String text) {
        Formats.sink(sink);
        Objects.requireNonNull(text, "text");
        int to = text.length();
        if (LengthBound.isShorterThan(text, 0, to, minLength)) {
            throw writeRefusal.length(this, Constraint.MIN_LENGTH, LengthBound.count(text, 0, to), minLength);
        }
        if (LengthBound.isLongerThan(text, 0, to, maxLength)) {
            throw writeRefusal.length(this, Constraint.MAX_LENGTH, LengthBound.count(text, 0, to), maxLength);
        }
        long scanned = UriTemplateGrammar.scan(text, 0, to);
        if (scanned < 0) {
            throw writeRefusal.syntax(text, this, UriTemplateGrammar.reason(scanned),
                    UriTemplateGrammar.index(scanned));
        }
        if (scanned > maxLevel) {
            throw writeRefusal.bound(text, this, Constraint.MAX_LEVEL, scanned, maxLevel);
        }
        sink.append(text);
    }

    /**
     * The read behind every form, under the options {@link UriTemplateParser} judged. A quiet read answers
     * {@link Formats#REFUSED} and calls no refusal.
     */
    @SuppressWarnings("unchecked")
    private <R> R read(CharSequence text, int from, int to, UriTemplateValue<?> value, boolean throwing) {
        Octets.checkRange(text, from, to);
        if (LengthBound.isShorterThan(text, from, to, minLength)) {
            if (throwing) {
                throw readRefusal.length(text, from, to, this, Constraint.MIN_LENGTH, LengthBound.count(text, from, to),
                        minLength);
            }
            return (R) Formats.REFUSED;
        }
        if (LengthBound.isLongerThan(text, from, to, maxLength)) {
            if (throwing) {
                throw readRefusal.length(text, from, to, this, Constraint.MAX_LENGTH, LengthBound.count(text, from, to),
                        maxLength);
            }
            return (R) Formats.REFUSED;
        }
        long scanned = UriTemplateGrammar.scan(text, from, to);
        if (scanned < 0) {
            if (throwing) {
                throw readRefusal.syntax(text, from, to, this, UriTemplateGrammar.reason(scanned),
                        UriTemplateGrammar.index(scanned));
            }
            return (R) Formats.REFUSED;
        }
        if (scanned > maxLevel) {
            if (throwing) {
                throw readRefusal.bound(text, from, to, this, Constraint.MAX_LEVEL, scanned, maxLevel);
            }
            return (R) Formats.REFUSED;
        }
        return (R) value.of(text, from, to, (int) scanned);
    }

    /**
     * What a read of a {@link UriTemplateFormat} throws in place of a template it refuses: the format is built with
     * one, and throws what it answers, so that the caller owns the refusal's type and its wording. Each method is given
     * what the read was, the sequence and the range, the format that refused, and why it refused, and answers the
     * exception to throw, which must not be null. It is called only where a read refuses, and never by a {@code
     * tryRead} or {@link #isValid}. The sequence must not be retained past the call. A read hands it the very sequence
     * the read was given, the same reference, with the range, so that a caller may know its call by it. No method has a
     * default, so that a refusal answers each kind itself.
     */
    public interface ReadRefusal {

        /**
         * The exception for {@code [from, to)} of {@code text}, which is not a URI Template.
         *
         * @param reason what was wrong, as {@link UriTemplateSyntaxException#reason()} says it
         * @param index where, as {@link UriTemplateSyntaxException#index()} says it: into {@code text}
         */
        RuntimeException syntax(CharSequence text, int from, int to, UriTemplateFormat format, Reason reason,
                int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, whose length in code points, {@code count}, breaks
         * {@code bound}, the {@code minLength} or {@code maxLength} of {@code format} that {@code constraint} names.
         * It is judged before the grammar. The read stops at the bound; the range is counted whole only once it has
         * refused, to hand {@code count}.
         */
        RuntimeException length(CharSequence text, int from, int to, UriTemplateFormat format, Constraint constraint,
                long count, long bound);

        /**
         * The exception for {@code [from, to)} of {@code text}, a template of {@code level}, above {@code bound}, the
         * {@code maxLevel} of {@code format}: {@code constraint} is {@link Constraint#MAX_LEVEL}, the one constraint
         * that is neither length.
         */
        RuntimeException bound(CharSequence text, int from, int to, UriTemplateFormat format, Constraint constraint,
                long level, long bound);

        /**
         * The refusal a format reads with where it is given none: a {@link UriTemplateSyntaxException} or a
         * {@link UriTemplateConstraintException}, which names the format's maximum level, with what its method is given
         * and nothing of the text.
         */
        static ReadRefusal throwing() {
            return ThrowingFormatRefusals.TEMPLATE_READ;
        }
    }

    /**
     * What a write of a {@link UriTemplateFormat} throws in place of a value it refuses: the format is built with one,
     * and throws what it answers, which must not be null. A write refuses where the format's read would refuse the text
     * it would write. It is called only where a write refuses, and the sink is then as it was. No method has a
     * default, so that a refusal answers each kind itself.
     *
     * <p>{@link #syntax} and {@link #bound} are handed the text of what the write was asked to write: the caller's own
     * {@code String}, or the text a {@link UriTemplate} holds, which is what the write would have appended, so nothing
     * is made to hand it over. {@link #length} is handed no text, since a template may be long: the format, which
     * bound, the text's count in code points and the bound.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, which the read refuses for {@code reason} at {@code index}: an index into
         * {@code text}, and so into a template's own text where a template is written.
         */
        RuntimeException syntax(CharSequence text, UriTemplateFormat format, Reason reason, int index);

        /**
         * The exception for a text written whose length in code points, {@code count}, breaks {@code bound}, the
         * {@code minLength} or {@code maxLength} of {@code format} that {@code constraint} names.
         */
        RuntimeException length(UriTemplateFormat format, Constraint constraint, long count, long bound);

        /**
         * The exception for {@code text}, a template of {@code level}, above {@code bound}, as
         * {@link ReadRefusal#bound} is handed it.
         */
        RuntimeException bound(CharSequence text, UriTemplateFormat format, Constraint constraint, long level,
                long bound);

        /**
         * The refusal a format writes with where it is given none: a {@link UriTemplateSyntaxException} or a
         * {@link UriTemplateConstraintException}, which names the format's maximum level, holding nothing of the text.
         */
        static WriteRefusal throwing() {
            return ThrowingFormatRefusals.TEMPLATE_WRITE;
        }
    }

    /**
     * The options of a {@link UriTemplateFormat} and its refusals, each at its default until given; an option given
     * twice is the second.
     */
    public static final class Builder {

        /** Null where unset. */
        private Long minLength;
        /** Null where unset. */
        private Long maxLength;
        private int maxLevel = 4;
        /** Null until given: the library's. */
        private ReadRefusal readRefusal;
        /** Null until given: the library's. */
        private WriteRefusal writeRefusal;

        private Builder() {
        }

        /** The shortest text admitted, in code points: 0 until given. */
        public Builder minLength(long minLength) {
            this.minLength = minLength;
            return this;
        }

        /** The longest text admitted, in code points, 0 to 65,536: 8,192 until given. */
        public Builder maxLength(long maxLength) {
            this.maxLength = maxLength;
            return this;
        }

        /** The highest of RFC 6570's levels admitted, 1 to 4: 4 until given. */
        public Builder maxLevel(int level) {
            maxLevel = level;
            return this;
        }

        /** What a read throws in place of a template it refuses: {@link ReadRefusal#throwing} until given. */
        public Builder readRefusal(ReadRefusal refusal) {
            readRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /** What a write throws in place of a text it refuses: {@link WriteRefusal#throwing} until given. */
        public Builder writeRefusal(WriteRefusal refusal) {
            writeRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /**
         * The format of these options and refusals.
         *
         * @throws IllegalArgumentException naming the option, where a length bound is outside its range or the lower is
         *         above the upper, or {@code maxLevel} is outside 1 to 4
         */
        public UriTemplateFormat build() {
            return new UriTemplateFormat(this);
        }
    }
}
