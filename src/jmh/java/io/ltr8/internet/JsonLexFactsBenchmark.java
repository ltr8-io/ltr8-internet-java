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
 * Whether collecting facts slows a real JSON lexer: one pass over a document of about 16 KiB, every token lexed, the
 * facts of the strings or of the numbers collected in one of {@link LexFacts}'s forms or not at all. {@code copy} is
 * TSON's JSON lexer as it is ({@link JsonCopyLexer}); {@code window} is its rules over the octets with no copy
 * ({@link JsonWindowLexer}).
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 2, jvmArgsAppend = {"-Xms2g", "-Xmx2g"})
public class JsonLexFactsBenchmark {

    @Param({"ascii", "latin1", "beyond"})
    public String text;

    @Param({"none", "string.measure", "string.range", "string.local", "string.kept", "string.fresh", "number.measure",
            "number.range", "number.local", "number.kept", "number.fresh"})
    public String arm;

    private JsonCopyLexer copy;
    private JsonWindowLexer window;

    @Setup
    public void setUp() {
        byte[] document = LexDocuments.json(text);
        int strings = LexFacts.form(arm, "string");
        int numbers = LexFacts.form(arm, "number");
        copy = new JsonCopyLexer(document, strings, numbers);
        window = new JsonWindowLexer(document, strings, numbers);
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
