package io.ltr8.internet;

import io.ltr8.unicode.identifier.Unicode;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;

/**
 * {@link TsonCopyLexer}'s token rules walked over the octets with no copy, for the benchmarks only and no part of the
 * library: no lookahead buffer, no {@code StringBuilder} and no {@code String} for a token. An unquoted token, or a
 * quoted token's content, is handed out as a kept window aimed at its range. Each code point is decoded where it is
 * not ASCII, through the port's own decoding, {@link Utf8Array#codePointAt}, and tested by the same predicates; the
 * line and column are kept.
 *
 * <p>Two things cannot be ranges. A quoted token with an escape falls back to a copy, its escapes decoded into a
 * {@code String}, and has no facts. And {@code checkNfc} needs the text as UTF-16: where it runs, the token is decoded
 * into a kept {@code StringBuilder} for {@link Normalizer#isNormalized}, which allocates nothing for the token but
 * reads it a second time. Where the facts bound the token below U+0300 it does not run.
 */
final class TsonWindowLexer {

    private final byte[] octets;
    private final int limit;
    private int i;
    private int line;
    private int col;

    private int tokenStartLine;
    private int tokenStartColumn;
    private int tokenStartByteOffset;
    /** The text of a quoted token with an escape, the one token copied; null for a token the window holds. */
    private String tokenText;
    private final StringBuilder nfcScratch = new StringBuilder();

    private final int unquotedFacts;
    private final int quotedFacts;
    private final boolean nfc;
    private final boolean skipNfc;
    final Utf8Array window;
    final LexFacts facts = new LexFacts();
    private final LexFacts.Accumulator accumulator = new LexFacts.Accumulator();
    boolean escaped;

