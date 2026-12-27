# Changelog

What each version of `ltr8-internet` changed. Its `MAJOR.MINOR` is the project's, the same in every port; its patch
is this port's own.

## Unreleased

- **A format of each type reads it and writes it, under one set of options.** `MacAddressFormat`,
  `Inet4AddressFormat`, `Inet6AddressFormat`, `CidrInet4NetworkFormat`, `CidrInet6NetworkFormat`, `HostNameFormat`,
  `HostFormat`, `HostPortFormat`, `MailboxFormat`, `IriFormat` and `UriTemplateFormat` are each made by a builder of
  the parser's options under their present names, with a `readRefusal` and a `writeRefusal` that answer the exception
  to throw. Each reads its type, a caller's value through a value function given at the read, and the text as given,
  with `tryRead` and `isValid` beside them, and writes the value, its parts and a `String` into a `StringBuilder`, an
  address and an EUI into a `byte[]` too, refusing what its read would refuse. The hub's suite runs through the
  formats.
- **The parsers are removed, a change a caller sees.** The nine parsers, their builders and `reading`, the eleven
  refusal interfaces, and the statics that read, wrote or built a parser (`HostName.parse`, `InternetAddress.parseIpv4`,
  `MacAddress.writeEui48`, `Iri.uriParser()` and the rest) are gone; each has its equal on a format. The README's
  "What the formats replace" lists each with its replacement.
- **A refusal is handed text, not a value.** A read's refusal is handed the very sequence the read was given, the
  same reference, with the range; a read of octets hands a `CharSequence` view of them. A write of a `String` hands
  the caller's own `String`, and a write of a value or of its parts hands the text the write would have appended, the
  format's own spelling, which it spells only once the write is refused. No refusal method takes a value or its parts:
  each `WriteRefusal` method of a value (`constraint(Inet4Address, ...)`, `constraint(long, ...)`,
  `constraint(HostName, ...)`, `constraint(HostPort, ...)`, `constraint(CidrInet4Network, ...)` and the rest) is
  removed, and a read's `constraint` of an address or a network is handed no address. The library's own refusal holds
  nothing of what it is handed.
- **A bound broken is refused at `bound`, with the figure and the bound.** A network's `MIN_PREFIX` and `MAX_PREFIX`
  are handed the prefix length and the bound, a host and port's `MIN_PORT` and `MAX_PORT` the port and the bound, and
  a template's `MAX_LEVEL` the level and the bound, on read and on write. A template's refusals have no `constraint`.
- **A length refused is handed its count.** A `length` refusal of a reference, a mailbox and a template is handed the
  text's length in code points and the bound, counted only once the text is refused. A write's `length` is handed no
  text: `length(format, constraint, count, bound)`.
- **A value with no text is refused at `unwritable`, not with an `IllegalArgumentException`.** An IPv6 address with
  a scope, written by `Inet6AddressFormat`, `HostFormat` or `HostPortFormat`, a prefix length outside 0 to the width,
  a port outside -1 to 65535, and an EUI of another width are refused through the `WriteRefusal`'s new
  `unwritable(format, reason)`, handed the format and a reason of the format's syntax exception and nothing of the
  value. The library's own exception is that syntax exception, with the index -1. `isWritable` answers false for each.
  `MacAddressFormat.WriteRefusal` and `HostFormat.WriteRefusal` are no longer functional interfaces.
- **An unwritable value's reason is the library's own, a change a caller sees.** Every `unwritable` is
  `unwritable(format, InternetTextException.Reason reason)`, in place of the syntax `Reason` above, and the default
  refusal throws the new `InternetTextException` of that reason, with no index and no cause, in place of the syntax
  exception of index -1: `SCOPED_ADDRESS` in `Inet6AddressFormat`, `HostFormat` and `HostPortFormat` alike, where it
  was `UNEXPECTED_CHARACTER`, `ZONE_IDENTIFIER` and `HOST`; `EUI_WIDTH` for `LENGTH`; `PREFIX_LENGTH` for
  `PREFIX_LENGTH` and `PREFIX_ABOVE_WIDTH`; and `PORT` for `PORT_RANGE`. The syntax reasons stay, each one a read
  gives.
- **A network's host bits are refused at `hostBits`, with its prefix length.** Both network formats' `ReadRefusal`
  and `WriteRefusal` gain `hostBits(text, from, to, format, prefixLength)` and `hostBits(text, format, prefixLength)`,
  which every read and write of a network or its parts with host bits set reaches, handed the text as `constraint` is;
  `ZERO_HOST_BITS` no longer arrives at `constraint`, where `WITHIN` and `EXCLUDING` stay. The default refusal still
  throws `CidrConstraintException` of `ZERO_HOST_BITS`.
- **`isWritable(CharSequence)` on every format** answers whether `write` of the text as a `String` would succeed.
- **`HostFormat` writes a `Host.Address`**: `write(StringBuilder, Host.Address)` and `isWritable(Host.Address)`.
- **`Iri.fromJavaUri` and `Iri.tryFromJavaUri` take an `IriFormat`**, in place of an `Iri.Grammar`, and read the
  `URI`'s text through it, its options, its bound and its refusal with it. `IriConversionException` is removed: the
  format's refusal, by default an `IriSyntaxException`, is thrown in its place.
- **An empty `excluding` list is unset.** `excluding()` answers an empty `Optional` where an empty list was given, on
  every format that has it.
- **`MailboxFormat.maxLength()` is held in every mode.** Without `allowDotAtomDomain` it answers 1,024 as before, and
  the sides' bounds keep every mailbox the format admits within 318 code points, so no longer text is admitted.
- **Every refusal is handed the format that refused**, typed as that format, after what was read or written and
  before the reason, constraint or limit, so that a caller's refusal reads the options back from it. Each method of
  every `ReadRefusal` and `WriteRefusal` takes it. `MacAddressFormat`'s refusals no longer take the width in bits,
  which is the format's `width()`. `IriFormat`'s and `UriTemplateFormat`'s `throwing()` take no grammar or level,
  and word their exceptions from the format they are handed.
- **Figures and length options are `long`.** A `length` refusal is handed its count and its bound as `long`s, and a
  template's `bound` its level. `minLength` and `maxLength` of the mailbox, reference and template formats, and `minPrefix`
  and `maxPrefix` of the network formats, take a `long`. Ports and `maxLevel` stay `int`.
- **`isWritable` replaces `violation`.** Each format's `isWritable(value)`, and `isWritable(parts...)` where it
  writes parts, answers whether that write would succeed; it never throws, answers false for null and calls no
  refusal. `MacAddressFormat`, `MailboxFormat` and `HostFormat` have it too. `violation` is removed.
- **An accessor answers what holds in the format.** `maxLength()` answers the bound in force as a `long`, the
  default until one is given, and `minLength()` the least in force, 0 until one is given. `minPrefix()` and
  `maxPrefix()` answer an `OptionalLong`, and `within()`, `excluding()` and `IriFormat.schemes()` an `Optional` of
  the list, empty until given.
- **A value function that answers null is refused.** `readValue` and `tryReadValue` throw a `NullPointerException`
  that names the function, where `readValue` returned null and `tryReadValue` answered empty.
- **A builder's message names the format**: `schemes is empty, so the format would admit nothing`, and the same of
  `within`.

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
