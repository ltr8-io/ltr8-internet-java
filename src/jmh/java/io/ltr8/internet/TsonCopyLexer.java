package io.ltr8.internet;

import io.ltr8.unicode.identifier.Unicode;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.text.Normalizer;

/**
 * The TSON text lexer of TSON's Java implementation, for the benchmarks only and no part of the library: the shape of
 * {@code tson-compiler/src/main/java/io/ltr8/tson/compiler/lexer/Lexer.java} at commit 0adf74fde of
 * github.com/litterat/ltr8-io-tson-java, which is under the Apache License 2.0. Its cursor (up to two code points of
 * lookahead, decoded from the octets here, with the line, column, offset and last code point kept), its dispatch, its
 * whitespace with the ignorable format controls, its unquoted token ({@code lexUnquoted}, {@code lexSignOrUnquoted},
 * {@code scanUnquotedContinuation} into a {@code StringBuilder}, {@code toString()}, {@code checkNfc} through
 * {@link Normalizer#isNormalized}) and its single-line quoted token ({@code lexSingleLineToken}, its raw
 * {@code StringBuilder}, the escapes decoded after) are kept as they are, over a resident source. The identifier
 * properties are ltr8-unicode-identifier's {@link Unicode#isXidStart} and {@link Unicode#isXidContinue}, the version
 * TSON uses. Left out: the streaming refill, multi-line tokens (none is in the documents), {@code \s} and the braced
 * escape's range checks, the error messages' text and the BOM.
 *
 * <p>Added: the facts of an unquoted token or of a quoted token's content, collected in one of {@link LexFacts}'s
 * forms; whether a quoted token held an escape, which leaves it no facts; and two switches for the cost of
 * {@code checkNfc}: off, and skipped where the token's facts bound it below U+0300, under which every code point is
 * NFC and starts no composition.
 */
final class TsonCopyLexer {

    static final int EOF = 0;
    static final int LBRACE = 1;
    static final int RBRACE = 2;
    static final int LBRACKET = 3;
    static final int RBRACKET = 4;
    static final int COLON = 5;
    static final int COMMA = 6;
    static final int VOID = 7;
    static final int UNQUOTED = 8;
    static final int SINGLE_LINE_STRING = 9;
    static final int MINUS = 10;
    static final int PLUS = 11;
    static final int OTHER = 12;

    private final byte[] bytes;
    private final MemorySegment resident;
    private int bytePosition;
    private int byteLimit;
    private boolean sourceExhausted;
    private int bytesDecoded;

    private final int[] lookaheadCodePoints = new int[4];
    private final int[] lookaheadByteLengths = new int[4];
    private int lookaheadCount;

    private int lastCodePoint = -1;

    private int line;
    private int col;
    private int byteOffset;

    private int tokenStartLine;
    private int tokenStartColumn;
    private int tokenStartByteOffset;
    private String tokenText;

    private final int unquotedFacts;
    private final int quotedFacts;
    private final boolean nfc;
    private final boolean skipNfc;
    final Utf8Array window;
    final LexFacts facts = new LexFacts();
    private final LexFacts.Accumulator accumulator = new LexFacts.Accumulator();
    boolean escaped;

    TsonCopyLexer(byte[] document, int unquotedFacts, int quotedFacts, boolean nfc, boolean skipNfc) {
        this.bytes = null;
        this.resident = MemorySegment.ofArray(document);
        this.window = Input.of(document, 0, 0);
        this.unquotedFacts = unquotedFacts;
        this.quotedFacts = quotedFacts;
        this.nfc = nfc;
        this.skipNfc = skipNfc;
        reset();
    }

    void reset() {
        bytePosition = 0;
        byteLimit = (int) resident.byteSize();
        sourceExhausted = false;
        bytesDecoded = 0;
        lookaheadCount = 0;
        lastCodePoint = -1;
        line = 1;
        col = 1;
        byteOffset = 0;
        tokenText = null;
    }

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

