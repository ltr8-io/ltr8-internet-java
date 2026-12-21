# Input windows for the IRI reader: measurements

An experiment on the branch `experiment/input-windows`. The IRI reader reads its input through a window (`Input`,
sealed over `Chars`, `Utf8Array` and `Utf8Buffer`), and its scan is one hand-written class (`IriScan`) that reads every
unit through that interface. Each public entry point makes one window for the call and hands it to the scan. A window
a caller keeps (package-private for now) is read with no allocation.

## What changed in what a read allocates

A public read now allocates its window: 24 bytes under the JIT and under the interpreter, since the scan is too large
for the JIT to inline (`IriScan::read`, "hot method too big" in `raw/compilation-1.xml.gz`), so escape analysis cannot
remove it.

| Promise | Before | Now |
|---|---|---|
| `isValid` of a `String`, a `StringBuilder` or octets, JIT (`-prof gc`) | 0 B/op | 24 B/op |
| `parse` of a reference, JIT | 352 to 1,824 B/op | 24 more in every arm |
| `Iri.isValid` and `IriReferenceParser.isValid` Javadoc: "allocates nothing" | true | false |
| README, "What a parse allocates", the URI and IRI reference rows | the figures below, before | false |
| `CLAUDE.md`: each figure of `parseAllocation` is the README's | true | false for those rows |

Under `-Xint` (`NameParseAllocationTest`, layout `-XX:-UseCompactObjectHeaders`), in bytes:

| Read | Before | Now |
|---|---:|---:|
| `Iri.parse`, `URI_REFERENCE`/`IRI_REFERENCE.parse` (also of a `StringBuilder`), beyond the value | 0 | 24 |
| `tryParse`, beyond the value | 16 | 40 |
| `isValid`; `tryParse` and `isValid` refused; a validating parser, admitted or refused | 0 | 24 |
| a validating parser over octets | 16 | 48 |
| `parse` refused, URI / IRI | 3,040 / 3,048 | 3,088 / 3,096 |
| `schemes(https)`: `parse` beyond the value / `tryParse` beyond it | 0 / 16 | 24 / 40 |
| `schemes(https)`: `isValid` and `tryParse` refused / its constraint refusal | 0 / 2,896 | 24 / 2,920 |
| `Iri.fromJavaUri` beyond the value / `tryFromJavaUri` beyond it | 0 / 16 | 24 / 40 |
| `Iri.fromJavaUri` refused / `tryFromJavaUri` refused | 6,024 / 0 | 6,072 / 24 |
| a kept window of any type: `isValid` (admitted, refused), `parse` beyond the value | — | 0 |

`NameParseAllocationTest.reference` and `fromJavaUri` assert these new ceilings (`WINDOW`, `OCTET_WINDOW`), and
`aKeptWindowIsReadWithNoAllocation` asserts the zeros. `LengthParseAllocationTest` is unchanged: its reads are refused
by length before a window is made. The README, the Javadoc and `CLAUDE.md` were not edited on this branch.

No form of the code was found that keeps one scan and makes no window per call: the scan's reads need a receiver, and
without a window the only receiver is the caller's `Object`, which is the scanner this branch removed.

## The machine and the JVM

- Apple M3 Max, 16 cores, 64 GB, macOS 26.5.1, with the system's own background load (load average about 3) throughout;
  nothing else of this work ran during a measurement.
- JMH 1.37. Every benchmark JVM: Java HotSpot(TM) 64-Bit Server VM, 27.0.1.1+4-22 (Oracle), its defaults (so compact
  object headers), `-Xms2g -Xmx2g`, compiler blackholes.
- Average time, 2 forks, 5 warmup and 5 measured iterations of 1 s each, unless a row says otherwise. The error is
  JMH's 99.9% interval. `B/op` is `gc.alloc.rate.norm` from `-prof gc`.

## How to reproduce

```
git checkout 3e2ad7b && benchmarks/run.sh public before   # the harness alone, on main's reader
git checkout experiment/input-windows
benchmarks/run.sh public after
benchmarks/run.sh pollution after                          # also run at 3e2ad7b and 0ae73b9 with this file's benchmark
benchmarks/run.sh windows
benchmarks/run.sh facts                                    # facts carried on the window, the third round
```

