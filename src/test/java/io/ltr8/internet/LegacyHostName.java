package io.ltr8.internet;

import io.ltr8.unicode.identifier.Unicode;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * {@link HostName#parse} and {@link Host#parse} written to throw at each rule rather than answer a refusal as a value:
 * the oracle {@link HostEquivalenceTest} holds the judgement to.
 */
final class LegacyHostName {

    /** A pattern's {@code .} is a character, where the judgement finds the third one's index itself. */
    private static final Pattern RESERVED_HYPHENS = Pattern.compile("..--.*", Pattern.DOTALL);

    private LegacyHostName() {
    }

    /** A name read: its two forms and whether it is internationalized. */
    record Name(String unicode, String ascii, boolean idn) {
    }

    /** A refusal, its message the library's exception's {@code detail()}. */
    static final class Refused extends RuntimeException {

        private static final long serialVersionUID = 1L;

        Refused(String detail) {
            super(detail);
        }
    }

    /** The host name {@code text} spells, in any spelling of it. */
    static Name parse(String text) {
        if (text.isEmpty()) {
            throw new Refused("is empty, and a host name has at least one label");
        }
        if (text.indexOf('%') >= 0) {
            throw new Refused("is percent-encoded, which is URI syntax rather than a host name -- "
                    + "write the characters themselves");
        }
        if (text.endsWith(".")) {
            throw new Refused("ends with a dot, and a host name carries no trailing dot -- write it without the dot");
        }
        List<String> unicodeLabels = new ArrayList<>(4);
        List<String> asciiLabels = new ArrayList<>(4);
        boolean idn = false;
        int start = 0;
        for (int number = 1; ; number++) {
            int dot = text.indexOf('.', start);
            String written = text.substring(start, dot < 0 ? text.length() : dot);
            if (written.isEmpty()) {
                throw new Refused("has an empty label -- two dots together, or a leading dot");
            }
            String label = asciiLowercase(written);
            long characters = label.codePoints().count();
            if (characters > 63 || characters > 59 && !isAscii(label)) {
                throw new Refused(tooLong(number));
            }
            if (isAscii(label)) {
                if (label.startsWith("xn--")) {
                    String uLabel = Idna.decodePunycode(label.substring(4)).orElse(null);
                    if (uLabel == null || isAscii(uLabel)) {
                        throw new Refused("has label " + number + ", which begins 'xn--' and is not an A-label: "
                                + "its rest does not decode to an internationalized label");
                    }
                    String problem = uLabelProblem(uLabel);
                    if (problem != null) {
                        throw new Refused("has label " + number + ", an A-label whose U-label " + problem);
                    }
                    String reencoded = Idna.encodePunycode(uLabel).orElse(null);
                    if (reencoded == null || !reencoded.equals(label.substring(4))) {
                        throw new Refused("has label " + number + ", which is not the A-label of its own U-label");
                    }
                    unicodeLabels.add(uLabel);
                    idn = true;
                } else {
                    String problem = ldhProblem(label);
                    if (problem != null) {
                        throw new Refused("has label " + number + ", which " + problem);
                    }
                    unicodeLabels.add(label);
                }
                asciiLabels.add(label);
            } else {
                String problem = uLabelProblem(label);
                if (problem != null) {
                    throw new Refused("has label " + number + ", which " + problem);
                }
                String encoded = Idna.encodePunycode(label).orElse(null);
                if (encoded == null) {
                    throw new Refused(tooLong(number));
                }
                unicodeLabels.add(label);
                asciiLabels.add("xn--" + encoded);
                idn = true;
            }
            String asciiLabel = asciiLabels.getLast();
            if (asciiLabel.length() > 63) {
                throw new Refused("has label " + number + ", which is " + asciiLabel.length()
                        + " octets as an A-label, and a label is at most 63");
            }
            if (dot < 0) {
                break;
            }
            start = dot + 1;
        }
        String last = unicodeLabels.getLast();
        if (Character.getType(last.codePointAt(0)) == Character.DECIMAL_DIGIT_NUMBER) {
            throw new Refused("ends in a label beginning with a digit, and a host name's last label "
                    + "begins with a letter -- a dotted-quad is an IPv4 address, not a host name");
        }
        if (idn && unicodeLabels.stream().anyMatch(Idna::hasRightToLeft)) {
            for (int number = 1; number <= unicodeLabels.size(); number++) {
                var violation = Idna.bidiViolation(unicodeLabels.get(number - 1));
                if (violation.isPresent()) {
                    throw new Refused("holds right-to-left text, and its label " + number + " breaks the Bidi rule: "
                            + violation.get().message());
                }
            }
        }
        String ascii = String.join(".", asciiLabels);
        if (ascii.length() > 253) {
            throw new Refused("is " + ascii.length() + " octets as A-labels, and a host name is at "
                    + "most 253");
        }
        return new Name(idn ? String.join(".", unicodeLabels) : ascii, ascii, idn);
    }

    /** The host {@code text} names: a bracketed or bare IPv6 address, a dotted-quad, or a host name. */
    static Object parseHost(String text) {
        if (text.startsWith("[") || text.indexOf(':') >= 0) {
            String inner = text.startsWith("[") && text.endsWith("]") ? text.substring(1, text.length() - 1) : text;
            if (inner.indexOf('%') >= 0) {
                throw new Refused("carries a zone identifier, which is local to one machine and not "
                        + "part of a host");
            }
            Optional<Inet6Address> address = text.startsWith("[") && !text.endsWith("]") ? Optional.empty()
                    : InternetAddress.tryParseIpv6(inner);
            if (address.isEmpty()) {
                throw new Refused("is not an IPv6 address, and a host holding ':' or '[' must be one");
            }
            return address.get();
        }
        Optional<Inet4Address> address = InternetAddress.tryParseIpv4(text);
        if (address.isPresent()) {
            return address.get();
        }
        if (isDottedDigits(text)) {
            throw new Refused("is not an IPv4 address, and a host name's last label begins with a "
                    + "letter");
        }
        return parse(text);
    }

    /** RFC 1123 §2.1 over a lowercase ASCII label that is not an A-label: why it is not one, or null. */
    private static String ldhProblem(String label) {
        for (int i = 0; i < label.length(); i++) {
            char c = label.charAt(i);
            if (!((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '-')) {
                return "holds a character other than a letter, a digit and a hyphen, which a label is made of";
            }
        }
        if (label.charAt(0) == '-' || label.charAt(label.length() - 1) == '-') {
            return "begins or ends with a hyphen";
        }
        if (label.length() >= 4 && label.charAt(2) == '-' && label.charAt(3) == '-') {
            return "has hyphens in its third and fourth places, which are reserved for A-labels (RFC 5890 \u00A72.3.1)";
        }
        return null;
    }

    /** RFC 5891 §5.4's U-label checks over an ASCII-folded label: why it is not one, or null. */
    private static String uLabelProblem(String label) {
        if (!Unicode.nfc(label).equals(label)) {
            return "is not in Normalization Form C";
        }
        if (RESERVED_HYPHENS.matcher(label).matches()) {
            return "has hyphens in its third and fourth places (RFC 5891 \u00A74.2.3.1)";
        }
        if (label.charAt(0) == '-' || label.charAt(label.length() - 1) == '-') {
            return "begins or ends with a hyphen";
        }
        int firstType = Character.getType(label.codePointAt(0));
        if (firstType == Character.NON_SPACING_MARK || firstType == Character.COMBINING_SPACING_MARK
                || firstType == Character.ENCLOSING_MARK) {
            return "begins with a combining mark (RFC 5891 \u00A74.2.3.2)";
        }
        Idna.Violation violation = Idna.characterViolation(label).orElse(null);
        if (violation == null) {
            return null;
        }
        int cp = label.codePointAt(violation.index());
        return switch (violation.rule()) {
            case CHARACTER_OUT_OF_CONTEXT -> "holds a character where RFC 5892's contextual rule for it does not hold";
            case UNASSIGNED_CHARACTER -> "holds a character not assigned in Unicode %s, this processor's version"
                    .formatted(Unicode.runtime().version());
            case DISALLOWED_CHARACTER -> !Character.toString(cp).toLowerCase(Locale.ROOT).equals(Character.toString(cp))
                    ? "holds an uppercase character, and a host name has no uppercase beyond ASCII -- write it in "
                            + "lowercase"
                    : "holds a character IDNA2008 does not permit in a host name (RFC 5892)";
            default -> throw new IllegalStateException("a character violation with the rule " + violation.rule());
        };
    }

    private static String tooLong(int number) {
        return "has label " + number + ", which is more than 63 octets as an A-label, and a label is at most 63";
    }

    private static String asciiLowercase(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 'A' && c <= 'Z') {
                char[] chars = text.toCharArray();
                for (int j = i; j < chars.length; j++) {
                    if (chars[j] >= 'A' && chars[j] <= 'Z') {
                        chars[j] += 'a' - 'A';
                    }
                }
                return new String(chars);
            }
        }
        return text;
    }

    private static boolean isAscii(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) >= 0x80) {
                return false;
            }
        }
        return true;
    }
    private static boolean isDottedDigits(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!(c == '.' || (c >= '0' && c <= '9'))) {
                return false;
            }
        }
        return !text.isEmpty();
    }
}
