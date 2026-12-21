package io.ltr8.internet;

import io.ltr8.number.NumberGrammar;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;

/**
 * The JSON lexer of TSON's Java implementation, for the benchmarks only and no part of the library: the shape of
 * {@code tson-json/src/main/java/io/ltr8/tson/json/lexer/JsonLexer.java} at commit 0adf74fde of
 * github.com/litterat/ltr8-io-tson-java, which is under the Apache License 2.0. Its cursor (one code point of
 * lookahead, decoded from the octets here, with the line, column and offset kept), its dispatch, its string scan into
 * a {@code StringBuilder} with {@code toString()}, and its number scan with {@link NumberGrammar#JSON} are kept as they
 * are, over a resident source. Left out: the streaming refill, the text of the error messages and the BOM.
 *
 * <p>Added: the facts of a string's or a number's content, collected in one of {@link LexFacts}'s forms, and a field
 * saying whether the string just scanned held an escape. A string with an escape has no facts: its value is not its
 * range.
 */
final class JsonCopyLexer {

    static final int EOF = 0;
    static final int BEGIN_OBJECT = 1;
    static final int END_OBJECT = 2;
    static final int BEGIN_ARRAY = 3;
    static final int END_ARRAY = 4;
    static final int NAME_SEPARATOR = 5;
    static final int VALUE_SEPARATOR = 6;
    static final int STRING = 7;
    static final int NUMBER = 8;
    static final int TRUE = 9;
    static final int FALSE = 10;
    static final int NULL = 11;

    private final byte[] bytes;
    private final MemorySegment resident;
    private int bytePosition;
    private int byteLimit;
    private boolean sourceExhausted;
    private int bytesDecoded;

    private final int[] lookaheadCodePoints = new int[1];
    private final int[] lookaheadByteLengths = new int[1];
    private int lookaheadCount;

    private int line;
    private int col;
    private int byteOffset;

    private int tokenStartLine;
    private int tokenStartColumn;
    private int tokenStartByteOffset;
    private String tokenText = "";

    private final StringBuilder scratch = new StringBuilder();

    private final int stringFacts;
    private final int numberFacts;
    final Utf8Array window;
    final LexFacts facts = new LexFacts();
    private final LexFacts.Accumulator accumulator = new LexFacts.Accumulator();
    boolean escaped;

    JsonCopyLexer(byte[] document, int stringFacts, int numberFacts) {
        this.bytes = null;
        this.resident = MemorySegment.ofArray(document);
        this.window = Input.of(document, 0, 0);
        this.stringFacts = stringFacts;
        this.numberFacts = numberFacts;
        reset();
    }

    void reset() {
        bytePosition = 0;
        byteLimit = (int) resident.byteSize();
        sourceExhausted = false;
        bytesDecoded = 0;
        lookaheadCount = 0;
        line = 1;
        col = 1;
        byteOffset = 0;
        tokenText = "";
    }