The script runs Gradle on the JDK `JAVA_HOME` names (27 by default) and the benchmarks on the Java 27 toolchain. JMH's
text and JSON output is in `raw/`. The before runs were made from a worktree at `3e2ad7b`, and the generated variant's
from one at `0ae73b9`, each with this branch's `IriPublicPollutionBenchmark` copied in.

The inputs (`src/jmh/java/io/ltr8/internet/IriInputs.java`), all under the IRI grammar: `short`, 31 ASCII characters;
`long`, 673 ASCII characters with a userinfo, a port, 24 path segments and 16 query parameters; `nonAscii`, 2-, 3- and
4-octet characters in the path and the query; `percent`, percent-encoding throughout; `refusedLate`, `long` with its
last character one no component admits. The `StringBuilder` and octet arms read three of them, and `parse` no refused
one.

## Before and now, through the public entry points

Each arm in its own JVM, which reads that one type. `octets` is `parse(byte[], from, to)` with functions that build
nothing, the public way to judge octets. Before is `3e2ad7b`, main's reader (`raw/before-*`); now is this branch
(`raw/after-*`).

| Arm | Input | Before ns/op | Now ns/op | Before B/op | Now B/op |
|---|---|---:|---:|---:|---:|
| isValid String | short | 32.5 ± 0.2 | 33.3 ± 0.6 | 0 | 24 |
| isValid String | long | 429.5 ± 0.8 | 435.4 ± 1.5 | 0 | 24 |
| isValid String | nonAscii | 77.3 ± 0.8 | 79.9 ± 1.2 | 0 | 24 |
| isValid String | percent | 68.0 ± 0.2 | 69.0 ± 2.4 | 0 | 24 |
| isValid String | refusedLate | 428.2 ± 1.2 | 434.2 ± 3.4 | 0 | 24 |
| isValid StringBuilder | short | 40.7 ± 0.0 | 42.3 ± 1.3 | 0 | 24 |
| isValid StringBuilder | long | 545.1 ± 1.1 | 1,835.5 ± 1,485.5 | 0 | 24 |
| isValid StringBuilder | nonAscii | 86.5 ± 0.4 | 95.7 ± 2.6 | 0 | 24 |
| isValid octets | short | 39.0 ± 0.7 | 40.2 ± 0.9 | 0 | 24 |
| isValid octets | long | 544.7 ± 1.7 | 557.5 ± 5.2 | 0 | 24 |
| isValid octets | nonAscii | 114.7 ± 6.4 | 117.3 ± 1.9 | 0 | 24 |
| parse String | short | 98.2 ± 1.2 | 69.6 ± 2.7 | 352 | 376 |
| parse String | long | 482.9 ± 2.5 | 498.5 ± 8.4 | 1,112 | 1,136 |
| parse String | nonAscii | 127.7 ± 1.5 | 124.0 ± 0.7 | 496 | 520 |
| parse String | percent | 105.3 ± 2.6 | 118.6 ± 24.0 | 408 | 432 |
| parse StringBuilder | short | 77.5 ± 0.8 | 80.1 ± 7.9 | 424 | 448 |
| parse StringBuilder | long | 615.3 ± 5.4 | 971.3 ± 8.5 | 1,824 | 1,848 |
| parse StringBuilder | nonAscii | 139.4 ± 0.8 | 406.9 ± 4.1 | 656 | 680 |
| parse octets | short | 97.4 ± 4.7 | 94.3 ± 6.6 | 424 | 448 |
| parse octets | long | 856.4 ± 5.2 | 861.6 ± 1.9 | 1,824 | 1,848 |
| parse octets | nonAscii | 444.7 ± 7.7 | 464.3 ± 8.4 | 1,184 | 1,208 |

`String` and octets are within a few percent of before, and the short `String` parse is faster. The `StringBuilder`
reads are slower: its long `isValid` ran at 2,780 ns in one fork and 905 in the other, and its parses are 1.6 and 2.9
times as slow (see below).

## The public entry points, clean and polluted

