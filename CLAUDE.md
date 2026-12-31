# ltr8-internet — the text forms of network identifiers

A Java library, `io.ltr8.internet`, of native recognizers for the text forms of network identifiers, each to its RFC:
`Iri` (RFC 3986 URIs, RFC 3987 IRIs), `InternetAddress` (IPv4, IPv6), the `CidrNetwork` pair (CIDR prefixes),
`MacAddress` (EUI-48, EUI-64), `HostName` (IDNA2008 host names), `Idna` (IDNA2008's mechanisms over a label: RFC 5892's
derived property, RFC 5893's Bidi rule, RFC 3492's Punycode), `Host` (a host name or an address), `HostPort` (RFC 3986
§3.2.2's host with §3.2.3's port), `UriTemplate` (RFC 6570) and `Mailbox` (RFC 5321's mailbox, which
`MailboxFormat`'s options widen to RFC 5322's `dot-atom` `addr-spec` and RFC 6531). Each type is read and written by a
format, which reads a text to a value or refuses it and writes a value or refuses it: `EuiFormat`,
`Ipv4AddressFormat`, `Ipv6AddressFormat`, `Ipv4NetworkFormat`, `Ipv6NetworkFormat`, `HostNameFormat`,
`HostFormat`, `HostPortFormat`, `MailboxFormat`, `IriFormat` and `UriTemplateFormat`. What narrows a format is an
option of its builder. Each format reads through an engine of the package's own, not public (`InternetAddressParser`,
`CidrNetworkParser`, `HostNameParser`, `HostPortParser`, `IriReferenceParser`, `MailboxParser`; a template's is
`UriTemplateFormat`'s own `read`).

Its runtime dependencies are of the ltr8 family alone: it may depend on another ltr8 library, and on nothing outside the
family. It has two. ltr8-unicode-identifier (`io.ltr8:ltr8-unicode-identifier`, module `io.ltr8.unicode.identifier`)
gives NFC, the Unicode properties the IDNA derivation reads and the runtime's Unicode version. ltr8-unicode-units 1.0.0
(`io.ltr8:ltr8-unicode-units`, module `io.ltr8.unicode.units`), from Maven Central, gives a text's length in code points
and in UTF-8 and the strict judging and stepping of UTF-8 and of UTF-16: those are that library's, and this one holds no
copy of them. Where the JDK answers one of those questions alike and faster, ltr8-unicode-units takes the JDK's answer
itself; this library does not go round it, but over a whole `String` it steps with the JDK's own `codePointAt`, which
answers alike. ltr8-unicode-units has no question for the code point of UTF-8 octets at an index, so `Octets.codePoint`
stays.

`README.md` is the account a consumer reads. Outstanding work is the hub's issues, and this repository keeps no list
of its own.

This repository is the Java port of the ltr8-internet project, one library in several languages, managed from its hub,
`../ltr8-internet` (`ltr8-io/ltr8-internet`). The hub holds what every port shares: the issues, the conformance suite
(`conformance/`), each question's name in each language (`docs/surface.md`), the differences that are deliberate
(`docs/differences.md`) and the rules of a release (`docs/releasing.md`).

- **No port is the reference.** Two ports that differ are settled by the text form's RFC, and never by what another
  port answers.
- **The value's type is the host's, where it has one.** Each value the library reads is answered with the JDK's own
  type for it, preferably an immutable one, and no new type is defined beside it: the library parses strictly itself,
  answers with the JDK's type, and adds what the type lacks as functions over it. Where the JDK has no such type, or
  its type cannot hold the standard's value exactly, the library defines its own. The ports agree in their answers,
  not in their types.
- **A parser refuses with a typed syntax exception** that carries a stable reason code and an index, and nothing
  returns null. The reason and the index are the contract between ports; the message is this port's own. A check that
  answers a boolean, with no exception, stands beside each read.
- **A change starts from an issue at the hub**, which commits and pull requests reference as
  `Refs ltr8-io/ltr8-internet#N` and never close: an issue that names ports is closed at the hub, when its fix is
  released in every port it names. No issue is opened in this repository, and no pull request is taken from outside the
  project: a change is made across every port at once.
