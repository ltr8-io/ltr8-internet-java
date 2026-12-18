package io.ltr8.internet;

import java.nio.charset.StandardCharsets;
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
 * Whether a text is a reference, through the public entry points alone, so that it runs alike before and after a
 * change to how they read: a {@code String}, a {@code StringBuilder}, and a range of octets, which the public API
 * judges by {@code parse} with functions that build nothing.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 2, jvmArgsAppend = {"-Xms2g", "-Xmx2g"})
public class IriIsValidBenchmark {

    static final IriReferenceParser<Boolean> VALIDATING = Iri.iriParser().reading(
            (text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo, hostKind, portAt, pathFrom, queryAt,
                    fragmentAt) -> Boolean.TRUE,
            IriRefusal.of((text, from, to, reason, index) -> Boolean.FALSE,
                    (text, from, to, constraint, bound) -> Boolean.FALSE,
                    (text, from, to, constraint, schemeEnd) -> Boolean.FALSE)).build();

    @Param({IriInputs.SHORT, IriInputs.LONG, IriInputs.NON_ASCII, IriInputs.PERCENT, IriInputs.REFUSED_LATE})
    public String input;

    private String string;
    private StringBuilder builder;
    private byte[] octets;

    @Setup
    public void setUp() {
        string = IriInputs.text(input);
        builder = new StringBuilder(string);
        octets = string.getBytes(StandardCharsets.UTF_8);
        boolean expected = !input.equals(IriInputs.REFUSED_LATE);
        if (string() != expected || builder() != expected || octets() != expected) {
            throw new IllegalStateException(input + " is not judged " + expected);
        }
    }

    @Benchmark
    public boolean string() {
        return IriReferenceParser.IRI_REFERENCE.isValid(string);
    }

    @Benchmark
    public boolean builder() {
        return IriReferenceParser.IRI_REFERENCE.isValid(builder);
    }

    @Benchmark
    public boolean octets() {
        return VALIDATING.parse(octets, 0, octets.length);
    }
}
