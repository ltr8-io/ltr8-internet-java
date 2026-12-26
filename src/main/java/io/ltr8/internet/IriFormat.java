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
 * points, {@code minLength} and {@code maxLength}, before anything else, and then the reference in the order
 * {@link Constraint} declares: {@code allowRelative} and {@code allowFragment}, true until set, and {@code schemes},
 * compared case-insensitively, where it is set. Each read is named for what it answers: {@link #readIri}, the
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
 * stays on {@link Iri}.
 *
 * <p>Text must not change during a call, and nothing retains it after the call returns but a value built from it.
 */
public final class IriFormat {

    private static final IriValue<Object> ADMITTED = (text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo,
            hostKind, portAt, pathFrom, queryAt, fragmentAt) -> Boolean.TRUE;

    /** The format of every IRI-reference of up to 8,192 code points: no option set, and the library's refusals. */
    public static final IriFormat STANDARD = builder().build();

    private final IriReferenceParser<Iri> parser;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;
    /** {@link #readRefusal} as the read behind every form calls it, made once so that a read captures nothing. */
    private final IriRefusal<Object> throwing;
    /** {@link #writeRefusal}, as the judging of a text written calls it. */
    private final IriRefusal<Object> writing;

    private IriFormat(Builder builder) {
        IriReferenceParser.Builder<Iri> options = (builder.grammar == Iri.Grammar.IRI ? Iri.iriParser()
                : Iri.uriParser()).minLength(builder.minLength).allowRelative(builder.allowRelative)
                .allowFragment(builder.allowFragment);
        if (builder.maxLength != null) {
            options.maxLength(builder.maxLength);
        }
        if (builder.schemes != null) {
            options.schemes(builder.schemes);
        }
        this.parser = options.build();
        this.readRefusal = builder.readRefusal != null ? builder.readRefusal : ReadRefusal.throwing(builder.grammar);
        this.writeRefusal = builder.writeRefusal != null ? builder.writeRefusal
                : WriteRefusal.throwing(builder.grammar);
        ReadRefusal read = readRefusal;
        this.throwing = new IriRefusal<>() {
            @Override
            public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
                throw read.syntax(text, from, to, reason, index);
            }

            @Override
            public Object length(CharSequence text, int from, int to, Constraint constraint, int bound) {
                throw read.length(text, from, to, constraint, bound);
            }

            @Override
            public Object constraint(CharSequence text, int from, int to, Constraint constraint, int schemeEnd) {
                throw read.constraint(text, from, to, constraint, schemeEnd);
            }
        };
        WriteRefusal write = writeRefusal;
        this.writing = new IriRefusal<>() {
            @Override
            public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
                throw write.syntax(text, reason, index);
            }

            @Override
            public Object length(CharSequence text, int from, int to, Constraint constraint, int bound) {
                throw write.length(text, constraint, bound);
            }

            @Override
            public Object constraint(CharSequence text, int from, int to, Constraint constraint, int schemeEnd) {
                throw write.constraint(text, constraint, schemeEnd);
            }
        };
    }

    /** A builder of every IRI-reference of up to 8,192 code points, no option set, and the library's refusals. */
    public static Builder builder() {
        return new Builder();
    }

    public Iri.Grammar grammar() {
        return parser.grammar();
    }

    public int minLength() {
        return parser.minLength();
    }

    public int maxLength() {
        return parser.maxLength();
    }

    /** The schemes admitted, as given; empty where every scheme is. */
    public List<String> schemes() {
        return parser.schemes();
    }

    public boolean allowRelative() {
        return parser.allowRelative();
    }

    public boolean allowFragment() {
        return parser.allowFragment();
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
     * returns or throws is the read's, null included.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null
     */
    public <T> T readValue(CharSequence text, int from, int to, IriValue<T> value) {
        return parser.read(text, from, to, Formats.value(value), throwing);
    }

    /**
     * As {@link #readValue(CharSequence, int, int, IriValue)}, of the octets {@code [from, to)} of {@code text}; the
     * boundaries count octets.
     */
    public <T> T readValue(byte[] text, int from, int to, IriValue<T> value) {
        return parser.read(text, from, to, Formats.value(value), throwing);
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

    public Optional<Iri> tryReadIri(CharSequence text) {
        return tryReadIri(text, 0, Formats.length(text));
    }

    /** What {@link #readIri(CharSequence, int, int)} would answer, or empty; the refusal is not called. */
    public Optional<Iri> tryReadIri(CharSequence text, int from, int to) {
        return Formats.optional(parser.read(text, from, to, Iri.NEW, Formats.QUIET));
    }

    public <T> Optional<T> tryReadValue(CharSequence text, IriValue<T> value) {
        return tryReadValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, IriValue)} would answer, or empty where it would refuse the text;
     * a value function's null is empty too. The refusal is not called.
     */
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, IriValue<T> value) {
        return Formats.optional(parser.read(text, from, to, Formats.value(value), Formats.QUIET));
    }

    public Optional<String> tryReadString(CharSequence text) {
        return tryReadString(text, 0, Formats.length(text));
    }

    /** What {@link #readString(CharSequence, int, int)} would answer, or empty; the refusal is not called. */
    public Optional<String> tryReadString(CharSequence text, int from, int to) {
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
     * The first of {@code allowRelative}, {@code schemes} and {@code allowFragment} that {@code value} breaks, or empty
     * where each admits it. Its length and its grammar are judged by a read of its text, as a write judges them.
     */
    public Optional<Constraint> violation(Iri value) {
        return parser.violation(value);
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
     * read was, the sequence and the range, and why it refused, and answers the exception to throw, which must not be
     * null. It is called only where a read refuses, and never by a {@code tryRead} or {@link #isValid}. The sequence
     * must not be retained past the call. No method has a default, so that a refusal answers each kind itself.
     */
    public interface ReadRefusal {

        /**
         * The exception for {@code [from, to)} of {@code text}, which is not a reference under the format's grammar.
         *
         * @param reason what was wrong, as {@link IriSyntaxException#reason()} says it
         * @param index where, as {@link IriSyntaxException#index()} says it: into {@code text}
         */
        RuntimeException syntax(CharSequence text, int from, int to, Reason reason, int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, whose length in code points breaks {@code bound}, the
         * {@code minLength} or {@code maxLength} that {@code constraint} names. It is judged before the grammar.
         */
        RuntimeException length(CharSequence text, int from, int to, Constraint constraint, int bound);

        /**
         * The exception for {@code [from, to)} of {@code text}, a reference whose scheme ends at {@code schemeEnd}, -1
         * where it has none, which breaks {@code constraint}, the first option in judging order it breaks.
         */
        RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint, int schemeEnd);

        /**
         * The refusal a format of {@code grammar} reads with where it is given none: an {@link IriSyntaxException}
         * worded for the grammar, or an {@link IriConstraintException}, with what its method is given and nothing of
         * the text.
         *
         * @throws NullPointerException if {@code grammar} is null
         */
        static ReadRefusal throwing(Iri.Grammar grammar) {
            return ThrowingFormatRefusals.iriRead(Objects.requireNonNull(grammar, "grammar"));
        }
    }

    /**
     * What a write of an {@link IriFormat} throws in place of a value it refuses: the format is built with one, and
     * throws what it answers, which must not be null. A write refuses where the format's read would refuse the text it
     * would write. Each method is handed what the write was asked to write, the text, beside why it refused. A
     * reference is its text, so a write of one hands the text the reference holds, and nothing is copied to hand it
     * over. It is called only where a write refuses, and the sink is then as it was. No method has a default, so that a
     * refusal answers each kind itself.
     */
    public interface WriteRefusal {

        /** The exception for {@code text}, which the read refuses for {@code reason} at {@code index} into it. */
        RuntimeException syntax(CharSequence text, Reason reason, int index);

        /** The exception for {@code text}, whose length in code points breaks {@code bound}. */
        RuntimeException length(CharSequence text, Constraint constraint, int bound);

        /** The exception for {@code text}, whose scheme ends at {@code schemeEnd}, -1 where it has none. */
        RuntimeException constraint(CharSequence text, Constraint constraint, int schemeEnd);

        /**
         * The refusal a format of {@code grammar} writes with where it is given none: an {@link IriSyntaxException} or
         * an {@link IriConstraintException}, holding nothing of the text.
         *
         * @throws NullPointerException if {@code grammar} is null
         */
        static WriteRefusal throwing(Iri.Grammar grammar) {
            return ThrowingFormatRefusals.iriWrite(Objects.requireNonNull(grammar, "grammar"));
        }
    }

    /**
     * The options of an {@link IriFormat} and its refusals, each at its default until given; an option given twice is
     * the second.
     */
    public static final class Builder {

        private Iri.Grammar grammar = Iri.Grammar.IRI;
        private int minLength;
        /** Null where unset. */
        private Integer maxLength;
        /** Null where unset. */
        private List<String> schemes;
        private boolean allowRelative = true;
        private boolean allowFragment = true;
        /** Null until given: the library's, of the grammar. */
        private ReadRefusal readRefusal;
        /** Null until given: the library's, of the grammar. */
        private WriteRefusal writeRefusal;

        private Builder() {
        }

        /** The RFC a reference is read under: {@link Iri.Grammar#IRI} until given. */
        public Builder grammar(Iri.Grammar grammar) {
            this.grammar = Objects.requireNonNull(grammar, "grammar");
            return this;
        }

        /** The shortest text admitted, in code points: 0 until given. */
        public Builder minLength(int minLength) {
            this.minLength = minLength;
            return this;
        }

        /** The longest text admitted, in code points, 0 to 65,536: 8,192 until given. */
        public Builder maxLength(int maxLength) {
            this.maxLength = maxLength;
            return this;
        }

        /** The schemes a reference must have one of, compared case-insensitively; unset, every scheme is admitted. */
        public Builder schemes(Collection<String> schemes) {
            this.schemes = List.copyOf(schemes);
            return this;
        }

        /** Whether a reference may be relative, with no scheme; true, the default, admits one. */
        public Builder allowRelative(boolean allow) {
            allowRelative = allow;
            return this;
        }

        /** Whether a reference may have a fragment; true, the default, admits one. */
        public Builder allowFragment(boolean allow) {
            allowFragment = allow;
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