    TsonWindowLexer(byte[] document, int unquotedFacts, int quotedFacts, boolean nfc, boolean skipNfc) {
        this.octets = document;
        this.limit = document.length;
        this.window = Input.of(document, 0, 0);
        this.unquotedFacts = unquotedFacts;
        this.quotedFacts = quotedFacts;
        this.nfc = nfc;
        this.skipNfc = skipNfc;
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
        while (nextToken() != TsonCopyLexer.EOF) {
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

    /** The code point at {@code at}, ASCII read as it is; a refusal where the octets there are not UTF-8. */
    private int codePoint(int at) {
        int b = octets[at] & 0xFF;
        if (b < 0x80) {
            return b;
        }
        int cp = Utf8Array.codePointAt(octets, at, limit);
        if (cp < 0) {
            throw errorHere("not UTF-8");
        }
        return cp;
    }

    /** The octets of the code point at {@code at}. */
    private int length(int at) {
        return 1 + Math.max(0, Utf8Array.continuations(octets[at] & 0xFF));
    }

    int nextToken() {
        skipWhitespace();
        tokenStartLine = line;
        tokenStartColumn = col;
        tokenStartByteOffset = i;
        tokenText = null;

        if (i >= limit) {
            return TsonCopyLexer.EOF;
        }

        int cp = codePoint(i);

        if (cp == '"') {
            return lexQuoted();
        }
        if (cp == '_') {
            return single(TsonCopyLexer.VOID);
        }
        if (cp == '{') {
            return single(TsonCopyLexer.LBRACE);
        }
        if (cp == '}') {
            return single(TsonCopyLexer.RBRACE);
        }
        if (cp == '[') {
            return single(TsonCopyLexer.LBRACKET);
        }
        if (cp == ']') {
            return single(TsonCopyLexer.RBRACKET);
        }
        if (cp == ':') {
            return single(TsonCopyLexer.COLON);
        }
        if (cp == ',') {
            return single(TsonCopyLexer.COMMA);
        }
        if (cp == '=' || cp == '!' || cp == '.') {
            throw errorAtTokenStart("not in these documents");
        }
        if (cp == '-' || cp == '+') {
            return lexSignOrUnquoted(cp);
        }
        if (TsonCopyLexer.isUnquotedStart(cp)) {
            return lexUnquoted(cp);
        }
        throw errorAtTokenStart("unrecognised character");
    }

    private int single(int type) {
        i++;
        col++;
        return type;
    }

    // ── Unquoted tokens ──────────────────────────────────────────────────

    private int lexSignOrUnquoted(int signCp) {
        int start = i;
        if (i + 1 < limit && TsonCopyLexer.isUnquotedContinuation(codePoint(i + 1))) {
            return unquoted(start, signCp);
        }
        i++;
        col++;
        return signCp == '-' ? TsonCopyLexer.MINUS : TsonCopyLexer.PLUS;
    }

    private int lexUnquoted(int first) {
        return unquoted(i, first);
    }

    /** The unquoted token from {@code start}, whose first code point is {@code first}, walked in its facts' form. */
    private int unquoted(int start, int first) {
        switch (unquotedFacts) {
            case LexFacts.MEASURE -> {
                window.window(start, limit);
                walkUnquotedMeasured();
                window.end(i);
            }
            case LexFacts.LOCAL -> {
                walkUnquotedLocal(first);
                window.window(start, i);
            }
            case LexFacts.KEPT -> {
                walkUnquotedAccumulated(accumulator.reset(), first);
                window.window(start, i);
            }
            case LexFacts.FRESH -> {
                walkUnquotedAccumulated(new LexFacts.Accumulator(), first);
                window.window(start, i);
            }
            case LexFacts.RANGE -> {
                walkUnquoted();
                window.window(start, i).measureRange();
            }
            default -> {
                walkUnquoted();
                window.window(start, i);
            }
        }
        nfc(start, i);
        return TsonCopyLexer.UNQUOTED;
    }

    /** The first code point and the continuation after it, stopping before a {@code ..} run; {@link #i} at the end. */
    private void walkUnquoted() {
        i += length(i);
        col++;
        while (i < limit) {
            int cp = codePoint(i);
            if (cp == '.') {
                if (i + 1 < limit && octets[i + 1] == '.') {
                    break;
                }
            } else if (!TsonCopyLexer.isUnquotedContinuation(cp)) {
                break;
            }
            // No continuation is a line terminator: the column alone moves.
            i += length(i);
            col++;
        }
    }

    private void walkUnquotedMeasured() {
        int next = i + length(i);
        for (; i < next; i++) {
            window.measure(i);
        }
        col++;
        while (i < limit) {
            int cp = codePoint(i);
            if (cp == '.') {
                if (i + 1 < limit && octets[i + 1] == '.') {
                    break;
                }
            } else if (!TsonCopyLexer.isUnquotedContinuation(cp)) {
                break;
            }
            next = i + length(i);
            for (; i < next; i++) {
                window.measure(i);
            }
            col++;
        }
    }

    private void walkUnquotedLocal(int first) {
        long classes = TextFacts.classOf(first);
        int count = 1;
        int most = first;
        i += length(i);
        col++;
        while (i < limit) {
            int cp = codePoint(i);
            if (cp == '.') {
                if (i + 1 < limit && octets[i + 1] == '.') {
                    break;
                }
            } else if (!TsonCopyLexer.isUnquotedContinuation(cp)) {
                break;
            }
            classes |= TextFacts.classOf(cp);
            count++;
            most = Math.max(most, cp);
            i += length(i);
            col++;
        }
        facts.set(classes, count, most);
    }

    private void walkUnquotedAccumulated(LexFacts.Accumulator into, int first) {
        into.fold(first);
        i += length(i);
        col++;
        while (i < limit) {
            int cp = codePoint(i);
            if (cp == '.') {
                if (i + 1 < limit && octets[i + 1] == '.') {
                    break;
                }
            } else if (!TsonCopyLexer.isUnquotedContinuation(cp)) {
                break;
            }
            into.fold(cp);
            i += length(i);
            col++;
        }
        facts.take(into);
    }

    /** checkNfc over the range, decoded into a kept scratch; skipped where the facts bound it below U+0300. */
    private void nfc(int from, int to) {
        if (!nfc) {
            return;
        }
        if (skipNfc && (unquotedFacts == LexFacts.RANGE || unquotedFacts == LexFacts.MEASURE ? window.bound()
                : facts.bound) < 0x300) {
            return;
        }
        nfcScratch.setLength(0);
        for (int k = from; k < to; k += length(k)) {
            nfcScratch.appendCodePoint(codePoint(k));
        }
        if (!Normalizer.isNormalized(nfcScratch, Normalizer.Form.NFC)) {
            throw errorAtTokenStart("an unquoted token is not NFC-normalized");
        }
    }

    // ── Quoted tokens ────────────────────────────────────────────────────

    private int lexQuoted() {
        i++;
        col++;
        if (i + 1 < limit && octets[i] == '"' && octets[i + 1] == '"') {
            throw errorAtTokenStart("multi-line tokens are not in these documents");
        }
        int start = i;
        int end;
        switch (quotedFacts) {
            case LexFacts.MEASURE -> {
                window.window(start, limit);
                end = walkQuotedMeasured();
                window.end(end);
            }
            case LexFacts.LOCAL -> end = walkQuotedLocal();
            case LexFacts.KEPT -> end = walkQuotedAccumulated(accumulator.reset());
            case LexFacts.FRESH -> end = walkQuotedAccumulated(new LexFacts.Accumulator());
            default -> {
                end = walkQuoted();
                if (!escaped) {
                    window.window(start, end);
                    if (quotedFacts == LexFacts.RANGE) {
                        window.measureRange();
                    }
                }
            }
        }
        if (escaped) {
            tokenText = TsonCopyLexer.decodeAllEscapes(new String(octets, start, end - start, StandardCharsets.UTF_8));
        } else if (quotedFacts >= LexFacts.LOCAL) {
            window.window(start, end);
        }
        return TsonCopyLexer.SINGLE_LINE_STRING;
    }

    /** The content's end; {@link #i} past the closing quote. */
    private int walkQuoted() {
        escaped = false;
        while (true) {
            if (i >= limit) {
                throw errorAtTokenStart("unterminated single-line token");
            }
            int cp = codePoint(i);
            if (cp == '"') {
                col++;
                return i++;
            }
            if (cp == '\\') {
                escaped = true;
                i++;
                col++;
                if (i >= limit) {
                    throw errorHere("unterminated escape sequence");
                }
                codePoint(i);
                i += length(i);
                col++;
                continue;
            }
            refuseInQuoted(cp);
            i += length(i);
            col++;
        }
    }

    private int walkQuotedMeasured() {
        escaped = false;
        while (true) {
            if (i >= limit) {
                throw errorAtTokenStart("unterminated single-line token");
            }
            int cp = codePoint(i);
            if (cp == '"') {
                col++;
                return i++;
            }
            if (cp == '\\') {
                escaped = true;
                i++;
                col++;
                if (i >= limit) {
                    throw errorHere("unterminated escape sequence");
                }
                codePoint(i);
                i += length(i);
                col++;
                continue;
            }
            refuseInQuoted(cp);
            int next = i + length(i);
            for (; i < next; i++) {
                window.measure(i);
            }
            col++;
        }
    }

    private int walkQuotedLocal() {
        escaped = false;
        long classes = 0;
        int count = 0;
        int most = 0;
        while (true) {
            if (i >= limit) {
                throw errorAtTokenStart("unterminated single-line token");
            }
            int cp = codePoint(i);
            if (cp == '"') {
                col++;
                if (escaped) {
                    facts.unknown();
                } else {
                    facts.set(classes, count, most);
                }
                return i++;
            }
            if (cp == '\\') {
                escaped = true;
                i++;
                col++;
                if (i >= limit) {
                    throw errorHere("unterminated escape sequence");
                }
                codePoint(i);
                i += length(i);
                col++;
                continue;
            }
            refuseInQuoted(cp);
            classes |= TextFacts.classOf(cp);
            count++;
            most = Math.max(most, cp);
            i += length(i);
            col++;
        }
    }

    private int walkQuotedAccumulated(LexFacts.Accumulator into) {
        escaped = false;
        while (true) {
            if (i >= limit) {
                throw errorAtTokenStart("unterminated single-line token");
            }
            int cp = codePoint(i);
            if (cp == '"') {
                col++;
                if (escaped) {
                    facts.unknown();
                } else {
                    facts.take(into);
                }
                return i++;
            }
            if (cp == '\\') {
                escaped = true;
                i++;
                col++;
                if (i >= limit) {
                    throw errorHere("unterminated escape sequence");
                }
                codePoint(i);
                i += length(i);
                col++;
                continue;
            }
            refuseInQuoted(cp);
            into.fold(cp);
            i += length(i);
            col++;
        }
    }

    private void refuseInQuoted(int cp) {
        if (cp < 0x20) {
            throw errorHere("a control character is not permitted unescaped in a single-line token");
        }
        if (cp == 0x0085 || cp == 0x2028 || cp == 0x2029) {
            throw errorHere("a line terminator is not permitted unescaped in a single-line token");
        }
    }

    // ── Whitespace ───────────────────────────────────────────────────────

    private void skipWhitespace() {
        int whitespaceStart = i;
        boolean sawHorizontalSpace = false;
        int control = -1;
        while (i < limit) {
            int cp = codePoint(i);
            if (cp == 0x200E || cp == 0x200F) {
                if (control == -1) {
                    control = cp;
                }
            } else if (Unicode.isPatternWhitespace(cp)) {
                sawHorizontalSpace = true;
            } else {
                break;
            }
            i += length(i);
            if (cp == '\n' || cp == 0x0085 || cp == 0x2028 || cp == 0x2029) {
                line++;
                col = 1;
            } else if (cp == '\r') {
                if (i >= limit || octets[i] != '\n') {
                    line++;
                    col = 1;
                }
            } else {
                col++;
            }
        }
        if (control != -1 && !sawHorizontalSpace && whitespaceStart > 0 && i < limit) {
            int before = whitespaceStart - 1;
            while (before > 0 && (octets[before] & 0xC0) == 0x80) {
                before--;
            }
            int following = codePoint(i);
            if (TsonCopyLexer.isUnquotedContinuation(codePoint(before))
                    && TsonCopyLexer.isUnquotedContinuation(following)
                    && !(following == '.' && i + 1 < limit && octets[i + 1] == '.')) {
                throw errorHere("an ignorable format control stands inside a token");
            }
        }
    }

    private IllegalStateException errorAtTokenStart(String message) {
        return new IllegalStateException(message + " at " + tokenStartLine + ":" + tokenStartColumn);
    }

    private IllegalStateException errorHere(String message) {
        return new IllegalStateException(message + " at " + line + ":" + col);
    }
}