- **The ports agree on `MAJOR.MINOR`, and the patch is this port's own**. Every port at `X.Y` gives the answers of the
  conformance suite at `X.Y`, which is the hub at the tag `vX.Y.0`, but for the differences `docs/differences.md`
  lists. A minor or major version changes what a caller sees, and is released in every port together. A patch fixes
  this port alone: a defect against the suite, the cost, the build, or packaging that Java alone needs and that breaks
  no dependent. It changes no answer the suite asks for, and moves no other port's number. A prerelease, `-SNAPSHOT`,
  is this port's own and claims no alignment.

The library was prepared as the module `ltr8-internet` of the TSON implementation for Java,
`litterat/ltr8-io-tson-java`, and imported from there. A commit imported from there carries an `Imported-from:`
trailer naming the original, and an issue or pull request such a message names is that repository's
(`litterat/ltr8-io-tson-java#N`).

## Build

```
scripts/fetch-suite.sh           # the conformance suite at the hub commit SUITE_PIN names, into .suite/
./gradlew build                  # compiles, generates the Javadoc (doclint) and runs the tests
./gradlew test --tests "io.ltr8.internet.<a test class>"
./gradlew publishToMavenLocal    # unsigned, and needs no key
scripts/check-line-length.sh     # lines this working tree adds over 125 characters
```

The build compiles for Java 21 on whichever JDK runs it. The tests run on that JDK, so a change is tested on Java 21
and on the latest by running the build under each (`JAVA_HOME`).

JDKs on the development machine are installed with SDKMAN, one directory a version under
`~/.sdkman/candidates/java/` (list it for what is there): `JAVA_HOME=~/.sdkman/candidates/java/<version> ./gradlew build`.

The module is `io.ltr8.internet`, and exports the one package of that name.

The tests include the project's conformance suite, which `HubVectorsTest` reads through `HubSuite` from
`.suite/cases/`: the hub's `conformance/cases/` at the commit `SUITE_PIN` names, whose `README.md` is the contract the
reader is written to. `scripts/fetch-suite.sh` fetches it, from the sibling `../ltr8-internet` when that holds the
commit and otherwise from GitHub, replaces a `.suite/` at another commit and leaves one at the pin alone. CI runs it
before the build. Without `.suite/`, or with `.suite/PIN` other than `SUITE_PIN`, the reader fails and says to run the
script; it never skips. `.suite/` is ignored by git and is in no jar. The reader parses the suite with `Json`, a strict
JSON reader in the test sources, since the JDK has none and JUnit stays the tests' one dependency. Moving the pin is a
change of its own, from a hub issue, and the report gives the count of cases run, which `HubVectorsTest` asserts. The
reader holds each file to the layout the README fixes, and the README's writer's reasons and writer's options to its
formats.

What a parse allocates is measured in the interpreter by `./gradlew parseAllocation`, which runs the
`*ParseAllocationTest` classes under `-Xint`; `test` excludes them and depends on it, so `build` runs both. Each figure
is the README's and is asserted as a ceiling, a figure of zero as zero: a call fails only by allocating more, since a
figure guards against a regression and a JDK that allocates less has made none. They are of one object layout, which
`parseAllocation` sets since JDK 27's default differs (and JDK 24 takes the flag only as experimental), and a thrown
refusal's of a stack made up to a fixed depth (`AllocationProbe.CALLER_DEPTH`), since the runner's is not. A message
is built without `String.format`, whose `Formatter` allocates differently on each JDK.

## A change

All work goes through a pull request: a branch off `main`, a pull request against `main`, and nothing committed to
`main` directly. A commit to a branch waits for nothing.

A pull request of code is assessed by an agent that did not write it, one given this repository and the pull request
and nothing else, and its assessment is a comment on the pull request. Code is everything but prose: sources, tests,
the build, the workflow and the scripts. A pull request of documentation alone, the Markdown files, needs no
assessment. The hub's manager merges, as a merge commit, when the assessment is clean and CI is green for the head
commit. A finding goes back to the writer, and the pull request is assessed again.

Whoever writes a change does not assess it and does not merge it.

### Before a pull request

