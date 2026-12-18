package io.ltr8.internet;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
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
import org.openjdk.jmh.annotations.TearDown;
import org.openjdk.jmh.annotations.Warmup;

/**
 * {@link IriWindowBenchmark}'s {@code perValue} reads over a {@link MemorySegment}: one from an array ({@code heap})
 * and one from an arena ({@code native}), each read by the copy of the scan for a segment.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 2, jvmArgsAppend = {"-Xms2g", "-Xmx2g"})
public class IriSegmentBenchmark {

    private static final IriValue<Boolean> ADMITTED = (text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo,
            hostKind, portAt, pathFrom, queryAt, fragmentAt) -> Boolean.TRUE;
    private static final IriRefusal<Iri> THROWING = IriRefusal.throwing(Iri.Grammar.IRI);

    @Param({"heap", "native"})
    public String segment;

    @Param({IriInputs.LONG, IriInputs.NON_ASCII})
    public String input;

    private Arena arena;
    private Utf8Segment text;

    @Setup
    public void setUp() {
        String string = IriInputs.text(input);
        byte[] octets = string.getBytes(StandardCharsets.UTF_8);
        arena = Arena.ofConfined();
        MemorySegment memory = switch (segment) {
            case "heap" -> MemorySegment.ofArray(octets);
            case "native" -> arena.allocate(octets.length).copyFrom(MemorySegment.ofArray(octets));
            default -> throw new IllegalArgumentException(segment);
        };
        text = new Utf8Segment(memory, 0, octets.length);
        if (!isValid() || !parse().text().equals(string)) {
            throw new IllegalStateException(input + " is not read through the " + segment + " segment");
        }
    }

    @TearDown
    public void tearDown() {
        arena.close();
    }

    @Benchmark
    public boolean isValid() {
        return text.read(IriReferenceParser.IRI_REFERENCE, ADMITTED, Answer.REFUSED);
    }

    @Benchmark
    public Iri parse() {
        return text.read(IriReferenceParser.IRI_REFERENCE, Iri.NEW, THROWING);
    }
}
