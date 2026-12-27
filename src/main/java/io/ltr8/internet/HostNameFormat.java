package io.ltr8.internet;

import io.ltr8.internet.HostNameConstraintException.Constraint;
import io.ltr8.internet.HostSyntaxException.Reason;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads a host name and writes it, under one set of options: from {@link #builder()}. Immutable, and as safe to share
 * between threads as the refusals it is built with; safe where it is given none.
 *
 * <p>A read takes a whole text, a range {@code [from, to)} of one, or a range of the octets of a {@code byte[]}, read
 * as UTF-8. It reads a name as {@link HostName} does: labels of letters, digits and hyphens, or internationalized
 * labels judged by IDNA2008, as U-labels or A-labels in any mix, ASCII's letters in either case. The option
 * {@code allowIdn}, true until set, admits an internationalized label. Each read is named for what it answers:
 * {@link #readHostName}, the library's value; {@link #readString}, the text as given; and
 * {@link #readValue(CharSequence, HostNameValue)}, what the caller's value function makes of the name's range and
 * kind, given at the read. A refused read throws what the format's {@link ReadRefusal} answers. {@code tryRead} and its
 * siblings answer empty in place of refusing, and {@link #isValid} a boolean; neither calls the refusal, and neither
 * makes an exception.
 *
 * <p>The value is the name, so that every spelling of one name is one value: {@code Example.COM} and
 * {@code example.com}, and {@code xn--bcher-kva.example} and {@code bücher.example}. A write of a {@link HostName}
 * appends {@link HostName#unicode()}, its canonical text: ASCII's letters lowercase and each label as its U-label
 * where it has one. A caller who wants the A-label form writes {@link HostName#ascii()} as a {@code String}, which a
 * write appends as given where a read of it would succeed. A write refuses what the read of the text it would append
 * refuses, through the format's {@link WriteRefusal}, and the sink is then as it was.
 *
 * <p>Text must not change during a call, and nothing retains it after the call returns but a value built from it.
 */
public final class HostNameFormat {

    private static final HostNameValue<Object> ADMITTED = (text, from, to, idn) -> Boolean.TRUE;

    /** The format of every host name: no option set, and the library's refusals. */
    public static final HostNameFormat STANDARD = builder().build();

    private final HostNameParser parser;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;
    /** {@link #readRefusal} as the read behind every form calls it, made once so that a read captures nothing. */
    private final HostNameRefusal<Object> throwing;
    /** {@link #writeRefusal}, as the judging of a {@code String} written calls it. */
    private final HostNameRefusal<Object> writing;

    private HostNameFormat(Builder builder) {
        this.parser = HostName.parser().allowIdn(builder.allowIdn).build();
        this.readRefusal = builder.readRefusal;
        this.writeRefusal = builder.writeRefusal;
        ReadRefusal read = readRefusal;
        this.throwing = new HostNameRefusal<>() {
            @Override
            public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
                throw read.syntax(text, from, to, HostNameFormat.this, reason, index);
            }

            @Override
            public Object constraint(CharSequence text, int from, int to, Constraint constraint) {
                throw read.constraint(text, from, to, HostNameFormat.this, constraint);
            }
        };
        WriteRefusal write = writeRefusal;
        this.writing = new HostNameRefusal<>() {
            @Override
            public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
                throw write.syntax(text, HostNameFormat.this, reason, index);
            }

            @Override
            public Object constraint(CharSequence text, int from, int to, Constraint constraint) {
                throw write.constraint(text, HostNameFormat.this, constraint);
            }
        };
    }

    /** A builder of every host name, no option set, and the library's refusals. */
    public static Builder builder() {
        return new Builder();
    }

    /** Whether a name may hold an internationalized label. */
    public boolean allowIdn() {
        return parser.allowIdn();
    }

    /** As {@link #readHostName(CharSequence, int, int)}, of the whole of {@code text}. */
    public HostName readHostName(CharSequence text) {
        return readHostName(text, 0, Formats.length(text));
    }

    /**
     * The host name {@code [from, to)} of {@code text} spells, if the options admit it.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a {@link HostSyntaxException}
     *         or a {@link HostNameConstraintException}, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public HostName readHostName(CharSequence text, int from, int to) {
        return parser.read(text, from, to, HostName.NEW, throwing);
    }

    /**
     * As {@link #readHostName(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}, read in place
     * as UTF-8. Each maximal subpart of octets that are not well-formed UTF-8 is read as one U+FFFD, which no host name
     * holds. The refusal is handed the octets as a {@link CharSequence} whose every character is the octet of its
     * value, and its index counts octets.
     */
    public HostName readHostName(byte[] text, int from, int to) {
        return parser.read(text, from, to, HostName.NEW, throwing);
    }

    /** As {@link #readValue(CharSequence, int, int, HostNameValue)}, of the whole of {@code text}. */
    public <T> T readValue(CharSequence text, HostNameValue<T> value) {
        return readValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@code value} makes of the range and kind of the host name {@code [from, to)} of {@code text} spells, if the
     * options admit it. The options are judged before {@code value} is called, so it is called once for a text admitted
     * and never for one refused; what it returns or throws is the read's, but for null, which the read refuses with a
     * {@link NullPointerException} naming the function.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null
     */
    public <T> T readValue(CharSequence text, int from, int to, HostNameValue<T> value) {
        return Formats.answered(parser.read(text, from, to, Formats.value(value), throwing), "HostNameValue");
    }

    /**
     * As {@link #readValue(CharSequence, int, int, HostNameValue)}, of the octets {@code [from, to)} of {@code text};
     * the value function is handed the octets, and its range counts them.
     */
    public <T> T readValue(byte[] text, int from, int to, HostNameValue<T> value) {
        return Formats.answered(parser.read(text, from, to, Formats.value(value), throwing), "HostNameValue");
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, Formats.length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as given, where {@link #readHostName(CharSequence, int, int)} would
     * read it: judged by every option, and refused as that read refuses it.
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

    public Optional<HostName> tryReadHostName(CharSequence text) {
        return tryReadHostName(text, 0, Formats.length(text));
    }

    /** What {@link #readHostName(CharSequence, int, int)} would answer, or empty; the refusal is not called. */
    public Optional<HostName> tryReadHostName(CharSequence text, int from, int to) {
        return Formats.optional(parser.read(text, from, to, HostName.NEW, Formats.QUIET));
    }

    /** As {@link #tryReadHostName(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Optional<HostName> tryReadHostName(byte[] text, int from, int to) {
        return Formats.optional(parser.read(text, from, to, HostName.NEW, Formats.QUIET));
    }

    public <T> Optional<T> tryReadValue(CharSequence text, HostNameValue<T> value) {
        return tryReadValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, HostNameValue)} would answer, or empty where it would refuse the
     * text; a value function's null is a {@link NullPointerException} naming the function, as there. The refusal is not
     * called.
     */
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, HostNameValue<T> value) {
        return Formats.optional(parser.read(text, from, to, Formats.value(value), Formats.QUIET), "HostNameValue");
    }

    /** As {@link #tryReadValue(CharSequence, int, int, HostNameValue)}, of the octets {@code [from, to)} of {@code text}. */
    public <T> Optional<T> tryReadValue(byte[] text, int from, int to, HostNameValue<T> value) {
        return Formats.optional(parser.read(text, from, to, Formats.value(value), Formats.QUIET), "HostNameValue");
    }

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
     * Whether {@link #write(StringBuilder, HostName)} would write {@code name}: true exactly where every option admits
     * it. It never throws, and answers false for null; it calls neither refusal, and allocates nothing.
     */
    public boolean isWritable(HostName name) {
        return name != null && (!name.isIdn() || parser.allowIdn());
    }

    /**
     * Whether {@link #write(StringBuilder, String)} would write {@code text}: as {@link #isValid(CharSequence)}
     * answers, but false for null. It never throws, and calls neither refusal.
     */
    public boolean isWritable(CharSequence text) {
        return text != null && isValid(text);
    }

    /**
     * Appends {@link HostName#unicode()} of {@code name}, its canonical text, which {@link #readHostName} reads back to
     * an equal name.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link HostNameConstraintException}, for a name the options refuse
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, HostName name) {
        Formats.sink(sink);
        Objects.requireNonNull(name, "name");
        if (name.isIdn() && !parser.allowIdn()) {
            throw writeRefusal.constraint(name.unicode(), this, Constraint.ALLOW_IDN);
        }
        sink.append(name.unicode());
    }

    /**
     * Appends {@code text} to {@code sink} as given, where {@link #readString} reads it: a host name's parts are its
     * text, so this is its write by parts too, and the write of its A-label form, {@link HostName#ascii()}.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers where the read would refuse the text,
     *         with the reason and the index, or the constraint, the read gives
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, String text) {
        Formats.sink(sink);
        parser.read(Objects.requireNonNull(text, "text"), 0, text.length(), ADMITTED, writing);
        sink.append(text);
    }

    /**
     * What a read of a {@link HostNameFormat} throws in place of a name it refuses: the format is built with one, and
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
         * The exception for {@code [from, to)} of {@code text}, which is not a host name.
         *
         * @param reason what was wrong, as {@link HostSyntaxException#reason()} says it
         * @param index where, as {@link HostSyntaxException#index()} says it: into {@code text}
         */
        RuntimeException syntax(CharSequence text, int from, int to, HostNameFormat format, Reason reason, int index);

        /** The exception for {@code [from, to)} of {@code text}, a host name, which breaks {@code constraint}. */
        RuntimeException constraint(CharSequence text, int from, int to, HostNameFormat format, Constraint constraint);

        /**
         * The refusal a format reads with where it is given none: a {@link HostSyntaxException} or a
         * {@link HostNameConstraintException}, with what its method is given and nothing of the text.
         */
        static ReadRefusal throwing() {
            return ThrowingFormatRefusals.HOST_NAME_READ;
        }
    }

    /**
     * What a write of a {@link HostNameFormat} throws in place of a value it refuses: the format is built with one, and
     * throws what it answers, which must not be null. A write refuses where the format's read would refuse the text it
     * would write. Each method is handed the text of what the write was asked to write, then the format that refused,
     * then why it refused. It is called only where a write refuses, and the sink is then as it was. No method has a
     * default, so that a refusal answers each kind itself.
     *
     * <p>A write of a {@code String} hands the caller's own {@code String}. A write of a {@link HostName} hands the text
     * the write would have appended, {@link HostName#unicode()}, which the name holds, so nothing is made for it; every
     * name has that text, so it is refused only for a constraint.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, a {@code String} written, which the format's read refuses for
         * {@code reason} at {@code index}, an index into {@code text}.
         */
        RuntimeException syntax(CharSequence text, HostNameFormat format, Reason reason, int index);

        /**
         * The exception for {@code text}, a {@code String} written or the text of a name written, which names a host
         * name that breaks {@code constraint}.
         */
        RuntimeException constraint(CharSequence text, HostNameFormat format, Constraint constraint);

        /**
         * The refusal a format writes with where it is given none: a {@link HostSyntaxException} or a
         * {@link HostNameConstraintException}, holding nothing of the value.
         */
        static WriteRefusal throwing() {
            return ThrowingFormatRefusals.HOST_NAME_WRITE;
        }
    }

    /**
     * The options of a {@link HostNameFormat} and its refusals, each at its default until given; an option given twice
     * is the second.
     */
    public static final class Builder {

        private boolean allowIdn = true;
        private ReadRefusal readRefusal = ReadRefusal.throwing();
        private WriteRefusal writeRefusal = WriteRefusal.throwing();

        private Builder() {
        }

        /**
         * Whether a name may hold an internationalized label, written as a U-label or an A-label alike; true, the
         * default, admits one.
         */
        public Builder allowIdn(boolean allow) {
            allowIdn = allow;
            return this;
        }

        /** What a read throws in place of a name it refuses: {@link ReadRefusal#throwing()} until given. */
        public Builder readRefusal(ReadRefusal refusal) {
            readRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /** What a write throws in place of a value it refuses: {@link WriteRefusal#throwing()} until given. */
        public Builder writeRefusal(WriteRefusal refusal) {
            writeRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /** The format of these options and refusals, which no combination of makes incoherent. */
        public HostNameFormat build() {
            return new HostNameFormat(this);
        }
    }
}
