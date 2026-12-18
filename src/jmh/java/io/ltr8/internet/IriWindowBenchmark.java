package io.ltr8.internet;

import java.nio.ByteBuffer;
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
 * A reference read through a window of octets the benchmark keeps, so that nothing is allocated for the input: with
 * the copy of the scan that reads the window's type, chosen once per reference ({@code perValue}), and with the scan
 * that reads every unit through the window's interface ({@code perRead}). Each JVM reads one type of window.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 2, jvmArgsAppend = {"-Xms2g", "-Xmx2g"})
public class IriWindowBenchmark {

    /** A heap buffer is read as its array, so it is the array's window, reached through the buffer. */
    @Param({"array", "directBuffer", "heapBuffer"})
    public String window;

    @Param({IriInputs.LONG, IriInputs.NON_ASCII})
    public String input;

    private Input text;
    private String string;

    @Setup
    public void setUp() {
        string = IriInputs.text(input);
        byte[] octets = string.getBytes(StandardCharsets.UTF_8);
        text = switch (window) {
            case "array" -> Input.of(octets, 0, octets.length);
            case "directBuffer" -> Input.of(ByteBuffer.allocateDirect(octets.length).put(octets).flip(), 0,
                    octets.length);
            case "heapBuffer" -> Input.of(ByteBuffer.wrap(octets), 0, octets.length);
            default -> throw new IllegalArgumentException(window);
        };
        if (!isValidPerValue() || !isValidPerRead() || !parsePerValue().text().equals(string)
                || !parsePerRead().text().equals(string)) {
            throw new IllegalStateException(input + " is not read through the " + window);
        }
    }

    @Benchmark
    public boolean isValidPerValue() {
        return IriReferenceParser.IRI_REFERENCE.isValid(text);
    }

    @Benchmark
    public boolean isValidPerRead() {
        return IriReferenceParser.IRI_REFERENCE.isValidPerRead(text);
    }

    @Benchmark
    public Iri parsePerValue() {
        return IriReferenceParser.IRI_REFERENCE.parse(text);
    }

    @Benchmark
    public Iri parsePerRead() {
        return IriReferenceParser.IRI_REFERENCE.parsePerRead(text);
    }
}