        if (atEnd()) {
            return finish(EOF, "");
        }

        int cp = peekCodePoint();

        if (cp == '"') {
            return lexQuoted();
        }
        if (cp == '_') {
            advance();
            return finish(VOID, "_");
        }
        if (cp == '{') {
            advance();
            return finish(LBRACE, "{");
        }
        if (cp == '}') {
            advance();
            return finish(RBRACE, "}");
        }
        if (cp == '[') {
            advance();
            return finish(LBRACKET, "[");
        }
        if (cp == ']') {
            advance();
            return finish(RBRACKET, "]");
        }
        if (cp == ':') {
            advance();
            return finish(COLON, ":");
        }
        if (cp == ',') {
            advance();
            return finish(COMMA, ",");
        }
        if (cp == '=' || cp == '!' || cp == '.') {
            throw errorAtTokenStart("not in these documents");
        }
        if (cp == '-' || cp == '+') {
            return lexSignOrUnquoted(cp);
        }
        if (isUnquotedStart(cp)) {
            return lexUnquoted();
        }
        throw errorAtTokenStart("unrecognised character");
    }

    // ── Unquoted tokens ──────────────────────────────────────────────────

    private int lexSignOrUnquoted(int signCp) {
        int start = byteOffset;
        if (unquotedFacts == LexFacts.MEASURE) {
            window.window(start, byteLimit);
            advanceMeasured();
        } else {
            advance(); // sign
        }
        int next = peekCodePoint();
        if (next != -1 && isUnquotedContinuation(next)) {
            StringBuilder sb = new StringBuilder();
            sb.appendCodePoint(signCp);
            continuation(sb, start, signCp);
            String text = sb.toString();
            nfc(text);
            return finish(UNQUOTED, text);
        }
        return signCp == '-' ? finish(MINUS, "-") : finish(PLUS, "+");
    }

    private int lexUnquoted() {
        int start = byteOffset;
        StringBuilder sb = new StringBuilder();
        int first;
        if (unquotedFacts == LexFacts.MEASURE) {
            window.window(start, byteLimit);
            first = advanceMeasured();
        } else {
            first = advance();
        }
        sb.appendCodePoint(first);
        continuation(sb, start, first);
        String text = sb.toString();
        nfc(text);
        return finish(UNQUOTED, text);
    }

    /** The token's continuation scanned in the form of {@link #unquotedFacts}, its first code point consumed. */
    private void continuation(StringBuilder sb, int start, int first) {
        switch (unquotedFacts) {
            case LexFacts.MEASURE -> {
                scanUnquotedContinuationMeasured(sb);
                window.end(byteOffset);
            }
            case LexFacts.LOCAL -> scanUnquotedContinuationLocal(sb, first);
            case LexFacts.KEPT -> scanUnquotedContinuationAccumulated(sb, accumulator.reset(), first);
            case LexFacts.FRESH -> scanUnquotedContinuationAccumulated(sb, new LexFacts.Accumulator(), first);
            case LexFacts.RANGE -> {
                scanUnquotedContinuation(sb);
                window.window(start, byteOffset).measureRange();
            }
            default -> scanUnquotedContinuation(sb);
        }
    }

    private void scanUnquotedContinuation(StringBuilder sb) {
        while (!atEnd()) {
            int cp = peekCodePoint();
            if (cp == '.') {
                int next = peekCodePointAt(1);
                if (next == '.') {
                    break;
                }
                sb.appendCodePoint(advance());
                continue;
            }
            if (isUnquotedContinuation(cp)) {
                sb.appendCodePoint(advance());
            } else {
                break;
            }
        }
    }

    /** {@link #scanUnquotedContinuation}, each consumed code point's octets read again through the window. */
    private void scanUnquotedContinuationMeasured(StringBuilder sb) {
        while (!atEnd()) {
            int cp = peekCodePoint();
            if (cp == '.') {
                int next = peekCodePointAt(1);
                if (next == '.') {
                    break;
                }
                sb.appendCodePoint(advanceMeasured());
                continue;
            }
            if (isUnquotedContinuation(cp)) {
                sb.appendCodePoint(advanceMeasured());
            } else {
                break;
            }
        }
    }

    /** {@link #scanUnquotedContinuation}, the facts folded into its locals from the first code point on. */
    private void scanUnquotedContinuationLocal(StringBuilder sb, int first) {
        long classes = TextFacts.classOf(first);
        int count = 1;
        int most = first;
        while (!atEnd()) {
            int cp = peekCodePoint();
            if (cp == '.') {
                int next = peekCodePointAt(1);
                if (next == '.') {
                    break;
                }
            } else if (!isUnquotedContinuation(cp)) {
                break;
            }
            advance();
            classes |= TextFacts.classOf(cp);
            count++;
            most = Math.max(most, cp);
            sb.appendCodePoint(cp);
        }
        facts.set(classes, count, most);
    }

    /** {@link #scanUnquotedContinuation}, folded into {@code into} from the first code point on. */
    private void scanUnquotedContinuationAccumulated(StringBuilder sb, LexFacts.Accumulator into, int first) {
        into.fold(first);
        while (!atEnd()) {
            int cp = peekCodePoint();
            if (cp == '.') {
                int next = peekCodePointAt(1);
                if (next == '.') {
                    break;
                }
            } else if (!isUnquotedContinuation(cp)) {
                break;
            }
            advance();
            into.fold(cp);
            sb.appendCodePoint(cp);
        }
        facts.take(into);
    }

    private void nfc(String text) {
        if (!nfc) {
            return;
        }
        if (skipNfc && (unquotedFacts == LexFacts.RANGE || unquotedFacts == LexFacts.MEASURE ? window.bound()
                : facts.bound) < 0x300) {
            return;
        }
        checkNfc(text);
    }

    private void checkNfc(String text) {
        if (!Normalizer.isNormalized(text, Normalizer.Form.NFC)) {
            throw errorAtTokenStart("an unquoted token is not NFC-normalized");
        }
    }

    static boolean isUnquotedStart(int cp) {
        return Unicode.isXidStart(cp) || isDecimalDigit(cp);
    }

    static boolean isUnquotedContinuation(int cp) {
        return Unicode.isXidContinue(cp) || cp == '-' || cp == '+' || cp == '.';
    }

    private static boolean isDecimalDigit(int cp) {
        return Character.getType(cp) == Character.DECIMAL_DIGIT_NUMBER;
    }

    // ── Quoted tokens ────────────────────────────────────────────────────

    private int lexQuoted() {
        advance(); // opening '"'
        if (peekCodePointAt(0) == '"' && peekCodePointAt(1) == '"') {
            throw errorAtTokenStart("multi-line tokens are not in these documents");
        }
        return switch (quotedFacts) {
            case LexFacts.MEASURE -> lexSingleLineTokenMeasured();
            case LexFacts.LOCAL -> lexSingleLineTokenLocal();
            case LexFacts.KEPT -> lexSingleLineTokenAccumulated(accumulator.reset());
            case LexFacts.FRESH -> lexSingleLineTokenAccumulated(new LexFacts.Accumulator());
            default -> lexSingleLineToken();
        };
    }

    private int lexSingleLineToken() {
        int start = byteOffset;
        StringBuilder raw = new StringBuilder();
        escaped = false;
        while (true) {
            if (atEnd()) {
                throw errorAtTokenStart("unterminated single-line token");
            }
            int cp = peekCodePoint();
            if (cp == '"') {
                if (quotedFacts == LexFacts.RANGE && !escaped) {
                    window.window(start, byteOffset).measureRange();
                }
                advance();
                break;
            }
            if (cp == '\\') {
                escaped = true;
                raw.appendCodePoint(advance());
                if (atEnd()) {
                    throw errorHere("unterminated escape sequence");
                }
                raw.appendCodePoint(advance());
                continue;
            }
            if (cp < 0x20) {
                throw errorHere("a control character is not permitted unescaped in a single-line token");
            }
            if (cp == 0x0085 || cp == 0x2028 || cp == 0x2029) {
                throw errorHere("a line terminator is not permitted unescaped in a single-line token");
            }
            raw.appendCodePoint(advance());
        }
        String text = raw.toString();
        return finish(SINGLE_LINE_STRING, escaped ? decodeAllEscapes(text) : text);
    }

    /** {@link #lexSingleLineToken}, the content's octets read again through the window; an escape voids them. */
    private int lexSingleLineTokenMeasured() {
        StringBuilder raw = new StringBuilder();
        escaped = false;
        window.window(byteOffset, byteLimit);
        while (true) {
            if (atEnd()) {
                throw errorAtTokenStart("unterminated single-line token");
            }
            int cp = peekCodePoint();
            if (cp == '"') {
                window.end(byteOffset);
                advance();
                break;
            }
            if (cp == '\\') {
                escaped = true;
                raw.appendCodePoint(advance());
                if (atEnd()) {
                    throw errorHere("unterminated escape sequence");
                }
                raw.appendCodePoint(advance());
                continue;
            }
            if (cp < 0x20) {
                throw errorHere("a control character is not permitted unescaped in a single-line token");
            }
            if (cp == 0x0085 || cp == 0x2028 || cp == 0x2029) {
                throw errorHere("a line terminator is not permitted unescaped in a single-line token");
            }
            raw.appendCodePoint(advanceMeasured());
        }
        String text = raw.toString();
        return finish(SINGLE_LINE_STRING, escaped ? decodeAllEscapes(text) : text);
    }

    private int lexSingleLineTokenLocal() {
        StringBuilder raw = new StringBuilder();
        escaped = false;
        long classes = 0;
        int count = 0;
        int most = 0;
        while (true) {
            if (atEnd()) {
                throw errorAtTokenStart("unterminated single-line token");
            }
            int cp = peekCodePoint();
            if (cp == '"') {
                advance();
                break;
            }
            if (cp == '\\') {
                escaped = true;
                raw.appendCodePoint(advance());
                if (atEnd()) {
                    throw errorHere("unterminated escape sequence");
                }
                raw.appendCodePoint(advance());
                continue;
            }
            if (cp < 0x20) {
                throw errorHere("a control character is not permitted unescaped in a single-line token");
            }
            if (cp == 0x0085 || cp == 0x2028 || cp == 0x2029) {
                throw errorHere("a line terminator is not permitted unescaped in a single-line token");
            }
            advance();
            classes |= TextFacts.classOf(cp);
            count++;
            most = Math.max(most, cp);
            raw.appendCodePoint(cp);
        }
        if (escaped) {
            facts.unknown();
        } else {
            facts.set(classes, count, most);
        }
        String text = raw.toString();
        return finish(SINGLE_LINE_STRING, escaped ? decodeAllEscapes(text) : text);
    }

    private int lexSingleLineTokenAccumulated(LexFacts.Accumulator into) {
        StringBuilder raw = new StringBuilder();
        escaped = false;
        while (true) {
            if (atEnd()) {
                throw errorAtTokenStart("unterminated single-line token");
            }
            int cp = peekCodePoint();
            if (cp == '"') {
                advance();
                break;
            }
            if (cp == '\\') {
                escaped = true;
                raw.appendCodePoint(advance());
                if (atEnd()) {
                    throw errorHere("unterminated escape sequence");
                }
                raw.appendCodePoint(advance());
                continue;
            }
            if (cp < 0x20) {
                throw errorHere("a control character is not permitted unescaped in a single-line token");
            }
            if (cp == 0x0085 || cp == 0x2028 || cp == 0x2029) {
                throw errorHere("a line terminator is not permitted unescaped in a single-line token");
            }
            advance();
            into.fold(cp);
            raw.appendCodePoint(cp);
        }
        if (escaped) {
            facts.unknown();
        } else {
            facts.take(into);
        }
        String text = raw.toString();
        return finish(SINGLE_LINE_STRING, escaped ? decodeAllEscapes(text) : text);
    }

    /** Lexer's decodeAllEscapes, over the escapes the documents hold. */
    static String decodeAllEscapes(String raw) {
        if (raw.indexOf('\\') < 0) {
            return raw;
        }
        StringBuilder sb = new StringBuilder(raw.length());
        int i = 0;
        while (i < raw.length()) {
            char c = raw.charAt(i);
            if (c != '\\') {
                sb.append(c);
                i++;
                continue;
            }
            char e = raw.charAt(i + 1);
            switch (e) {
                case 'n' -> sb.append('\n');
                case 't' -> sb.append('\t');
                case 'r' -> sb.append('\r');
                case 'u' -> {
                    int close = raw.indexOf('}', i);
                    sb.appendCodePoint(Integer.parseInt(raw, i + 3, close, 16));
                    i = close + 1;
                    continue;
                }
                default -> sb.append(e);
            }
            i += 2;
        }
        return sb.toString();
    }

    // ── Whitespace ───────────────────────────────────────────────────────

    private void skipWhitespace() {
        int precedingCodePoint = lastCodePoint;
        boolean sawHorizontalSpace = false;
        int control = -1;
        while (!atEnd()) {
            int cp = peekCodePoint();
            if (isIgnorableFormatControl(cp)) {
                if (control == -1) {
                    control = cp;
                }
            } else if (Unicode.isPatternWhitespace(cp)) {
                sawHorizontalSpace = true;
            } else {
                break;
            }
            advance();
        }
        if (control != -1 && !sawHorizontalSpace) {
            requireTokenBoundary(precedingCodePoint);
        }
    }

    private void requireTokenBoundary(int precedingCodePoint) {
        int following = peekCodePoint();
        if (!continuesAToken(precedingCodePoint) || !continuesAToken(following)) {
            return;
        }
        if (following == '.' && peekCodePointAt(1) == '.') {
            return;
        }
        throw errorHere("an ignorable format control stands inside a token");
    }

    private static boolean continuesAToken(int cp) {
        return cp != -1 && isUnquotedContinuation(cp);
    }

    private static boolean isIgnorableFormatControl(int cp) {
        return cp == 0x200E || cp == 0x200F;
    }

    // ── Cursor primitives ────────────────────────────────────────────────

    private boolean atEnd() {
        return peekCodePointAt(0) == -1;
    }

    private int peekCodePoint() {
        return peekCodePointAt(0);
    }

    private int peekCodePointAt(int ahead) {
        ensureBuffered(ahead + 1);
        return ahead < lookaheadCount ? lookaheadCodePoints[ahead] : -1;
    }

    private void ensureBuffered(int count) {
        while (lookaheadCount < count && !sourceExhausted) {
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
        ensureBuffered(1);
        int cp = lookaheadCodePoints[0];
        byteOffset += lookaheadByteLengths[0];
        dropBufferedCodePoint();

        if (cp == '\n' || cp == 0x0085 || cp == 0x2028 || cp == 0x2029) {
            line++;
            col = 1;
        } else if (cp == '\r') {
            if (peekCodePointAt(0) != '\n') {
                line++;
                col = 1;
            }
        } else {
            col++;
        }
        lastCodePoint = cp;
        return cp;
    }

    /** {@link #advance}, and the octets of the code point consumed read again through the window's measuring read. */
    private int advanceMeasured() {
        int at = byteOffset;
        ensureBuffered(1);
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

    private int finish(int type, String text) {
        this.tokenText = text;
        return type;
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
