package io.ltr8.internet;

import io.ltr8.number.NumberGrammar;
import java.nio.charset.StandardCharsets;

/**
 * {@link JsonCopyLexer}'s token rules walked over the octets with no copy, for the benchmarks only and no part of the
 * library: no lookahead buffer, no {@code StringBuilder} and no {@code String}. A string's or a number's content is
 * handed out as a kept window aimed at its range. The line and column are kept as the copying lexer keeps them, and
 * UTF-8 is checked as it checks it, through the port's own decoding, {@link Utf8Array#codePointAt}.
 *
 * <p>A string with an escape is not a range of the document: for one, the lexer falls back to a copy, decoding its
 * escapes into a {@code String} as the copying lexer does, and collects no facts. The documents' share of such strings
 * is stated with the results.
 */
final class JsonWindowLexer {

    private final byte[] octets;
    private final int limit;
    private final AsciiView view;
    private int i;
    private int line;
    private int col;

    private int tokenStartLine;
    private int tokenStartColumn;
    private int tokenStartByteOffset;
    /** The text of a string with an escape, the one token copied; null for a token the window holds. */
    private String tokenText;
    private final StringBuilder scratch = new StringBuilder();

    private final int stringFacts;
    private final int numberFacts;
    final Utf8Array window;
    final LexFacts facts = new LexFacts();
    private final LexFacts.Accumulator accumulator = new LexFacts.Accumulator();
    boolean escaped;

    JsonWindowLexer(byte[] document, int stringFacts, int numberFacts) {
        this.octets = document;
        this.limit = document.length;
        this.view = new AsciiView(document);
        this.window = Input.of(document, 0, 0);
        this.stringFacts = stringFacts;
        this.numberFacts = numberFacts;
        reset();
    }

    void reset() {
        i = 0;
        line = 1;
        col = 1;
        tokenText = null;
    }

    int lexAll() {
        reset();
        int tokens = 0;
        while (nextToken() != JsonCopyLexer.EOF) {
            tokens++;
        }
        return tokens;
    }

    String text() {
        return tokenText;
    }

    int startByteOffset() {
        return tokenStartByteOffset;
    }

    int endByteOffset() {
        return i;
    }

    int nextToken() {
        skipWhitespace();

        tokenStartLine = line;
        tokenStartColumn = col;
        tokenStartByteOffset = i;
        tokenText = null;

        if (i >= limit) {
            return JsonCopyLexer.EOF;
        }
        int b = octets[i] & 0xFF;
        return switch (b) {
            case '{' -> single(JsonCopyLexer.BEGIN_OBJECT);
            case '}' -> single(JsonCopyLexer.END_OBJECT);
            case '[' -> single(JsonCopyLexer.BEGIN_ARRAY);
            case ']' -> single(JsonCopyLexer.END_ARRAY);
            case ':' -> single(JsonCopyLexer.NAME_SEPARATOR);
            case ',' -> single(JsonCopyLexer.VALUE_SEPARATOR);
            case '"' -> string();
            case 't' -> literal(JsonCopyLexer.TRUE, "true");
            case 'f' -> literal(JsonCopyLexer.FALSE, "false");
            case 'n' -> literal(JsonCopyLexer.NULL, "null");
            default -> {
                if (b == '-' || (b >= '0' && b <= '9')) {
                    yield number();
                }
                throw errorHere("not the start of any JSON value");
            }
        };
    }

    private void skipWhitespace() {
        while (i < limit) {
            int b = octets[i];
            if (b == ' ' || b == '\t') {
                i++;
                col++;
            } else if (b == '\n') {
                i++;
                line++;
                col = 1;
            } else if (b == '\r') {
                i++;
                if (i >= limit || octets[i] != '\n') {
                    line++;
                    col = 1;
                }
            } else {
                return;
            }
        }
    }

    // ── Strings ──────────────────────────────────────────────────────────

    private int string() {
        i++;
        col++;
        int start = i;
        int end;
        switch (stringFacts) {
            case LexFacts.MEASURE -> {
                window.window(start, limit);
                end = walkStringMeasured();
                window.end(end);
            }
            case LexFacts.LOCAL -> end = walkStringLocal();
            case LexFacts.KEPT -> end = walkStringAccumulated(accumulator.reset());
            case LexFacts.FRESH -> end = walkStringAccumulated(new LexFacts.Accumulator());
            default -> {
                end = walkString();
                if (!escaped) {
                    window.window(start, end);
                    if (stringFacts == LexFacts.RANGE) {
                        window.measureRange();
                    }
                }
            }
        }
        if (escaped) {
            tokenText = unescape(start, end);
        } else if (stringFacts >= LexFacts.LOCAL) {
            window.window(start, end);
        }
        return JsonCopyLexer.STRING;
    }