`polluted` reads a `String`, a `StringBuilder` and octets through the public entry points 20,000 times each before the
first iteration and again before each (`IriPublicPollutionBenchmark`); the measured call is the same. These are two
window types, `Chars` and `Utf8Array`, so no call on `Input` is megamorphic here. The polluted `B/op` includes part of
the pollution's own allocation, which the iteration's setup makes.

| Read | Input | Before clean | Before polluted | Generated clean | Generated polluted | Now clean | Now polluted |
|---|---|---:|---:|---:|---:|---:|---:|
| isValid String | long | 427.0 | 436.2 | 429.4 | 434.3 | 432.9 | 547.0 |
| isValid String | nonAscii | 77.2 | 150.6 | 81.7 | 82.0 | 80.9 | 224.6 |
| isValid octets | long | 543.7 | 551.5 | 545.4 | 542.9 | 556.6 | 563.2 |
| isValid octets | nonAscii | 109.6 | 162.5 | 115.7 | 117.1 | 115.1 | 183.0 |
| parse String | long | 479.7 | 487.7 | 482.4 | 489.0 | 487.8 | 604.3 |
| parse String | nonAscii | 135.5 | 255.8 | 123.6 | 148.2 | 123.8 | 367.3 |

ns/op; every error is under 3% but `parse String nonAscii` polluted (±15.3, ±12.3, ±9.2). Main's reader already loses up
to 2 times under this mix over non-ASCII text; the one scan loses more (up to 3 times), and the generated copies lost
almost nothing (`raw/before-public-pollution.*`, `raw/generated-public-pollution.*`, `raw/after-public-pollution.*`).

## A window kept, per type

The benchmark makes the window once and keeps it, so the read allocates nothing for its input. A heap buffer is read as
its array.

| Read | Window | Input | ns/op | B/op |
|---|---|---|---:|---:|
| isValid | array | long | 545.5 ± 4.7 | 0 |
| isValid | array | nonAscii | 113.2 ± 1.4 | 0 |
| isValid | direct buffer | long | 486.9 ± 3.7 | 0 |
| isValid | direct buffer | nonAscii | 123.8 ± 0.3 | 0 |
| isValid | heap buffer | long | 543.7 ± 1.4 | 0 |
| isValid | heap buffer | nonAscii | 113.2 ± 1.2 | 0 |
| parse | array | nonAscii | 535.4 ± 128.4 | 1,208 |
| parse | direct buffer | nonAscii | 484.4 ± 7.0 | 1,440 |

The array `parse` ran at 616 ns in one fork and 455 in the other; the generated copies read it at 459 ns and 1,184 B.
Where its 24 more bytes come from was not traced. A direct buffer reads the long ASCII reference 11% faster than an
array, as it did in the first round, and allocates 256 bytes more in a parse, since each component's octets are copied
out of the buffer before they are decoded.

The `MemorySegment` arm was dropped with the generated copies: it read through a window class of its own in the
benchmark sources, and the sealed `Input` admits no fourth type without changing the library.

## Where the mixed-type cost comes from

`IriDispatchBenchmark` measures one call, `isValid` of the long ASCII reference through a kept array window, in JVMs
whose scan has also read other window types before each iteration (`raw/dispatch.*`). The second column is a throwaway
with `Input` as a sealed abstract class in place of an interface, not committed (`raw/abstract-dispatch.*`). The last
row is `raw/dispatch-dontinline.*`.

| Window types the scan has read | Interface ns/op | Abstract class ns/op |
|---|---:|---:|
| 1: the array alone | 545.7 ± 6.3 | 535.2 ± 11.4 |
| 2: the array and a `String`'s `Chars` | 503.7 ± 1.1 | 503.3 ± 1.1 |
| 3: and a direct buffer | 1,534.3 ± 17.9 | 1,568.0 ± 35.7 |
| 3 during the warmup only, the array alone measured | 1,543.6 ± 20.7 | |
| 1, with `-XX:CompileCommand=dontinline,io.ltr8.internet.*::unit` (default heap) | 1,240.6 ± 47.1 | |

What the compiler logged (`-XX:+LogCompilation`, one fork, 5 + 3 iterations; `raw/compilation-1.xml.gz`,
`raw/compilation-3.xml.gz`; `-XX:+PrintInlining` in `raw/inlining-1.txt` and `raw/inlining-3.txt`). In the last C2
compile of `IriScan::characters` and `IriScan::read`, at the per-octet call `Input::unit`:

