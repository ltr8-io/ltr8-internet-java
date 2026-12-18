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
import org.openjdk.jmh.infra.IterationParams;
import org.openjdk.jmh.runner.IterationType;

/**
 * {@code isValid} of the long ASCII reference through an array window, the one call measured, in JVMs whose scan has
 * also read other window types: none ({@code 1}); a {@code String}'s ({@code 2}); a {@code String}'s and a direct
 * buffer's ({@code 3}), before the first iteration and again before each; and the three before the warmup's
 * iterations alone ({@code 3-warmup}), so that the measured iterations read the array alone through code compiled for
 * three types. A ladder of the receiver types the scan's calls see.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 2, jvmArgsAppend = {"-Xms2g", "-Xmx2g"})
public class IriDispatchBenchmark {

    private static final int POLLUTING_READS = 20_000;

    @Param({"1", "2", "3", "3-warmup"})
    public String types;

    private Input array;
    private List<Input> others;

    @Setup
    public void setUp() {
        String string = IriInputs.text(IriInputs.LONG);
        byte[] octets = string.getBytes(StandardCharsets.UTF_8);
        array = Input.of(octets, 0, octets.length);
        Input chars = Input.of(string);
        Input direct = Input.of(ByteBuffer.allocateDirect(octets.length).put(octets).flip(), 0, octets.length);
        others = switch (types) {
            case "1" -> List.of();
            case "2" -> List.of(chars);
            case "3", "3-warmup" -> List.of(chars, direct);
            default -> throw new IllegalArgumentException(types);
        };
    }

    @Setup(Level.Iteration)
    public void pollute(IterationParams iteration) {
        if (types.equals("3-warmup") && iteration.getType() == IterationType.MEASUREMENT) {
            return;
        }
        for (int i = 0; i < POLLUTING_READS; i++) {
            for (Input other : others) {
                if (!IriReferenceParser.IRI_REFERENCE.isValid(other)) {
                    throw new IllegalStateException("the reference is not read through " + other);
                }
            }
        }
    }

    @Benchmark
    public boolean isValid() {
        return IriReferenceParser.IRI_REFERENCE.isValid(array);
    }
}
