package io.ltr8.internet;

import org.openjdk.jmh.infra.Blackhole;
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
 * The lexer and the parser together, the number that settles whether the facts are worth carrying: a buffer of at
 * least 16 KiB of values, each found and read through the one kept window, which the lexer measures as it finds the
 * end ({@code perOctet}), measures after finding it ({@code perValue}), or does not measure ({@code without}).
 * {@code mixed} holds the short, long, non-ASCII and percent-encoded references in turn, {@code ascii} the short, long
 * and percent-encoded ones. Every one is admitted.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 2, jvmArgsAppend = {"-Xms2g", "-Xmx2g"})
public class IriLexParseBenchmark {

    @Param({"ascii", "mixed"})
    public String text;

    /** Measured per octet as the end is found, in one call after it is found, or not at all. */
    @Param({"without", "perOctet", "perValue"})
    public String facts;

    private Lexer lexer;
    private int form;

    @Setup
    public void setUp() {
        lexer = new Lexer(IriLexBenchmark.values(text), 16 * 1024);
        form = switch (facts) {
            case "without" -> 0;
            case "perOctet" -> 1;
            case "perValue" -> 2;
            default -> throw new IllegalArgumentException(facts);
        };
    }

    private int lex(int start) {
        return form == 0 ? lexer.plain(start) : form == 1 ? lexer.measuring(start) : lexer.measuringAfter(start);
    }

    @Benchmark
    public int isValid() {
        int admitted = 0;
        for (int i = 0; i < lexer.buffer.length; ) {
            i = lex(i);
            if (IriReferenceParser.IRI_REFERENCE.isValid(lexer.window)) {
                admitted++;
            }
        }
        return admitted;
    }

    @Benchmark
    public void parse(Blackhole sink) {
        for (int i = 0; i < lexer.buffer.length; ) {
            i = lex(i);
            sink.consume(IriReferenceParser.IRI_REFERENCE.parse(lexer.window));
        }
    }
}
