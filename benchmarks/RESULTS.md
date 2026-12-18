# Input windows for the IRI reader: measurements

An experiment on the branch `experiment/input-windows`. The IRI reader reads its input through windows (`Input`, sealed
over `Chars`, `Utf8Array` and `Utf8Buffer`). The reader's scan is written once (`IriScan`). The build writes one copy of
it for each type (variant B, dispatch once per reference), and `IriScan` itself reads every unit through the interface
(variant A, dispatch per read). The public entry points call variant B.

## The machine and the JVM

- Apple M3 Max, 16 cores, 64 GB, macOS 26.5.1. Background load from the system's own indexing (load average about 3.4)
  ran throughout; nothing else of this work ran during a measurement.
- JMH 1.37. Every benchmark JVM: Java HotSpot(TM) 64-Bit Server VM, 27.0.1.1+4-22 (Oracle), its defaults (so compact
  object headers), `-Xms2g -Xmx2g`, compiler blackholes.
- Average time, 2 forks, 5 warmup and 5 measured iterations of 1 s each. The error is JMH's 99.9% interval.
  `B/op` is `gc.alloc.rate.norm` from `-prof gc`.

## How to reproduce

```
git checkout 3e2ad7b && benchmarks/run.sh public before   # the harness alone, on main's reader
git checkout experiment/input-windows
benchmarks/run.sh public after
benchmarks/run.sh windows
```

The script runs Gradle on the JDK `JAVA_HOME` names (27 by default) and the benchmarks on the Java 27 toolchain. JMH's
text and JSON output of the runs reported here is in `raw/`. The before run was made from a worktree at `3e2ad7b`
with the commands `run.sh public` holds, which `3e2ad7b` does not have yet.

What was cut to keep the whole run near 25 minutes: the `StringBuilder` and octet arms of the public benchmarks read
three of the five inputs; `parse` reads no refused input, since its time would be the exception's; the window `parse`
arms read the non-ASCII input over an array and a direct buffer only; the segment `parse` arm reads the non-ASCII input
only.

The inputs (`src/jmh/java/io/ltr8/internet/IriInputs.java`), all under the IRI grammar: `short`, 31 ASCII characters;
`long`, 673 ASCII characters with a userinfo, a port, 24 path segments and 16 query parameters; `nonAscii`, 2-, 3- and
4-octet characters in the path and the query; `percent`, percent-encoding throughout; `refusedLate`, `long` with its
last character one no component admits.

## Before and after, through the public entry points

Each arm in its own JVM, which reads that one type. `octets` is `parse(byte[], from, to)` with functions that build
nothing, the public way to judge octets.

| Arm | Input | Before ns/op | After ns/op | Before B/op | After B/op |
|---|---|---:|---:|---:|---:|
| isValid String | short | 32.5 ± 0.2 | 32.4 ± 0.3 | 0 | 0 |
| isValid String | long | 429.5 ± 0.8 | 429.4 ± 1.6 | 0 | 0 |
| isValid String | nonAscii | 77.3 ± 0.8 | 80.7 ± 0.9 | 0 | 0 |
| isValid String | percent | 68.0 ± 0.2 | 67.2 ± 1.3 | 0 | 0 |
| isValid String | refusedLate | 428.2 ± 1.2 | 427.6 ± 0.1 | 0 | 0 |
| isValid StringBuilder | short | 40.7 ± 0.0 | 40.6 ± 0.1 | 0 | 0 |
| isValid StringBuilder | long | 545.1 ± 1.1 | 552.3 ± 1.9 | 0 | 0 |
| isValid StringBuilder | nonAscii | 86.5 ± 0.4 | 84.0 ± 1.2 | 0 | 0 |
| isValid octets | short | 39.0 ± 0.7 | 38.2 ± 0.0 | 0 | 0 |
| isValid octets | long | 544.7 ± 1.7 | 542.6 ± 0.8 | 0 | 0 |
| isValid octets | nonAscii | 114.7 ± 6.4 | 116.5 ± 2.1 | 0 | 0 |
| parse String | short | 98.2 ± 1.2 | 120.0 ± 15.6 | 352 | 352 |
| parse String | long | 482.9 ± 2.5 | 479.6 ± 1.2 | 1112 | 1112 |
| parse String | nonAscii | 127.7 ± 1.5 | 123.5 ± 1.9 | 496 | 496 |
| parse String | percent | 105.3 ± 2.6 | 102.8 ± 1.6 | 408 | 408 |
| parse StringBuilder | short | 77.5 ± 0.8 | 77.8 ± 1.4 | 424 | 424 |
| parse StringBuilder | long | 615.3 ± 5.4 | 705.6 ± 1.8 | 1824 | 1824 |
| parse StringBuilder | nonAscii | 139.4 ± 0.8 | 137.9 ± 1.2 | 656 | 656 |
| parse octets | short | 97.4 ± 4.7 | 88.1 ± 1.7 | 424 | 424 |
| parse octets | long | 856.4 ± 5.2 | 832.7 ± 3.1 | 1824 | 1824 |
| parse octets | nonAscii | 444.7 ± 7.7 | 468.0 ± 6.9 | 1184 | 1184 |