- One type: `<call method='Input unit' count='204992' receiver='Utf8Array' receiver_count='204992'>`, then
  `Utf8Array::unit` `inline_success reason='inline (hot)'`, behind `predicted_call klass='Utf8Array'` with a
  `class_check` uncommon trap. `Input::indexOf` and `Input::text` the same.
- Three types: `<call method='Input unit' count='898177' receiver='Utf8Buffer' receiver_count='461214'
  receiver2='Chars' receiver2_count='424480'>`, then `inline_fail reason='virtual call'` and `virtual_call`. PrintInlining
  prints it as `@ 28 io.ltr8.internet.Input::unit (0 bytes) failed to inline: virtual call`. `Input::indexOf` and
  `Input::text` the same. The profile records two receivers; the 12,483 calls it places with neither would be the
  array's.
- `Input::codePointAt` and `Input::next` were never reached in either: the long reference is ASCII.
- No hsdis was available, so the machine code was not read.

What the evidence proves: with three window types the per-octet read is compiled as an interface call that is not
inlined, and with one or two it is inlined behind a type guard. The cliff comes at the third type, as HotSpot's
two-receiver profile predicts, and two types are not slower than one. The cost is in the compiled code and not in
alternating types at run time: compiled for three types during the warmup, the scan stays as slow when the measured
iterations read the array alone, since the call it compiled has no trap to recompile from.

What it only suggests: that most of the cost is the lost inlining rather than the dispatch itself. Keeping `unit` out
of line with one type, a direct call with no dispatch, costs 1,241 ns, about 70% of the way to the 1,534 of three
types; the rest would be the interface dispatch. A call per octet also stops the loop's optimizations, which these runs
cannot separate from the call without the machine code.

What it leaves open: an abstract class in place of the interface changes nothing measurable (1,568 against 1,534 ns),
so the lever is the number of types a call site sees, not the kind of call. Whether a program mixes three window types
in one JVM is the design question; one that reads one kind of buffer sees one type.

## The StringBuilder reads

The `StringBuilder` parse of the long reference went from 615 ns before to 706 with the generated copies and to 971
now; the non-ASCII one from 139 to 407, and the long `isValid` from 545 to 905 or 2,780 by fork. A bounded look found:

- The compile log of `parse` and `isValid` over a `StringBuilder` (one fork each) shows every unit read inlined through
  `Chars::unit`, `Octets::at`, `StringBuilder::charAt`, `AbstractStringBuilder::charAt` and its `checkIndex` and
  `isLatin1`, monomorphic, and no deoptimization of the scan after its last compile. It is not a megamorphic call.
- In the `parse` compile, `IriScan::read` reaches C2's inlining budget: `Iri::build`, `IriReferenceParser::judge` and
  `Chars::text` fail with `size > DesiredMethodLimit`. A `String` reaches it too, at `IriScan::characters`, and is not
  slower, so the budget alone does not explain it.
- The two forks of the long `isValid` differ by three times with the same inlining, which points at how C2 compiled
  the loop, and that needs the machine code. The cause is not found.

## Facts carried on the window

The third round (`ff44d38`). The array and character windows measure what a lexer reads through them: the classes of
ASCII character present and whether a unit past ASCII occurs (`TextFacts`, one `long`), the code points, a bound below
U+0080, U+0100 or U+0300, and well-formedness. A lexer calls `measure(i)` for each unit as it walks the value, or
`measureRange()` once after finding its end. Nothing else sets a fact, re-aiming forgets them, and a window answers
them only of exactly the range it measured. The scan skips a delimiter search where its class cannot occur, takes the
count for the length bounds, and copies a value's octets with no ASCII test where the window is ASCII.

Run with `benchmarks/run.sh facts` (`raw/facts-*`). The system's own indexing ran throughout: the load average went
from 3.8 at the start to 7 to 10 near the end, on 16 cores, and was 16 a minute after. Two arms were run again with
four forks at a load of about 5 (`raw/facts-parse-recheck.*`).

### The lexer's cost