Run these and report the results; fix what fails.

1. **Tests for the area, then `./gradlew build`, on Java 21 and on the latest Java installed.** The build compiles for
   21 whichever JDK runs it, and the tests run on that JDK: `JAVA_HOME=<jdk> ./gradlew build` for each. `build` runs
   javadoc, so a dangling `{@link}` fails here. Count the tests that ran from `build/test-results`, not the last line.
2. **A fix's test fails without the fix.** Undo the main-code change in the working tree, rerun the new test, watch it
   fail, restore. Say in the report that you did. A test that passes either way guards nothing.
3. **`scripts/check-line-length.sh main`**: lines the branch adds over 125 *characters*. Long lines already in a
   touched file are not this change's to fix.
4. **Comments in every edited class say why, never what**: the ones the edit made untrue or unnecessary are deleted,
   and none was added to describe the change (Conventions).
5. **`README.md` says what the library now does.** A change a caller can see changes the README in the same pull
   request.
6. **This file's invariants are updated only if an invariant changed**, and each still names the test that holds it.
7. **Check the hub's open issues**, which are the outstanding work (`gh issue list -R ltr8-io/ltr8-internet`). Ask of
   *each* "does this branch settle it, or make it false?", not only the issue the work started from, and name each
   one that it does in the report, for the manager. Closing an issue is the hub's.

### The pull request

1. The issue at the hub that the work starts from (`gh issue view <n> -R ltr8-io/ltr8-internet`): the defect or the goal,
   with the reproduction, and the durable record of *why*. It exists before the work does. No issue is opened in this
   repository; where the work has none at the hub, say so and wait for it.
2. One commit, or the cadence the manager set; the message ends `Refs ltr8-io/ltr8-internet#N`, then the co-author line.
   Never a closing keyword (`Closes`, `Fixes`), in the commit or in the pull request: it would close the hub issue at
   the merge, and an issue that names ports closes when its fix is released in every port it names.
3. `git push -u origin <branch>`, then `gh pr create --base main`.
4. CI, matched to the head commit: `gh pr checks --watch` can return at once with the *previous* commit's finished
   run.

   ```
   SHA=$(git rev-parse HEAD)
   gh run list --commit "$SHA" --json databaseId,status,conclusion
   gh run watch <id> --exit-status        # never piped: a pipe reports the last command's status
   ```

   Report the pull request's link and the conclusion for that SHA. Then stop: the assessment and the merge are not
   the writer's.

## Releasing

A release waits for the owner's word for that version, and it is the one thing here that does. It goes to Maven
Central as one signed archive, and once published it is permanent. A minor or major version is the project's: every
port releases it together, each by its own steps, under the rules of the hub's `docs/releasing.md`, and a port with
nothing to change still releases the number. A patch is this port's own: it is released here alone, by the same steps,
and moves no other port's number. Only Gradle's own plugins take part; the upload is `curl`.

1. A pull request sets `version` in `build.gradle.kts` to the release, and its merge commit is tagged `v<version>`.
2. `./gradlew centralBundle`, on that tag, makes `build/central/ltr8-internet-<version>-central-bundle.zip`: the jars, the
   POM and the module metadata, each with its signature and checksums. It refuses a snapshot. The signer is the `gpg`
   on the path, with its default key or the one `signing.gnupg.keyName` names in `~/.gradle/gradle.properties`. A
   machine with no keyring passes the private key, ascii-armoured, in `ORG_GRADLE_PROJECT_signingKey` and its
   passphrase in `ORG_GRADLE_PROJECT_signingPassword`.
3. `scripts/upload-central-bundle.sh <the zip>` uploads it, with a Central Portal user token in
   `CENTRAL_TOKEN_USERNAME` and `CENTRAL_TOKEN_PASSWORD`. Maven Central validates the bundle and holds it.
4. The owner publishes the held deployment in the Central Portal. Nothing else publishes it.
5. A pull request sets `version` to the next snapshot, and the README's coordinates name the version released.

## Conventions

