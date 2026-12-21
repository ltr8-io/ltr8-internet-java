package io.ltr8.internet;

import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

/**
 * Whether collecting facts slows a real TSON lexer: one pass over a document of about 16 KiB, every token lexed, the
 * facts of the unquoted or of the quoted tokens collected in one of {@link LexFacts}'s forms or not at all.
 * {@code nfcOff} lexes with no {@code checkNfc}, for its share; an arm ending {@code .skip} skips {@code checkNfc}
 * where the token's facts bound it below U+0300. {@code copy} is TSON's lexer as it is ({@link TsonCopyLexer});
 * {@code window} is its rules over the octets with no copy ({@link TsonWindowLexer}).
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 2, jvmArgsAppend = {"-Xms2g", "-Xmx2g"})
public class TsonLexFactsBenchmark {

    @Param({"ascii", "latin1", "beyond"})
    public String text;

    @Param({"none", "nfcOff", "unquoted.measure", "unquoted.range", "unquoted.local", "unquoted.kept",
            "unquoted.fresh", "unquoted.range.skip", "unquoted.local.skip", "quoted.measure", "quoted.range",
            "quoted.local", "quoted.kept", "quoted.fresh"})
    public String arm;

    private TsonCopyLexer copy;
    private TsonWindowLexer window;

    @Setup
    public void setUp() {
        byte[] document = LexDocuments.tson(text);
        int unquoted = LexFacts.form(arm, "unquoted");
        int quoted = LexFacts.form(arm, "quoted");
        boolean nfc = !arm.equals("nfcOff");
        boolean skip = arm.endsWith(".skip");
        copy = new TsonCopyLexer(document, unquoted, quoted, nfc, skip);
        window = new TsonWindowLexer(document, unquoted, quoted, nfc, skip);
    }

    @Benchmark
    public int copy() {
        return copy.lexAll();
    }

    @Benchmark
    public int window() {
        return window.lexAll();
    }
}