    /** The content's end; {@link #i} past the closing quote. */
    private int walkString() {
        escaped = false;
        while (true) {
            if (i >= limit) {
                throw errorAtTokenStart("the document ends inside a string");
            }
            int b = octets[i] & 0xFF;
            if (b == '"') {
                col++;
                return i++;
            }
            if (b == '\\') {
                escaped = true;
                i++;
                col++;
                skipEscape();
                continue;
            }
            if (b < 0x20) {
                throw errorHere("a control character must be escaped inside a string");
            }
            if (b < 0x80) {
                i++;
                col++;
                continue;
            }
            if (Utf8Array.codePointAt(octets, i, limit) < 0) {
                throw errorHere("not UTF-8");
            }
            i += 1 + Utf8Array.continuations(b);
            col++;
        }
    }

    /** {@link #walkString}, each octet of the content's code points read again through the window's measuring read. */
    private int walkStringMeasured() {
        escaped = false;
        while (true) {
            if (i >= limit) {
                throw errorAtTokenStart("the document ends inside a string");
            }
            int b = octets[i] & 0xFF;
            if (b == '"') {
                col++;
                return i++;
            }
            if (b == '\\') {
                escaped = true;
                i++;
                col++;
                skipEscape();
                continue;
            }
            if (b < 0x20) {
                throw errorHere("a control character must be escaped inside a string");
            }
            if (b < 0x80) {
                window.measure(i);
                i++;
                col++;
                continue;
            }
            if (Utf8Array.codePointAt(octets, i, limit) < 0) {
                throw errorHere("not UTF-8");
            }
            int next = i + 1 + Utf8Array.continuations(b);
            for (; i < next; i++) {
                window.measure(i);
            }
            col++;
        }
    }

    /** {@link #walkString}, the facts folded into its locals and set at the end. */
    private int walkStringLocal() {
        escaped = false;
        long classes = 0;
        int count = 0;
        int most = 0;
        while (true) {
            if (i >= limit) {
                throw errorAtTokenStart("the document ends inside a string");
            }
            int b = octets[i] & 0xFF;
            if (b == '"') {
                col++;
                if (escaped) {
                    facts.unknown();
                } else {
                    facts.set(classes, count, most);
                }
                return i++;
            }
            if (b == '\\') {
                escaped = true;
                i++;
                col++;
                skipEscape();
                continue;
            }
            if (b < 0x20) {
                throw errorHere("a control character must be escaped inside a string");
            }
            if (b < 0x80) {
                classes |= TextFacts.classOf(b);
                count++;
                most = Math.max(most, b);
                i++;
                col++;
                continue;
            }
            int cp = Utf8Array.codePointAt(octets, i, limit);
            if (cp < 0) {
                throw errorHere("not UTF-8");
            }
            classes |= TextFacts.NON_ASCII;
            count++;
            most = Math.max(most, cp);
            i += 1 + Utf8Array.continuations(b);
            col++;
        }
    }

    /** {@link #walkString}, folded into {@code into}. */
    private int walkStringAccumulated(LexFacts.Accumulator into) {
        escaped = false;
        while (true) {
            if (i >= limit) {
                throw errorAtTokenStart("the document ends inside a string");
            }
            int b = octets[i] & 0xFF;
            if (b == '"') {
                col++;
                if (escaped) {
                    facts.unknown();
                } else {
                    facts.take(into);
                }
                return i++;
            }
            if (b == '\\') {
                escaped = true;
                i++;
                col++;
                skipEscape();
                continue;
            }
            if (b < 0x20) {
                throw errorHere("a control character must be escaped inside a string");
            }
            if (b < 0x80) {
                into.fold(b);
                i++;
                col++;
                continue;
            }
            int cp = Utf8Array.codePointAt(octets, i, limit);
            if (cp < 0) {
                throw errorHere("not UTF-8");
            }
            into.fold(cp);
            i += 1 + Utf8Array.continuations(b);
            col++;
        }
    }

    /** An escape, the backslash consumed: checked as the copying lexer checks it, and stepped over. */
    private void skipEscape() {
        if (i >= limit) {
            throw errorAtTokenStart("the document ends inside a string");
        }
        int b = octets[i];
        switch (b) {
            case '"', '\\', '/', 'b', 'f', 'n', 'r', 't' -> {
                i++;
                col++;
            }
            case 'u' -> {
                i++;
                col++;
                int first = hex4();
                if (Character.isLowSurrogate((char) first)) {
                    throw errorHere("a low surrogate with no high surrogate before it");
                }
                if (Character.isHighSurrogate((char) first)) {
                    if (i + 1 >= limit || octets[i] != '\\' || octets[i + 1] != 'u') {
                        throw errorHere("a high surrogate with no \\u escape after it");
                    }
                    i += 2;
                    col += 2;
                    if (!Character.isLowSurrogate((char) hex4())) {
                        throw errorHere("a high surrogate not followed by a low surrogate");
                    }
                }
            }
            default -> throw errorHere("not a JSON escape character");
        }
    }

    private int hex4() {
        int value = 0;
        for (int k = 0; k < 4; k++) {
            int digit = i < limit ? Character.digit(octets[i], 16) : -1;
            if (digit < 0) {
                throw errorHere("a \\u escape takes four hexadecimal digits");
            }
            i++;
            col++;
            value = (value << 4) | digit;
        }
        return value;
    }