- Java 21, and no runtime dependency outside the ltr8 family; JUnit (Jupiter) for tests only.
- **A comment says why, never what.** The code says what it does and a test's name says what must hold. A comment
  earns its place with the invariant a reader would break or the reason the obvious alternative is wrong. Present
  tense, current contract: no dates, no "used to", no "no longer". An edit deletes the comments it makes untrue.
- Public API (the exported package) is the one place a comment says what: what a caller may pass and what comes back.
  Javadoc and the README describe each RFC in words that read without the RFC.
- A behaviour is pinned by a test that asserts results exactly, and a fix's test is shown to fail without the fix.
- Lines are at most 125 characters, comments and code.
- No literal control, BOM, NEL, LS or PS character and no lone surrogate in source or tests: `\uXXXX` escapes.
- Every jar carries `LICENSE` and `NOTICE` in its `META-INF`. `LICENSE` is the one every ltr8 repository carries.

## Invariants

Each is easy to break silently; the test that holds it is named, or it says that review does.

- The port passes the hub's conformance suite, every case, skipping none: it declares no capability lacking
  (`HubVectorsTest`, through `HubSuite`, at version 3 of the case format). A failing case is a defect of the port or
  of the case, and either is a hub issue; neither the reader nor the case is bent to pass. Every call of the library
  goes through `Entries.ask`, which finds the method by the name it records, the class, the method and its parameter
  types and the site, and calls it, so a call cannot be swapped for a sibling without its name changing; it holds a
  site of a place to a text of the place's class, and a `STANDARD` site to the class's `STANDARD`. A case asks
  exactly the names its shape requires (`HubVectorsTest.required`, found from the classes' public methods): every read,
  `tryRead`, `readString`, `readValue` and `isValid` of the format, of a `String`, a `StringBuilder` and a `CharBuffer`,
  of a range of a larger `String` and `CharBuffer`, and of octets, whole and of a range, where the text is UTF-8,
  each range asked again between two of each character that continues the format's grammar
  (`HubVectorsTest.CONTINUING`), so that a read past the range or before it changes the answer; of
  `STANDARD` where the case sets no option, of the format of its options, and of the same built with the caller's
  refusals; the write of the text and its check; every write and check of the value read, of a case's `value`, and of
  the value read again without the options on the value, by the value, its parts and into octets; the read back of an
  accepted case's `written` by each format that wrote it, or by the networks' `parse` and `Idna.decodePunycode`, to
  the value read (`HubVectorsTest.readBack`); and the plain writes, `InternetAddress.text` and the networks'
  `writeText`, of a case of no option. A value's own text, `text()` and `toString()`, is no write the hub's README
  asks, and is not asked. The suite asks each name as
  often as `hub-asked.txt` holds, makes as many comparisons of each kind as `HubVectorsTest.TALLIES` holds, and asks
  every public form of the formats but those `NOT_ASKED` names with its reason. `HubRunnerTest` plants a wrong answer
  of every kind on every name the suite asks, and each fails a case that asked it. Punycode is asked of the quiet
  `Idna.decodePunycode` and `encodePunycode`, held to the verdict, and of `Idna.readPunycode` and `writePunycode`,
  held to the reason, or the limit with its figure, and the index: a read's `TOO_LONG` at 0 and a write's at none,
  which `HubAnswers` gives as a refusal of its own kind, `LIMIT`. When the pin moves, `build/hub-asked.txt` is what
  the run asked: its differences from the resource are read and agreed before it is copied over. A new entry point
  joins the reader with its change.
- `Iri` rewrites nothing: no resolution, normalisation, case folding or percent-decoding; callers compare as written.
  A value type is equal by its value instead -- `HostName` by name in either label form and `Host.Address` by octets
  (`IriTest.equalityIsTheText`, `HostTest.anIpv6AddressComparesByItsOctets`).
- IDNA2008 maps nothing: `HostName` refuses what is not already a valid label and names the fix. UTS #46's mapping
  (and `java.net.IDN`, which is IDNA2003) are never used (`HostNameTest.uppercaseBeyondAsciiIsRefusedWithItsFix`,
  `aFullwidthSpellingIsRefused`). A rule of a label's places counts characters, not `char`s: the reserved hyphens are
  its third and fourth (`ReservedHyphensTest`).
- `Idna` reads `ltr8-unicode-identifier` through its public API alone, and no public signature here names one of its
  types, nor one of ltr8-unicode-units', which keeps both dependencies `implementation` and the module's requirements
  not transitive (`PublicSurfaceTest.noPublicSignatureNamesATypeOfTheDependency`,
  `theModuleExportsTheOnePackageAndRequiresTheBaseAndTheTwoUnicodeLibrariesAlone`). `IdnaDerivationTest` holds the
  derivation to IANA's Unicode 12.0 table, and it and `BidiRuleTest` hold the contextual rules and the Bidi rule to
  characters beyond the BMP, which the suite's cases of them do not hold. Its checks keep
  `ltr8-unicode-identifier`'s rules: a label that passes allocates nothing for a refusal it does not make
  (`NameParseAllocationTest.idna`), data never throws and answers with the refusing value, and `null` or an index out
  of bounds throws at entry (`IdnaInvalidInputTest`).
- Never delegate to `java.net.URI` (RFC 2396, no non-ASCII host) or `InetAddress`'s literal parsing (leading
  zeros, short forms, bare integers). A JDK type holds a value, never judges text: `Iri.toJavaUri` converts a
  value already read, one method for both grammars, and `URI`'s refusal is a `JavaUriConversionException`, never
  a syntax one. `JavaUriConversionTest` holds it to `LegacyJavaUri`, the conversion per grammar it replaced.
  `Iri.fromJavaUri` is the reverse: the `URI`'s `toString()` read through the `IriFormat` it is given, refused as
  that format refuses the text, never percent-encoded, since `URI.equals` holds a character and its escaped octets apart
  and the round trip back through `toJavaUri` is to an equal `URI`. The one exception is a `URI` with no scheme whose
  first path segment holds a `:`, as `relativize` makes, which is read with `./` before it, as RFC 3986 §4.2 writes such
  a reference, so that it is not read as a scheme; it then converts back to a `URI` that is not equal, which RFC 3986
  §5.2 resolves alike against every base and `URI.resolve` against every hierarchical base with a scheme. The `./`
  is part of the text read, counted toward `maxLength` and in a refusal's index (`IriFromJavaUriTest`).
