package io.ltr8.internet;

import io.ltr8.internet.IriConstraintException.Constraint;
import io.ltr8.internet.IriSyntaxException.Reason;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads an IRI-reference or a URI-reference and writes it, under one set of options: from {@link #builder()}.
 * Immutable, and as safe to share between threads as the refusals it is built with; safe where it is given none.
 *
 * <p>A read takes a whole text, a range {@code [from, to)} of one, or a range of the octets of a {@code byte[]}, read
 * as UTF-8. It reads a reference under the format's {@link Iri.Grammar}: RFC 3987's {@code IRI-reference} until
 * {@code grammar} is set, or RFC 3986's {@code URI-reference}, US-ASCII throughout. It judges the text's length in code
 * points, {@code minLength} and {@code maxLength}, before anything else. {@code refuseRelative} and
 * {@code refuseFragment}, false until set, narrow what the grammar reads, and refuse as syntax: a reference with no
 * scheme for {@link Reason#MISSING_SCHEME}, once the delimiters are found and before every component, and one with a
 * fragment for {@link Reason#FRAGMENT}, after the query and before the fragment's characters. It then judges the
 * reference read by {@code schemes}, compared case-insensitively, where it is set. Each read is named for what it
 * answers: {@link #readIri}, the
 * library's value; {@link #readString}, the text as given; and {@link #readValue(CharSequence, IriValue)}, what the
 * caller's value function makes of the reference's component boundaries, given at the read. A refused read throws what
 * the format's {@link ReadRefusal} answers. {@code tryRead} and its siblings answer empty in place of refusing, and
 * {@link #isValid} a boolean; neither calls the refusal, and neither makes an exception.
 *
 * <p>A reference is its text as written, and two are equal exactly when their texts are: RFC 3986 section 6.2.1's
 * simple string comparison. Nothing is normalized, so a reference has one spelling, and a write appends its text,
 * {@link Iri#text()}, where this format's read would admit it, and refuses it through the format's
 * {@link WriteRefusal} where the read would refuse it, as a reference read under another grammar or wider options may
 * be. The sink is then as it was. A write of a {@code String} is judged and appended the same way. A conversion to or
 * from {@link java.net.URI}, {@link Iri#toJavaUri()} and {@link Iri#fromJavaUri}, is no read or write of the text, and
 * stays on {@link Iri}, which reads a {@code URI}'s text through a format.
 *
 * <p>An authority's host is RFC 3986's {@code host}, and a registered name is judged as its {@code reg-name} (RFC
 * 3987's {@code ireg-name} under the IRI grammar): unreserved characters, percent-encodings and sub-delims, and not a
 * host name. So {@code http://a_b.example/} is read, though {@link HostFormat} and {@link HostNameFormat} refuse
 * {@code a_b.example}. A caller who needs the host to be a host name reads {@link Iri.Host#text()} with one of them.
 *
 * <p>A value this format's read answers is a value its write writes, under every option. A bound on the text's length
 * is the one option under which that could fail, where a write chose another spelling than the one read, a shorter or a
 * longer one; a reference is written as the text it was read from, so its length is the one judged at the read, and the
 * write rule holds here without exception.
 *
 * <p>Text must not change during a call, and nothing retains it after the call returns but a value built from it.
 */
public final class IriFormat {

    private static final IriValue<Object> ADMITTED = (text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo,
            hostKind, portAt, pathFrom, queryAt, fragmentAt) -> Boolean.TRUE;

    /** The format of every IRI-reference of up to 8,192 code points: no option set, and the library's refusals. */
    public static final IriFormat STANDARD = builder().build();

    private final IriReferenceParser parser;
    private final long minLength;
    private final Optional<List<String>> schemes;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;
    /** {@link #readRefusal} as the read behind every form calls it, made once so that a read captures nothing. */
    private final IriRefusal<Object> throwing;
    /** {@link #writeRefusal}, as the judging of a text written calls it. */
    private final IriRefusal<Object> writing;

    private IriFormat(Builder builder) {
        long min = builder.minLength != null ? builder.minLength : 0;
        long max = builder.maxLength != null ? builder.maxLength : LengthBound.REFERENCE;
        LengthBound.check(min, max, 0, LengthBound.REFERENCE);
        IriReferenceParser.Builder options = (builder.grammar == Iri.Grammar.IRI ? Iri.iriParser()
                : Iri.uriParser()).minLength(LengthBound.narrow(min)).maxLength(LengthBound.narrow(max))
                .refuseRelative(builder.refuseRelative).refuseFragment(builder.refuseFragment);
        if (builder.schemes != null) {
            options.schemes(builder.schemes);
        }
        this.parser = options.build();
        this.minLength = min;
        this.schemes = Optional.ofNullable(builder.schemes);
        this.readRefusal = builder.readRefusal != null ? builder.readRefusal : ReadRefusal.throwing();
        this.writeRefusal = builder.writeRefusal != null ? builder.writeRefusal : WriteRefusal.throwing();
        ReadRefusal read = readRefusal;
        this.throwing = new IriRefusal<>() {
            @Override
            public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
                throw read.syntax(text, from, to, IriFormat.this, reason, index);
            }

            @Override
            public Object length(CharSequence text, int from, int to, Constraint constraint, int bound) {
                throw read.length(text, from, to, IriFormat.this, constraint, LengthBound.count(text, from, to),
                        bound);
            }

            @Override
            public Object constraint(CharSequence text, int from, int to, Constraint constraint, int schemeEnd) {
                throw read.constraint(text, from, to, IriFormat.this, constraint, schemeEnd);
            }
        };
        WriteRefusal write = writeRefusal;
        this.writing = new IriRefusal<>() {
            @Override
            public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
                throw write.syntax(text, IriFormat.this, reason, index);
            }

            @Override
            public Object length(CharSequence text, int from, int to, Constraint constraint, int bound) {
                throw write.length(IriFormat.this, constraint, LengthBound.count(text, from, to), bound);
            }

            @Override
            public Object constraint(CharSequence text, int from, int to, Constraint constraint, int schemeEnd) {
                throw write.constraint(text, IriFormat.this, constraint, schemeEnd);
            }
        };
    }

    /** A builder of every IRI-reference of up to 8,192 code points, no option set, and the library's refusals. */
    public static Builder builder() {
        return new Builder();
    }

    /** The RFC a reference is read under: what was given, else {@link Iri.Grammar#IRI}. */
    public Iri.Grammar grammar() {
        return parser.grammar();
    }

    /** The shortest text admitted, in code points: what was given, else 0. */
    public long minLength() {
        return minLength;
    }

    /** The longest text admitted, in code points: what was given, else 8,192. */
    public long maxLength() {
        return parser.maxLength();
    }

    /**
     * The greatest {@code maxLength} the builder takes, in code points: 65,536, eight times the default, under either
     * grammar. A {@code MAX_LENGTH} refusal whose {@code bound()} is the format's {@code maxLengthCeiling()} cannot be
     * moved by raising the option.
     */
    public long maxLengthCeiling() {
        return LengthBound.ceiling(LengthBound.REFERENCE);
    }

    /** The schemes admitted, as given; empty where it was not given, which admits every scheme. */
    public Optional<List<String>> schemes() {
        return schemes;
    }

    /** Whether a reference with no scheme is refused: what was given, else false. */
    public boolean refuseRelative() {
        return parser.refuseRelative();
    }

    /** Whether a reference with a fragment is refused: what was given, else false. */
    public boolean refuseFragment() {
        return parser.refuseFragment();
    }

    /** As {@link #readIri(CharSequence, int, int)}, of the whole of {@code text}. */
    public Iri readIri(CharSequence text) {
        return readIri(text, 0, Formats.length(text));
    }

    /**
     * The reference {@code [from, to)} of {@code text} is, if the grammar and the options admit it.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default an {@link IriSyntaxException}
     *         or an {@link IriConstraintException}, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Iri readIri(CharSequence text, int from, int to) {
        return parser.read(text, from, to, Iri.NEW, throwing);
    }

    /**
     * As {@link #readIri(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}, read in place as
     * UTF-8. The refusal is handed the octets as a {@link CharSequence} whose every character is the octet of its
     * value, and its index counts octets.
     */
    public Iri readIri(byte[] text, int from, int to) {
        return parser.read(text, from, to, Iri.NEW, throwing);
    }

    /** As {@link #readValue(CharSequence, int, int, IriValue)}, of the whole of {@code text}. */
    public <T> T readValue(CharSequence text, IriValue<T> value) {
        return readValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@code value} makes of the component boundaries of the reference {@code [from, to)} of {@code text} is, if
     * the grammar and the options admit it. It is called once for a text admitted and never for one refused; what it
     * returns or throws is the read's. A value function may not answer null: every read through it, {@code readValue}
     * and {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null
     */
    public <T> T readValue(CharSequence text, int from, int to, IriValue<T> value) {
        return Formats.made(parser.read(text, from, to, Formats.value(value), throwing));
    }

    /**
     * As {@link #readValue(CharSequence, int, int, IriValue)}, of the octets {@code [from, to)} of {@code text}; the
     * boundaries count octets.
     */
    public <T> T readValue(byte[] text, int from, int to, IriValue<T> value) {
        return Formats.made(parser.read(text, from, to, Formats.value(value), throwing));
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, Formats.length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as given, where {@link #readIri(CharSequence, int, int)} would read
     * it, and refused as that read refuses it.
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

    /** As {@link #tryReadIri(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<Iri> tryReadIri(CharSequence text) {
        return tryReadIri(text, 0, Formats.length(text));
    }

    /** What {@link #readIri(CharSequence, int, int)} would answer, or empty; the refusal is not called. */
    public Optional<Iri> tryReadIri(CharSequence text, int from, int to) {
        return Formats.optional(parser.read(text, from, to, Iri.NEW, Formats.QUIET));
    }

    /** As {@link #tryReadIri(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Optional<Iri> tryReadIri(byte[] text, int from, int to) {
        return Formats.optional(parser.read(text, from, to, Iri.NEW, Formats.QUIET));
    }

    /** As {@link #tryReadValue(CharSequence, int, int, IriValue)}, of the whole of {@code text}. */
    public <T> Optional<T> tryReadValue(CharSequence text, IriValue<T> value) {
        return tryReadValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, IriValue)} would answer, or empty where it would refuse the text.
     * A value function may not answer null: every read through it, {@code readValue} and {@code tryReadValue} alike,
     * throws a {@link NullPointerException} whose message is {@code the value function answered null}. The refusal is
     * not called.
     */
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, IriValue<T> value) {
        return Formats.optionalMade(parser.read(text, from, to, Formats.value(value), Formats.QUIET));
    }

    /** As {@link #tryReadValue(CharSequence, int, int, IriValue)}, of the octets {@code [from, to)} of {@code text}. */
    public <T> Optional<T> tryReadValue(byte[] text, int from, int to, IriValue<T> value) {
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
     * Whether {@link #write(StringBuilder, Iri)} would write {@code value}: true exactly where this format's read
     * admits its text, as a reference read under another grammar or wider options may not be. It never throws, and
     * answers false for null; it calls neither refusal, and allocates nothing.
     */
    public boolean isWritable(Iri value) {
        return value != null && isValid(value.text());
    }

    /**
     * Whether {@link #write(StringBuilder, String)} would write {@code text}: as {@link #isValid(CharSequence)}
     * answers, but false for null. It never throws, and calls neither refusal.
     */
    public boolean isWritable(CharSequence text) {
        return text != null && isValid(text);
    }

    /**
     * Appends {@code value}'s text, which {@link #readIri} reads back to an equal reference, where this format's read
     * admits it.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers where the read would refuse the text, as
     *         a reference read under another grammar or wider options may be refused
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, Iri value) {
        write(sink, Objects.requireNonNull(value, "value").text());
    }

    /**
     * Appends {@code text} to {@code sink} as given, where {@link #readString} reads it: a reference's parts are its
     * text, so this is its write by parts too.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers where the read would refuse the text,
     *         with what the read gives
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, String text) {
        Formats.sink(sink);
        parser.read(Objects.requireNonNull(text, "text"), 0, text.length(), ADMITTED, writing);
        sink.append(text);
    }

    /**
     * What a read of an {@link IriFormat} throws in place of a reference it refuses: the format is built with one, and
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
         * The exception for {@code [from, to)} of {@code text}, which is not a reference under the format's grammar.
         *
         * @param reason what was wrong, as {@link IriSyntaxException#reason()} says it
         * @param index where, as {@link IriSyntaxException#index()} says it: into {@code text}
         */
        RuntimeException syntax(CharSequence text, int from, int to, IriFormat format, Reason reason, int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, whose length in code points, {@code count}, breaks
         * {@code bound}, the {@code minLength} or {@code maxLength} of {@code format} that {@code constraint} names.
         * It is judged before the grammar. The read stops at the bound; the range is counted whole only once it has
         * refused, to hand {@code count}.
         */
        RuntimeException length(CharSequence text, int from, int to, IriFormat format, Constraint constraint,
                long count, long bound);

        /**
         * The exception for {@code [from, to)} of {@code text}, a reference whose scheme ends at {@code schemeEnd}, an
         * index into {@code text}, or -1 where it has none, which breaks {@code constraint}:
         * {@link Constraint#SCHEMES}. {@link Constraint#MIN_LENGTH} and {@link Constraint#MAX_LENGTH} arrive by
         * {@link #length} instead.
         */
        RuntimeException constraint(CharSequence text, int from, int to, IriFormat format, Constraint constraint,
                int schemeEnd);

        /**
         * The refusal a format reads with where it is given none: an {@link IriSyntaxException} worded for the format's
         * grammar, or an {@link IriConstraintException}, with what its method is given and nothing of the text.
         */
        static ReadRefusal throwing() {
            return ThrowingFormatRefusals.IRI_READ;
        }
    }

    /**
     * What a write of an {@link IriFormat} throws in place of a value it refuses: the format is built with one, and
     * throws what it answers, which must not be null. A write refuses where the format's read would refuse the text it
     * would write. It is called only where a write refuses, and the sink is then as it was. No method has a default,
     * so that a refusal answers each kind itself.
     *
     * <p>{@link #syntax} and {@link #constraint} are handed the text of what the write was asked to write: the caller's
     * own {@code String}, or the text an {@link Iri} holds, which is what the write would have appended, so nothing is
     * made to hand it over. {@link #length} is handed no text, since a reference may be long: the format, which bound,
     * the text's count in code points and the bound.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, which the read refuses for {@code reason} at {@code index}: an index into
         * {@code text}, and so into a reference's own text where a reference is written.
         */
        RuntimeException syntax(CharSequence text, IriFormat format, Reason reason, int index);

        /**
         * The exception for a text written whose length in code points, {@code count}, breaks {@code bound}, the
         * {@code minLength} or {@code maxLength} of {@code format} that {@code constraint} names.
         */
        RuntimeException length(IriFormat format, Constraint constraint, long count, long bound);

        /**
         * The exception for {@code text}, whose scheme ends at {@code schemeEnd}, -1 where it has none, which breaks
         * {@code constraint}, as {@link ReadRefusal#constraint} is handed it.
         */
        RuntimeException constraint(CharSequence text, IriFormat format, Constraint constraint, int schemeEnd);

        /**
         * The refusal a format writes with where it is given none: an {@link IriSyntaxException} worded for the
         * format's grammar, or an {@link IriConstraintException}, holding nothing of the text.
         */
        static WriteRefusal throwing() {
            return ThrowingFormatRefusals.IRI_WRITE;
        }
    }

    /**
     * The options of an {@link IriFormat} and its refusals, each at its default until given; an option given twice is
     * the second.
     */
    public static final class Builder {

        private Iri.Grammar grammar = Iri.Grammar.IRI;
        /** Null where unset. */
        private Long minLength;
        /** Null where unset. */
        private Long maxLength;
        /** Null where unset. */
        private List<String> schemes;
        private boolean refuseRelative;
        private boolean refuseFragment;
        /** Null until given: the library's. */
        private ReadRefusal readRefusal;
        /** Null until given: the library's. */
        private WriteRefusal writeRefusal;

        private Builder() {
        }

        /** The RFC a reference is read under: {@link Iri.Grammar#IRI} until given. */
        public Builder grammar(Iri.Grammar grammar) {
            this.grammar = Objects.requireNonNull(grammar, "grammar");
            return this;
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

        /**
         * The schemes a reference must have one of, compared with ASCII's letters folded; unset, every scheme is
         * admitted. A member that is no RFC 3986 scheme is held as given, and no reference has it.
         *
         * @throws NullPointerException if {@code schemes} is null or holds null
         */
        public Builder schemes(Collection<String> schemes) {
            int index = 0;
            for (String scheme : Objects.requireNonNull(schemes, "schemes")) {
                if (scheme == null) {
                    throw new NullPointerException("schemes holds null, at index " + index);
                }
                index++;
            }
            this.schemes = List.copyOf(schemes);
            return this;
        }

        /**
         * Whether a relative reference, one with no scheme, is refused, for {@link Reason#MISSING_SCHEME}; false, the
         * default, reads one.
         */
        public Builder refuseRelative(boolean refuse) {
            refuseRelative = refuse;
            return this;
        }

        /**
         * Whether a reference with a fragment, an empty one included, is refused, for {@link Reason#FRAGMENT}; false,
         * the default, reads one.
         */
        public Builder refuseFragment(boolean refuse) {
            refuseFragment = refuse;
            return this;
        }

        /** What a read throws in place of a reference it refuses: {@link ReadRefusal#throwing} until given. */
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
         *         above the upper, or {@code schemes} is empty
         */
        public IriFormat build() {
            return new IriFormat(this);
        }
    }
}