One pass over a buffer of values separated by spaces (`IriLexBenchmark`, `Lexer` in the jmh sources): `ascii` is
16,485 octets of the short, long and percent-encoded references, `nonAscii` 16,405 of the non-ASCII one.

| Lexer | ascii ns/op | nonAscii ns/op | ascii ns/KiB | nonAscii ns/KiB |
|---|---:|---:|---:|---:|
| finds each end, plain | 2,564 ± 41 | 2,708 ± 43 | 159 | 169 |
| measures each octet as it finds the end | 10,780 ± 120 | 37,173 ± 993 | 670 | 2,320 |
| finds the end, then `measureRange` | 8,212 ± 128 | 22,051 ± 390 | 510 | 1,376 |

### The parser's saving, through a kept window

`IriFactsBenchmark`: the window is measured once at the setup (`with`) or never (`without`). ns/op; every `isValid`
allocates nothing, with facts or without.

| Read | Window | short | long | nonAscii | percent | refusedLate |
|---|---|---:|---:|---:|---:|---:|
| isValid without | array | 40.6 ± 0.8 | 549.5 ± 6.4 | 116.2 ± 2.0 | 82.3 ± 0.3 | 547.0 ± 5.8 |
| isValid with | array | 37.6 ± 0.5 | 552.4 ± 12.2 | 115.4 ± 3.0 | 82.2 ± 1.9 | 548.0 ± 6.1 |
| isValid without | chars | 34.0 ± 0.5 | 434.5 ± 3.6 | 81.0 ± 0.4 | 69.1 ± 1.9 | 431.2 ± 2.1 |
| isValid with | chars | 32.5 ± 0.2 | 437.7 ± 6.0 | 81.4 ± 2.7 | 67.1 ± 0.8 | 432.5 ± 4.1 |
| parse without | array | 93.9 ± 4.9 | 864.0 ± 6.5 | 454.8 ± 9.1 | 148.2 ± 1.8 | |
| parse with | array | 132.7 ± 1.2 | 633.1 ± 1.4 | 552.2 ± 141.4 | 116.3 ± 3.5 | |
| parse without | chars | 101.5 ± 1.8 | 485.4 ± 3.1 | 128.0 ± 1.4 | 102.5 ± 2.8 | |
| parse with | chars | 98.5 ± 2.0 | 487.1 ± 4.0 | 130.7 ± 1.0 | 100.8 ± 0.6 | |

Run again with four forks: the short array parse is 92.7 ± 2.6 without and 122.6 ± 15.2 with, its forks 93, 133, 132
and 133; the non-ASCII one 465.4 ± 19.8 against 464.9 ± 6.5, 1,184 B/op both. The first run's non-ASCII arm with
facts had one fork at 641 ns, and allocated 1,208 bytes against 1,184; the second did not.

### The two together

`IriLexParseBenchmark`: lex a buffer and read every value through the one kept window. `ascii` is 63 values in 16,485
octets, `mixed` 76 values in 16,530 (the short, long, non-ASCII and percent-encoded references in turn).

| Read | Buffer | Without ns/op | Measured each octet | Measured after the end | Each octet | After the end |
|---|---|---:|---:|---:|---:|---:|
| isValid | ascii | 15,280 ± 217 | 27,082 ± 203 | 22,088 ± 118 | +77% | +45% |
| isValid | mixed | 16,113 ± 81 | 48,516 ± 545 | 25,014 ± 307 | +201% | +55% |
| parse | ascii | 23,945 ± 161 | 29,071 ± 279 | 24,830 ± 81 | +21% | +4% |
| parse | mixed | 31,456 ± 347 | 59,920 ± 1,964 | 34,171 ± 460 | +90% | +9% |

`B/op` is the same with facts and without (58,296 for the ascii parse, 76,608 for the mixed one), but for the mixed
parse measured after the end at 75,240; `isValid` allocates nothing in any form.

### The two-type profile, and the public reads

`IriFactsProfileBenchmark` reads a kept array window in a JVM whose scan also reads a kept `String` window: 556.3 ±
12.2 ns without facts and 552.8 ± 5.2 with over the long reference; 167.3 ± 8.9 and 177.2 ± 27.8 over the non-ASCII
one, whose forks with facts are 160 and 194. Both allocate nothing.

