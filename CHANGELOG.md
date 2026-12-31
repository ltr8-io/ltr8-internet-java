# Changelog

What each version of `ltr8-internet` changed. Its `MAJOR.MINOR` is the project's, the same in every port; its patch
is this port's own.

## 1.1.0 - YYYY-MM-DD

What a caller of 1.0.1 gains, loses and must change.

- **A constraint refusal's `bound()` answers the option's figure, as a `long`.** `HostPortConstraintException.bound()`
  and `CidrConstraintException.bound()` are new: a host and port's `minPort` or `maxPort`; a network's `minPrefix` or
  `maxPrefix` for `MIN_PREFIX` and `MAX_PREFIX`, and -1 for `ZERO_HOST_BITS`, `WITHIN` and `EXCLUDING`, which have no
  figure. Each is the figure the format's refusal function is handed as `bound`. `UriTemplateConstraintException.bound()`
  answers the format's `maxLevel` for `MAX_LEVEL`, where it answered -1, and the message states that bound and not the
  template's level, which is read from the text: `the template's level is above the maximum, 2`, where it was
  `the template is a Level 3 template, above the maximum, 2`. `bound()` of `IriConstraintException`,
  `MailboxConstraintException` and `UriTemplateConstraintException` is a `long`, where it was an `int`, as `count()`
  is: a caller that kept it in an `int` casts it. A caller that told a length from another constraint by
  `bound() == -1` matches `constraint()`. No exception carries a figure read from the text: a port, a prefix length or
  a template's level.
- **A format with a `maxLength` answers its ceiling.** `IriFormat.maxLengthCeiling()`,
  `UriTemplateFormat.maxLengthCeiling()` and `MailboxFormat.maxLengthCeiling()`, a `long`, answer the greatest
  `maxLength` the builder takes: 65,536, 65,536 and 8,192. A `MAX_LENGTH` refusal whose `bound()` is the format's
  `maxLengthCeiling()` cannot be moved by raising the option.

- **Punycode is read and written by forms that throw, which say why.** `Idna.readPunycode(String)` and
  `Idna.writePunycode(String)` read and write as `decodePunycode` and `encodePunycode` do, which keep their answers,
  and throw exactly where those answer empty. A read throws a `PunycodeLimitException` of a text of more than 256
  code points, before any of it is read: `limit()` `TOO_LONG`, `bound()` 256, `index()` 0. It throws a
  `PunycodeSyntaxException` of a text that is no Punycode: `reason()` `NOT_BASIC`, `DIGIT`, `TRUNCATED`, `OVERFLOW`
  or `CODE_POINT`, and `index()` where. A write refuses in this order, naming no index: a text of more than 256 code
  points, the `PunycodeLimitException` with `index()` -1; a text holding a lone surrogate, an
  `InternetTextException` of the new reason `CODE_POINT`; a text whose Punycode would pass 256 code points, the
  `PunycodeLimitException` again. `PunycodeParserException`, new, is sealed over the two Punycode kinds. A switch over
  `InternetTextException.Reason` with no `default` meets `CODE_POINT`, which no format's write gives.

- **Four options that narrow a read are renamed, reversed and refuse as syntax.** `allowIdn`, `allowNoPort`,
  `allowRelative` and `allowFragment`, each true until set and each refusing as a constraint with no index, are
  removed, with no alias. In their place `refuseIdn` (`HostNameFormat`, `HostPortFormat`), `refuseNoPort`
  (`HostPortFormat`), `refuseRelative` and `refuseFragment` (`IriFormat`) are each false until set, so a format that
  set none reads as before. A caller moves `allowX(false)` to `refuseX(true)`, and drops `allowX(true)`, which was the
  default. Each refuses as a `…SyntaxException` of a new reason: `HostSyntaxException.Reason.INTERNATIONALIZED_LABEL`
  at the label's start; in a host and port, `HOST` at the same index, its cause the host name's
  `INTERNATIONALIZED_LABEL`; `HostPortSyntaxException.Reason.MISSING_PORT` at the text's length, for `host` and
  `host:`; `IriSyntaxException.Reason.MISSING_SCHEME` at 0; and `IriSyntaxException.Reason.FRAGMENT` at the first `#`.
  Each is judged in its place in the format's order, before every constraint but a length: `refuseIdn` within a
  label after its size and before IDNA2008's checks, so `xn--a.example` and `BÜCHER.example` are refused at 0;
  `refuseNoPort` after the host and before the port's characters, so `example.com:x` is `PORT` at 12;
  `refuseRelative` before every component, and under the URI grammar after `NON_ASCII`; `refuseFragment` after every
  fault before the `#` and before every fault after it, and under the URI grammar after `NON_ASCII` wherever it
  stands. A caller that caught a `…ConstraintException` for one catches the `…SyntaxException`, or matches its reason.
  A `minPort` or `maxPort` admits a value with no port, as before. A write refuses a value as the read of its text
  would, at `WriteRefusal.syntax`, handed the text the write would have appended and the index into it.
