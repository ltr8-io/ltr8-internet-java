package io.ltr8.internet;

import java.nio.charset.StandardCharsets;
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
 * The public reads in a JVM that reads the measured type alone ({@code clean}) and in one where every public read
 * also reads a {@code String}, a {@code StringBuilder} and octets, before the first iteration and again before each
 * ({@code polluted}). It goes through the public entry points alone, so it runs alike on any commit from the harness's.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 2, jvmArgsAppend = {"-Xms2g", "-Xmx2g"})
public class IriPublicPollutionBenchmark {

    private static final int POLLUTING_READS = 20_000;

    @Param({"clean", "polluted"})
    public String profile;

    @Param({IriInputs.LONG, IriInputs.NON_ASCII})
    public String input;

    private String string;
    private StringBuilder builder;
    private byte[] octets;

    @Setup
    public void setUp() {
        string = IriInputs.text(input);
        builder = new StringBuilder(string);
        octets = string.getBytes(StandardCharsets.UTF_8);
        pollute();
    }

    /** Every type through every public read the benchmarks measure, as many times as a JIT's profile needs. */
    @Setup(Level.Iteration)
    public void pollute() {
        if (!profile.equals("polluted")) {
            return;
        }
        IriReferenceParser<Iri> parser = IriReferenceParser.IRI_REFERENCE;
        for (int i = 0; i < POLLUTING_READS; i++) {
            boolean read = parser.isValid(string) && parser.isValid(builder)
                    && IriIsValidBenchmark.VALIDATING.parse(octets, 0, octets.length)
                    && parser.parse(string) != null && parser.parse(builder) != null
                    && parser.parse(octets, 0, octets.length) != null;
            if (!read) {
                throw new IllegalStateException(input + " is not read alike from each form");
            }
        }
    }

    @Benchmark
    public boolean isValidString() {
        return IriReferenceParser.IRI_REFERENCE.isValid(string);
    }

    @Benchmark
    public boolean isValidOctets() {
        return IriIsValidBenchmark.VALIDATING.parse(octets, 0, octets.length);
    }

    @Benchmark
    public Iri parseString() {
        return IriReferenceParser.IRI_REFERENCE.parse(string);
    }
}