- **A refusal holds nothing of the text**: its message states the reason, the index and a length or a bound, a
  host's, a reference's and a host and port's detail names a label by its number and a character by its index, and no
  accessor answers the text, a value read from it or a character of it (`Idna.Violation` has no code point). A
  message holds no message of the JDK's: `java.net.URI`'s words are `JavaUriConversionException.reason()`, and not
  its message. A refusal's cause is the library's own refusal or none, never the JDK's exception, which holds the text
  whole, and none has a suppressed exception (`RefusalHoldsNothingOfTheTextTest`, over every format and path). A
  caller that would show the text quotes it itself, with ltr8-unicode-units' `Quote`.
- Every format's `ReadRefusal` and `WriteRefusal` has every method abstract, each answering the exception to throw,
  and no static but `throwing()`: a throwing default would throw where a caller's lambda meant to answer
  (`FormatSurfaceTest.aFormatIsMadeByItsBuilderAndARefusalAnswersAnException`, `CallerFunctionsTest`).
- A format's refusals are bound once, by its builder's `readRefusal` and `writeRefusal`, and a value function is given
  to the one read that takes it, `readValue` or `tryReadValue`; no public read outside a format takes a function and no
  type is a reader (`PublicSurfaceTest.noReadOutsideAFormatTakesAFunctionAndNoReaderBindsThem`). A read captures
  nothing: `tryRead…` and `isValid` hand the engine an `Answer`, a constant, in place of the refusal, and never call
  the format's (`CallerFunctionsTest`, the `…ParseAllocationTest` classes). A constant, a format's `STANDARD` or an
  engine's, is declared after every static its construction reads: a static is null until its own declaration has
  run, and a constant built before it holds null. `UriTemplateFormat.ReadRefusal.throwing()` words its exception from
  the `bound` it is handed, the format's `maxLevel`, and never from the template's level, which is read from the text
  (`CallerFunctionsTest.theThrowingTemplateRefusalNamesItsFormatsMaximum`). A constraint exception's `bound()` is the
  figure the format's refusal function is handed as `bound`, or -1 where it is handed none, and no figure read from
  the text (`ConstraintBoundTest`, `RefusalHoldsNothingOfTheTextTest.noBoundsRefusalHoldsTheFigureReadFromTheText`); a
  format's `maxLengthCeiling()` and its builder's check are one figure, `LengthBound.ceiling` (`MaxLengthCeilingTest`).
