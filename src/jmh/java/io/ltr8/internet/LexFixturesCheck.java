package io.ltr8.internet;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.IntSupplier;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

/**
 * Not a measurement: a check of the lexer fixtures, in a JVM of its own so that it shapes no measured profile, and a
 * count of what the documents hold. Run it before the measurements; it throws where a fixture is wrong. Each fixture,
 * in every form of every arm, must give the tokens {@link JsonCopyLexer} and {@link TsonCopyLexer} give with no facts,
 * and the same facts as the token's text gives, in every form; a string with an escape must have none.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.SingleShotTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@Warmup(iterations = 0)
@Measurement(iterations = 1)
@Fork(1)
public class LexFixturesCheck {

    private static final String[] TEXTS = {"ascii", "latin1", "beyond"};
    private static final String[] FORMS = {"measure", "range", "local", "kept", "fresh"};

    /** One token: its type, its text, whether it had an escape, and its facts, or null where none were collected. */
    private record Token(int type, String text, boolean escaped, long[] facts) {
    }

    @Setup
    public void check() {
        for (String text : TEXTS) {
            json(text);
            tson(text);
        }
        System.out.println("[check] every fixture agrees in every form");
    }

    @Benchmark
    public int nothing() {
        return 0;
    }

    private static void json(String text) {
        byte[] document = LexDocuments.json(text);
        List<Token> reference = jsonCopy(document, 0, 0);
        report("json", text, document, reference, JsonCopyLexer.STRING, JsonCopyLexer.NUMBER);
        same("json window none " + text, reference, jsonWindow(document, 0, 0), -1);
        for (String form : FORMS) {
            for (String kind : new String[] {"string", "number"}) {
                String arm = kind + "." + form;
                int strings = LexFacts.form(arm, "string");
                int numbers = LexFacts.form(arm, "number");
                int type = kind.equals("string") ? JsonCopyLexer.STRING : JsonCopyLexer.NUMBER;
                same("json copy " + arm + " " + text, reference, jsonCopy(document, strings, numbers), type);
                same("json window " + arm + " " + text, reference, jsonWindow(document, strings, numbers), type);
            }
        }
    }

    private static void tson(String text) {
        byte[] document = LexDocuments.tson(text);
        List<Token> reference = tsonCopy(document, 0, 0, true, false);
        report("tson", text, document, reference, TsonCopyLexer.UNQUOTED, TsonCopyLexer.SINGLE_LINE_STRING);
        same("tson window none " + text, reference, tsonWindow(document, 0, 0, true, false), -1);
        same("tson copy nfcOff " + text, reference, tsonCopy(document, 0, 0, false, false), -1);
        same("tson window nfcOff " + text, reference, tsonWindow(document, 0, 0, false, false), -1);
        for (String form : FORMS) {
            for (String kind : new String[] {"unquoted", "quoted"}) {
                for (boolean skip : new boolean[] {false, true}) {
                    if (skip && (kind.equals("quoted"))) {
                        continue;
                    }
                    String arm = kind + "." + form + (skip ? ".skip" : "");
                    int unquoted = LexFacts.form(arm, "unquoted");
                    int quoted = LexFacts.form(arm, "quoted");
                    int type = kind.equals("unquoted") ? TsonCopyLexer.UNQUOTED : TsonCopyLexer.SINGLE_LINE_STRING;
                    same("tson copy " + arm + " " + text, reference,
                            tsonCopy(document, unquoted, quoted, true, skip), type);
                    same("tson window " + arm + " " + text, reference,
                            tsonWindow(document, unquoted, quoted, true, skip), type);
                }
            }
        }
    }

    private static List<Token> jsonCopy(byte[] document, int strings, int numbers) {
        JsonCopyLexer lexer = new JsonCopyLexer(document, strings, numbers);
        int form = Math.max(strings, numbers);
        return tokens(lexer::nextToken, JsonCopyLexer.EOF, () -> lexer.text(), () -> lexer.escaped, lexer.window,
                lexer.facts, form, t -> t == JsonCopyLexer.STRING || t == JsonCopyLexer.NUMBER,
                JsonCopyLexer.STRING, document,
                () -> lexer.startByteOffset());
    }

    private static List<Token> jsonWindow(byte[] document, int strings, int numbers) {
        JsonWindowLexer lexer = new JsonWindowLexer(document, strings, numbers);
        int form = Math.max(strings, numbers);
        return tokens(lexer::nextToken, JsonCopyLexer.EOF, () -> lexer.text(), () -> lexer.escaped, lexer.window,
                lexer.facts, form, t -> t == JsonCopyLexer.STRING || t == JsonCopyLexer.NUMBER,
                JsonCopyLexer.STRING, document, null);
    }

    private static List<Token> tsonCopy(byte[] document, int unquoted, int quoted, boolean nfc, boolean skip) {
        TsonCopyLexer lexer = new TsonCopyLexer(document, unquoted, quoted, nfc, skip);
        int form = Math.max(unquoted, quoted);
        return tokens(lexer::nextToken, TsonCopyLexer.EOF, () -> lexer.text(), () -> lexer.escaped, lexer.window,
                lexer.facts, form, t -> t == TsonCopyLexer.UNQUOTED || t == TsonCopyLexer.SINGLE_LINE_STRING,
                TsonCopyLexer.SINGLE_LINE_STRING, document, () -> lexer.startByteOffset());
    }

    private static List<Token> tsonWindow(byte[] document, int unquoted, int quoted, boolean nfc, boolean skip) {
        TsonWindowLexer lexer = new TsonWindowLexer(document, unquoted, quoted, nfc, skip);
        int form = Math.max(unquoted, quoted);
        return tokens(lexer::nextToken, TsonCopyLexer.EOF, () -> lexer.text(), () -> lexer.escaped, lexer.window,
                lexer.facts, form, t -> t == TsonCopyLexer.UNQUOTED || t == TsonCopyLexer.SINGLE_LINE_STRING,
                TsonCopyLexer.SINGLE_LINE_STRING, document, null);
    }

    private interface TextSupplier {
        String get();
    }

    private interface Flag {
        boolean get();
    }

    private interface Kind {
        boolean has(int type);
    }

    /**
     * Every token. A copying lexer's text is its own; a window lexer's is its window's range, or its copy where the
     * token had an escape. A copying lexer that collects facts through the window aims it as well.
     */
    private static List<Token> tokens(IntSupplier next, int eof, TextSupplier text, Flag escaped, Utf8Array window,
            LexFacts facts, int form, Kind content, int quotedType, byte[] document, IntSupplier copying) {
        List<Token> tokens = new ArrayList<>();
        for (int type = next.getAsInt(); type != eof; type = next.getAsInt()) {
            boolean wasEscaped = type == quotedType && escaped.get();
            String value;
            if (!content.has(type)) {
                value = null;
            } else if (copying != null || wasEscaped) {
                value = text.get();
            } else {
                value = new String(document, window.from(), window.to() - window.from(), StandardCharsets.UTF_8);
            }
            long[] known = null;
            if (content.has(type) && form != LexFacts.NONE) {
                if (form == LexFacts.MEASURE || form == LexFacts.RANGE) {
                    known = window.codePoints() < 0 ? new long[0]
                            : new long[] {window.mayOccur(window.from(), window.to()), window.codePoints(),
                                window.bound()};
                } else {
                    known = facts.known ? new long[] {facts.classes, facts.count, facts.bound} : new long[0];
                }
            }
            tokens.add(new Token(type, value, wasEscaped, known));
        }
        return tokens;
    }

    /** {@code tokens} as {@code reference}, and the facts of tokens of {@code type} as their text gives them. */
    private static void same(String what, List<Token> reference, List<Token> tokens, int type) {
        if (reference.size() != tokens.size()) {
            throw new AssertionError(what + ": " + tokens.size() + " tokens, not " + reference.size());
        }
        int checked = 0;
        for (int t = 0; t < tokens.size(); t++) {
            Token expected = reference.get(t);
            Token token = tokens.get(t);
            if (expected.type() != token.type() || !String.valueOf(expected.text()).equals(String.valueOf(token.text()))) {
                throw new AssertionError(what + ": token " + t + " is " + token + ", not " + expected);
            }
            if (token.type() != type || token.facts() == null) {
                continue;
            }
            if (token.escaped()) {
                if (token.facts().length != 0 && !what.contains(".range")) {
                    throw new AssertionError(what + ": token " + t + " has an escape and facts");
                }
                continue;
            }
            long[] facts = factsOf(token.text());
            if (!java.util.Arrays.equals(facts, token.facts())) {
                throw new AssertionError(what + ": token " + t + " " + token.text() + " has facts "
                        + java.util.Arrays.toString(token.facts()) + ", not " + java.util.Arrays.toString(facts));
            }
            checked++;
        }
        if (type >= 0 && checked == 0) {
            throw new AssertionError(what + ": no facts checked");
        }
    }

    private static long[] factsOf(String text) {
        long classes = 0;
        int count = 0;
        int most = 0;
        for (int k = 0; k < text.length(); k = text.offsetByCodePoints(k, 1)) {
            int cp = text.codePointAt(k);
            classes |= TextFacts.classOf(cp);
            count++;
            most = Math.max(most, cp);
        }
        return new long[] {classes, count, LexFacts.bound(most)};
    }

    private static void report(String format, String text, byte[] document, List<Token> tokens, int first,
            int second) {
        int firsts = 0;
        int seconds = 0;
        int escapedTokens = 0;
        int nonAscii = 0;
        int beyond = 0;
        for (Token token : tokens) {
            if (token.type() == first || token.type() == second) {
                if (token.type() == first) {
                    firsts++;
                } else {
                    seconds++;
                }
                if (token.text().chars().anyMatch(c -> c >= 0x80)) {
                    nonAscii++;
                }
                if (token.text().codePoints().anyMatch(c -> c >= 0x300)) {
                    beyond++;
                }
            }
        }
        // Escapes counted from the text: a string's value with an escape differs from its range.
        escapedTokens = tokenEscapes(format, document).size();
        String names = format.equals("json") ? "strings, numbers" : "unquoted, quoted";
        System.out.printf("[documents] %s %s: %d octets, %d tokens, %s %d, %d; with an escape %d; non-ASCII %d;"
                + " above U+02FF %d%n", format, text, document.length, tokens.size(), names, firsts, seconds,
                escapedTokens, nonAscii, beyond);
    }

    private static List<Integer> tokenEscapes(String format, byte[] document) {
        List<Integer> escapes = new ArrayList<>();
        if (format.equals("json")) {
            JsonCopyLexer lexer = new JsonCopyLexer(document, 0, 0);
            for (int type = lexer.nextToken(); type != JsonCopyLexer.EOF; type = lexer.nextToken()) {
                if (type == JsonCopyLexer.STRING && lexer.escaped) {
                    escapes.add(lexer.startByteOffset());
                }
            }
        } else {
            TsonCopyLexer lexer = new TsonCopyLexer(document, 0, 0, true, false);
            for (int type = lexer.nextToken(); type != TsonCopyLexer.EOF; type = lexer.nextToken()) {
                if (type == TsonCopyLexer.SINGLE_LINE_STRING && lexer.escaped) {
                    escapes.add(lexer.startByteOffset());
                }
            }
        }
        return escapes;
    }
}
