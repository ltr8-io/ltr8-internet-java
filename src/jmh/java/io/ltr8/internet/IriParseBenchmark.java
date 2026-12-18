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
 * A reference parsed to an {@link Iri}, through the public entry points alone. A refused text is not parsed here: its
 * time is the exception's, and not the read's.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 2, jvmArgsAppend = {"-Xms2g", "-Xmx2g"})
public class IriParseBenchmark {

    @Param({IriInputs.SHORT, IriInputs.LONG, IriInputs.NON_ASCII, IriInputs.PERCENT})
    public String input;

    private String string;
    private StringBuilder builder;
    private byte[] octets;

    @Setup
    public void setUp() {
        string = IriInputs.text(input);
        builder = new StringBuilder(string);
        octets = string.getBytes(StandardCharsets.UTF_8);
        if (!string().equals(builder()) || !string().equals(octets()) || !string().text().equals(string)) {
            throw new IllegalStateException(input + " is not read alike from each form");
        }
    }

    @Benchmark
    public Iri string() {
        return IriReferenceParser.IRI_REFERENCE.parse(string);
    }

    @Benchmark
    public Iri builder() {
        return IriReferenceParser.IRI_REFERENCE.parse(builder);
    }

    @Benchmark
    public Iri octets() {
        return IriReferenceParser.IRI_REFERENCE.parse(octets, 0, octets.length);
    }
}