- A value function may not answer null: every read through it, `readValue` and `tryReadValue` alike, throws a
  `NullPointerException` whose message is `the value function answered null`. The format checks the answer the engine
  hands back, which is the function's own, unread, so a read never answers null and an empty `tryReadValue` is always
  a refusal (`CallerFunctionsTest.aValueFunctionThatAnswersNullIsANullPointerExceptionOfTheOneMessage`).
- Every format refuses one way, a `…SyntaxException` with a `reason()` code and an `index()` that every port of the
  library agrees on, and a value outside a format's options that judge a value is a `…ConstraintException`, another
  type. An option that narrows what the grammar reads, `refuseIdn`, `refuseNoPort`, `refuseRelative` and
  `refuseFragment`, false until set, refuses as syntax in its place in the format's order, before every constraint but
  a length (`NameAndReferenceFormatTest`, `HostPortTest`). A format's
  two kinds are one sealed base, `InternetAddressParserException` and the rest, which permits exactly them; a host's
  and a host name's base, `HostParserException`, permits the one kind, `HostSyntaxException`, since no option of
  theirs judges a value; an EUI's one kind has no base, and
  a refusal that is no parse's (`UriTemplateExpansionException`, the conversions', and `InternetTextException`, a
  write's refusal of a value its form has no text for) stands outside every base
  (`PublicSurfaceTest.eachBaseIsSealedOverItsKindsAndHasNoMemberOfItsOwn`, `RefusalKindsTest`). A host's and a
  reference's exception also carry `detail()`, the sentence naming what is wrong, which a caller may show and which is
  not the contract. The non-throwing forms (`tryRead…`, `isValid`, `isWritable`) never catch: every
  judgement answers a refusal as a packed `long` of reason and index, and only the throwing form builds an exception
  from it. A host's and a reference's sentence is built by reading the text again (`HostSyntaxException.detail`,
  `IriSyntaxException.detail`), since a refusal function is handed the reason and index alone, under the option that
  gives the reason where one does (`INTERNATIONALIZED_LABEL`, `MISSING_PORT`, `MISSING_SCHEME`, `FRAGMENT`); a host and
  port's syntax refusal is also handed the host's reason, an `Optional` present for `HOST` and `HOST_TOO_LONG` alone
  and one of `HostPortSyntaxException`'s constants, so that handing it allocates nothing, and
  `HostPortSyntaxException.detail` takes it in place of an option (`HostPortHostReasonTest`); the judgement builds
  its words only when asked for them (`HostJudgement.WORDS`, `IriGrammar.WORDS`), and a read that is not asked
  allocates nothing for a refusal, which the `…ParseAllocationTest` classes measure. An internationalized label is
  the exception: its IDNA2008 checks answer with an `Idna.Violation` and a predicate, asked for or not.
  `Iri.tryToJavaUri` is the one that catches, since `java.net.URI` answers only by throwing; it builds no exception
  of its own. `AddressScannerEquivalenceTest` holds the scanners to a regex-and-split oracle of the same RFC
  productions; `HostEquivalenceTest` and `IriEquivalenceTest` hold the host and reference judgements to
  `LegacyHostName` and `LegacyIriGrammar`, a throwing implementation of each kept as the oracle, message for message.
  An oracle sees no defect in what it shares with the code it judges: `LegacyHostName` has `HostName`'s own checks of
  a U-label, which `HostRefusalTest` and the suite hold, but for the reserved hyphens, which it finds by a pattern
  and `ReservedHyphensTest` holds to stated answers; and it calls `Idna` and `Punycode`, which `IdnaDerivationTest`,
  `BidiRuleTest` and `PunycodeTest` hold to stated answers, and `LegacyIriGrammar` has `IriGrammar`'s `ucschar` and
  `iprivate`, which `IriTest.everyCharacterBeyondAsciiIsJudgedByRfc3987sRanges` holds to the ABNF's ranges.
