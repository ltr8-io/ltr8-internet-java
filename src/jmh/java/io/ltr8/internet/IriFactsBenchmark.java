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
 * The parser's saving: a reference read through a window the benchmark keeps, measured once at the setup by reading
 * each unit through it (`with`) or never (`without`). Each JVM reads one type of window.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 2, jvmArgsAppend = {"-Xms2g", "-Xmx2g"})
public class IriFactsBenchmark {

    /** Octets in an array, or a `String`'s characters. */
    @Param({"array", "chars"})
    public String window;

    @Param({"without", "with"})
    public String facts;

    @Param({IriInputs.SHORT, IriInputs.LONG, IriInputs.NON_ASCII, IriInputs.PERCENT, IriInputs.REFUSED_LATE})
    public String input;

    private Input text;

    @Setup
    public void setUp() {
        String string = IriInputs.text(input);
        byte[] octets = string.getBytes(StandardCharsets.UTF_8);
        text = switch (window) {
            case "array" -> Input.of(octets, 0, octets.length);
            case "chars" -> Input.of(string);
            default -> throw new IllegalArgumentException(window);
        };
        if (facts.equals("with")) {
            measure(text);
            if (text.codePoints() != string.codePointCount(0, string.length())) {
                throw new IllegalStateException(input + " is not measured through the " + window);
            }
        }
        if (isValid() != !input.equals(IriInputs.REFUSED_LATE)) {
            throw new IllegalStateException(input + " is not read through the " + window);
        }
    }

    /** Every unit of the window read in turn through its measuring read, as a lexer reads them. */
    static void measure(Input window) {
        for (int i = window.from(); i < window.to(); i++) {
            switch (window) {
                case Utf8Array octets -> octets.measure(i);
                case Chars chars -> chars.measure(i);
                case Utf8Buffer buffer -> throw new IllegalArgumentException("a buffer is not measured");
            }
        }
    }

    @Benchmark
    public boolean isValid() {
        return IriReferenceParser.IRI_REFERENCE.isValid(text);
    }

    @Benchmark
    public Iri parse() {
        return IriReferenceParser.IRI_REFERENCE.parse(text);
    }
}
