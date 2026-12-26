package io.ltr8.internet;

import io.ltr8.internet.MacAddressSyntaxException.Reason;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;

/**
 * The EUI-48 and EUI-64 text forms, as pure text-to-octets functions: six or eight pairs of hex digits, the first
 * the first octet. RFC 9542 §1.1 writes each octet as two hexadecimal digits and separates successive octets by a
 * hyphen, for both widths; {@code :} is read in its place, though the RFC does not write it. The text keeps one
 * separator throughout, the two being alternatives rather than a character class, so a mixed spelling
 * ({@code AA-BB:CC-DD:EE-FF}) is not an address. A text of one width is not an address of the other.
 *
 * <p>{@link MacAddressFormat} reads and writes them, one width a format: {@link MacAddressFormat#STANDARD} is
 * EUI-48's, and {@link MacAddressFormat#builder()} makes EUI-64's. A read answers the octets, the octets as a number,
 * the text as given, or what the caller's {@link MacAddressValue} makes of the number, and a refusal is what the
 * format's {@link MacAddressFormat.ReadRefusal} answers. A write appends RFC 9542 §1.1's notation to a
 * {@link StringBuilder}, or writes it into a {@code byte[]}.
 *
 * <p>A format's text is any {@link CharSequence}, read in place: copied only to build a refusal, and taken whole or as
 * a range {@code [from, to)}, or a range of octets in a {@code byte[]}. It must not change during a call, and nothing
 * retains it after the call returns.
 */
public final class MacAddress {

    private static final long ACCEPTED = -1L;

    /** Read once: {@code values()} copies the array on every call. */
    private static final Reason[] REASONS = Reason.values();

    static final int EUI48_OCTETS = 6;

    static final int EUI64_OCTETS = 8;

    private static final byte[] HEX = "0123456789ABCDEF".getBytes(StandardCharsets.US_ASCII);

    /** The value of each hexadecimal digit of ASCII, by its code; -1 for every other character. */
    private static final byte[] NIBBLES = new byte[128];

    static {
        Arrays.fill(NIBBLES, (byte) -1);
        for (int digit = 0; digit < 16; digit++) {
            NIBBLES[Character.forDigit(digit, 16)] = (byte) digit;
            NIBBLES[Character.toUpperCase(Character.forDigit(digit, 16))] = (byte) digit;
        }
    }

    static final MacAddressValue<byte[]> EUI48 = address -> Networks.octets(0, address, EUI48_OCTETS);
    static final MacAddressValue<byte[]> EUI64 = address -> Networks.octets(0, address, EUI64_OCTETS);
    private static final MacAddressValue<Optional<byte[]>> PRESENT_EUI48 = address -> Optional.of(EUI48.of(address));
    private static final MacAddressValue<Optional<byte[]>> PRESENT_EUI64 = address -> Optional.of(EUI64.of(address));
    static final MacAddressValue<Boolean> ADMITTED = address -> Boolean.TRUE;

    private MacAddress() {
    }

    /** A builder of a parser of EUI-48 addresses, which makes the six octets and throws a refusal. */
    static MacAddressParser.Builder<byte[]> eui48Parser() {
        return new MacAddressParser.Builder<>(EUI48_OCTETS, EUI48, MacAddressRefusal.throwing());
    }

    /** A builder of a parser of EUI-64 addresses, as {@link #eui48Parser()} makes one of EUI-48 addresses. */
    static MacAddressParser.Builder<byte[]> eui64Parser() {
        return new MacAddressParser.Builder<>(EUI64_OCTETS, EUI64, MacAddressRefusal.throwing());
    }

    /**
     * Writes the address {@code address} of {@code octets} octets into {@code destination} from {@code offset}, as
     * uppercase hex digits with {@code -} between octets.
     *
     * @return the index after the last octet written
     * @throws IndexOutOfBoundsException if {@code destination} has too little room from {@code offset}, before anything
     *         is written
     * @throws NullPointerException if {@code destination} is null
     */
    static int write(long address, int octets, byte[] destination, int offset) {
        Objects.checkFromIndexSize(offset, MacAddressSyntaxException.length(octets),
                Objects.requireNonNull(destination, "destination").length);
        int at = offset;
        for (int shift = (octets - 1) * 8; shift >= 0; shift -= 8) {
            if (at > offset) {
                destination[at++] = '-';
            }
            destination[at++] = HEX[(int) (address >>> shift + 4) & 0xF];
            destination[at++] = HEX[(int) (address >>> shift) & 0xF];
        }
        return at;
    }