    /** Every token of the document, counted. */
    int lexAll() {
        reset();
        int tokens = 0;
        while (nextToken() != EOF) {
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
        return byteOffset;
    }

    int nextToken() {
        skipWhitespace();

        tokenStartLine = line;
        tokenStartColumn = col;
        tokenStartByteOffset = byteOffset;

        int cp = peekCodePoint();
        if (cp == -1) {
            return finish(EOF, "");
        }

        return switch (cp) {
            case '{' -> single(BEGIN_OBJECT, "{");
            case '}' -> single(END_OBJECT, "}");
            case '[' -> single(BEGIN_ARRAY, "[");
            case ']' -> single(END_ARRAY, "]");
            case ':' -> single(NAME_SEPARATOR, ":");
            case ',' -> single(VALUE_SEPARATOR, ",");
            case '"' -> finish(STRING, string());
            case 't' -> literal(TRUE, "true");
            case 'f' -> literal(FALSE, "false");
            case 'n' -> literal(NULL, "null");
            default -> {
                if (cp == '-' || (cp >= '0' && cp <= '9')) {
                    yield finish(NUMBER, scanNumber());
                }
                throw errorHere("not the start of any JSON value");
            }
        };
    }

    private void skipWhitespace() {
        while (true) {
            int cp = peekCodePoint();
            if (cp == ' ' || cp == '\t' || cp == '\n' || cp == '\r') {
                advance();
            } else {
                return;
            }
        }
    }

    // ── Strings ──────────────────────────────────────────────────────────

    private String string() {
        return switch (stringFacts) {
            case LexFacts.MEASURE -> scanStringMeasured();
            case LexFacts.LOCAL -> scanStringLocal();
            case LexFacts.KEPT -> scanStringAccumulated(accumulator.reset());
            case LexFacts.FRESH -> scanStringAccumulated(new LexFacts.Accumulator());
            case LexFacts.RANGE -> {
                String text = scanString();
                if (!escaped) {
                    window.window(tokenStartByteOffset + 1, byteOffset - 1).measureRange();
                }
                yield text;
            }
            default -> scanString();
        };
    }

    /** JsonLexer's scanString, with {@link #escaped} kept. */
    private String scanString() {
        advance(); // the opening quote
        scratch.setLength(0);
        escaped = false;
        while (true) {
            int cp = peekCodePoint();
            if (cp == -1) {
                throw errorAtTokenStart("the document ends inside a string");
            }
            if (cp == '"') {
                advance();
                return scratch.toString();
            }
            if (cp == '\\') {
                escaped = true;
                advance();
                scanEscape();
                continue;
            }
            if (cp < 0x20) {
                throw errorHere("a control character must be escaped inside a string");
            }
            advance();
            scratch.appendCodePoint(cp);
        }
    }

    /**
     * {@link #scanString}, each octet of the content's code points read again through the window as it is consumed.
     * An escape's octets are not: the next measure is out of turn, and the window's facts void themselves.
     */
    private String scanStringMeasured() {
        advance();
        scratch.setLength(0);
        escaped = false;
        window.window(byteOffset, byteLimit);
        while (true) {
            int cp = peekCodePoint();
            if (cp == -1) {
                throw errorAtTokenStart("the document ends inside a string");
            }
            if (cp == '"') {
                window.end(byteOffset);
                advance();
                return scratch.toString();
            }
            if (cp == '\\') {
                escaped = true;
                advance();
                scanEscape();
                continue;
            }
            if (cp < 0x20) {
                throw errorHere("a control character must be escaped inside a string");
            }
            advanceMeasured();
            scratch.appendCodePoint(cp);
        }
    }

    /** {@link #scanString}, the facts folded into its locals from the code point it holds, and set at the end. */
    private String scanStringLocal() {
        advance();
        scratch.setLength(0);
        escaped = false;
        long classes = 0;
        int count = 0;
        int most = 0;
        while (true) {
            int cp = peekCodePoint();
            if (cp == -1) {
                throw errorAtTokenStart("the document ends inside a string");
            }
            if (cp == '"') {
                advance();
                if (escaped) {
                    facts.unknown();
                } else {
                    facts.set(classes, count, most);
                }
                return scratch.toString();
            }
            if (cp == '\\') {
                escaped = true;
                advance();
                scanEscape();
                continue;
            }
            if (cp < 0x20) {
                throw errorHere("a control character must be escaped inside a string");
            }
            advance();
            classes |= TextFacts.classOf(cp);
            count++;
            most = Math.max(most, cp);
            scratch.appendCodePoint(cp);
        }
    }

    /** {@link #scanString}, the facts folded into {@code facts} and taken from it at the end. */
    private String scanStringAccumulated(LexFacts.Accumulator into) {
        advance();
        scratch.setLength(0);
        escaped = false;
        while (true) {
            int cp = peekCodePoint();
            if (cp == -1) {
                throw errorAtTokenStart("the document ends inside a string");
            }
            if (cp == '"') {
                advance();
                if (escaped) {
                    facts.unknown();
                } else {
                    facts.take(into);
                }
                return scratch.toString();
            }
            if (cp == '\\') {
                escaped = true;
                advance();
                scanEscape();
                continue;
            }
            if (cp < 0x20) {
                throw errorHere("a control character must be escaped inside a string");
            }
            advance();
            into.fold(cp);
            scratch.appendCodePoint(cp);
        }
    }

    private void scanEscape() {
        int cp = peekCodePoint();
        if (cp == -1) {
            throw errorAtTokenStart("the document ends inside a string");
        }
        switch (cp) {
            case '"', '\\', '/' -> {
                advance();
                scratch.append((char) cp);
            }
            case 'b' -> escaped('\b');
            case 'f' -> escaped('\f');
            case 'n' -> escaped('\n');
            case 'r' -> escaped('\r');
            case 't' -> escaped('\t');
            case 'u' -> {
                advance();
                scanUnicodeEscape();
            }
            default -> throw errorHere("not a JSON escape character");
        }
    }

    private void escaped(char denoted) {
        advance();
        scratch.append(denoted);
    }

    private void scanUnicodeEscape() {
        int first = hex4();
        if (Character.isLowSurrogate((char) first)) {
            throw errorHere("a low surrogate with no high surrogate before it");
        }
        if (!Character.isHighSurrogate((char) first)) {
            scratch.append((char) first);
            return;
        }
        if (peekCodePoint() != '\\') {
            throw errorHere("a high surrogate with no escape after it");
        }
        advance();
        if (peekCodePoint() != 'u') {
            throw errorHere("a high surrogate and the escape after it is not \\u");
        }
        advance();
        int second = hex4();
        if (!Character.isLowSurrogate((char) second)) {
            throw errorHere("a high surrogate not followed by a low surrogate");
        }
        scratch.appendCodePoint(Character.toCodePoint((char) first, (char) second));
    }

    private int hex4() {
        int value = 0;
        for (int i = 0; i < 4; i++) {
            int cp = peekCodePoint();
            int digit = Character.digit(cp, 16);
            if (cp == -1 || digit < 0) {
                throw errorHere("a \\u escape takes four hexadecimal digits");
            }
            advance();
            value = (value << 4) | digit;
        }
        return value;
    }

    // ── Numbers ──────────────────────────────────────────────────────────

    /** JsonLexer's scanNumber, with the facts of the number's characters collected in {@link #numberFacts}' form. */
    private String scanNumber() {
        int start = byteOffset;
        int form = numberFacts;
        LexFacts.Accumulator into = form == LexFacts.KEPT ? accumulator.reset()
                : form == LexFacts.FRESH ? new LexFacts.Accumulator() : null;
        if (form == LexFacts.MEASURE) {
            window.window(start, byteLimit);
        }
        scratch.setLength(0);
        int consumed = 0;
        int result;
        boolean blockEnded;
        do {
            skipNumberCharacters(scratch.length() - consumed);
            consumed = scratch.length();
            blockEnded = isNumberCharacter(peekCodePoint()) && copy(form, into);
            result = NumberGrammar.JSON.scan(scratch, 0, scratch.length());
        } while (blockEnded && (result < 0 ? ~result : result) == scratch.length());

        int end = result < 0 ? ~result : result;
        skipNumberCharacters(end - consumed);
        int next = peekCodePoint();
        if (result < 0) {
            throw errorHere("a number lacks a digit");
        }
        if (next >= '0' && next <= '9') {
            throw errorHere("a number's integer part is a single '0' or starts with a nonzero digit");
        }
        // A number's characters are ASCII, one octet each, so its count is its length; a run copied past its end has
        // facts of more than the number, and is unknown.
        switch (form) {
            case LexFacts.MEASURE -> window.end(start + end);
            case LexFacts.RANGE -> window.window(start, start + end).measureRange();
            case LexFacts.LOCAL -> {
                if (scratch.length() == end) {
                    facts.set(numberClasses, end, numberMost);
                } else {
                    facts.unknown();
                }
            }
            case LexFacts.KEPT, LexFacts.FRESH -> {
                if (into.count == end) {
                    facts.take(into);
                } else {
                    facts.unknown();
                }
            }
            default -> { }
        }
        scratch.setLength(end);
        return scratch.toString();
    }

    private boolean copy(int form, LexFacts.Accumulator into) {
        return switch (form) {
            case LexFacts.MEASURE -> copyNumberCharactersMeasured();
            case LexFacts.LOCAL -> copyNumberCharactersLocal();
            case LexFacts.KEPT, LexFacts.FRESH -> copyNumberCharactersAccumulated(into);
            default -> copyNumberCharacters();
        };
    }

    private static boolean isNumberCharacter(int c) {
        return (c >= '0' && c <= '9') || c == '-' || c == '.' || c == 'e' || c == 'E' || c == '+';
    }

    private boolean copyNumberCharacters() {
        scratch.append((char) lookaheadCodePoints[0]);
        MemorySegment segment = resident;
        if (segment != null) {
            for (int at = bytePosition; at < byteLimit; at++) {
                byte b = segment.get(ValueLayout.JAVA_BYTE, at);
                if (!isNumberCharacter(b)) {
                    return false;
                }
                scratch.append((char) b);
            }
            return false;
        }
        for (int at = bytePosition; at < byteLimit; at++) {
            byte b = bytes[at];
            if (!isNumberCharacter(b)) {
                return false;
            }
            scratch.append((char) b);
        }
        return true;
    }

    /** {@link #copyNumberCharacters}, each number character's octet read again through the window's measuring read. */
    private boolean copyNumberCharactersMeasured() {
        window.measure(byteOffset);
        scratch.append((char) lookaheadCodePoints[0]);
        MemorySegment segment = resident;
        for (int at = bytePosition; at < byteLimit; at++) {
            byte b = segment.get(ValueLayout.JAVA_BYTE, at);
            if (!isNumberCharacter(b)) {
                return false;
            }
            window.measure(at);
            scratch.append((char) b);
        }
        return false;
    }

    private long numberClasses;
    private int numberMost;

    /** {@link #copyNumberCharacters}, the classes and the greatest folded into its locals and set once. */
    private boolean copyNumberCharactersLocal() {
        int first = lookaheadCodePoints[0];
        long classes = TextFacts.classOf(first);
        int most = first;
        scratch.append((char) first);
        MemorySegment segment = resident;
        int at = bytePosition;
        for (; at < byteLimit; at++) {
            byte b = segment.get(ValueLayout.JAVA_BYTE, at);
            if (!isNumberCharacter(b)) {
                break;
            }
            classes |= TextFacts.classOf(b);
            most = Math.max(most, b);
            scratch.append((char) b);
        }
        numberClasses = classes;
        numberMost = most;
        return false;
    }

    /** {@link #copyNumberCharacters}, folded into {@code into}. */
    private boolean copyNumberCharactersAccumulated(LexFacts.Accumulator into) {
        int first = lookaheadCodePoints[0];
        into.fold(first);
        scratch.append((char) first);
        MemorySegment segment = resident;
        for (int at = bytePosition; at < byteLimit; at++) {
            byte b = segment.get(ValueLayout.JAVA_BYTE, at);
            if (!isNumberCharacter(b)) {
                return false;
            }
            into.fold(b);
            scratch.append((char) b);
        }
        return false;
    }

    private void skipNumberCharacters(int count) {
        if (count == 0) {
            return;
        }
        lookaheadCount = 0;
        bytePosition += count - 1;
        bytesDecoded += count - 1;
        byteOffset += count;
        col += count;
    }

    // ── Literal names and single characters ──────────────────────────────

    private int literal(int type, String spelling) {
        for (int i = 0; i < spelling.length(); i++) {
            if (peekCodePoint() != spelling.charAt(i)) {
                throw errorAtTokenStart("not a JSON literal");
            }
            advance();
        }
        return finish(type, spelling);
    }

    private int single(int type, String spelling) {
        advance();
        return finish(type, spelling);
    }

    private int finish(int type, String text) {
        this.tokenText = text;
        return type;
    }

    // ── The cursor ───────────────────────────────────────────────────────

    private int peekCodePoint() {
        ensureBuffered();
        return lookaheadCount > 0 ? lookaheadCodePoints[0] : -1;
    }

    private void ensureBuffered() {
        while (lookaheadCount < 1 && !sourceExhausted) {
            int start = bytesDecoded;
            int cp = decodeCodePoint();
            if (cp == -1) {
                sourceExhausted = true;
            } else {
                lookaheadCodePoints[lookaheadCount] = cp;
                lookaheadByteLengths[lookaheadCount] = bytesDecoded - start;
                lookaheadCount++;
            }
        }
    }

    private void dropBufferedCodePoint() {
        lookaheadCount--;
        for (int i = 0; i < lookaheadCount; i++) {
            lookaheadCodePoints[i] = lookaheadCodePoints[i + 1];
            lookaheadByteLengths[i] = lookaheadByteLengths[i + 1];
        }
    }

    private int advance() {
        ensureBuffered();
        int cp = lookaheadCodePoints[0];
        byteOffset += lookaheadByteLengths[0];
        dropBufferedCodePoint();

        if (cp == '\n') {
            line++;
            col = 1;
        } else if (cp == '\r') {
            if (peekCodePoint() != '\n') {
                line++;
                col = 1;
            }
        } else {
            col++;
        }
        return cp;
    }

    /** {@link #advance}, and the octets of the code point consumed read again through the window's measuring read. */
    private int advanceMeasured() {
        int at = byteOffset;
        ensureBuffered();
        int length = lookaheadByteLengths[0];
        int cp = advance();
        for (int k = 0; k < length; k++) {
            window.measure(at + k);
        }
        return cp;
    }

    private int decodeCodePoint() {
        int sequenceStart = bytesDecoded;
        int first = nextByte();
        if (first < 0) {
            return -1;
        }
        if (first < 0x80) {
            return first;
        }

        int continuations;
        int codePoint;
        if ((first & 0xE0) == 0xC0) {
            continuations = 1;
            codePoint = first & 0x1F;
        } else if ((first & 0xF0) == 0xE0) {
            continuations = 2;
            codePoint = first & 0x0F;
        } else if ((first & 0xF8) == 0xF0) {
            continuations = 3;
            codePoint = first & 0x07;
        } else {
            throw malformed(sequenceStart, "not a valid first byte of a UTF-8 sequence");
        }

        for (int i = 0; i < continuations; i++) {
            int next = nextByte();
            if (next < 0) {
                throw malformed(sequenceStart, "the document ends in the middle of a UTF-8 sequence");
            }
            if ((next & 0xC0) != 0x80) {
                throw malformed(sequenceStart, "not a UTF-8 continuation byte");
            }
            codePoint = (codePoint << 6) | (next & 0x3F);
        }

        int shortestForm = switch (continuations) {
            case 1 -> 0x80;
            case 2 -> 0x800;
            default -> 0x10000;
        };
        if (codePoint < shortestForm) {
            throw malformed(sequenceStart, "not the shortest form");
        }
        if (codePoint >= 0xD800 && codePoint <= 0xDFFF) {
            throw malformed(sequenceStart, "a surrogate code point");
        }
        if (codePoint > 0x10FFFF) {
            throw malformed(sequenceStart, "beyond the last Unicode code point");
        }
        return codePoint;
    }

    private int nextByte() {
        if (bytePosition >= byteLimit && !fillBytes()) {
            return -1;
        }
        bytesDecoded++;
        return resident != null
                ? resident.get(ValueLayout.JAVA_BYTE, bytePosition++) & 0xFF
                : bytes[bytePosition++] & 0xFF;
    }

    /** A resident source has nothing to refill. */
    private boolean fillBytes() {
        return false;
    }

    private IllegalStateException malformed(int sequenceStart, String detail) {
        return new IllegalStateException("not UTF-8 at " + sequenceStart + ": " + detail);
    }

    private IllegalStateException errorAtTokenStart(String message) {
        return new IllegalStateException(message + " at " + tokenStartLine + ":" + tokenStartColumn);
    }

    private IllegalStateException errorHere(String message) {
        return new IllegalStateException(message + " at " + line + ":" + col);
    }
}