- **The constraints of the four are removed.** `HostPortConstraintException.Constraint.ALLOW_IDN` and
  `ALLOW_NO_PORT`, and `IriConstraintException.Constraint.ALLOW_RELATIVE` and `ALLOW_FRAGMENT`; a switch over them
  loses the arms. `HostPortFormat.ReadRefusal.constraint` and `WriteRefusal.constraint`, which only the two of a host
  and port reached, are removed, so a caller's refusal overrides `syntax` and `bound` alone. A host name has no
  constraint left: `HostNameConstraintException`, its `Constraint`, `HostNameRefusal`, and
  `HostNameFormat.ReadRefusal.constraint` and `WriteRefusal.constraint` are removed. `HostParserException` stays, and
  permits `HostSyntaxException` alone. `HostNameFormat`'s `ReadRefusal` and `WriteRefusal` have the one method
  `syntax`, so a lambda is one.
- **A host and port's syntax refusal is handed the host's reason.** `HostPortFormat.ReadRefusal.syntax` and
  `WriteRefusal.syntax` take, last, an `Optional<HostSyntaxException.Reason>`: for `HOST` and `HOST_TOO_LONG` the
  reason of the library's own refusal's cause, under the format's options, `refuseIdn` among them, and empty for
  every other reason. A caller's refusal words it in one line,
  `HostPortSyntaxException.detail(text, from, to, reason, index, host)`. `ReadRefusal.throwing()` and
  `WriteRefusal.throwing()` must be handed the `host` the refusal was handed: a null one is a
  `NullPointerException`, and an empty one with `HOST` or `HOST_TOO_LONG`, a present one with any other reason, or a
  host's reason the text is not refused for an `IllegalArgumentException`.