    /**
     * The read behind every form, of a {@link CharSequence} or a {@code byte[]}. A quiet read and the tests pass an
     * {@link Answer}, which builds no refusal, so that they catch nothing.
     *
     * <p>The form is read first, and only admits: its length, one separator throughout, then the digits through a
     * table of ASCII's hexadecimal digits. Anything it does not take goes to {@link #scan}, which alone says why.
     */
    static <T> T read(Object text, int from, int to, int octets, MacAddressValue<T> value,
            MacAddressRefusal<T> refusal) {
        Octets.checkRange(text, from, to);
        if (to - from == MacAddressSyntaxException.length(octets)) {
            char separator = Octets.at(text, from + 2);
            int digits = separator == ':' || separator == '-' ? 0 : -1;
            long address = 0;
            for (int i = from; i < to && digits >= 0; i += 3) {
                if (i > from && Octets.at(text, i - 1) != separator) {
                    digits = -1;
                }
                int high = nibble(Octets.at(text, i));
                int low = nibble(Octets.at(text, i + 1));
                digits |= high | low;
                address = address << 8 | high << 4 | low;
            }
            if (digits >= 0) {
                return value.of(address);
            }
        }
        if (refusal instanceof Answer<T> answer) {
            return answer.answer();
        }
        CharSequence sequence = Octets.of(text);
        long refused = scan(sequence, from, to, octets);
        if (refused == ACCEPTED) {
            throw new IllegalStateException("the read refused an address its scan accepts");
        }
        return refusal.syntax(sequence, from, to, octets * 8, REASONS[(int) (refused >>> 32)],
                (int) refused);
    }

    /** The digit's value, or -1: past U+007F, {@code 0x7F - c} is negative and its sign fills every bit. */
    static int nibble(char c) {
        return NIBBLES[c & 0x7F] | (0x7F - c) >> 31;
    }

    /**
     * {@link #ACCEPTED}, or the refusal packed as {@code reason << 32 | index}: the one judge of why a text is refused,
     * and the reading {@link #read} is proved against. Each character up to the form's length is judged before the
     * length, so that a refusal names the same index in every port, whose strings count a character outside ASCII in
     * units of their own.
     */
    static long scan(CharSequence text, int from, int to, int octetCount) {
        int length = MacAddressSyntaxException.length(octetCount);
        int end = to - from > length ? from + length : to;
        char separator = 0;
        for (int i = from; i < end; i++) {
            char c = Octets.at(text, i);
            int at = i - from;
            if (at % 3 == 2) {
                if (at == 2 ? c != ':' && c != '-' : c != separator) {
                    return refusal(Reason.SEPARATOR, i);
                }
                separator = c;
                continue;
            }
            if (hexDigit(c) < 0) {
                return refusal(Reason.DIGIT, i);
            }
        }
        return to - from == length ? ACCEPTED : refusal(Reason.LENGTH, end);
    }

    /** The reason of a refusal {@link #scan} packs. */
    static Reason reason(long refused) {
        return REASONS[(int) (refused >>> 32)];
    }

    /** The uppercase hexadecimal digit of {@code nibble}, 0 to 15, as a write of an address writes it. */
    static char hexDigit(int nibble) {
        return (char) HEX[nibble];
    }

    private static long refusal(Reason reason, int index) {
        return (long) reason.ordinal() << 32 | index;
    }

    /** {@link Character#digit} is not used: it takes the digits of every script, a fullwidth one among them. */
    private static int hexDigit(char c) {
        if (c >= '0' && c <= '9') {
            return c - '0';
        }
        if (c >= 'a' && c <= 'f') {
            return c - 'a' + 10;
        }
        if (c >= 'A' && c <= 'F') {
            return c - 'A' + 10;
        }
        return -1;
    }
}