- A reference, a template and a mailbox of any dot-atom domain are held to a length before any character is judged, and
  nothing else is: ltr8-unicode-units' two questions of a length in code points (`CodePoints.isLongerThan`,
  `isShorterThan`, over a text and over octets), asked through `LengthBound` in the engine's `read` and never in the
  grammar's, which words a refusal from a text of a length some format took (`LengthBoundTest`, `LengthCountTest`).
  Neither question is made from the other, and neither answers a length: a bound of n reads at most 2n units or 4n
  octets, and the tests count what is read. A label's 63, a name's 253 and a local part's 64 are octets, as their
  standards state them, and are no option. A text refused for one was not parsed, so its exception has no value. A
  value made, an expansion and a `java.net.URI` converted are no text read (`LengthBoundTest.whatIsNoTextReadHasNoBound`).
- What takes time that grows with the square of a text is bounded before it runs: a label is refused by its size before
  its other checks (`LabelLengthTest`), and Punycode by itself at 256 code points, read and written (`PunycodeTest`).
- Punycode has one decoder and one encoder, `Punycode.decoded` and `Punycode.encoded`, which the quiet forms, the host
  name's reads and the forms that throw share. The decoder builds its exception only where it is asked why
  (`readPunycode`), so the quiet forms and the host name's reads allocate nothing more for a refusal; each form that
  throws throws exactly where its quiet form is empty (`PunycodeRefusalTest`).
- An address, a network and an EUI are read twice over: an admit-only reader (`AddressGrammar.admitIpv4`,
  `admitIpv6`, `MacAddress.read`) that takes a `CharSequence` or a `byte[]` and yields numbers, and the scanner, the
  one judge of a refusal's reason and index, run only on what the reader did not admit. Change the language of either
  and `AdmitOracleTest` fails: the two must admit exactly the same texts, and the scanner accepting what the reader
  refused is an `IllegalStateException`. Options are judged on the numbers (`Networks`), never on a built value
  (`AddressParseAllocationTest`).
- One grammar per form: `Iri`'s IPv6 literals and IPv4 hosts are read by `InternetAddress`'s own reader,
  `AddressGrammar` (`IriTest.anIpHostIsExactlyWhatInternetAddressReads`).
- A character of a sequence is read by `Octets.at`, never by the sequence's own method, which is an interface call in a
  program that passes sequences of several types, and several times as slow for a `String` (`CharacterReadTest`, over the
  sources).
- Text is a `CharSequence`, read by `Octets.at` within `[from, to)` and never by `toString()`, `subSequence()`,
  `indexOf` or `substring` short of building a value or a refusal, and a refusal's index is into the caller's
  sequence; the unranged form is the ranged one over `[0, length)`. The one exception is a host-name label beyond
  ASCII or an A-label, decoded to a `String` for IDNA2008. `CharSequenceInputTest`, and
  `HostPortAndUriTemplateInputTest` for a host and port and a template, hold it with a sequence that throws on a copy
  or an out-of-range read. A range may end between a surrogate pair's halves, and the second is not read
  (`CharSequenceInputTest.aRangeThatCutsASurrogatePairIsRefusedAtTheHalfItHolds`).
