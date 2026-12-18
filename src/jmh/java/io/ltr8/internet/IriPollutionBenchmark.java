package io.ltr8.internet;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

/**
 * Whether a reference is one, read through a window of an array, in a JVM that reads that type alone ({@code clean})
 * and in one where the same scan also reads a {@code String}, a {@code StringBuilder} and a direct buffer, before the
 * first iteration and again before each ({@code polluted}): the measured call is the same in both, so the difference
 * is what the other types did to the code the JIT made for it.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 2, jvmArgsAppend = {"-Xms2g", "-Xmx2g"})
public class IriPollutionBenchmark {

    private static final int POLLUTING_READS = 20_000;

    @Param({"clean", "polluted"})
    public String profile;

    @Param({IriInputs.LONG, IriInputs.NON_ASCII})
    public String input;

    private Input array;
    private List<Input> others;

    @Setup
    public void setUp() {
        String string = IriInputs.text(input);
        byte[] octets = string.getBytes(StandardCharsets.UTF_8);
        array = Input.of(octets, 0, octets.length);
        others = List.of(Input.of(string), Input.of(new StringBuilder(string)),
                Input.of(ByteBuffer.allocateDirect(octets.length).put(octets).flip(), 0, octets.length));
        pollute();
    }

    /** The other types, read by both scans as many times as a JIT's profile needs to see them. */
    @Setup(Level.Iteration)
    public void pollute() {
        if (!profile.equals("polluted")) {
            return;
        }
        for (int i = 0; i < POLLUTING_READS; i++) {
            for (Input other : others) {
                if (!IriReferenceParser.IRI_REFERENCE.isValid(other)
                        || !IriReferenceParser.IRI_REFERENCE.isValidPerRead(other)) {
                    throw new IllegalStateException(input + " is not read through " + other);
                }
            }
        }
    }

    @Benchmark
    public boolean perValue() {
        return IriReferenceParser.IRI_REFERENCE.isValid(array);
    }

    @Benchmark
    public boolean perRead() {
        return IriReferenceParser.IRI_REFERENCE.isValidPerRead(array);
    }
}
