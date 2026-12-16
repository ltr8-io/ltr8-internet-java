# Changelog

What each version of `ltr8-internet` changed. Its `MAJOR.MINOR` is the project's, the same in every port; its patch
is this port's own.

## Unreleased

**A network's halves are of its block, with no host bit, the lower first** (ltr8-io/ltr8-internet#48).
`halves()` of `CidrInet4Network` and `CidrInet6Network` masks the network to its prefix before it splits it, so that
`10.1.2.3/8` halves to `10.0.0.0/9` and `10.128.0.0/9`, `::1/127` to `::/128` and `::1/128`, and the two halves
are never the same network.

**A sealed base for each format's refusals, and a length refusal's bound as data** (ltr8-io/ltr8-internet#61).

- Added: `InternetAddressParserException`, `CidrNetworkParserException`, `HostParserException`,
  `HostPortParserException`, `IriReferenceParserException`, `MailboxParserException` and
  `UriTemplateParserException`, each a sealed base over its format's `…SyntaxException` and `…ConstraintException`
  (a host's and a host name's `HostSyntaxException` and `HostNameConstraintException`), which extends
  `IllegalArgumentException`. A caller catches the base and switches over it with no `default`. Each kind keeps its
  name, accessors and messages. `MacAddressSyntaxException`, of one kind, has no base, and
  `UriTemplateExpansionException`, `IriConversionException` and `JavaUriConversionException`, which are no parse's
  refusal, stand outside every base.
- Added: `bound()` on `IriConstraintException`, `MailboxConstraintException` and `UriTemplateConstraintException`:
  the `minLength` or `maxLength` a text was held to, a length constraint's figure alone: -1 for every other
  constraint, `MAX_LEVEL` included, and no other constraint exception has one. The refusal functions' `length` names
  that parameter `bound`.
- A new kind of refusal, a new subtype a base permits, is a change a caller sees: it breaks a switch with no
  `default`.
- Refusals are not meant to be serialized; no serialized form is kept between versions, and none declares a
  `serialVersionUID`.
- Punycode's 256 code points, read and written, is a limit: `Idna.decodePunycode` and `encodePunycode` answer empty
  past it, as before, and no parser's read meets it.

**Breaking: a parser's builder binds the value function and the refusal, and a parser takes them nowhere else**
(ltr8-io/ltr8-internet#57). Every parser is generic in what it returns, and every builder's `reading(value, refusal)`
makes it a builder of that result. A caller that passed the two functions to a parse, or bound them in a reader,
builds a parser with them once and parses with it:

```java
T t = parser.parse(text, value, refusal);       // or: parser.reader(value, refusal).read(text)
T t = HostName.parser()/* options */.reading(value, refusal).build().parse(text);
```

- Removed: every `parse` and `parseEui48`/`parseEui64` that takes a value function and a refusal, `Host.parse` of a
  range or of octets with them among them; every `reader(...)`, `Host.reader`, `MacAddress.eui48Reader` and
  `eui64Reader`; and the reader types `HostNameReader`, `HostReader`, `IriReader`, `MailboxReader`, `HostPortReader`,
  `InternetAddressReader`, `CidrNetworkReader` and `MacAddressReader`.
- Added: `reading(value, refusal)` on every builder, which leaves the builder it is called on as it was; `parse` of a
  range and of a `byte[]` on every parser but a URI Template's; `HostParser<T>` (`Host.parser()`) and
  `MacAddressParser<T>` (`MacAddress.eui48Parser()`, `eui64Parser()`), the parsers of the two formats that had none;
  and `UriTemplateValue<T>` and `UriTemplateRefusal<T>`, so that a template parser binds functions as every other
  does.
- Changed: `HostNameParser<T>`, `HostPortParser<T>`, `IriReferenceParser<T>`, `MailboxParser<T>` and
  `UriTemplateParser<T>` take the result as their parameter, and `InternetAddressParser<A, N, T>` and
  `CidrNetworkParser<N, T>` add it after the family's. Their constants (`HostNameParser.ANY`,
  `InternetAddressParser.IPV4`, …) are parsers of the library's value. `parse` returns `T`, and `tryParse` an
  `Optional<T>`: it makes its value with the bound value function, and answers a refusal empty without calling the
  bound refusal; `isValid` calls neither. A value function that returns null makes `parse` return null and `tryParse`
  empty. An address's or network's function of the other family is refused by `reading`, no longer at the parse.
  `UriTemplate.expand(…, IriReferenceParser<T>)` returns that parser's `T`. The value types' statics are unchanged.

**Breaking: a refusal holds nothing of the input, and every refusal method is required**
(ltr8-io/ltr8-internet#49). Compile again. Where a lambda of `syntax` alone served as a refusal of
more than one method, make it with that refusal's `of(...)`, one function for each method; a caller
that would show the refused text quotes it itself with `io.ltr8.unicode.units.Quote`.

- Removed, each holding the text or a value read from it: `IriSyntaxException.text()`,
  `HostSyntaxException.text()`, `HostPortSyntaxException.text()`, `IriConstraintException.iri()`,
  `IriConversionException.javaUri()`, `JavaUriConversionException.iri()`,
  `CidrConstraintException.network()`, `InternetAddressConstraintException.address()`,
  `HostNameConstraintException.hostName()`, `HostPortConstraintException.hostPort()`,
  `UriTemplateConstraintException.template()`, and `Idna.Violation.codePoint()`, whose record is now
  `Violation(rule, index, message)`.
- No message, `detail()` or `Idna.Violation.message()` quotes the text, a label, a character or a fix:
  each states the reason, the index, a label by its number, a length or a bound. The masking of a
  reference's userinfo goes with the quotation it masked.
- `Inet4AddressRefusal`, `Inet6AddressRefusal`, `CidrInet4NetworkRefusal`, `CidrInet6NetworkRefusal`,
  `HostNameRefusal`, `HostPortRefusal`, `IriRefusal` and `MailboxRefusal` are no longer
  `@FunctionalInterface`, and their `constraint` and `length` no longer have a throwing default. Each
  has a static `of(...)` taking one function per method, and a nested functional interface for each
  function: `SyntaxFunction`, `ConstraintFunction`, `LengthFunction` (`HostNameRefusal.of` takes a
  `HostRefusal` for its syntax). `HostRefusal` and `MacAddressRefusal`, of one method, are unchanged.

The first release. It reads the text forms of network identifiers, each to its standard: URI and IRI
references, IPv4 and IPv6 addresses, CIDR networks, EUI-48 and EUI-64 addresses, host names, hosts,
hosts with a port, mailboxes and URI Templates. It depends on ltr8-unicode-identifier 1.0.0 and on
ltr8-unicode-units 1.0.0, by which it counts a text's code points and its UTF-8, those of octets that are
no UTF-8 one a maximal subpart. The
length bounds of its own, a reference's, a URI Template's and a dot-atom mailbox's, count code
points; those a standard states in octets, a label's, a name's and a local part's, count octets. A
refusal holds nothing of the text, and no refusal's cause is the JDK's exception, which would hold
the text whole: `JavaUriConversionException` gives `java.net.URI`'s reason and index and has no
cause.