- Every format but a URI Template, which is read once and expanded many times, also reads a range of a `byte[]` as
  UTF-8 (`Octets`), through each of its reads, `tryRead`s and its `isValid` of `(byte[], from, to)`: strict UTF-8,
  with no overlong form and no encoded
  surrogate (`OctetsTest`). Octets that are no UTF-8 count as ltr8-unicode-units counts them, each maximal subpart of an
  ill-formed sequence one character no format admits, so a host-name label counts `E2 82` as one of its 59
  (`OctetsTest.theTextOfOctetsAndAnIndexIntoItCountAlike`, `HubVectorsTest`'s `octets.labels`); the JDK's decoder
  decodes only octets that are UTF-8, since it substitutes one U+FFFD for two octets of an encoded surrogate. A
  refusal's index is then in octets (`CallerFunctionsTest.aHostNamesRefusalOverOctetsIsIndexedInOctets`,
  `aReferencesRefusalOverOctetsIsIndexedInOctets`, and `HubVectorsTest` over the suite), and over text in `char`s, two
  of them for a character beyond the BMP (`HostNameTest.aRefusalAfterACharacterBeyondTheBmpIsIndexedInTheTextsOwnUnits`,
  `MailboxTest.anIndexAfterACharacterBeyondTheBmpIsInTheTextsOwnUnits`). A range that cuts a sequence is refused where
  the sequence begins, the octets after the range not read
  (`aHostNamesRangeOfOctetsThatCutsASequenceIsRefusedWhereItBegins`,
  `aReferencesRangeOfOctetsThatCutsASequenceIsRefusedWhereItBegins`).
- A hot read is sized for the JIT, which inlines a hot callee only under 325 bytes of bytecode: `MailboxParser.scan`
  keeps the host-name domain apart, and `Octets.string` the octets' decoding, and a `String` is searched by its own
  `indexOf` (`HostName.indexOf`, `plainLdh`). `HotReadSizeTest` holds these methods to the size. That a change to one
  is no slower is held by review: time it with each row in its own JVM against `main`'s classes, a read as well as
  an `isValid`, since the gap between them is the build.
- An engine handed the library's own value function (`HostName.value()`, `HostPort.value()`, `Mailbox.value()`,
  `Iri.NEW`) recognises it by identity and builds the value it has judged. `NameParseAllocationTest` holds a host
  name's read to one judgement, `HostPortTest.aParseJudgesTheHostOnce` a host and port's, and
  `MailboxCharSequenceTest.aReadJudgesTheMailboxOnce` a mailbox's. The first three called directly judge their range
  again, since a caller can hand them anything, so an equal lambda in their place judges twice
  (`HostNameTest.theValueFunctionCalledDirectlyJudgesItsRange`,
  `HostPortTest.theLibrarysValueFunctionCalledDirectlyJudgesItsRangeAgain`,
  `MailboxTest.theValueFunctionCalledDirectlyJudgesItsRange`). `Iri.of` trusts its boundaries, as the record's
  constructor does, so `Iri.NEW` by identity spares a call and no judgement.
- A mailbox's language is the owner's ruling, never a fix: by default RFC 5321's, its domain `HostName`'s to judge
  and nothing else's, so a mailbox and a host name never disagree on a domain. `allowDotAtomDomain` is the pattern
  the default replaced, `LegacyMailboxPattern`, which `MailboxEquivalenceTest` holds it to; `allowInternationalized`
  widens `atext` and lets the domain hold U-labels. The judging order and the reasons match the `ltr8-internet` hub's
  mailbox cases (`HubVectorsTest`, `MailboxTest.theJudgingOrder`). Its scanner answers the `@`'s index or a refusal
  with the sign bit set, and a read copies the range once, into the value (`MailboxCharSequenceTest`).
- `HostPort` judges its host through `HostGrammar.judge`, a packed copy of `HostGrammar.read`'s routing (an IPv6
  host's numbers it leaves to `AddressGrammar.admitIpv6`, with the port's `:` passed in place of a prefix length),
  so that no function capturing the port is made per call. Change how `Host` routes a text and change both:
  `HostPortTest.hostGrammarsPackedJudgementIsHostsReading` holds them to one verdict, and `HostPortSyntaxException`'s
  cause is built by `HostSyntaxException.of` from the host's reason the read hands it, with no second judgement, and
  throws where the two readings disagree.
- `UriTemplate` refuses a literal `'`, as RFC 6570 §2.1's ABNF does, though two cases of the uritemplate-test corpus
  expect it read; an exploded pair with an empty value follows §3.2.1, not Appendix A's hint. Neither is a bug to fix
  toward the corpus or the hint: the README's table is the ruling
  (`UriTemplateTest.eachRefusalNamesItsReasonAndIndex`, `anExplodedPairWithAnEmptyValueIsItsNameUnlessFormStyle`, and
  `HubVectorsTest`).
