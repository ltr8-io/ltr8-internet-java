package io.ltr8.internet;

/**
 * The references every benchmark reads, by name, so that each benchmark makes its own copy of one into a field of its
 * state: a constant would let the JIT fold what it reads. Every one is read under the IRI grammar.
 */
final class IriInputs {

    /** The names the benchmarks take as a parameter. */
    static final String SHORT = "short";
    static final String LONG = "long";
    static final String NON_ASCII = "nonAscii";
    static final String PERCENT = "percent";
    static final String REFUSED_LATE = "refusedLate";

    private IriInputs() {
    }

    static String text(String name) {
        return switch (name) {
            // 31 characters, a registered name of 11, which is also tried as an IPv4 address.
            case SHORT -> "https://example.com/a/b?q=1#top";
            case LONG -> longReference('x');
            // Two-, three- and four-octet characters in the path and the query.
            case NON_ASCII -> "https://example.org/café/日本語/😀/résumé"
                    + "?q=üße&k=値🎉&m=журнал#s";
            case PERCENT -> "https://example.com/a%20b/%E2%82%AC/c%2Fd/%F0%9F%98%80?x=%41%42&y=%7E%7e#f%20g";
            // The long reference with its last character one no component admits: refused after every other is read.
            case REFUSED_LATE -> longReference('^');
            default -> throw new IllegalArgumentException(name);
        };
    }

    /** A reference of some 500 characters with a userinfo, a port, a deep path and a query, ending in {@code last}. */
    private static String longReference(char last) {
        StringBuilder text = new StringBuilder("https://user.name:secret@www.example.com:8443");
        for (int i = 0; i < 24; i++) {
            text.append("/segment-").append(i).append("_a.b~c");
        }
        text.append('?');
        for (int i = 0; i < 16; i++) {
            text.append(i == 0 ? "" : "&").append("key").append(i).append("=value-").append(i);
        }
        return text.append("#section-").append(last).toString();
    }
}