An `isValid` figure of 0 is below 0.01 B/op: JMH's own bookkeeping spread over the operations.

## The windows, after only

A window the benchmark makes once and keeps, so the reads allocate nothing for their input. A heap buffer is read as
its array, so its arm is the array's reached through `Input.of(ByteBuffer)`.

| Arm | Input | Variant A, per read | Variant B, per value | A B/op | B B/op |
|---|---|---:|---:|---:|---:|
| isValid array | long | 545.9 ± 0.9 | 543.5 ± 0.8 | 0 | 0 |
| isValid array | nonAscii | 113.4 ± 1.2 | 114.1 ± 0.4 | 0 | 0 |
| isValid direct buffer | long | 484.8 ± 2.2 | 489.3 ± 0.4 | 0 | 0 |
| isValid direct buffer | nonAscii | 122.8 ± 0.6 | 122.0 ± 0.8 | 0 | 0 |
| isValid heap buffer | long | 545.8 ± 0.5 | 549.0 ± 5.5 | 0 | 0 |
| isValid heap buffer | nonAscii | 113.7 ± 1.2 | 117.4 ± 1.2 | 0 | 0 |
| parse array | nonAscii | 452.5 ± 9.3 | 459.1 ± 13.6 | 1184 | 1184 |
| parse direct buffer | nonAscii | 487.6 ± 5.9 | 508.5 ± 16.0 | 1440 | 1440 |

### A polluted profile

`isValid` of an array window. `polluted` reads a `String`, a `StringBuilder` and a direct buffer through the same two
scans 20,000 times each before the first iteration and again before each; the measured call is the same.

| Variant | Input | Clean ns/op | Polluted ns/op | B/op |
|---|---|---:|---:|---:|
| A, per read | long | 546.3 ± 2.0 | 1621.7 ± 6.8 | 0 |
| A, per read | nonAscii | 116.4 ± 3.7 | 271.6 ± 5.4 | 0 |
| B, per value | long | 543.2 ± 0.8 | 548.8 ± 1.6 | 0 |
| B, per value | nonAscii | 114.4 ± 1.3 | 120.8 ± 2.0 | 0 |

### A MemorySegment

`Utf8Segment`, a window in the jmh source set read by its own generated copy of the scan. What a parse builds is read
through the segment as a `ByteBuffer`.

| Arm | Input | Heap segment ns/op | Native segment ns/op | B/op |
|---|---|---:|---:|---:|
| isValid | long | 500.1 ± 0.5 | 501.1 ± 1.2 | 0 |
| isValid | nonAscii | 171.6 ± 0.6 | 148.4 ± 1.0 | 0 |
| parse | nonAscii | 556.1 ± 6.5 | 516.3 ± 5.6 | 1512 |

## What the numbers show

Through the public entry points the change is neither faster nor slower in a JVM that reads one type: most arms are
within a few percent, and every allocation is the same. One arm is slower: `parse` of the long `StringBuilder`, by 15%
(615 to 706 ns), outside the error. The short `String` parse moved from 98 to 120 ns with an error of 16 ns, which is
noise or a second case; neither has been explained.

Dispatch once per value is what keeps the scan's speed when a program reads several types: with the profile polluted,
the scan that reads through the interface is 3.0 times as slow over the long reference and 2.3 times over the
non-ASCII one, and the copies lose 1% and 6%. With one type per JVM the two variants are equal within the error, so
the JIT's inlining of a monomorphic interface call costs nothing; the copies buy robustness, not speed.

`isValid` over every window, and over the public entry points, allocates nothing. A `parse` over a direct buffer
allocates 256 bytes more than over an array (1,440 against 1,184), since each component's octets are copied out of the
buffer before they are decoded.

## What surprised, and what the numbers cannot decide

- A direct buffer reads the long ASCII reference 10% faster than an array (489 against 543 ns), through the same
  generated scan. Over the non-ASCII one it is 7% slower. The cause has not been looked for in the compiled code.
- The `String` copy is the fastest of all over long ASCII (429 ns), likely because it finds the delimiters with
  `String.indexOf`, which is a JIT intrinsic; no octet window has one, and an octet window is about a quarter slower.
- A segment is no single loop that could replace the array and the buffer loops on this evidence: over long ASCII it
  sits between them (500 ns), but over the non-ASCII reference it is 20% to 50% slower than both, and a heap segment is
  slower there than a native one.
- The polluted run measures one window type under one polluting mix. It says nothing of the public entry points in a
  polluted program, which were not measured that way.
- The machine had background load throughout; the errors are small, but a difference under about 3% is not one these
  runs can stand behind.
