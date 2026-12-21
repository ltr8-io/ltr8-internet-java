package io.ltr8.internet;

import java.nio.charset.StandardCharsets;
import org.openjdk.jmh.annotations.Level;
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
 * The two-type profile: `isValid` through a kept array window in a JVM whose scan also reads a kept window of a
 * `String`'s characters, 20,000 times before the first iteration and again before each. Both windows are measured
 * (`with`) or neither (`without`).
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 2, jvmArgsAppend = {"-Xms2g", "-Xmx2g"})
public class IriFactsProfileBenchmark {

    private static final int POLLUTING_READS = 20_000;

    @Param({"without", "with"})
    public String facts;

    @Param({IriInputs.LONG, IriInputs.NON_ASCII})
    public String input;

    private Input array;
    private Input chars;

    @Setup
    public void setUp() {
        String string = IriInputs.text(input);
        byte[] octets = string.getBytes(StandardCharsets.UTF_8);
        array = Input.of(octets, 0, octets.length);
        chars = Input.of(string);
        if (facts.equals("with")) {
            IriFactsBenchmark.measure(array);
            IriFactsBenchmark.measure(chars);
        }
    }

    @Setup(Level.Iteration)
    public void pollute() {
        for (int i = 0; i < POLLUTING_READS; i++) {
            if (!IriReferenceParser.IRI_REFERENCE.isValid(chars) || !IriReferenceParser.IRI_REFERENCE.isValid(array)) {
                throw new IllegalStateException("the reference is not read");
            }
        }
    }

    @Benchmark
    public boolean isValid() {
        return IriReferenceParser.IRI_REFERENCE.isValid(array);
    }
}