The public reads, whose windows are never measured, read as they did before the facts within a few percent
(`raw/facts-public-*`): `isValid` of a `String`, long, 437.1 ± 4.1 ns; of octets 568.8 ± 24.5; `parse` of octets,
long, 862.3 ± 7.1. Their windows carry the meter's field: under JDK 27's compact headers an octet window grows from 24
to 32 bytes, so `isValid` of octets allocates 32 B/op where it allocated 24, and `parse` 8 more; a `String`'s window
stays at 24. Under the layout of the allocation tests it is the other way round, and `WINDOW` is 32.

### What the numbers show

- The facts do not earn their place for this reader. Lexing and parsing together are slower with them in every case:
  by 4% and 9% for `parse` when the lexer measures a value after finding its end, and by 21% to 201% otherwise.
- One fact carries all the saving: that no unit past ASCII occurs, which lets `parse` over octets copy each component
  with no ASCII test. It saves 231 ns on the long reference (864 to 633) and 32 on the percent-encoded one. About 350
  ns a KiB, which is what measuring after the end costs over ASCII (510 against 159 ns a KiB). So the ASCII buffer
  comes out nearly even, and the mixed one does not.
- The count saves nothing: every input is under the length bounds in units, which `CodePoints` settles with no read.
  The class bits save nothing measurable either: every input holds `#`, `?`, `/` and `:`, so only the `@` search over a
  short authority is skipped. `isValid` changes by 3 ns at most, and a `String` window gains nothing, since its copies
  are substrings and its searches are `String.indexOf`.
- Measuring a unit at a time through the window costs the lexer one and a half times what measuring the range in one
  call costs over ASCII (511 against 351 ns a KiB beyond the plain loop), and nearly twice over non-ASCII text. Each
  measure updates the meter's fields in memory, where the one-call loop keeps an ASCII run in locals. Inside the
  combined loop the gap is wider still (the mixed `isValid`), which was not looked into.
- With the kept array window, `parse` of the short reference is 30 to 40 ns slower with facts in three of four forks.
  Its compiled code differs by fork, and the cause is not found.

### What they do not show

- A faster lexer. The measuring loops are scalar Java, and a vectorized class scan (the Vector API is incubating) or
  a lexer that already classifies each octet for its own grammar would pay less. A lexer that does the classification
  anyway gets the facts for nearly nothing, and this one does not.
- Other parsers. The review's inventory names searches that a clear bit would skip in a host name, a JSON Pointer and
  a number, and the identifier's normalization that the bound below U+0300 would skip; none was measured.
- Values in the length band, where the count would replace a counting pass.

## The removed generated variant

The first round (commits `a39e8c5` and `0ae73b9`, results in `a537b5c`) had the build write one copy of the scan for
each window type, so that the type was settled once per reference, and the public entry points called those copies.
It was removed for maintainability on the owner's decision: generated code is hard to debug and to keep. Its numbers
(`raw/generated-*`; the public before figures are the ones above):

| Arm | Input | Before ns/op | Generated ns/op |
|---|---|---:|---:|
| isValid String | long | 429.5 | 429.4 |
| isValid StringBuilder | long | 545.1 | 552.3 |
| isValid octets | long | 544.7 | 542.6 |
| isValid octets | nonAscii | 114.7 | 116.5 |
| parse String | short | 98.2 | 120.0 ± 15.6 |
| parse StringBuilder | long | 615.3 | 705.6 |
| parse StringBuilder | nonAscii | 139.4 | 137.9 |
| parse octets | long | 856.4 | 832.7 |

Every public read allocated as before, `isValid` nothing. Over a kept array window with three window types read, the
scan through the interface went from 546 to 1,622 ns over the long reference and from 116 to 272 over the non-ASCII
one, and the copies from 543 to 549 and from 114 to 121 (`raw/generated-pollution.*`). A `MemorySegment` window read the
long reference in 500 ns, heap or native, and the non-ASCII one in 172 (heap) and 148 (native).

## What the numbers cannot decide

- The machine had background load throughout; a difference under about 3% is not one these runs can stand behind.
- The polluted public mix is one mix. A program that reads three window types through one JVM was measured only
  through `IriDispatchBenchmark`, and only over ASCII.
