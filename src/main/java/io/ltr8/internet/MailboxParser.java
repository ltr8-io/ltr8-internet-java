package io.ltr8.internet;

import io.ltr8.internet.MailboxConstraintException.Constraint;
import io.ltr8.internet.MailboxSyntaxException.Reason;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Reads a {@link Mailbox} under its options: from {@link Mailbox#parser()}. Immutable, and safe to share between
 * threads.
 *
 * <p>With no option set, a mailbox is RFC 5321 §4.1.2's {@code Mailbox} with a {@code Dot-string} local part: the
 * local part RFC 5322 §3.2.3's {@code dot-atom-text} of at most 64 octets (RFC 5321 §4.5.3.1.1), and the domain a host
 * name as {@link HostName} reads one, its labels written in ASCII, at most 253 octets, which keeps it within RFC 5321
 * §4.5.3.1.2's 255. Each option widens that, and none is set by default:
 *
 * <ul>
 *   <li>{@code allowDotAtomDomain}: the domain is any {@code dot-atom-text}, as RFC 5322 §3.4.1's {@code addr-spec}
 *       writes it, and neither side has a limit of its own. The whole text then has one, {@code maxLength}, 1,024 UTF-8
 *       bytes unless it is set, and may have a {@code minLength};</li>
 *   <li>{@code allowInternationalized}: RFC 6531's mailbox, {@code atext} also any character beyond US-ASCII (RFC
 *       6532 §3.2's {@code UTF8-non-ascii}) and a host-name domain's labels U-labels as well.</li>
 * </ul>
 *
 * <p>A text's length, where the parser has the option, is judged before anything else of it, {@code minLength} and then
 * {@code maxLength}, in UTF-8 bytes: a surrogate standing alone, which UTF-8 does not encode, counts three.
 *
 * <p>The judging order {@link MailboxSyntaxException} gives decides the reason where text breaks two rules.
 *
 * <p>The caller decides what a parse builds: {@code parse(text, value, refusal)} takes the function that makes the
 * value from the range and the {@code @}'s index and the one that answers a refusal, and {@code reader} binds the two
 * once. {@code tryParse} and {@code isValid} consult no caller's function.
 *
 * <p>Text is any {@link CharSequence}, read in place by {@code charAt}, taken whole or as a range {@code [from, to)},
 * or a range of octets in a {@code byte[]}, read as UTF-8. It must not change during a call, and only a value built
 * from it outlives the call.
 */
public final class MailboxParser {

    /** The parser of RFC 5321's mailbox: no option set. */
    public static final MailboxParser SMTP = Mailbox.parser().build();

    private static final MailboxValue<Optional<Mailbox>> PRESENT = (text, from, to, at) -> Optional.of(
            Mailbox.build(Octets.source(text), from, to, at));
    private static final MailboxValue<Boolean> ADMITTED = (text, from, to, at) -> Boolean.TRUE;

    private static final Reason[] REASONS = Reason.values();

    private static final long ATEXT_LOW = mask(0);
    private static final long ATEXT_HIGH = mask(64);

    private static final int LOCAL_PART_OCTETS = 64;

    private final boolean allowDotAtomDomain;
    private final boolean allowInternationalized;
    /** Read only where {@link #allowDotAtomDomain} is set. */
    private final int minLength;
    private final int maxLength;

    private MailboxParser(Builder builder) {
        this.allowDotAtomDomain = builder.allowDotAtomDomain;
        this.allowInternationalized = builder.allowInternationalized;
        this.minLength = builder.minLength();
        this.maxLength = builder.maxLength();
    }

    /**
     * The mailbox {@code text} holds.
     *
     * @throws MailboxSyntaxException if it is not a mailbox under the options
     * @throws MailboxConstraintException if an option refuses its length
     * @throws NullPointerException if {@code text} is null
     */
    public Mailbox parse(CharSequence text) {
        return parse(text, 0, AddressGrammar.length(text));
    }

    /**
     * The mailbox {@code text} holds over {@code [from, to)}.
     *
     * @throws MailboxSyntaxException if it is not a mailbox under the options
     * @throws MailboxConstraintException if an option refuses its length
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Mailbox parse(CharSequence text, int from, int to) {
        return read(text, from, to, Mailbox.NEW, ThrowingRefusal.MAILBOX);
    }

    /** The mailbox {@code text} holds, or empty if it is not one under the options. */
    public Optional<Mailbox> tryParse(CharSequence text) {
        return tryParse(text, 0, AddressGrammar.length(text));
    }

    /** The mailbox {@code text} holds over {@code [from, to)}, or empty if it is not one under the options. */
    public Optional<Mailbox> tryParse(CharSequence text, int from, int to) {
        return read(text, from, to, PRESENT, Answer.empty());
    }

    /** Whether {@code text} is a mailbox under the options; allocates nothing but for an internationalized host name. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, AddressGrammar.length(text));
    }

    /**
     * Whether {@code text} over {@code [from, to)} is a mailbox under the options; allocates nothing but for an
     * internationalized host name.
     */
    public boolean isValid(CharSequence text, int from, int to) {
        return read(text, from, to, ADMITTED, Answer.REFUSED);
    }

    /**
     * What {@code value} makes of the mailbox {@code text} holds, and otherwise what {@code refusal} answers:
     * {@link #parse(CharSequence)} with the caller deciding what is built. Whatever either function returns or throws
     * is the parse's.
     *
     * @throws NullPointerException if an argument is null
     */
    public <T> T parse(CharSequence text, MailboxValue<T> value, MailboxRefusal<T> refusal) {
        return parse(text, 0, AddressGrammar.length(text), value, refusal);
    }

    /**
     * {@link #parse(CharSequence, MailboxValue, MailboxRefusal)} of the text {@code text} holds over
     * {@code [from, to)}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if an argument is null
     */
    public <T> T parse(CharSequence text, int from, int to, MailboxValue<T> value, MailboxRefusal<T> refusal) {
        return read(text, from, to, Objects.requireNonNull(value, "value"), Objects.requireNonNull(refusal,
                "refusal"));
    }

    /**
     * {@link #parse(CharSequence, MailboxValue, MailboxRefusal)} of the octets of {@code text} over
     * {@code [from, to)}, read in place as UTF-8. An index a function is handed counts octets into {@code text}, as
     * the local part's limit does, and the functions are handed the octets as a {@link CharSequence} whose every
     * character is the octet of its value. Octets that are not well-formed UTF-8 are no {@code atext}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if an argument is null
     */
    public <T> T parse(byte[] text, int from, int to, MailboxValue<T> value, MailboxRefusal<T> refusal) {
        return read(text, from, to, Objects.requireNonNull(value, "value"), Objects.requireNonNull(refusal,
                "refusal"));
    }

    /**
     * This parser with {@code value} and {@code refusal} bound to it, for a caller that reads many texts with the
     * same two functions.
     *
     * @throws NullPointerException if an argument is null
     */
    public <T> MailboxReader<T> reader(MailboxValue<T> value, MailboxRefusal<T> refusal) {
        return new MailboxReader<>(this, value, refusal);
    }

    public boolean allowDotAtomDomain() {
        return allowDotAtomDomain;
    }

    public boolean allowInternationalized() {
        return allowInternationalized;
    }

    /**
     * The least length of a text, in UTF-8 bytes, 0 where the option is not set; empty where
     * {@code allowDotAtomDomain} is not, since each side of the {@code @} then has its own limit.
     */
    public OptionalInt minLength() {
        return allowDotAtomDomain ? OptionalInt.of(minLength) : OptionalInt.empty();
    }

    /** The greatest length of a text, 1,024 UTF-8 bytes where the option is not set; empty as {@link #minLength} is. */
    public OptionalInt maxLength() {
        return allowDotAtomDomain ? OptionalInt.of(maxLength) : OptionalInt.empty();
    }

    @SuppressWarnings("unchecked")
    <T> T read(Object text, int from, int to, Object value, Object refusal) {
        Octets.checkRange(text, from, to);
        if (allowDotAtomDomain) {
            if (Utf8Length.isShorterThan(text, from, to, minLength)) {
                return refuseLength(text, from, to, refusal, Constraint.MIN_LENGTH, minLength);
            }
            if (Utf8Length.isLongerThan(text, from, to, maxLength)) {
                return refuseLength(text, from, to, refusal, Constraint.MAX_LENGTH, maxLength);
            }
        }
        long scanned = scan(text, from, to, allowDotAtomDomain, allowInternationalized);
        if (scanned < 0) {
            return refusal instanceof Answer<?> answer ? (T) answer.answer() : ((MailboxRefusal<T>) refusal).syntax(
                    Octets.of(text), from, to, REASONS[reason(scanned)], (int) scanned);
        }
        return value == Mailbox.NEW ? (T) Mailbox.build(text, from, to, (int) scanned)
                : ((MailboxValue<T>) value).of(Octets.of(text), from, to, (int) scanned);
    }

    @SuppressWarnings("unchecked")
    private static <T> T refuseLength(Object text, int from, int to, Object refusal, Constraint broken, int limit) {
        return refusal instanceof Answer<?> answer ? (T) answer.answer()
                : ((MailboxRefusal<T>) refusal).length(Octets.of(text), from, to, broken, limit);
    }

    static int reason(long refusal) {
        return (int) (refusal >>> 32) & 0x7FFFFFFF;
    }

    /**
     * The index of the {@code @}, or the refusal, its reason above its index, with the sign bit set, so that a
     * negative answer is a refusal. The local part is read from the left up to the {@code @}; a host-name domain is
     * then {@link HostName}'s to judge, and a {@code dot-atom-text} one is read on as the local part is. The caller has
     * judged the range to be within the text.
     */
    static long scan(Object text, int from, int to, boolean dotAtom, boolean internationalized) {
        int at = -1;
        boolean inAtom = false;
        int i = from;
        while (i < to) {
            char c = Octets.at(text, i);
            if (isAtext(c)) {
                inAtom = true;
            } else if (c >= 0x80) {
                int width = internationalized ? nonAscii(text, i, to) : 0;
                if (width == 0) {
                    return refusal(Reason.CHARACTER, i);
                }
                inAtom = true;
                i += width;
                continue;
            } else if (c == '.') {
                if (!inAtom) {
                    return refusal(Reason.EMPTY_ATOM, i);
                }
                inAtom = false;
            } else if (c == '@') {
                if (at >= 0) {
                    return refusal(Reason.SECOND_AT, i);
                }
                if (i == from) {
                    return refusal(Reason.EMPTY_LOCAL_PART, i);
                }
                if (!inAtom) {
                    return refusal(Reason.EMPTY_ATOM, i);
                }
                at = i;
                inAtom = false;
                if (!dotAtom) {
                    break;
                }
            } else {
                return refusal(Reason.CHARACTER, i);
            }
            i++;
        }
        if (at < 0) {
            return refusal(Reason.MISSING_AT, to);
        }
        if (!dotAtom) {
            return hostNameDomain(text, from, to, at, internationalized);
        }
        if (at == to - 1) {
            return refusal(Reason.EMPTY_DOMAIN, to);
        }
        return inAtom ? at : refusal(Reason.EMPTY_ATOM, to);
    }

    /**
     * {@link #scan}'s judgement of a local part read to the {@code @} at {@code at} and the host-name domain after it,
     * apart so that the scan stays small enough for the JIT to inline.
     */
    private static long hostNameDomain(Object text, int from, int to, int at, boolean internationalized) {
        if (octets(text, from, at) > LOCAL_PART_OCTETS) {
            return refusal(Reason.LOCAL_PART_TOO_LONG, -1);
        }
        if (at == to - 1) {
            return refusal(Reason.EMPTY_DOMAIN, to);
        }
        int second = HostName.indexOf(text, '@', at + 1, to);
        if (second >= 0) {
            return refusal(Reason.SECOND_AT, second);
        }
        if (!internationalized) {
            for (int j = at + 1; j < to; j++) {
                if (Octets.at(text, j) >= 0x80) {
                    return refusal(Reason.CHARACTER, j);
                }
            }
        }
        long judged = HostName.judgeAny(text, at + 1, to, null);
        if (judged >= 0) {
            int index = HostName.index(judged);
            return index < 0 ? refusal(Reason.DOMAIN_TOO_LONG, -1) : refusal(Reason.DOMAIN, index);
        }
        return at;
    }

    private static long refusal(Reason reason, int index) {
        return Long.MIN_VALUE | (long) reason.ordinal() << 32 | index & 0xFFFFFFFFL;
    }

    /**
     * The width of RFC 6532's {@code UTF8-non-ascii} character at {@code i}, which is {@code atext} in an
     * internationalized mailbox, or 0 where there is none: a surrogate standing alone, or octets not well-formed.
     */
    private static int nonAscii(Object text, int i, int to) {
        if (text instanceof byte[] octets) {
            int codePoint = Octets.codePoint(octets, i, to);
            return codePoint < 0 ? 0 : Octets.length(codePoint);
        }
        CharSequence sequence = (CharSequence) text;
        char c = sequence.charAt(i);
        if (!Character.isSurrogate(c)) {
            return 1;
        }
        return Character.isHighSurrogate(c) && i + 1 < to && Character.isLowSurrogate(sequence.charAt(i + 1)) ? 2
                : 0;
    }

    /** The UTF-8 octets of {@code [from, to)}, which holds no surrogate standing alone. */
    private static int octets(Object text, int from, int to) {
        if (text instanceof byte[]) {
            return to - from;
        }
        int octets = 0;
        for (int i = from; i < to; i++) {
            char c = Octets.at(text, i);
            octets += c < 0x80 ? 1 : c < 0x800 || Character.isSurrogate(c) ? 2 : 3;
        }
        return octets;
    }

    private static boolean isAtext(char c) {
        return c < 64 ? (ATEXT_LOW >>> c & 1) != 0 : c < 128 && (ATEXT_HIGH >>> c & 1) != 0;
    }

    /** RFC 5322 §3.2.3's {@code atext} among the 64 characters from {@code base}, one bit each. */
    private static long mask(int base) {
        String atext = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!#$%&'*+-/=?^_`{|}~";
        long mask = 0;
        for (int i = 0; i < atext.length(); i++) {
            int c = atext.charAt(i) - base;
            if (c >= 0 && c < 64) {
                mask |= 1L << c;
            }
        }
        return mask;
    }

    /** The options of a {@link MailboxParser}, each off or unset until given; one given twice is the second. */
    public static final class Builder {

        private boolean allowDotAtomDomain;
        private boolean allowInternationalized;
        /** Null where unset: a parser whose domain is a host name takes neither. */
        private Integer minLength;
        private Integer maxLength;

        Builder() {
        }

        /**
         * Whether the domain may be any {@code dot-atom-text}, as RFC 5322 §3.4.1 writes it, where a host name is
         * otherwise required, with no limit of its own on either side; false by default. The whole text is then held to
         * {@code maxLength}.
         */
        public Builder allowDotAtomDomain(boolean allow) {
            allowDotAtomDomain = allow;
            return this;
        }

        /**
         * Whether a mailbox may be internationalized (RFC 6531): {@code atext} also any character beyond US-ASCII,
         * and a host-name domain's labels U-labels as well as A-labels; false by default.
         */
        public Builder allowInternationalized(boolean allow) {
            allowInternationalized = allow;
            return this;
        }

        /**
         * The least length of a text, in UTF-8 bytes; 0, which is none, by default. Only a parser with
         * {@code allowDotAtomDomain} has the option.
         */
        public Builder minLength(int minLength) {
            this.minLength = minLength;
            return this;
        }

        /**
         * The greatest length of a text, in UTF-8 bytes, 1 to 8,192; 1,024 by default. Only a parser with
         * {@code allowDotAtomDomain} has the option.
         */
        public Builder maxLength(int maxLength) {
            this.maxLength = maxLength;
            return this;
        }

        private int minLength() {
            return minLength == null ? 0 : minLength;
        }

        private int maxLength() {
            return maxLength == null ? LengthLimit.MAILBOX : maxLength;
        }

        /**
         * The parser of these options.
         *
         * @throws IllegalArgumentException where {@code minLength} or {@code maxLength} is given and
         *         {@code allowDotAtomDomain} is not true; where {@code minLength} is negative or above {@code maxLength};
         *         or where {@code maxLength} is outside 1 to 8,192
         */
        public MailboxParser build() {
            if (!allowDotAtomDomain && (minLength != null || maxLength != null)) {
                throw new IllegalArgumentException((minLength != null ? "minLength" : "maxLength") + " is set without "
                        + "allowDotAtomDomain, where each side of the '@' has its own limit");
            }
            LengthLimit.check(minLength(), maxLength(), 1, LengthLimit.MAILBOX);
            return new MailboxParser(this);
        }
    }
}