- **`HostPortSyntaxException.detail(text, from, to, reason, index)`, 1.0.1's, is removed.** It read with no option,
  and so worded another cause for a `HOST` refused under `refuseIdn`. In its place a caller calls
  `detail(text, from, to, reason, index, host)`: inside a refusal function with the `host` it is handed; outside one
  with `Optional.empty()` for a reason that is not the host's, and for `HOST` or `HOST_TOO_LONG` the reason of the
  exception's cause, `e.getCause() instanceof HostSyntaxException cause ? Optional.of(cause.reason())
  : Optional.empty()`. A caller that holds only the text, the reason and the index of a `HOST` has no host's reason,
  and reads the text again to get it.
- **A host name `refuseIdn` refuses allocates less.** It is refused before IDNA2008 judges the label: a throwing read
  of `bücher.example` allocates 3,256 bytes, where it allocated 5,160, and its `tryRead`, its `isValid` and a refused
  write of its text allocate nothing, where they allocated 2,368.

- **The parsers and the statics that read are removed.** `InternetAddressParser`, `CidrNetworkParser`,
  `HostNameParser`, `HostParser`, `HostPortParser`, `IriReferenceParser`, `MailboxParser`, `MacAddressParser` and
  `UriTemplateParser`, with their builders, `reading`, `violation` and constants (`IPV4`, `IPV6`, `ANY`, `SMTP`,
  `URI_REFERENCE`, `IRI_REFERENCE`); the eleven refusal interfaces (`Inet4AddressRefusal` and the rest), with their
  `of`, their `…Function` interfaces and `throwing`; and the statics that read, wrote or built a parser:
  `parse`, `tryParse`, `isValid` and `parser()` of `HostName`, `Host`, `HostPort`, `Mailbox` and `UriTemplate`;
  `parseIpv4`, `tryParseIpv4`, `isIpv4`, `writeIpv4`, `ipv4Parser()` and the IPv6 forms of `InternetAddress`;
  `parseEui48`, `tryParseEui48`, `isEui48`, `writeEui48`, `eui48Parser()` and the EUI-64 forms of `MacAddress`;
  `Iri.parse`, `tryParse` and `isValid` of a grammar, `Iri.uriParser()` and `iriParser()`; and
  `CidrInet4Network.parser()` and `CidrInet6Network.parser()`. Each has its equal on a format, which What the formats
  replace, below, lists. Kept are the networks' `parse`, `tryParse`, `isWellFormed` and `writeText`, which admit
  host bits, `InternetAddress.text`, `inet4Address` and `inet6Address`, the value functions `HostName.value()`,
  `HostPort.value()` and `Mailbox.value()`, the `…Value` interfaces, and every exception but `IriConversionException`
  and `HostNameConstraintException`, which the entry above removes.
- **A refusal answers the exception to throw.** Each method of a format's `ReadRefusal` and `WriteRefusal` returns a
  `RuntimeException`, which the read or the write throws: a refusal of 1.0.1 that answered a value for the parse to
  return has no equal, and such a caller uses a `tryRead`, which answers empty, or `isValid`. Each method is handed the
  format that refused after the text, so that a refusal reads the options back from it. A read's refusal is handed the
  very sequence the read was given, with the range, and a read of octets a `CharSequence` view of them, as in 1.0.1.
- **What a read's refusal is handed differs by kind.** A bound broken is refused at `bound`, handed the figure and the
  bound: a network's `MIN_PREFIX` and `MAX_PREFIX`, a host and port's `MIN_PORT` and `MAX_PORT`, and a template's
  `MAX_LEVEL`, which 1.0.1 handed to `constraint`, the network's with its address and prefix length and the template's
  with its level. A network's host bits are refused at `hostBits`, handed the prefix length, where 1.0.1's
  `constraint` was handed `ZERO_HOST_BITS`; `constraint` keeps `WITHIN` and `EXCLUDING`, handed no address, as an
  address's `constraint` is handed none. A `length` refusal is handed the text's length in code points and the bound,
  both `long`, where 1.0.1's was handed the bound alone, an `int`. `EuiFormat`'s `syntax` is handed no width,
  which is the format's `width()`. The default refusals throw 1.0.1's exceptions, of the same reasons and constraints.
- **An EUI-48 past 48 bits is refused.** `MacAddress.writeEui48(address, destination, offset)` of an address with a
  bit set above the 48th wrote its low 48 bits and returned `offset + 17`: `1L << 48` wrote `00-00-00-00-00-00`, and
  `-1L` `FF-FF-FF-FF-FF-FF`. `EuiFormat.STANDARD.write(destination, offset, address)` refuses it at
  `unwritable` with `EUI_WIDTH`, by default an `InternetTextException`, and writes nothing; and where the destination
  has too little room for such an address it refuses it so, where `writeEui48` threw an
  `IndexOutOfBoundsException`. An EUI-64 is written as `writeEui64` wrote it.
- **A text holding a lone surrogate is written as no Punycode.** `Idna.encodePunycode` of such a text answered
  Punycode its own `decodePunycode` refuses: `"\uD800"` gave `ib9b`, `"a\uDFFF"` `a-qo7g`, and `"a\uD800b"`
  `ab-zd9k`. It answers an empty `Optional`. A text of more than 256 code points is still refused before anything else
  of it is judged, and the surrogate is judged before any of the text is encoded, so a text within 256 code points
  whose Punycode would be longer is refused for the surrogate it holds. The answer is empty either way.
- **A null sink is named `sink`.** `InternetAddress.writeIpv4(address, sink)` of a null `StringBuilder` threw a
  `NullPointerException` whose message was `destination`; every format's `write` into a `StringBuilder` names it
  `sink`.
- **`Iri.fromJavaUri` and `Iri.tryFromJavaUri` take an `IriFormat`**, in place of an `Iri.Grammar`, and read the
  `URI`'s text through it, its options, its bound and its refusal with it. `IriConversionException` is removed: the
  format's refusal, by default an `IriSyntaxException`, is thrown in its place.
- **A `URI` with no scheme whose first segment holds a `:` is read with `./` before it.** `relativize` makes one:
  `URI.create("http://x/").relativize(URI.create("http://x/a:b"))` is the `URI` `a:b` with no scheme. 1.0.1's
  `Iri.fromJavaUri` answered the absolute reference `a:b`, of the scheme `a`; it answers the relative reference
  `./a:b`, as RFC 3986 §4.2 writes it, which by RFC 3986 §5.2 resolves to one target with the relative path `a:b`
  against every base. Its `toJavaUri()` is the `URI` `./a:b`, which `URI.equals` holds apart from `a:b`; `URI.resolve`
  resolves the two alike against every hierarchical base with a scheme, and not against an opaque base (`urn:x`) or
  some relative ones (`a`, the empty `URI`). A format that refuses a relative reference, or that admits only some
  schemes, refuses it. The `./` is part of the text read: it counts toward `maxLength`, so that such a `URI` of 8,191
  code points is refused under `IriFormat.STANDARD`, and a refusal's index and the text a caller's `ReadRefusal` is
  handed are of `./a:b`, not of the `URI`'s own text (`é:x` under the URI grammar is refused as `NON_ASCII` at 2).
- **`UriTemplate.expand` of an `IriFormat` answers an `Iri`**, in place of `expand` of an `IriReferenceParser<T>`,
  which answered what its parser built.
- **A value function that answers null is refused.** Every read through one, `readValue` and `tryReadValue` alike,
  throws a `NullPointerException` whose message is `the value function answered null`, the same in every format, where
  a parser bound to it by `reading` returned null from `parse` and answered empty from `tryParse`.
- **An accessor answers what holds in the format.** `maxLength()` answers the bound in force as a `long`, and
  `minLength()` the least in force, 0 until one is given: a mailbox's `maxLength()` is 1,024 in every mode, where 1.0.1's
  `MailboxParser.maxLength()` was empty without `allowDotAtomDomain` and its `minLength()` empty until given, and a
  reference's and a template's were `int`s. The sides' bounds keep every mailbox the default format admits within 318
  code points, so no longer text is admitted. `minPrefix()` and `maxPrefix()` answer an `OptionalLong`, in place of an
  `OptionalInt`; `within()`, `excluding()` and `IriFormat.schemes()` an `Optional` of the list, empty until given, in
  place of the list, empty until given. An empty `excluding` list is unset: `excluding()` answers an empty `Optional`.
- **Length and prefix options take a `long`.** `minLength` and `maxLength` of the mailbox, reference and template
  formats, and `minPrefix` and `maxPrefix` of the network formats; ports and `maxLevel` stay `int`.
- **`isWritable` replaces `violation`.** Each format's `isWritable(value)`, and `isWritable(parts...)` where it
  writes parts, answers whether that write would succeed, where `violation(value)` answered the constraint broken; it
  never throws, answers false for null and calls no refusal. `EuiFormat`, `MailboxFormat` and `HostFormat`,
  whose parsers had no `violation`, have it too, and every format has `isWritable(CharSequence)`.
- **A builder's message names the format.** `schemes is empty, so the parser would admit nothing` is
  `schemes is empty, so the format would admit nothing`, and the same of `within`.
- **A null scheme is named.** `IriFormat.Builder.schemes` of a list that holds null throws a `NullPointerException`
  whose message is `schemes holds null, at index ` and the index, where 1.0.1's `List.copyOf` threw one with no
  message; of a null list, its message is `schemes`.
- **A format of each type reads it and writes it, under one set of options.** `EuiFormat`, `Ipv4AddressFormat`,
  `Ipv6AddressFormat`, `Ipv4NetworkFormat`, `Ipv6NetworkFormat`, `HostNameFormat`, `HostFormat`, `HostPortFormat`,
  `MailboxFormat`, `IriFormat` and `UriTemplateFormat` are each made by a builder of the options the parser had, under
  their names but for the four renamed above, with a `readRefusal` and a `writeRefusal`, and each has a `STANDARD` of
  no option set. Each reads its type, a caller's value through a value function given at the read (`readValue`), and
  the text as given (`readString`), each with a `tryRead` beside it and `isValid`, of a whole `CharSequence`, of a
  range of one and of a range of a `byte[]`, but a template, which reads no octets. Each writes the value, its parts
  and a `String` into a `StringBuilder`, and an address, a network and an EUI into a `byte[]` too, refusing what its
  read would refuse, and `isWritable` answers whether a write would succeed. `EuiFormat.Width` chooses EUI-48 or
  EUI-64.
- **A write refuses through the format's `WriteRefusal`, which is new.** It is handed the caller's own `String`, or
  the text the write of a value would have appended, spelled only once the write is refused; a write's `length` is
  handed no text. A value with no text, an IPv6 address with a scope, a prefix length outside 0 to the width, a port
  outside -1 to 65535 and an EUI of another width, is refused at `unwritable(format, InternetTextException.Reason)`,
  handed nothing of the value. The library's own refusal throws the new `InternetTextException` of that reason,
  `SCOPED_ADDRESS`, `EUI_WIDTH`, `PREFIX_LENGTH` or `PORT`, with no index and no cause.
- **A refusal for a text's length carries the length.** `IriConstraintException.count()`,
  `MailboxConstraintException.count()` and `UriTemplateConstraintException.count()`, a `long`, answer the code points
  of the text a `MIN_LENGTH` or `MAX_LENGTH` was held to: of the text or the range read, the octets' code points of a
  read of a `byte[]`, or of the text a write would have written. Every other constraint, `SCHEMES` or `MAX_LEVEL`
  among them, answers -1. The message is as it was, and states the bound alone. A throwing read refused for its length
  allocates 2,904 bytes, where it allocated 2,896, for the field.

### What the formats replace

The parsers, their builders, `reading`, the refusal interfaces and the statics that read, wrote or built a parser of
1.0.1 are removed, and each type is read and written by its format alone. Each removed name has its equal on a format:

| Removed | Its replacement |
|---|---|
| `MacAddress.parseEui48`, `tryParseEui48`, `isEui48` | `EuiFormat.STANDARD`'s `readBytes`, `tryReadBytes`, `isValid` |
| `MacAddress.parseEui64`, `tryParseEui64`, `isEui64` | the same of `EuiFormat.builder().width(Width.EUI_64).build()` |
| `MacAddress.writeEui48(address, destination, offset)` | `EuiFormat.STANDARD.write(destination, offset, address)`, which refuses an address with a bit set above the 48th, as `writeEui48` did not: it wrote the low 48 bits |
| `MacAddress.writeEui64(address, destination, offset)` | the EUI-64 format's `write(destination, offset, address)` |
| `MacAddress.eui48Parser()`, `eui64Parser()`, `MacAddressParser` | `EuiFormat.builder()` |
| `InternetAddress.parseIpv4`, `tryParseIpv4`, `isIpv4` | `Ipv4AddressFormat.STANDARD`'s `readInet4Address`, `tryReadInet4Address`, `isValid` |
| `InternetAddress.parseIpv6`, `tryParseIpv6`, `isIpv6` | `Ipv6AddressFormat.STANDARD`'s `readInet6Address`, `tryReadInet6Address`, `isValid` |
| `InternetAddress.writeIpv4(address, destination, offset)` | `Ipv4AddressFormat.STANDARD.write(destination, offset, address)` |
| `InternetAddress.writeIpv4(address, sink)` | `Ipv4AddressFormat.STANDARD.write(sink, address)` |
| `InternetAddress.writeIpv6(high, low, destination, offset)` | `Ipv6AddressFormat.STANDARD.write(destination, offset, high, low)` |
| `InternetAddress.ipv4Parser()`, `ipv6Parser()`, `InternetAddressParser` | `Ipv4AddressFormat.builder()`, `Ipv6AddressFormat.builder()` |
| `CidrInet4Network.parser()`, `CidrInet6Network.parser()`, `CidrNetworkParser`, its `IPV4` and `IPV6` | `Ipv4NetworkFormat`, `Ipv6NetworkFormat`: `builder()`, `STANDARD` |
| `HostName.parse`, `tryParse`, `isValid`, `parser()`, `HostNameParser`, its `ANY` | `HostNameFormat`: `readHostName`, `tryReadHostName`, `isValid`, `builder()`, `STANDARD` |
| `Host.parse`, `tryParse`, `isValid`, `parser()`, `HostParser` | `HostFormat`: `readHost`, `tryReadHost`, `isValid`, `builder()`, `STANDARD` |
| `HostPort.parse`, `tryParse`, `isValid`, `parser()`, `HostPortParser`, its `ANY` | `HostPortFormat`: `readHostPort`, `tryReadHostPort`, `isValid`, `builder()`, `STANDARD` |
| `Mailbox.parse`, `tryParse`, `isValid`, `parser()`, `MailboxParser`, its `SMTP` | `MailboxFormat`: `readMailbox`, `tryReadMailbox`, `isValid`, `builder()`, `STANDARD` |
| `Iri.parse(text, grammar)`, `tryParse`, `isValid` | `IriFormat.STANDARD` for `IRI`, and `IriFormat.builder().grammar(Iri.Grammar.URI).build()` for `URI`: `readIri`, `tryReadIri`, `isValid` |
| `Iri.uriParser()`, `iriParser()`, `IriReferenceParser`, its `URI_REFERENCE` and `IRI_REFERENCE` | `IriFormat.builder().grammar(...)`, `IriFormat.STANDARD` |
| `UriTemplate.parse`, `tryParse`, `isValid`, `parser()`, `UriTemplateParser`, its `ANY` | `UriTemplateFormat`: `readUriTemplate`, `tryReadUriTemplate`, `isValid`, `builder()`, `STANDARD` |
| `UriTemplate.expand(variables, IriReferenceParser<T>)` | `UriTemplate.expand(variables, IriFormat)`, which answers an `Iri` |
| a builder's `reading(value, refusal)` | the value function given at the read, `readValue(text, value)`, and the refusal on the format's builder, `readRefusal(...)` |
| a refusal that answered a value, the parse answering it | a `tryRead`, which answers empty, or `isValid`: a format's refusal answers the exception to throw, a `RuntimeException`, and the read throws it |
| the eleven `*Refusal<T>` interfaces, their `of(...)` and `*Function` interfaces | each format's `ReadRefusal`, every method of which is handed the format after the text and its range |
| their `throwing()`, and `IriRefusal.throwing(grammar)` | `ReadRefusal.throwing()`, which words its exception from the format it is handed |
| `Inet4AddressRefusal.constraint(text, from, to, constraint, address)`, and the IPv6 address's of `high, low` | `constraint(text, from, to, format, constraint)`, handed no address |
| `CidrInet4NetworkRefusal.constraint(text, from, to, constraint, address, prefixLength)`, and the IPv6 network's of `high, low, prefixLength` | `constraint(text, from, to, format, constraint)` for `WITHIN` and `EXCLUDING`, `bound(text, from, to, format, constraint, prefixLength, bound)` for `MIN_PREFIX` and `MAX_PREFIX`, and `hostBits(text, from, to, format, prefixLength)` for `ZERO_HOST_BITS` |
| `HostPortRefusal.constraint(text, from, to, constraint)` of `MIN_PORT` or `MAX_PORT` | `bound(text, from, to, format, constraint, port, bound)` |
| `MailboxRefusal.length(text, from, to, constraint, bound)`, and the same of `IriRefusal` and `UriTemplateRefusal` | `length(text, from, to, format, constraint, count, bound)`, handed the text's length in code points |
| `UriTemplateRefusal.constraint(text, from, to, constraint, level)` | `bound(text, from, to, format, constraint, level, bound)` |
| `MacAddressRefusal.syntax(text, from, to, bits, reason, index)` | `syntax(text, from, to, format, reason, index)`, the width being the format's `width()` |
| each parser's `violation(value)` | `isWritable(value)`, and `isWritable(parts...)`, true where the format's write would succeed |
| `Iri.fromJavaUri(uri, grammar)`, `Iri.tryFromJavaUri(uri, grammar)` | `Iri.fromJavaUri(uri, format)`, `Iri.tryFromJavaUri(uri, format)`, which read the `URI`'s text through the format |
| `IriConversionException` | the format's refusal of the `URI`'s text, by default an `IriSyntaxException` or an `IriConstraintException` |

Each range form of a removed read, `parse(text, from, to)` and its siblings, is the same of the format's read. The
`Width` of the EUI-64 row is `EuiFormat.Width`. Kept, since no format's call equals them:
`CidrInet4Network.parse`, `tryParse`, `isWellFormed` and `writeText`, and the IPv6 network's, which admit and write a
network's host bits where a format refuses them; `InternetAddress.text`, `inet4Address` and `inet6Address`;
`HostName.value()`, `HostPort.value()`, `Mailbox.value()` and `Iri.of`; `Iri.toJavaUri()`, and `fromJavaUri` and
`tryFromJavaUri`, which take a format; and `UriTemplate.expand` of a function or a map, and into a `StringBuilder`. The
sealed bases of the refusals keep their names, `HostParserException` among them.

## 1.0.1 - 2026-12-17

- **Runs beside ltr8-unicode-identifier 1.1.0.** It depends on 1.1.0 and is compiled against it. 1.0.0 calls the
  `String` forms of `Unicode.nfc` and `Unicode.nfkcCasefold`, which 1.1.0 replaces with `CharSequence` forms, so 1.0.0
  throws `NoSuchMethodError` on reading a host name when a build resolves ltr8-unicode-identifier to 1.1.0, as Gradle
  does for a build that depends on 1.1.0 itself. 1.0.0 runs with ltr8-unicode-identifier 1.0.x only, and 1.0.1 with
  1.1.0 or later.
- **A host name beyond ASCII, or with an A-label, allocates more**: 768 bytes for `bücher.example` and for
  `xn--bcher-kva.example`. Its IDNA2008 checks fold each code point by ltr8-unicode-identifier's `NFKC_CASEFOLD`,
  which from 1.0.1 folds the text in NFD so that two spellings of one text fold to one string. The README's table and
  the allocation ceilings state the new figures.

## 1.0.0 - 2026-12-17

The first release. It reads the text forms of network identifiers, each to its standard: URI and IRI
references, IPv4 and IPv6 addresses, CIDR networks, EUI-48 and EUI-64 addresses, host names by
IDNA2008, hosts, hosts with a port, mailboxes and URI Templates, which it also expands. It depends on
ltr8-unicode-identifier 1.0.0 and on ltr8-unicode-units 1.0.0, and on nothing else.

- **Values.** An address is the JDK's `Inet4Address` or `Inet6Address`, and an EUI a `byte[]`. A
  network, a host name, a host, a host and port, a reference, a mailbox and a template are records
  and classes of the library. A network's `halves()` are those of its block with no host bit, the
  lower first: `10.1.2.3/8` halves to `10.0.0.0/9` and `10.128.0.0/9`.
- **Parsers.** Each format has a parser built from options by a builder. A builder's
  `reading(value, refusal)` binds a value function and a refusal, so that the parser answers what
  the caller makes of a value or a refusal; a parser takes the two nowhere else. `tryParse` answers
  a refusal empty without calling the refusal, and `isValid` calls neither. Every parser reads a
  range of a text and, but a URI Template's, a range of octets.
- **Refusals.** Each format's refusals share a sealed base, an `IllegalArgumentException`:
  `InternetAddressParserException`, `CidrNetworkParserException`, `HostParserException`,
  `HostPortParserException`, `IriReferenceParserException`, `MailboxParserException` and
  `UriTemplateParserException`, each over its format's `…SyntaxException` and
  `…ConstraintException`, so that a `switch` over one needs no `default`. A later minor version
  may add a kind, which such a switch then needs. `MacAddressSyntaxException` is of one kind and has
  no base. `UriTemplateExpansionException`, `IriConversionException` and
  `JavaUriConversionException` are no parse's refusal and stand outside every base.
- **What a refusal holds.** A refusal gives its reason, its index and the option broken, and
  nothing of the text: no message, accessor or cause holds a character of it, so it is safe to log.
  A caller that would show the text quotes it itself, with `io.ltr8.unicode.units.Quote`.
  `JavaUriConversionException` gives `java.net.URI`'s reason and index, and has no cause.
- **Lengths.** A reference and a URI Template are read to 8,192 code points, and a mailbox whose
  domain may be any `dot-atom` to 1,024, unless a parser sets `maxLength`, to 65,536 and 8,192 at
  most. A length refused is a constraint whose `bound()` is the figure the text was held to, and -1
  for every other constraint. Octets that are no UTF-8 count one a maximal subpart. A label's 63, a
  name's 253 and a local part's 64 count octets, as their standards state them.
- **Punycode.** `Idna.decodePunycode` and `encodePunycode` answer empty past 256 code points, read
  or written, a limit no option moves.
- **Serialization.** Refusals are not meant to be serialized; no serialized form is kept between
  versions, and none declares a `serialVersionUID`.
