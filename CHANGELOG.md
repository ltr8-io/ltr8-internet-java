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
- **A write's refusal is handed what the write was asked to write**: the value, its parts or the text, a number of
  the parts an `int`'s widened to `long`, nothing boxed. A mailbox, a reference and a template hand the text they
  hold. The library's own refusal holds nothing of it.
- **Every refusal is handed the format that refused**, typed as that format, after what was read or written and
  before the reason, constraint or limit, so that a caller's refusal reads the options back from it. Each method of
  every `ReadRefusal` and `WriteRefusal` takes it. `MacAddressFormat`'s refusals no longer take the width in bits,
  which is the format's `width()`. `IriFormat`'s and `UriTemplateFormat`'s `throwing()` take no grammar or level,
  and word their exceptions from the format they are handed.
- **Figures and length options are `long`.** A `length` refusal is handed its bound as a `long`, and a template's
  `constraint` its level. `minLength` and `maxLength` of the mailbox, reference and template formats, and `minPrefix`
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
