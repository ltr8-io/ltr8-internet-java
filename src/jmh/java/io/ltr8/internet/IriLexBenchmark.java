package io.ltr8.internet;

import java.util.List;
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
 * The lexer's cost of measuring: one pass over a buffer of at least 16 KiB of values, finding each value's end and
 * aiming a kept window at it: plain, measuring each octet through the window, or measuring each value in one call
 * after finding its end. `ascii` holds the short, long and
 * percent-encoded references in turn, `nonAscii` the non-ASCII one alone.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 2, jvmArgsAppend = {"-Xms2g", "-Xmx2g"})
public class IriLexBenchmark {

    @Param({"ascii", "nonAscii"})
    public String text;

    private Lexer lexer;

    @Setup
    public void setUp() {
        lexer = new Lexer(values(text), 16 * 1024);
    }

    static List<String> values(String text) {
        return switch (text) {
            case "ascii" -> List.of(IriInputs.text(IriInputs.SHORT), IriInputs.text(IriInputs.LONG),
                    IriInputs.text(IriInputs.PERCENT));
            case "nonAscii" -> List.of(IriInputs.text(IriInputs.NON_ASCII));
            case "mixed" -> List.of(IriInputs.text(IriInputs.SHORT), IriInputs.text(IriInputs.LONG),
                    IriInputs.text(IriInputs.NON_ASCII), IriInputs.text(IriInputs.PERCENT));
            default -> throw new IllegalArgumentException(text);
        };
    }

    @Benchmark
    public int plain() {
        int ends = 0;
        for (int i = 0; i < lexer.buffer.length; ) {
            i = lexer.plain(i);
            ends += lexer.window.to();
        }
        return ends;
    }

    @Benchmark
    public int measuringAfter() {
        int ends = 0;
        for (int i = 0; i < lexer.buffer.length; ) {
            i = lexer.measuringAfter(i);
            ends += lexer.window.to();
        }
        return ends;
    }

    @Benchmark
    public int measuring() {
        int ends = 0;
        for (int i = 0; i < lexer.buffer.length; ) {
            i = lexer.measuring(i);
            ends += lexer.window.to();
        }
        return ends;
    }
}
