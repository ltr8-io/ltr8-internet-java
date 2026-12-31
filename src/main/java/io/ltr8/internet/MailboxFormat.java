package io.ltr8.internet;

import io.ltr8.internet.MailboxConstraintException.Constraint;
import io.ltr8.internet.MailboxSyntaxException.Reason;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads a mailbox and writes it, under one set of options: from {@link #builder()}. Immutable, and as safe to share
 * between threads as the refusals it is built with; safe where it is given none.
 *
 * <p>A read takes a whole text, a range {@code [from, to)} of one, or a range of the octets of a {@code byte[]}, read
 * as UTF-8. It reads {@code local-part "@" domain} as {@link Mailbox} does: by default RFC 5321's {@code Mailbox} with
 * a {@code Dot-string} local part of at most 64 octets and a host name for its domain, in ASCII. The options widen it:
 * {@code allowDotAtomDomain} reads the domain as a dot-atom too, and {@code allowInternationalized} admits UTF-8 beyond
 * ASCII on both sides. {@code minLength} and {@code maxLength} bound the whole text in code points, and are set only
 * with {@code allowDotAtomDomain}, since without it each side has a bound of its own, which keeps a mailbox within the
 * default {@code maxLength}. Each read is named for what it
 * answers: {@link #readMailbox}, the library's value; {@link #readString}, the text as given; and
 * {@link #readValue(CharSequence, MailboxValue)}, what the caller's value function makes of the mailbox's range and
 * its {@code @}, given at the read. A refused read throws what the format's {@link ReadRefusal} answers.
 * {@code tryRead} and its siblings answer empty in place of refusing, and {@link #isValid} a boolean; neither calls the
 * refusal, and neither makes an exception.
 *
 * <p>A mailbox is its text as written: the local part is case-sensitive, and the domain is not folded. So a mailbox
 * has one spelling, and a write appends its text, {@link Mailbox#toString()}, where this format's read would admit it,
 * and refuses it through the format's {@link WriteRefusal} where the read would refuse it, as a mailbox read under
 * wider options may be. The sink is then as it was. A write of a {@code String} is judged and appended the same way.
 *
 * <p>A value this format's read answers is a value its write writes, under every option. A bound on the text's length
 * is the one option under which that could fail, where a write chose another spelling than the one read, a shorter or a
 * longer one; a mailbox is written as the text it was read from, so its length is the one judged at the read, and the
 * write rule holds here without exception.
 *
 * <p>Text must not change during a call, and nothing retains it after the call returns.
 */
public final class MailboxFormat {

    private static final MailboxValue<Object> ADMITTED = (text, from, to, at) -> Boolean.TRUE;

    /** The format of RFC 5321's mailbox: no option set, and the library's refusals. */
    public static final MailboxFormat STANDARD = builder().build();

    private final MailboxParser parser;
    private final long minLength;
    private final long maxLength;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;
    /** {@link #readRefusal} as the read behind every form calls it, made once so that a read captures nothing. */
    private final MailboxRefusal<Object> throwing;
    /** {@link #writeRefusal}, as the judging of a text written calls it. */
    private final MailboxRefusal<Object> writing;

    private MailboxFormat(Builder builder) {
        MailboxParser.Builder options = Mailbox.parser().allowDotAtomDomain(builder.allowDotAtomDomain)
                .allowInternationalized(builder.allowInternationalized);
        if (builder.allowDotAtomDomain) {
            LengthBound.check(builder.minLength != null ? builder.minLength : 0,
                    builder.maxLength != null ? builder.maxLength : LengthBound.MAILBOX, 1, LengthBound.MAILBOX);
        }
        if (builder.minLength != null) {
            options.minLength(LengthBound.narrow(builder.minLength));
        }
        if (builder.maxLength != null) {
            options.maxLength(LengthBound.narrow(builder.maxLength));
        }
        this.parser = options.build();
        this.minLength = builder.minLength != null ? builder.minLength : 0;
        this.maxLength = builder.maxLength != null ? builder.maxLength : LengthBound.MAILBOX;
        this.readRefusal = builder.readRefusal;
        this.writeRefusal = builder.writeRefusal;
        ReadRefusal read = readRefusal;
        this.throwing = new MailboxRefusal<>() {
            @Override
            public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
                throw read.syntax(text, from, to, MailboxFormat.this, reason, index);
            }

            @Override
            public Object length(CharSequence text, int from, int to, Constraint constraint, int bound) {
                throw read.length(text, from, to, MailboxFormat.this, constraint, LengthBound.count(text, from, to),
                        bound);
            }
        };
        WriteRefusal write = writeRefusal;
        this.writing = new MailboxRefusal<>() {
            @Override
            public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
                throw write.syntax(text, MailboxFormat.this, reason, index);
            }

            @Override
            public Object length(CharSequence text, int from, int to, Constraint constraint, int bound) {
                throw write.length(MailboxFormat.this, constraint, LengthBound.count(text, from, to), bound);
            }
        };
    }

    /** A builder of RFC 5321's mailbox, no option set, and the library's refusals. */
    public static Builder builder() {
        return new Builder();
    }

    /** Whether the domain may be a dot-atom as well as a host name: what was given, else false. */
    public boolean allowDotAtomDomain() {
        return parser.allowDotAtomDomain();
    }

    /** Whether the text may hold UTF-8 beyond ASCII, RFC 6531's: what was given, else false. */
    public boolean allowInternationalized() {
        return parser.allowInternationalized();
    }

    /** The shortest text admitted, in code points: what was given, else 0. */
    public long minLength() {
        return minLength;
    }

    /**
     * The longest text admitted, in code points: what was given, else 1,024, in every mode. With
     * {@code allowDotAtomDomain} the read judges it before anything else. Without it the bound cannot be broken: the
     * sides' own bounds, 64 octets and a host name's 253, keep every mailbox the read admits within 318 code points, so
     * the read refuses a longer text for the side that is too long, as every port of the library does, and never for
     * its length.
     */
    public long maxLength() {
        return maxLength;
    }

    /**
     * The greatest {@code maxLength} the builder takes with {@code allowDotAtomDomain}, in code points: 8,192, eight
     * times the default, in every mode, as {@link #maxLength()} answers its bound in every mode; without the option the
     * builder takes no {@code maxLength}, and no text is refused for its length. A {@code MAX_LENGTH} refusal whose
     * {@code bound()} is the format's {@code maxLengthCeiling()} cannot be moved by raising the option.
     */
    public long maxLengthCeiling() {
        return LengthBound.ceiling(LengthBound.MAILBOX);
    }

    /** As {@link #readMailbox(CharSequence, int, int)}, of the whole of {@code text}. */
    public Mailbox readMailbox(CharSequence text) {
        return readMailbox(text, 0, Formats.length(text));
    }

    /**
     * The mailbox {@code [from, to)} of {@code text} holds, if the options admit it.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link MailboxSyntaxException} or a {@link MailboxConstraintException}, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Mailbox readMailbox(CharSequence text, int from, int to) {
        return parser.read(text, from, to, Mailbox.NEW, throwing);
    }

    /**
     * As {@link #readMailbox(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}, read in place
     * as UTF-8. The refusal is handed the octets as a {@link CharSequence} whose every character is the octet of its
     * value, and its index counts octets.
     */
    public Mailbox readMailbox(byte[] text, int from, int to) {
        return parser.read(text, from, to, Mailbox.NEW, throwing);
    }

    /** As {@link #readValue(CharSequence, int, int, MailboxValue)}, of the whole of {@code text}. */
    public <T> T readValue(CharSequence text, MailboxValue<T> value) {
        return readValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@code value} makes of the range and the {@code @} of the mailbox {@code [from, to)} of {@code text} holds,
     * if the options admit it. It is called once for a text admitted and never for one refused; what it returns or
     * throws is the read's. A value function may not answer null: every read through it, {@code readValue} and
     * {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null
     */
    public <T> T readValue(CharSequence text, int from, int to, MailboxValue<T> value) {
        return Formats.made(parser.read(text, from, to, Formats.value(value), throwing));
    }

    /**
     * As {@link #readValue(CharSequence, int, int, MailboxValue)}, of the octets {@code [from, to)} of {@code text};
     * the range and the {@code @} count octets.
     */
    public <T> T readValue(byte[] text, int from, int to, MailboxValue<T> value) {
        return Formats.made(parser.read(text, from, to, Formats.value(value), throwing));
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, Formats.length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as given, where {@link #readMailbox(CharSequence, int, int)} would
     * read it, and refused as that read refuses it.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public String readString(CharSequence text, int from, int to) {
        parser.read(text, from, to, ADMITTED, throwing);
        return Formats.string(text, from, to);
    }

    /** As {@link #readString(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}, as UTF-8. */
    public String readString(byte[] text, int from, int to) {
        parser.read(text, from, to, ADMITTED, throwing);
        return Formats.string(text, from, to);
    }

    /** As {@link #tryReadMailbox(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<Mailbox> tryReadMailbox(CharSequence text) {
        return tryReadMailbox(text, 0, Formats.length(text));
    }

    /** What {@link #readMailbox(CharSequence, int, int)} would answer, or empty; the refusal is not called. */
    public Optional<Mailbox> tryReadMailbox(CharSequence text, int from, int to) {
        return Formats.optional(parser.read(text, from, to, Mailbox.NEW, Formats.QUIET));
    }

    /** As {@link #tryReadMailbox(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Optional<Mailbox> tryReadMailbox(byte[] text, int from, int to) {
        return Formats.optional(parser.read(text, from, to, Mailbox.NEW, Formats.QUIET));
    }

    /** As {@link #tryReadValue(CharSequence, int, int, MailboxValue)}, of the whole of {@code text}. */
    public <T> Optional<T> tryReadValue(CharSequence text, MailboxValue<T> value) {
        return tryReadValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, MailboxValue)} would answer, or empty where it would refuse the
     * text. A value function may not answer null: every read through it, {@code readValue} and {@code tryReadValue}
     * alike, throws a {@link NullPointerException} whose message is {@code the value function answered null}. The
     * refusal is not called.
     */
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, MailboxValue<T> value) {
        return Formats.optionalMade(parser.read(text, from, to, Formats.value(value), Formats.QUIET));
    }

    /** As {@link #tryReadValue(CharSequence, int, int, MailboxValue)}, of the octets {@code [from, to)} of {@code text}. */
    public <T> Optional<T> tryReadValue(byte[] text, int from, int to, MailboxValue<T> value) {
        return Formats.optionalMade(parser.read(text, from, to, Formats.value(value), Formats.QUIET));
    }

    /** As {@link #tryReadString(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<String> tryReadString(CharSequence text) {
        return tryReadString(text, 0, Formats.length(text));
    }

    /** What {@link #readString(CharSequence, int, int)} would answer, or empty; the refusal is not called. */
    public Optional<String> tryReadString(CharSequence text, int from, int to) {
        return isValid(text, from, to) ? Optional.of(Formats.string(text, from, to)) : Optional.empty();
    }

    /** As {@link #tryReadString(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Optional<String> tryReadString(byte[] text, int from, int to) {
        return isValid(text, from, to) ? Optional.of(Formats.string(text, from, to)) : Optional.empty();
    }

    /** As {@link #isValid(CharSequence, int, int)}, of the whole of {@code text}. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, Formats.length(text));
    }

    /** Whether a read of {@code [from, to)} of {@code text} would succeed: no refusal is called, and no exception made. */
    public boolean isValid(CharSequence text, int from, int to) {
        return parser.read(text, from, to, ADMITTED, Formats.QUIET) != Formats.REFUSED;
    }

    /** As {@link #isValid(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}, as UTF-8. */
    public boolean isValid(byte[] text, int from, int to) {
        return parser.read(text, from, to, ADMITTED, Formats.QUIET) != Formats.REFUSED;
    }

    /**
     * Whether {@link #write(StringBuilder, Mailbox)} would write {@code mailbox}: true exactly where this format's read
     * admits its text, as a mailbox read under wider options may not be. It never throws, and answers false for null;
     * it calls neither refusal. It allocates nothing but where the domain holds a label beyond ASCII or an A-label,
     * which IDNA2008 judges again as the read does: the README's What a read allocates gives the figures.
     */
    public boolean isWritable(Mailbox mailbox) {
        return mailbox != null && isValid(mailbox.toString());
    }

    /**
     * Whether {@link #write(StringBuilder, String)} would write {@code text}: as {@link #isValid(CharSequence)}
     * answers, but false for null. It never throws, and calls neither refusal.
     */
    public boolean isWritable(CharSequence text) {
        return text != null && isValid(text);
    }

    /**
     * Appends {@code mailbox}'s text, which {@link #readMailbox} reads back to an equal mailbox, where this format's
     * read admits it.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers where the read would refuse the text, as
     *         a mailbox read under wider options may be refused
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, Mailbox mailbox) {
        write(sink, Objects.requireNonNull(mailbox, "mailbox").toString());
    }

    /**
     * Appends {@code text} to {@code sink} as given, where {@link #readString} reads it: a mailbox's parts are its
     * text, so this is its write by parts too.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers where the read would refuse the text,
     *         with the reason and the index, or the constraint and its bound, the read gives
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, String text) {
        Formats.sink(sink);
        parser.read(Objects.requireNonNull(text, "text"), 0, text.length(), ADMITTED, writing);
        sink.append(text);
    }

    /**
     * What a read of a {@link MailboxFormat} throws in place of a mailbox it refuses: the format is built with one, and
     * throws what it answers, so that the caller owns the refusal's type and its wording. Each method is given what the
     * read was, the sequence and the range, the format that refused, and why it refused, and answers the exception to
     * throw, which must not be null. It is called only where a read refuses, and never by a {@code tryRead} or {@link
     * #isValid}. The sequence must not be retained past the call. A read hands it the very sequence the read was given,
     * the same reference, with the range, so that a caller may know its call by it. A read of a {@code byte[]} hands a
     * {@link CharSequence} view of the octets, one character for each octet, made only for the refusal: one small
     * object over the array, which copies none of it. No method has a default, so that a refusal answers each kind
     * itself.
     */
    public interface ReadRefusal {

        /**
         * The exception for {@code [from, to)} of {@code text}, which is not a mailbox the options admit.
         *
         * @param reason what was wrong, as {@link MailboxSyntaxException#reason()} says it
         * @param index where, as {@link MailboxSyntaxException#index()} says it: into {@code text}, the text's end for
         *        {@link Reason#MISSING_AT}, or -1 for {@link Reason#LOCAL_PART_TOO_LONG} and
         *        {@link Reason#DOMAIN_TOO_LONG}, which name no index
         */
        RuntimeException syntax(CharSequence text, int from, int to, MailboxFormat format, Reason reason, int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, whose length in code points, {@code count}, is outside
         * {@code bound}, the {@code minLength} or {@code maxLength} of {@code format} that {@code constraint} names. The
         * read stops at the bound; the range is counted whole only once it has refused, to hand {@code count}.
         */
        RuntimeException length(CharSequence text, int from, int to, MailboxFormat format, Constraint constraint,
                long count, long bound);

        /**
         * The refusal a format reads with where it is given none: a {@link MailboxSyntaxException} or a
         * {@link MailboxConstraintException}, with what its method is given and nothing of the text.
         */
        static ReadRefusal throwing() {
            return ThrowingFormatRefusals.MAILBOX_READ;
        }
    }

    /**
     * What a write of a {@link MailboxFormat} throws in place of a value it refuses: the format is built with one, and
     * throws what it answers, which must not be null. A write refuses where the format's read would refuse the text it
     * would write. It is called only where a write refuses, and the sink is then as it was. No method has a default,
     * so that a refusal answers each kind itself.
     *
     * <p>{@link #syntax} is handed the text of what the write was asked to write: the caller's own {@code String}, or
     * the text a {@link Mailbox} holds, which is what the write would have appended, so nothing is made to hand it
     * over. {@link #length} is handed no text, since a mailbox may be long: the format, which bound, the text's count
     * in code points and the bound.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, which the read refuses for {@code reason} at {@code index}: an index into
         * {@code text}, and so into a mailbox's own text where a mailbox is written.
         */
        RuntimeException syntax(CharSequence text, MailboxFormat format, Reason reason, int index);

        /**
         * The exception for a text written whose length in code points, {@code count}, is outside {@code bound}, the
         * {@code minLength} or {@code maxLength} of {@code format} that {@code constraint} names.
         */
        RuntimeException length(MailboxFormat format, Constraint constraint, long count, long bound);

        /**
         * The refusal a format writes with where it is given none: a {@link MailboxSyntaxException} or a
         * {@link MailboxConstraintException}, holding nothing of the text.
         */
        static WriteRefusal throwing() {
            return ThrowingFormatRefusals.MAILBOX_WRITE;
        }
    }

    /**
     * The options of a {@link MailboxFormat} and its refusals, each at its default until given; an option given twice
     * is the second.
     */
    public static final class Builder {

        private boolean allowDotAtomDomain;
        private boolean allowInternationalized;
        /** Null where unset. */
        private Long minLength;
        /** Null where unset. */
        private Long maxLength;
        private ReadRefusal readRefusal = ReadRefusal.throwing();
        private WriteRefusal writeRefusal = WriteRefusal.throwing();

        private Builder() {
        }

        /** Whether the domain may be a dot-atom as well as a host name. */
        public Builder allowDotAtomDomain(boolean allow) {
            allowDotAtomDomain = allow;
            return this;
        }

        /** Whether the text may hold UTF-8 beyond ASCII, RFC 6531's. */
        public Builder allowInternationalized(boolean allow) {
            allowInternationalized = allow;
            return this;
        }

        /** The shortest text admitted, in code points: 0 until given, and only with {@code allowDotAtomDomain}. */
        public Builder minLength(long minLength) {
            this.minLength = minLength;
            return this;
        }

        /**
         * The longest text admitted, in code points, 1 to 8,192: 1,024 until given, and only with
         * {@code allowDotAtomDomain}.
         */
        public Builder maxLength(long maxLength) {
            this.maxLength = maxLength;
            return this;
        }

        /** What a read throws in place of a mailbox it refuses: {@link ReadRefusal#throwing()} until given. */
        public Builder readRefusal(ReadRefusal refusal) {
            readRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /** What a write throws in place of a text it refuses: {@link WriteRefusal#throwing()} until given. */
        public Builder writeRefusal(WriteRefusal refusal) {
            writeRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /**
         * The format of these options and refusals.
         *
         * @throws IllegalArgumentException naming the option, where a length bound is set without
         *         {@code allowDotAtomDomain}, is outside its range, or the lower is above the upper
         */
        public MailboxFormat build() {
            return new MailboxFormat(this);
        }
    }
}