    /** The value of a string with an escape: the fallback copy. */
    private String unescape(int from, int to) {
        String raw = new String(octets, from, to - from, StandardCharsets.UTF_8);
        scratch.setLength(0);
        for (int k = 0; k < raw.length(); k++) {
            char c = raw.charAt(k);
            if (c != '\\') {
                scratch.append(c);
                continue;
            }
            char e = raw.charAt(++k);
            switch (e) {
                case 'b' -> scratch.append('\b');
                case 'f' -> scratch.append('\f');
                case 'n' -> scratch.append('\n');
                case 'r' -> scratch.append('\r');
                case 't' -> scratch.append('\t');
                case 'u' -> {
                    scratch.append((char) Integer.parseInt(raw, k + 1, k + 5, 16));
                    k += 4;
                }
                default -> scratch.append(e);
            }
        }
        return scratch.toString();
    }

    // ── Numbers ──────────────────────────────────────────────────────────

    private int number() {
        int start = i;
        int form = numberFacts;
        int run;
        switch (form) {
            case LexFacts.MEASURE -> {
                window.window(start, limit);
                run = runMeasured(start);
            }
            case LexFacts.LOCAL -> run = runLocal(start);
            case LexFacts.KEPT -> run = runAccumulated(start, accumulator.reset());
            case LexFacts.FRESH -> run = runAccumulated(start, new LexFacts.Accumulator());
            default -> run = run(start);
        }
        view.aim(start, run);
        int result = NumberGrammar.JSON.scan(view, 0, run - start);
        int end = result < 0 ? ~result : result;
        if (result < 0) {
            throw errorHere("a number lacks a digit");
        }
        i = start + end;
        col += end;
        if (i < limit && octets[i] >= '0' && octets[i] <= '9') {
            throw errorHere("a number's integer part is a single '0' or starts with a nonzero digit");
        }
        switch (form) {
            case LexFacts.MEASURE -> window.end(i);
            case LexFacts.RANGE -> window.window(start, i).measureRange();
            case LexFacts.LOCAL, LexFacts.KEPT, LexFacts.FRESH -> {
                if (run != i) {
                    facts.unknown();
                }
                window.window(start, i);
            }
            default -> window.window(start, i);
        }
        return JsonCopyLexer.NUMBER;
    }

    /** The end of the run of number characters from {@code start}. */
    private int run(int start) {
        int j = start;
        while (j < limit && isNumberCharacter(octets[j])) {
            j++;
        }
        return j;
    }

    private int runMeasured(int start) {
        int j = start;
        while (j < limit && isNumberCharacter(octets[j])) {
            window.measure(j);
            j++;
        }
        return j;
    }

    private int runLocal(int start) {
        int j = start;
        long classes = 0;
        int most = 0;
        while (j < limit) {
            int b = octets[j];
            if (!isNumberCharacter(b)) {
                break;
            }
            classes |= TextFacts.classOf(b);
            most = Math.max(most, b);
            j++;
        }
        facts.set(classes, j - start, most);
        return j;
    }

    private int runAccumulated(int start, LexFacts.Accumulator into) {
        int j = start;
        while (j < limit) {
            int b = octets[j];
            if (!isNumberCharacter(b)) {
                break;
            }
            into.fold(b);
            j++;
        }
        facts.take(into);
        return j;
    }

    private static boolean isNumberCharacter(int c) {
        return (c >= '0' && c <= '9') || c == '-' || c == '.' || c == 'e' || c == 'E' || c == '+';
    }

    // ── Literal names and single characters ──────────────────────────────

    private int literal(int type, String spelling) {
        for (int k = 0; k < spelling.length(); k++) {
            if (i >= limit || octets[i] != spelling.charAt(k)) {
                throw errorAtTokenStart("not a JSON literal");
            }
            i++;
            col++;
        }
        return type;
    }

    private int single(int type) {
        i++;
        col++;
        return type;
    }

    private IllegalStateException errorAtTokenStart(String message) {
        return new IllegalStateException(message + " at " + tokenStartLine + ":" + tokenStartColumn);
    }

    private IllegalStateException errorHere(String message) {
        return new IllegalStateException(message + " at " + line + ":" + col);
    }

    /** ASCII octets read as characters, kept and re-aimed: a number's characters for the grammar, with no copy. */
    static final class AsciiView implements CharSequence {

        private final byte[] octets;
        private int from;
        private int to;

        AsciiView(byte[] octets) {
            this.octets = octets;
        }

        void aim(int from, int to) {
            this.from = from;
            this.to = to;
        }

        @Override
        public int length() {
            return to - from;
        }

        @Override
        public char charAt(int index) {
            return (char) (octets[from + index] & 0xFF);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            throw new UnsupportedOperationException();
        }

        @Override
        public String toString() {
            return new String(octets, from, to - from, StandardCharsets.ISO_8859_1);
        }
    }
}
