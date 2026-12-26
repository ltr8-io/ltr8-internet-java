# ltr8-internet

ltr8-internet is a Java library for the text forms of network identifiers, each to its standard: URI and IRI
references ([RFC 3986](https://www.rfc-editor.org/rfc/rfc3986), [RFC 3987](https://www.rfc-editor.org/rfc/rfc3987)),
IPv4 addresses as RFC 3986 writes them, IPv6 addresses ([RFC 4291](https://www.rfc-editor.org/rfc/rfc4291),
[RFC 5952](https://www.rfc-editor.org/rfc/rfc5952)), CIDR networks ([RFC 4632](https://www.rfc-editor.org/rfc/rfc4632)),
EUI-48 and EUI-64 addresses ([RFC 9542](https://www.rfc-editor.org/rfc/rfc9542)), host names
([RFC 1123](https://www.rfc-editor.org/rfc/rfc1123), and IDNA2008: [RFC 5890](https://www.rfc-editor.org/rfc/rfc5890),
[RFC 5891](https://www.rfc-editor.org/rfc/rfc5891), [RFC 5892](https://www.rfc-editor.org/rfc/rfc5892),
[RFC 5893](https://www.rfc-editor.org/rfc/rfc5893) and the Punycode of [RFC 3492](https://www.rfc-editor.org/rfc/rfc3492)),
hosts, hosts with a port, mailboxes ([RFC 5321](https://www.rfc-editor.org/rfc/rfc5321),
[RFC 5322](https://www.rfc-editor.org/rfc/rfc5322), [RFC 6531](https://www.rfc-editor.org/rfc/rfc6531)), and URI
Templates ([RFC 6570](https://www.rfc-editor.org/rfc/rfc6570)), which it reads and expands. Each is a short text that
names something on a network, and its standard gives the grammar the text is judged by. None is delegated to the JDK.
A parse returns a value or refuses the text; it never rewrites the text into something it would accept.

It is the Java port of the ltr8-internet project, one library in several languages, whose hub is
[ltr8-io/ltr8-internet](https://github.com/ltr8-io/ltr8-internet). The documentation of the ltr8 libraries is published at
https://ltr8.io.

## Requirements

- Java 21 or later: the jar is compiled with `--release 21`.
- JPMS module `io.ltr8.internet`, exporting `io.ltr8.internet`.
- Two runtime dependencies, and none outside the ltr8 libraries:
  [ltr8-unicode-identifier](https://github.com/ltr8-io/ltr8-unicode-identifier) 1.1.0
  (`io.ltr8:ltr8-unicode-identifier`, module `io.ltr8.unicode.identifier`), for NFC, the runtime's Unicode version and
  the Unicode properties IDNA2008 reads that `java.lang.Character` lacks; and
  [ltr8-unicode-units](https://github.com/ltr8-io/ltr8-unicode-units) 1.0.0 (`io.ltr8:ltr8-unicode-units`, module
  `io.ltr8.unicode.units`), which counts a text's code points and its UTF-8, and judges and steps through it.

The coordinates are `io.ltr8:ltr8-internet:1.0.1`, on Maven Central:

```kotlin
implementation("io.ltr8:ltr8-internet:1.0.1")
```

```xml
<dependency>
    <groupId>io.ltr8</groupId>
    <artifactId>ltr8-internet</artifactId>
    <version>1.0.1</version>
</dependency>
```

A host name beyond ASCII is judged by the runtime's Unicode version: Java 21 carries Unicode 15.0. Every case of the
project's conformance suite answers alike in each version from its floor to its ceiling; two runtimes may part on a
code point assigned between their versions, and on the few characters a version changed: U+1171E at
16.0, which became a spacing mark, and U+1B3A, U+1B3C and U+1B42 at 18.0, whose Bidi_Class changed
(the hub's [`docs/differences.md`](https://github.com/ltr8-io/ltr8-internet/blob/main/docs/differences.md)).

## What it reads

| Format | Read by | Standard |
|---|---|---|
| URI-reference, IRI-reference | `Iri`, `IriReferenceParser` | RFC 3986 Appendix A, RFC 3987 §2.2 |
| IPv4 address | `InternetAddress`, `InternetAddressParser` | RFC 3986's `IPv4address` |
| IPv6 address | `InternetAddress`, `InternetAddressParser` | RFC 4291 §2.2, written back in RFC 5952's form |
| CIDR network | `CidrInet4Network`, `CidrInet6Network`, `CidrNetworkParser` | RFC 4632, RFC 4291 §2.3 |
| EUI-48, EUI-64 address | `MacAddress` | RFC 9542 §1.1's hexadecimal notation, hyphen-separated; `:` also read |
| Host name | `HostName`, `HostNameParser` | RFC 1123 §2.1, IDNA2008 (RFC 5890 to 5893), Punycode (RFC 3492) |
| Host | `Host` | RFC 3987's `ihost` with a DNS name: a host name, an IPv4 or an IPv6 address |
| Host and port | `HostPort`, `HostPortParser` | RFC 3986 §3.2.2 and §3.2.3's `host [":" port]`, the host `Host`'s and the port 0 to 65535 (RFC 6335 §6) |
| Mailbox | `Mailbox`, `MailboxParser` | RFC 5321 §4.1.2's `Mailbox` with a `Dot-string` local part; options for RFC 5322 §3.4.1's `addr-spec` and RFC 6531 (below) |
| URI Template | `UriTemplate`, `UriTemplateParser` | RFC 6570, all four levels, read by §2's Level 4 grammar and expanded by §3 (below) |

What each refuses, and the JDK's answer it does not use:

- **Addresses.** `java.net.InetAddress`'s literal parsing accepts `0177.0.0.1`, the short form `1.2.3` and a bare
  32-bit integer. Here a `dec-octet` has no leading zero and an address is exactly its RFC form; the JDK's types hold
  the value and judge no text. An EUI-48 or EUI-64 address uses one separator throughout, `-` or `:`, and neither
  width is read as the other. An IPv6 address carries no zone identifier: RFC 4007 §11's `fe80::1%eth0` is refused,
  as an address and as a host, and so is the zone in a reference's IP literal (`http://[fe80::1%25eth0]/`), which
  RFC 6874 added to RFC 3986's syntax and RFC 9844 withdrew.
- **References.** `java.net.URI` implements RFC 2396: it refuses references RFC 3986 admits and cannot hold a host
  beyond US-ASCII. Nothing is resolved, normalised, case-folded or percent-decoded: a component is the substring the
  text holds, and two references are equal when their texts are. RFC 3987 §4's bidirectional rules are not checked.
- **Host names.** IDNA2008 maps nothing, so UTS #46 is not applied: a label must already be in its one valid form, and
  text that is not is refused, never rewritten into it: uppercase beyond ASCII, a trailing dot, percent-encoding and a
  last label beginning with a digit among them, each refusal naming what to change. A label is at most 63 octets as an
  A-label, and one of more than 63 characters, or of more than 59 where one is beyond ASCII, is refused for that
  before any other check of it. `Idna.encodePunycode` and `decodePunycode`, which take Punycode by itself, write and
  read 256 code points of it at most, the library's own limit, and answer empty past it.
- **Hosts with a port.** The host is `Host`'s, a DNS name or an address, never RFC 3986's wider `reg-name` (any
  `unreserved`, `sub-delims` or percent-encoding, and empty) or an IPvFuture literal (`[v1.x]`). An IPv6 address is
  bracketed: bare, its `:` and the port's are one character, so `::1` and `2001:db8::1:443` are refused, the message
  naming the brackets. An empty host (`:8080`, "every interface" to several tools) is refused, since `Host` has no
  empty value. The port is digits read as a number, leading zeros included, at most 65535 even though RFC 3986's
  `port = *DIGIT` is unbounded; an empty port is no port, so `example.com:` is `example.com` (RFC 3986 §6.2.3).
  `java.net.InetSocketAddress` is not the value: it has no absent port, compares an unresolved name by
  `equalsIgnoreCase` (so `bücher.example` and its A-label differ), never equals a resolved instance, and its
  `(String, int)` constructor resolves through DNS.

A refusal is a `…SyntaxException` with a `reason()` and an `index()`; a value a configured parser's options refuse is
a `…ConstraintException` naming the option. The two kinds of each format are a sealed base named after its parser,
which permits them and no other, and which extends `IllegalArgumentException`:

| Base | Kinds |
|---|---|
| `InternetAddressParserException` | `InternetAddressSyntaxException`, `InternetAddressConstraintException` |
| `CidrNetworkParserException` | `CidrSyntaxException`, `CidrConstraintException` |
| `HostParserException`, of a host and a host name | `HostSyntaxException`, `HostNameConstraintException` |
| `HostPortParserException` | `HostPortSyntaxException`, `HostPortConstraintException` |
| `IriReferenceParserException` | `IriSyntaxException`, `IriConstraintException` |
| `MailboxParserException` | `MailboxSyntaxException`, `MailboxConstraintException` |
| `UriTemplateParserException` | `UriTemplateSyntaxException`, `UriTemplateConstraintException` |

A caller catches the one base and switches over it with no `default`, or catches `IllegalArgumentException`:

```java
try {
    return parser.parse(text);
} catch (IriReferenceParserException e) {
    throw switch (e) {
        case IriSyntaxException s -> new BadRequest("not a reference: " + s.reason());
        case IriConstraintException c -> new BadRequest("not admitted: " + c.constraint());
    };
}
```

An EUI is refused by its syntax alone, a `MacAddressSyntaxException` with no base. What is no parse's refusal
stands outside every base: `UriTemplateExpansionException`, `IriConversionException` and
`JavaUriConversionException`. Refusals are not meant to be serialized; no serialized form is kept between versions.

A minor version may add a reason or a constraint; a caller that matches every reason, or every
constraint, keeps a default arm. A new kind of refusal, a new subtype a base permits, is a change a caller sees: it
breaks a switch with no `default`.

**The limit.** One bound of the library's own is a limit, which no option moves: a caller whose text meets it stores
the value another way, or uses another reader. Punycode read or written by `Idna.decodePunycode` and `encodePunycode`
is 256 code points at most, counted in the Punycode, and either answers empty past it, as it answers any other text
that is not Punycode. No parser's read meets it: a host name's label is at most 63 octets as an A-label, the
standard's bound, so one whose Punycode would pass 256 code points is refused as `LABEL_TOO_LONG`. Punycode's
overflow (RFC 3492 §6.4) and the standards' own bounds, a label's 63 octets, a name's 253 and a local part's 64, are
syntax.

## Mailboxes

`Mailbox` reads RFC 5321 §4.1.2's `Mailbox` with a `Dot-string` local part: the local part RFC 5322 §3.2.3's
`dot-atom-text`, one or more atoms of `atext` separated by single dots, of at most 64 octets (RFC 5321 §4.5.3.1.1),
and the domain a host name as `HostName` reads one, its labels in ASCII:

```
mailbox       = dot-atom-text "@" host-name
dot-atom-text = 1*atext *("." 1*atext)
atext         = ALPHA / DIGIT / "!" / "#" / "$" / "%" / "&" / "'" / "*" / "+" / "-" / "/" / "=" / "?" /
                "^" / "_" / "`" / "{" / "|" / "}" / "~"
```

A host name is at most 253 octets, which keeps a domain within RFC 5321 §4.5.3.1.2's 255, so that bound never
refuses one. A `MailboxParser` widens the language by two options, each off by default and the two coherent together:

- `allowDotAtomDomain(true)`: the domain is any `dot-atom-text`, as RFC 5322 §3.4.1's `addr-spec` writes it, and
  neither side has a bound of its own. The whole text has one, 1,024 code points unless it is raised
  ([below](#the-bound-on-a-texts-length)).
- `allowInternationalized(true)`: RFC 6531's mailbox. `atext` is also any character beyond US-ASCII (RFC 6532's
  `UTF8-non-ascii`; a surrogate standing alone, or octets that are not well-formed UTF-8, is none), and a host-name
  domain's labels may be U-labels as well as A-labels. The local part's 64 octets count its UTF-8.

Under every option a quoted local part, an address literal, a comment or folding white space and RFC 5322 §4.4's
obsolete forms are refused: they are outside this library's scope.

A mailbox is its text as written: `localPart()` and `domain()` are the text either side of the `@`, nothing is
folded, and two mailboxes are equal when their texts are. A refusal's `reason()` is judged in this order: the local
part from the left up to the first `@` (`EMPTY_LOCAL_PART`, `EMPTY_ATOM`, `CHARACTER`); then `MISSING_AT`,
`LOCAL_PART_TOO_LONG` and `EMPTY_DOMAIN`; then a second `@` (`SECOND_AT`); then, without `allowInternationalized`, a
character beyond US-ASCII in the domain (`CHARACTER`); then the domain as a host name, `DOMAIN` at the index where
`HostName` refuses it, or `DOMAIN_TOO_LONG`. `LOCAL_PART_TOO_LONG` and `DOMAIN_TOO_LONG` name no index, and answer -1.
Under `allowDotAtomDomain` the whole text is read from the left, the domain as the local part is.

What it reads differs from each standard that defines a mailbox, as follows. A row holds under every option unless
it names one.

**RFC 5321 §4.1.2's `Mailbox`**, `Local-part "@" ( Domain / address-literal )`:

| Text | Here | RFC 5321 |
|---|---|---|
| `a@[192.0.2.1]`, `a@[IPv6:2001:db8::1]` | refused | read: an `address-literal` (§4.1.3) |
| `"a b"@example.com` | refused | read: `Local-part = Dot-string / Quoted-string` |
| a mailbox of 255 to 318 octets | read | §4.5.3.1.3: the maximum total length of a path, `"<" Mailbox ">"`, is 256 octets |
| `a@localhost` | read | read by `Domain`; §2.3.5 admits a top-level domain used by itself and refuses an unqualified name in a transaction, which the text does not tell apart |
| `ada@Example.COM` and `ada@example.com` | two mailboxes | §2.4: a mailbox's domain is not case-sensitive, and only its local part is |
| `a@-example.com`, `a@example-.com`, `a@_dmarc.example.com`, `a@ex!ample.com`, `a@#.com`; a local part of 65 octets; a domain of 256 octets | read under `allowDotAtomDomain` | refused: `sub-domain = Let-dig [Ldh-str]`, §4.1.2's note that the underscore is not permitted, and §4.5.3.1's lengths |

**RFC 5322 §3.4.1's `addr-spec`**, `local-part "@" domain`:

| Text | Here | RFC 5322 |
|---|---|---|
| `"a b"@example.com`, `"a\"b"@example.com` | refused | read: `local-part = dot-atom / quoted-string / obs-local-part` |
| `a@[192.0.2.1]` | refused | read: `domain = dot-atom / domain-literal / obs-domain` |
| `a(note)@example.com`, `a@example.com (note)`, `a@example.com ` | refused | read: `dot-atom = [CFWS] dot-atom-text [CFWS]` (§3.2.3), a comment or folding white space either side of each side |
| `a. b@example.com`, `"a".b@example.com`, `a@example .com` | refused | read: §4.4's `obs-local-part = word *("." word)` and `obs-domain = atom *("." atom)`, forms §4 says a conformant receiver must accept |
| `a@-example.com`, `a@#.com`, `a@192.0.2.1`, a domain with a label of 64 octets, a local part of 65 octets | refused, read under `allowDotAtomDomain` | read: a `dot-atom` domain and no length bound; §3.4.1 interprets the domain as a domain name of RFC 1034, RFC 1035 and RFC 1123, which none of these domains is |

**RFC 6531 §3.3's internationalised `Mailbox`**, which extends RFC 5321's:

| Text | Here | RFC 6531 |
|---|---|---|
| `jörg@example.com`, `用户@example.com` | refused, read under `allowInternationalized` | read: `atext =/ UTF8-non-ascii` |
| `a@bücher.example` | refused, read under `allowInternationalized` | read: `sub-domain =/ U-label` |
| a local part not in NFC | read under `allowInternationalized`, as written | RFC 6532 §3.1: a string should be normalised to NFC |

## Hosts and ports

`HostPort` is a record of a `Host` and an `OptionalInt` port, equal as `Host` equates hosts: `bücher.example:80`
and `xn--bcher-kva.example:80` are one value. `text()` is canonical: the host's text, an IPv6 address bracketed,
then `:port` where there is one. A refusal's `reason()` is judged in this order: the delimiters first
(`UNCLOSED_IP_LITERAL` at a `[` with no `]`, `AFTER_IP_LITERAL` at a character after the `]` other than `:`,
`UNBRACKETED_IPV6` at a second `:` outside brackets), then the host (`HOST`, at the index `Host` refuses it, or
`HOST_TOO_LONG`, with no index, for a name of more than 253 octets; either way its `HostSyntaxException` the cause and
its words in `detail()`), then the port's characters (`PORT`), then its value (`PORT_RANGE`, at its first digit).
A `HostPortParser`'s options are `allowIdn`, `allowNoPort` (false refuses `host` and `host:` alike), `minPort` and
`maxPort`, judged in that order after the text, and `build()` refuses a bound outside 0 to 65535 or `minPort` above
`maxPort`.

## URI Templates

`UriTemplate.parse` reads RFC 6570 §2's Level 4 grammar, whatever level the template is, as §2 recommends; `level()`
is the lowest of §1.2's levels that holds it, and `UriTemplateParser`'s option `maxLevel` refuses a template above a
level as a `UriTemplateConstraintException`. A template is parsed once and expanded many times: the parse keeps its
literal runs encoded as §3.1 copies them and its expressions read, so an expansion looks up and encodes values and
nothing else, and into a builder with room allocates nothing for string values. Matching, expansion's reverse, is not
offered (§1.4).

A variable's value is a `UriTemplate.Value`: `Value.of(String)`, `Value.of(List<String>)` or
`Value.of(SequencedMap<String, String>)`, the map's order being the order its pairs expand in (a `HashMap` has none to
give). Variables reach `expand` through a function, null where one is undefined, or a `Map`. An empty list or map is
undefined (§2.3), a pair with a null value is left out (§2.4.2), and a list holding null is refused, since §2.3's list
holds strings. Values are expanded as given and never normalised (§1.6's NFC is the caller's).

```java
UriTemplate users = UriTemplate.parse("https://example.com/users{/id}{?fields*}");
String uri = users.expand(Map.of("id", Value.of("ada"), "fields", Value.of(List.of("name", "email"))));
// "https://example.com/users/ada?fields=name&fields=email"
users.expand(variables::get, builder);                                 // appended; left as it was if refused
Iri iri = users.expand(variables, IriReferenceParser.URI_REFERENCE);   // the expansion judged by the caller's parser
```

The expansion is US-ASCII and is not judged: RFC 6570 does not promise a URI reference (a literal may hold `[`, and
`{+x}` passes reserved characters), so `expand` returns a `String`, and the overload taking an `IriReferenceParser`
returns what that parser reads, refused as it refuses. A refusal is whole, a `UriTemplateExpansionException`
with a `reason()` and the varspec's `index()` in the template, and §3's partial result is never returned:
`PREFIX_OF_COMPOSITE` where a prefix modifier names a defined list or map, to which §2.4.1 says a prefix does not
apply, and `NOT_UNICODE` where the text expanded holds a surrogate standing alone. A syntax refusal's reasons are
`LITERAL`, `NOT_UCSCHAR`, `PERCENT_ENCODING`, `UNCLOSED_EXPRESSION` (an expression runs from its `{` to the first `}`,
found before its content is judged), `RESERVED_OPERATOR`, `VARIABLE_NAME` and `MODIFIER`, judged from the left.

Where RFC 6570 is read one way of two:

| Text | Here | Why |
|---|---|---|
| `'{var}'` | refused, `LITERAL` at 0 | §2.1's `literals` excludes `'`; two cases of the uritemplate-test corpus expect it read |
| `{p*}`, `{.p*}`, `{/p*}` with a pair whose value is empty | `name` | §3.2.1; Appendix A's non-normative algorithm writes `name=` |
| a map's names under `;`, `?` and `&` with `*` | encoded as values are | §3.2.1; Appendix A encodes them as literals, which differs only for a reserved character |
| `{+x:2}` of `%2Fab` | `%252` | the prefix counts the value's code points (§2.4.1), and a triplet passes only whole within it |

The corpus at github.com/uri-templates/uritemplate-test (commit `4171dac`) runs 268 of its 270 cases as it expects,
`{keys:1}` and `{+keys:1}` among them as expansion refusals; the two others are the `'` literals above.

## The bound on a text's length

Three formats have a text their standard does not bound. Every read of one holds its text to a maximum length:

| What is read | Default `maxLength` | From, to | By |
|---|---|---|---|
| a URI-reference or an IRI-reference | 8,192 | 0 to 65,536 | `Iri`, `IriReferenceParser` |
| a URI Template | 8,192 | 0 to 65,536 | `UriTemplate`, `UriTemplateParser` |
| a mailbox under `allowDotAtomDomain` | 1,024 | 1 to 8,192 | `MailboxParser` |

The length is in code points of the text as it is written, or of the range where one is read: `é` is one, and `%C3%A9`
six. A lone surrogate counts one. Over octets, each character of their UTF-8 counts one, and so does each maximal
subpart of an ill-formed sequence. The bounds are this library's and no standard's; RFC 9110 §4.1 recommends that a URI
of 8,000 octets be read, and 8,192 code points are at least that many. Every other text is
bounded by its standard or its form, a mailbox of a host name among them, but for the leading zeros of a port.

A text past its bound is refused for that, whatever else is wrong with it. One of more than twice as many `char`s as the
bound, or four times as many octets, is refused with none read, and a bound of n is told from at most 2n `char`s or 4n
octets, so the cost does not grow with the text. The
refusal is an `IriConstraintException`, a `UriTemplateConstraintException` or a `MailboxConstraintException`, and no
`…SyntaxException`. It has no index. Its `constraint()` is `MAX_LENGTH`, or `MIN_LENGTH` where a caller has set a
`minLength`; its `bound()` is the figure the length was held to, by default 8,192 for a reference or a template and
1,024 for a mailbox. Only a length constraint carries its figure: `bound()` is -1 for every other constraint, a
template's `MAX_LEVEL` included, and no other constraint exception has one. The message states the bound, as
`the text is longer than maxLength, 8192 code points`.

**To tell a text too long from one that is malformed** where `tryParse` is empty or `isValid` false, `parse` the text
and catch the one exception or the other, or build the parser with an `IriRefusal`, a `MailboxRefusal` or a
`UriTemplateRefusal` ([below](#the-callers-functions)): it is called at `length` for the one and at `syntax` for the
other, and nothing is thrown.

**To raise it**, a caller makes a parser, up to the greatest bound of the table:

```java
IriReferenceParser<Iri> longer = Iri.uriParser().maxLength(20_000).build();
Iri search = longer.parse("https://example.com/?q=" + "a".repeat(10_000));     // 10,023 code points, which Iri.parse refuses
MailboxParser<Mailbox> any = Mailbox.parser().allowDotAtomDomain(true).maxLength(4_096).build();
```

`minLength` is 0 unless it is set. Lengths no text could meet, or past the greatest, are refused by `build()` with an
`IllegalArgumentException`; so is either length given to a mailbox parser without `allowDotAtomDomain`, whose two sides
have bounds of their own. There is no way to say no bound: a longer text takes a parser of the caller's own.

**What is made and not read is not bounded**: an expansion, a value built from its parts, and `Iri.fromJavaUri`, whose
`URI` is a value already. `expand` into an `Iri` reads the expansion by the parser it is given, and holds it to that
parser's bound. `violation` judges no length.

## Formats

Each type has a format, which reads it and writes it under one set of options. A format is made by its builder, and
`STANDARD` is the format of no option set. It is immutable and not generic, and its options are readable from it.

| Format | Reads and writes | Options | Writes a value as |
|---|---|---|---|
| `MacAddressFormat` | an EUI as `byte[]` or `long` | `width`: `EUI_48`, `EUI_64` | uppercase hex, `-` between octets |
| `Inet4AddressFormat` | `Inet4Address`, or its bits | `within`, `excluding` | the dotted quad |
| `Inet6AddressFormat` | `Inet6Address`, or its halves | `within`, `excluding` | RFC 5952's text |
| `CidrInet4NetworkFormat` | `CidrInet4Network`, or its bits and prefix length | `minPrefix`, `maxPrefix`, `within`, `excluding` | the dotted quad, `/`, the prefix length |
| `CidrInet6NetworkFormat` | `CidrInet6Network`, or its halves and prefix length | as the IPv4 network's | RFC 5952's text, `/`, the prefix length |
| `HostNameFormat` | `HostName` | `allowIdn` | its U-label form, ASCII's letters lowercase |
| `HostFormat` | `Host`, or an address's bits | none | its member's canonical text, an IPv6 address unbracketed |
| `HostPortFormat` | `HostPort`, or an address's bits and a port | `allowIdn`, `allowNoPort`, `minPort`, `maxPort` | its canonical text, an IPv6 address bracketed |
| `MailboxFormat` | `Mailbox` | `allowDotAtomDomain`, `allowInternationalized`, `minLength`, `maxLength` | its text |
| `IriFormat` | `Iri` | `grammar`: `IRI`, `URI`; `minLength`, `maxLength`, `schemes`, `allowRelative`, `allowFragment` | its text |
| `UriTemplateFormat` | `UriTemplate` | `minLength`, `maxLength`, `maxLevel` | its text |

Every format reads in the same five ways, each of a whole `CharSequence`, a range `[from, to)` of one, and a range of a
`byte[]` read as UTF-8, but a template's, which the library reads from no octets:

- `read` and the type's name, `readInet4Address`, answers the library's value, and `readBytes` and `readLong` an
  EUI's;
- `readValue` answers what the caller's value function, given at the read, makes of what the read found;
- `readString` answers the text as given, where the read would admit it;
- `tryRead` and the same names answer an `Optional` in place of refusing;
- `isValid` answers a `boolean`, and makes no exception.

A refused read throws what the format's `ReadRefusal` answers, which is the library's exception until the builder is
given another. A refusal function answers the exception to throw and never a value, and is called only where a read
refuses: no `tryRead` and no `isValid` calls it.

A write appends to a `StringBuilder` the text that the format's read gives back as the same value, and refuses where
that read would refuse it, through the format's `WriteRefusal`; a refused write appends nothing. `write` of the value
writes it in the spelling the table names, and `write` of its parts, the numbers a value function is handed, writes
the same. `write` of a `String` judges the text as `readString` does and appends it as given, so a caller who wants
another spelling, a host name's A-label form or a bracketed host, writes it as text. An address and an EUI are also
written into a `byte[]`. A mailbox, a reference and a template are their text, so each has one spelling, and a write
of one read under other options judges it again.

A `WriteRefusal`'s every method is handed what the write was asked to write, beside why it refused: the value of a
write of a value, the parts of a write by parts, and the text of a write of a `String`, so that a caller's refusal can
word its own message, which the refusal given to the builder could not otherwise see. A number of the parts is an
`int`'s, widened to `long`, and nothing is boxed or copied to hand it over. A mailbox, a reference and a template are
their text, so a write of one hands the text it holds. The library's own refusal still holds nothing of what it is
handed.

What a value is, and so which spellings are one value:

- an EUI is its octets; `00:1a:2b:3c:4d:5e` and `00-1A-2B-3C-4D-5E` are one;
- an address is its family and bits; `2001:DB8:0::1` and `2001:db8::1` are one, and `::ffff:192.0.2.1` is no
  `192.0.2.1`;
- a network is its bits and prefix length;
- a host name is the name; `Example.COM`, `example.com`, `xn--bcher-kva.example` and `bücher.example` are two values,
  each of two spellings;
- a host is its member, so `[::1]` and `::1` are one; a host and port is its host and its port's number, so
  `example.com:080` and `example.com:80` are one, and `example.com:` is `example.com`;
- a mailbox, a reference and a template are their text, and no two spellings are one: a reference's case, its
  percent-encoding, its host's label form and its IPv6 address's compression are kept as written.

A conversion is no write of a value's text, and stays where it is: `Iri.toJavaUri()` and `Iri.fromJavaUri`, and a
template's `expand`. The formats stand beside the parsers, which are unchanged; both read every case of the suite.

## Use

Each format reads three ways: a throwing `parse`, a `tryParse` answering an `Optional`, and a test answering a
`boolean`. Each also reads a range `[from, to)` of a larger `CharSequence`, in place: a host through a `HostParser`
(`Host.parser()`) and a reference through an `IriReferenceParser`, since `Host`'s and `Iri`'s statics read a text whole,
and every other format by the same three. Every parser but a URI Template's also parses a range of a `byte[]`, an EUI's
through a `MacAddressParser` (`MacAddress.eui48Parser()`, `eui64Parser()`); a template takes no octets. Octets are read
as UTF-8, and for octet input every index, in a refusal or handed to a function, counts octets; for a `CharSequence` it
counts UTF-16 units. Octets that are no UTF-8 are read as ltr8-unicode-units reads them, each maximal subpart of an
ill-formed sequence (Unicode §3.9) one character that no format admits, the one U+FFFD a decoder puts in its place: the
octet BF alone is one character, and `E2 82`, a character cut short, is one. A host name's label counts them so, of the
59 characters a label beyond ASCII may hold.

A refusal holds nothing of the text, and is safe to log: its message states the reason, the index and a length or a
bound, and neither it, an accessor nor a cause holds a character of the text or a value read from it, so a password
in a reference's userinfo is never shown. A host's, a reference's and a host and port's message also words what is
wrong, naming a label by its number and a character by its index. A refusal's cause, where it has one, is another
refusal of the library's, holding nothing either, and none has a suppressed exception. A `JavaUriConversionException`
has no cause: `java.net.URI`'s own exception holds the text whole, and its words and index are the refusal's
`reason()` and `index()`. A caller that would show the text quotes it itself, with ltr8-unicode-units'
`io.ltr8.unicode.units.Quote`.

```java
Inet4Address address = InternetAddress.parseIpv4("192.0.2.1");          // InternetAddressSyntaxException if not
Optional<Inet6Address> maybe = InternetAddress.tryParseIpv6("2001:db8::1");
boolean isOne = InternetAddress.isIpv4(buffer, from, to);                 // a range of a larger CharSequence

HostName name = HostName.parse("bücher.example");
name.ascii();                                                             // "xn--bcher-kva.example"
Iri reference = Iri.parse("https://example.com/a?q=1", Iri.Grammar.URI);
URI legacy = reference.toJavaUri();                                       // for an API that takes a java.net.URI
Iri back = Iri.fromJavaUri(legacy, Iri.Grammar.URI);                      // and from one: toJavaUri() is equal again
byte[] eui64 = MacAddress.parseEui64("02-00-5E-10-00-00-00-01");          // eight octets

int end = InternetAddress.writeIpv6(high, low, out, at);                  // RFC 5952's text, as octets at `at`
InternetAddress.writeIpv4(address, builder);                              // appended, no String made
end = CidrInet4Network.writeText(address, 24, out, end);                  // "192.0.2.0/24"
end = MacAddress.writeEui48(0x00005E005301L, out, end);                   // "00-00-5E-00-53-01"
```

An address, a network and an EUI are written from their numbers, as the caller's functions receive them (below), so
a caller holding them builds no value and no `String` to write one: an IPv6 address in RFC 5952's form, as `text`
writes it, and an EUI in RFC 9542 §1.1's notation, uppercase and hyphen-separated. Each writer into a `byte[]` returns
the index after what it wrote, and refuses an array too short from the offset with an `IndexOutOfBoundsException`
before writing anything. An IPv4 address and network are also appended to a `StringBuilder`, which grows; an IPv6
address or network and an EUI are not, since appending a `String` made whole (`text`, or the JDK's
`HexFormat.ofDelimiter("-").withUpperCase().formatHex`) is as fast as a builder taking them a character at a time
(below).

`toJavaUri()` gives a `java.net.URI` for an API that takes one, percent-encoding the few space-like characters an
IRI may hold and `URI` refuses, and throws a `JavaUriConversionException` for a reference `URI` cannot hold
(`https://`, `a:`); `tryToJavaUri()` answers an `Optional` instead. `Iri.fromJavaUri(uri, grammar)` is the reverse:
the reference whose text is the `URI`'s `toString()`, so that `toJavaUri()` gives back an equal `URI`. It throws an
`IriConversionException` where the grammar does not admit that text, `tryFromJavaUri` answering an `Optional`: a
zone identifier (`http://[fe80::1%eth0]/`), a port that is not digits and a bracket in the query, which RFC 2396
admits and RFC 3986 does not, and under the URI grammar a character beyond US-ASCII. That character is not
percent-encoded, as `URI.toASCIIString()` would: `URI.equals` holds a character and its escaped octets apart, so the
encoded text reads back to another `URI`. A non-ASCII registered name is refused on the same terms; its
percent-encoding (`b%C3%BCcher.example`) is a different `URI`, and its A-label a different name.

A configured parser narrows a format by its options, and refuses what they exclude with a constraint exception:

```java
InternetAddressParser<Inet4Address, CidrInet4Network, Inet4Address> internal = InternetAddress.ipv4Parser()
        .within(List.of(CidrInet4Network.parse("10.0.0.0/8")))
        .excluding(List.of(CidrInet4Network.parse("10.255.0.0/16")))
        .build();
internal.parse("10.1.2.3");                    // an Inet4Address
internal.tryParse("192.0.2.1");                // Optional.empty()

IriReferenceParser<Iri> https = Iri.uriParser().schemes(List.of("https")).allowRelative(false).build();
CidrNetworkParser<CidrInet6Network, CidrInet6Network> routes = CidrInet6Network.parser().minPrefix(32).maxPrefix(64)
        .build();
HostNameParser<HostName> ascii = HostName.parser().allowIdn(false).build();
HostPortParser<HostPort> listener = HostPort.parser().allowNoPort(false).minPort(1024).build();
UriTemplateParser<UriTemplate> simple = UriTemplate.parser().maxLevel(2).build();
```

`InternetAddressParser.IPV4` and `IPV6`, `CidrNetworkParser.IPV4` and `IPV6`, `HostNameParser.ANY`,
`IriReferenceParser.URI_REFERENCE` and `IRI_REFERENCE`, `MailboxParser.SMTP`, `HostPortParser.ANY` and
`UriTemplateParser.ANY` are the parsers with no option set, a reference's and a template's holding its text to 8,192
code points.
A list is the set it holds: an unset `within` or `schemes` admits every value, and an empty one admits none, so
`build()` refuses it; an empty `excluding` excludes nothing. A parser is immutable, and safe to share between threads
where its two functions are, as the library's own are.

## The caller's functions

The library scans and judges; the caller can decide what is built. Every builder's `reading(value, refusal)` returns a
builder of the same options whose parser makes its result with `value` and answers a refusal with `refusal`: the
format's function types, of a result `T` the caller chooses. Bind what the parser does, pass what it is given: the
functions are bound once, and `parse(text)`, `parse(text, from, to)` and `parse(octets, from, to)` return `T` through
them, so a parser that captures nothing serves every call and is safe to share where its functions are. `reading`
refuses a null function, and leaves the builder it is called on as it was, so that no reference to it holds a parser
of another value than its type says. Without it a parser makes the library's value and refuses with the format's
`throwing()`.

An address parser's value function is an `Inet4AddressValue<T>`, which makes the result from the address's 32 bits as
an `int`, or an `Inet6AddressValue<T>`, from its two 64-bit halves, and its refusal the family's, which answers text
that is not an address (with the reason and the index `InternetAddressSyntaxException` would carry) or an address the
options refuse (with the constraint and the address's numbers). A network's functions receive the address's numbers
and the prefix length, and an EUI's the address as a `long`, its refusal also the width, 48 or 64. A refusal is handed
the text and the range given, and returns the result or throws; what it returns is not judged again. The options are
judged on the numbers before the value function is called, so a refused address or network is never built. A function
of the other family is refused by `reading`, with an `IllegalArgumentException`.

`tryParse` makes its value with the bound value function and answers a refusal empty itself, never calling the bound
refusal; `isValid` calls neither function. A value function that returns null makes `parse` return null and
`tryParse` empty. `violation` takes no function and states what the options admit.

```java
// The caller's own exception: one exception per refusal, not two.
Inet4AddressRefusal<Integer> mine = Inet4AddressRefusal.of(
        (text, from, to, reason, index) -> { throw new BadRequest("not an IPv4 address at " + index); },
        (text, from, to, constraint, address) -> { throw new BadRequest("not an internal address"); });
InternetAddressParser<Inet4Address, CidrInet4Network, Integer> bits = InternetAddress.ipv4Parser()
        .within(List.of(CidrInet4Network.parse("10.0.0.0/8")))
        .reading(address -> address, mine)
        .build();
int read = bits.parse(text);
int inPlace = bits.parse(utf8, from, to);                 // read from octets in place
MacAddressParser<Long> eui = MacAddress.eui48Parser().reading(address -> address, MacAddressRefusal.throwing())
        .build();
```

A host name, a host, a reference, a mailbox, a host and port and a URI Template are built the same way, and their
value functions receive where the value lies in the text, not a built object:

- `HostNameValue<T>`: the name's range and `idn`, whether a label is internationalized; `HostName.value()` builds the
  library's `HostName`.
- `HostValue<T>`: a host name's as above, or an address's numbers; `HostValue.of(name, ipv4, ipv6)` makes one of the
  three functions.
- `IriValue<T>`: the reference's range and the boundaries of its components: the scheme's end, the userinfo's end,
  the host's range (an IP literal without its brackets) and its kind, the port's `:`, the path's start, the query's
  `?` and the fragment's `#`, each -1 where absent. `Iri::of` builds the library's `Iri`.
- `MailboxValue<T>`: the mailbox's range and the index of its `@`; `Mailbox.value()` builds the library's `Mailbox`.
- `HostPortValue<T>`: `HostValue<T>`'s three methods, each also handed the port, -1 for none, so the host is judged
  once; `HostPort.value()` builds the library's `HostPort`.
- `UriTemplateValue<T>`: the template's range and its level.

Their refusals receive the reason and the index the exception would carry, and a constraint refusal the option and,
for a reference, where its scheme ends, and for a template, its level. `HostSyntaxException.detail(...)`,
`IriSyntaxException.detail(...)` and `HostPortSyntaxException.detail(...)` word a refusal as the exception's
`detail()` does, reading the text again. An `IriRefusal`, a `MailboxRefusal` and a `UriTemplateRefusal` also answer a
text of a length the options refuse, at `length`, with the constraint and the bound. No option refuses a mailbox that
was read, so a `MailboxRefusal` has no other constraint. A host name, a reference and a mailbox are their text, so
none has a writer: `append(name.text())` or `append(iri.text())` is the text already made.

```java
// Read a reference from a UTF-8 buffer without building one: its scheme, compared in place.
IriReferenceParser<Boolean> secure = Iri.uriParser().reading(
        (text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo, kind, portAt, pathFrom, queryAt, fragmentAt)
                -> schemeEnd - from == 5 && text.charAt(from + 4) == 's',
        IriRefusal.of((text, from, to, reason, index) -> false, (text, from, to, constraint, bound) -> false,
                (text, from, to, constraint, schemeEnd) -> false)).build();
boolean https = secure.parse(utf8, from, to);           // false too where it is past 8,192 code points
```

Each `throwing()` throws the format's syntax and constraint exceptions exactly as `parse` does. A refusal of more than
one method is made by its `of(...)`, one function for each, so that none is left to throw where the caller meant to
answer: `IriRefusal.of(syntax, length, constraint)`, `UriTemplateRefusal.of(syntax, length, constraint)`,
`MailboxRefusal.of(syntax, length)`, `HostNameRefusal.of(syntax, constraint)`, and each address's, network's and host
and port's `of(syntax, constraint)`. A `HostRefusal` and a `MacAddressRefusal`, of `syntax` alone, are a lambda. Over
octets the refusal is handed them as a `CharSequence` whose every character is the octet of its value, made only for a
refusal and only for the caller's own function.

No form here admits an IPv6 address's zone (`fe80::1%eth0`), so the functions carry none.

## Speed

An address, a network and an EUI are read in one pass that admits only well-formed text and yields its numbers: IPv4
digit by digit, IPv6 group by group through a table of ASCII's hexadecimal digits, an EUI by the separator at each
third position and the same table. Anything that pass does not admit goes to the scanner, one character at a time,
which alone names a refusal's reason and index. `parseIpv6`, which builds the JDK's `Inet6Address` from octets, is
the one form that runs the scanner first, writing the octets as it goes. The JDK's own readers are not used, since
their verdicts are not the RFCs': `Inet4Address.ofLiteral` takes `0177.0.0.1` (as 177.0.0.1), `1.2.3` and
`3221225985`; `Inet6Address.ofLiteral` takes `[::1]`, `::00001`, `::0177.0.0.1` and `fe80::1%1`, and answers
`::ffff:192.0.2.1` with an `Inet4Address`; `HexFormat` reads one separator it is told and no other.

Nanoseconds a call, median of 7 timed runs in each of two JVMs, cycling through 1,024 distinct texts, JDK 25.0.2,
Apple M3 Max, JIT warmed, with the JDK's own call beside each where it has one:

| | IPv4 | IPv6 | The JDK's |
|---|---|---|---|
| `InternetAddress.parseIpv4` / `parseIpv6` | 16 | 58 | `ofLiteral`: 15 / 69 |
| `tryParseIpv4` / `tryParseIpv6` | 16 | 61 | |
| `isIpv4` / `isIpv6` | 17 | 46 | |
| a parser built by `reading`, `.parse` of a `String` / UTF-8 octets | 18 / 25 | 45 / 40 | |
| `writeIpv4` / `writeIpv6` into a `byte[]` | 10 | 30 | |
| `writeIpv4` into a `StringBuilder` | 16 | | `append(text(address))`: 23 |
| `text` | 18 | 52 | `getHostAddress`: 11 / 78 |
| `CidrInet4Network.parse` / `CidrInet6Network.parse` | 21 | 39 | |
| `isWellFormed` | 21 | 40 | |
| a network parser built by `reading`, `.parse` of a `String` / UTF-8 octets | 23 / 18 | 43 / 37 | |
| `writeText` into a `byte[]` | 10 | 31 | |
| `CidrInet4Network.writeText` into a `StringBuilder` | 20 | | `append(network.text())`: 30 / 43 |

| | EUI-48 | EUI-64 | The JDK's |
|---|---|---|---|
| `MacAddress.parseEui48` / `parseEui64` | 11 | 14 | `HexFormat.ofDelimiter` the text's separator, `parseHex`: 23 |
| `isEui48` / `isEui64` | 11 | 15 | |
| a parser built by `reading`, `.parse` of a `String` / UTF-8 octets | 12 / 10 | 14 | |
| `writeEui48` into a `byte[]` | 7.8 | | `HexFormat.formatHex` into a `StringBuilder`: 10 |

`getHostAddress` writes an IPv6 address's eight groups uncompressed, not RFC 5952's form. An IPv6 address or network
and an EUI have no `StringBuilder` writer: appending the `String` written whole is as fast as a builder taking the
text a character at a time.

A host name of letters, digits and hyphens is admitted in one pass, and a parse builds its value from that pass; any
other name is judged label by label, which alone names a refusal, and an internationalized label through IDNA2008's
checks and Punycode. A reference is read in one pass that records its components' boundaries, each character tested
once against its component's set, and a mailbox's domain is judged as a host name. Texts are
`www1.example1.com`, `bücher1.example`, `https://user@example1.com:8443/a/b1?q=1#frag`,
`https://例え1.jp/パス1?q=値#節` and `ada.lovelace1@example1.com`, each with its number running to 1,023:

| | Name / URI / mailbox | IDN / IRI | The JDK's |
|---|---|---|---|
| `HostName.parse` | 37 | 522 | `IDN.toASCII`: 200 / 683 |
| `HostName.isValid` | 30 | 465 | |
| `Host.parse` / `Host.isValid` | 25 / 31 | | |
| a name parser built by `reading`, `.parse` of a `String` / UTF-8 octets | 26 / 54 | — / 529 | |
| `Iri.parse` | 112 | 86 | `new URI`: 246 / 176 |
| `Iri.isValid` | 56 | 43 | |
| a reference parser built by `reading`, `.parse` of a `String` / UTF-8 octets | 58 / 70 | 44 / 80 | |
| `Mailbox.parse` / `Mailbox.isValid` | 36 / 37 | | |
| an `allowDotAtomDomain` parser's `.parse` / `.isValid` | 22 / 21 | | |
| a mailbox parser built by `reading`, `.parse` of a `String` / UTF-8 octets | 39 / 45 | | |

The bound on a length costs a reference or a template of up to 8,192 `char`s nothing, since a code point is one or two,
and a mailbox of up to 1,024; nor one of more than twice that. Between, a `String` is counted by `codePointCount` and
any other text read only as far as tells: at most 2n `char`s for a bound of n. Octets are as many code points as their
number or fewer, so as many as the bound cost nothing either; a longer run is read only until it tells, at most 4n.

The JDK's verdicts are not the RFCs'. `IDN.toASCII` is IDNA2003 and maps: it reads `_dmarc.example.com`,
`-a.example`, `ab--cd.example`, `a!b.example`, `a b.example`, `xn--abc.example` and `example.com.` as written, and
reads `BÜCHER.example` as `xn--bcher-kva.example`, `ｅxample.com` (a fullwidth `e`) as `example.com` and `straße.de`
as `strasse.de`; every one of these but `straße.de` is refused here. `new URI` is RFC 2396: it reads non-ASCII text
as a URI, `http://a@b@c/` and the zone in `http://[fe80::1%25eth0]/`, and refuses `http:`, `//` and
`http://[v1.x]/`, which RFC 3986 reads.

## What a parse allocates

Bytes allocated per call, for the input named. **Beyond the value** is what a successful call allocates and drops:
its bytes less the bytes of building the same value directly, by its constructor or factory over fresh copies of the
same strings. A `tryParse`'s `Optional` (16 bytes) is counted beyond the value. For a form that returns a `boolean`,
the figure is everything it allocates. A thrown refusal is the exception, its message and its stack trace, most of
it the stack trace, which grows with the caller's stack: these were measured with the parse called from a frame 103 deep.

Measured on JDK 21.0.12 and 25.0.2 (Oracle HotSpot, 64-bit, arm64), with compressed oops and class pointers and without
compact object headers, which `parseAllocation` sets since JDK 27's default differs, **in the interpreter** (`-Xint`), and
alike on both but in the three rows of `bücher.example`, whose four figures 25.0.2 measures 24 bytes lower: the table gives
21's. The interpreter allocates exactly what the bytecode does, the same on every run; compiled code only allocates less,
because C2 removes some objects at some call sites and not at others. So each figure is the most a call allocates. Another
object layout moves the figures; compact object headers make every object smaller.

`AddressParseAllocationTest` holds the addresses, networks and EUIs, and `NameParseAllocationTest` the host names,
hosts and references, each asserting every figure as a ceiling and a figure of zero as zero: a call fails them only
by allocating more, since a figure guards against a regression and a JDK that allocates less has made none.
`./gradlew parseAllocation` runs both, and `test` runs it. `MailboxParseAllocationTest`, `HostPortParseAllocationTest`
and `UriTemplateParseAllocationTest` hold the mailbox, the host and port and the template on the same terms, and
`LengthParseAllocationTest` a text refused for its length.

**A text refused for its length** allocates nothing by `tryParse`, `isValid` or a refusal bound by `reading`, but for
the octets' view where it is octets, and 2,896 bytes by `parse`, whatever its length: the exception holds none of the text.

**Every format reads the text by index, in place**, and copies it only into a value or a refusal: a whole `String`
is the value's own text, and a range or another `CharSequence` is copied once into the value (56 bytes for
`www.example.com`). A host-name label beyond ASCII or an A-label is the exception, decoded to a `String` for
IDNA2008. Read from a `byte[]`, a function is handed the octets as a `CharSequence`, 16 bytes a call.

**A parser built by `reading` captures nothing per call**: a parse through functions that build nothing allocates
nothing, refused or not, but for that view of octets. A validating parser, whose value function answers `TRUE` and
whose refusal records the reason and index in fields of the caller's and answers `FALSE`, allocates nothing either.

### Addresses

IPv4 `192.0.2.1`, refused `192.0.2.256`; IPv6 `2001:db8::1`, refused `2001:db8::g`. Figures are IPv4 / IPv6.

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `InternetAddress.parseIpv4` / `parseIpv6` | `Inet4Address` (56) / `Inet6Address` (120) | 24 / 32: the octet array the JDK's factory takes | 3,000 / 3,056 | |
| `InternetAddress.tryParseIpv4` / `tryParseIpv6` | `Optional` of the address | 40 / 48 | | 0 |
| `InternetAddress.isIpv4` / `isIpv6` | `boolean` | 0 | | 0 |
| `InternetAddressParser.IPV4` / `IPV6` `.parse` | the address | 24 / 32: the octet array | 3,000 / 3,056 | |
| `InternetAddressParser.IPV4` / `IPV6` `.tryParse` | `Optional` of the address | 40 / 48 | | 0 |
| `InternetAddressParser.IPV4` / `IPV6` `.isValid` | `boolean` | 0 | | 0 |
| a parser with `within` and `excluding` set, `.parse` | the address | 24 / 32: the octet array | 2,792 / 2,824, `198.51.100.1` / `2001:db9::1` outside `within` | |
| the same parser, `.tryParse` | `Optional` of the address | 40 / 48 | | 0 |
| the same parser, `.isValid` | `boolean` | 0 | | 0 |
| the same options built by `reading` with functions that build nothing, `.parse` | what they return | 0 | | 0, refused as text or by an option |
| the same, of a `byte[]` | what they return | 0 | | 16 for text refused: the octets' view the refusal is handed |
| a validating `Boolean` parser, `.parse` | `TRUE` / `FALSE` | 0 | | 0 |
| `InternetAddress.writeIpv4` / `writeIpv6`, into a `byte[]`; `writeIpv4` into a `StringBuilder` with room | the end / nothing | 0 | | |

### CIDR networks

IPv4 `192.0.2.0/24`, refused `192.0.2.0/33`; IPv6 `2001:db8::/32`, refused `2001:db8::/129`. Figures are IPv4 / IPv6.

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `CidrInet4Network.parse` / `CidrInet6Network.parse` | `CidrInet4Network` (48) / `CidrInet6Network` (56) | 24 / 32: the prefix octets, which the record's constructor copies | 2,920 / 2,920 | |
| `CidrInet4Network.tryParse` / `CidrInet6Network.tryParse` | `Optional` of the network | 40 / 48 | | 0 |
| `CidrInet4Network.isWellFormed` / `CidrInet6Network.isWellFormed` | `boolean` | 0 | | 0 |
| `CidrNetworkParser.IPV4` / `IPV6` `.parse` | the network | 24 / 32: the prefix octets | 2,920 / 2,920 | |
| `CidrNetworkParser.IPV4` / `IPV6` `.tryParse` | `Optional` of the network | 40 / 48 | | 0 |
| `CidrNetworkParser.IPV4` / `IPV6` `.isValid` | `boolean` | 0 | | 0 |
| a parser with `minPrefix`, `maxPrefix`, `within` and `excluding` set, `.parse` of `10.2.0.0/16` / `2001:db8:1::/48` | the network | 24 / 32: the prefix octets | 2,872 / 2,872, `10.1.2.0/24` / `2001:db8:ffff::/56` excluded | |
| the same parser, `.tryParse` | `Optional` of the network | 40 / 48 | | 0 |
| the same parser, `.isValid` | `boolean` | 0 | | 0 |
| the same options built by `reading` with functions that build nothing, `.parse` of text or a `byte[]` | what they return | 0 | | 0, refused as text or by an option |
| a validating `Boolean` parser, `.parse` | `TRUE` / `FALSE` | 0 | | 0 |
| `CidrInet4Network.writeText` / `CidrInet6Network.writeText`, into a `byte[]`; IPv4's into a `StringBuilder` with room | the end / nothing | 0 | | |

### EUI-48 and EUI-64

EUI-48 `00:00:5e:00:53:01`, refused `00:00:5e:00:53:0g`; EUI-64 `02:00:5e:10:00:00:00:01`, refused
`02:00:5e:10:00:00:00:0g`. Figures are EUI-48 / EUI-64.

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `MacAddress.parseEui48` / `parseEui64` | `byte[]` (24 / 24) | 0 | 2,904 / 2,904 | |
| `MacAddress.tryParseEui48` / `tryParseEui64` | `Optional<byte[]>` | 16: the `Optional` | | 0 |
| `MacAddress.isEui48` / `isEui64` | `boolean` | 0 | | 0 |
| `MacAddress.eui48Parser()` / `eui64Parser()` built by `reading` with functions that build nothing, `.parse` of text or a `byte[]` | what they return | 0 | | 0 |
| a validating `Boolean` EUI-48 parser, `.parse` | `TRUE` / `FALSE` | 0 | | 0 |
| `MacAddress.writeEui48` / `writeEui64`, into a `byte[]` | the end | 0 | | |

### Mailbox

`ada.lovelace@example.com`, refused `ada..lovelace@example.com`. A mailbox's value is its text: a `String` taken
whole is the value's own, and a range or another `CharSequence` is copied once into it (64 bytes here), which is
counted in the value.

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `Mailbox.parse`, `MailboxParser.SMTP.parse`, an `allowDotAtomDomain` parser's | `Mailbox` (24; 88 with the copy) | 0 | 2,944 | |
| `Mailbox.tryParse` | `Optional<Mailbox>` | 16: the `Optional` | | 0 |
| `Mailbox.isValid` | `boolean` | 0 | | 0 |
| a validating `Boolean` parser, `.parse` of text / of a `byte[]` | `TRUE` / `FALSE` | 0 / 16: the octets' view | | 0 |

### Host names and hosts

`www.example.com`, refused `www..example.com` (an empty label). A name of letters, digits and hyphens is judged in
place, and its value holds the text's `String`: the caller's own where the text is one, which is safe to share since
a `String` cannot change. A name with a label beyond ASCII or an A-label is judged label by label, through a `String`
per label, and its value holds names the parse builds.

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `HostName.parse` | `HostName` (24; 80 with the copy) | 0 | 3,056 | |
| `HostName.parse` of `bücher.example` | `HostName` (144) | 2,752: the IDNA2008 checks of the label and its Punycode encoding, a `String` per label | | |
| `HostName.tryParse` | `Optional<HostName>` | 16: the `Optional` | | 0 |
| `HostName.isValid` | `boolean` | 0 | | 0 |
| `HostNameParser.ANY` `.parse`, `.tryParse`, `.isValid` | as `HostName`'s | 0, 16, 0 | 3,056 | 0 |
| a validating `Boolean` parser, `.parse` of text / of a `byte[]` | `TRUE` / `FALSE` | 0 / 16: the octets' view | | 0 |
| `allowIdn(false)` parser, `.parse` | `HostName` (24) | 0 | 5,160, `bücher.example`: judged whole, then refused | |
| the same parser, `.tryParse`, `.isValid` | as `HostName`'s | 16, 0 | | 2,368: judged whole, then refused |
| `Host.parse` | `HostName` (24) | 0 | 3,056 | |
| `Host.parse` of `192.0.2.1` / `[2001:db8::1]` | `Host.Address` (72 / 136) | 24 / 32: the octet array | 3,048, `192.0.2.256` | |
| `Host.tryParse` of the three | `Optional<Host>` | 16, 40, 48 | | 0 |
| `Host.isValid` of the three | `boolean` | 0 | | 0 |
| a validating `Boolean` `Host.parser()`, `.parse` | `TRUE` / `FALSE` | 0 | | 0 |

### Hosts and ports

`example.com:8080` and `[2001:db8::1]:443`, refused `example.com:8a` (the port) and `exa mple.com:80` (the host,
whose own refusal is the cause). A host and port is judged in place, and its value is a `HostPort` over the host and
an `OptionalInt`, with the host name copied out of the text or the address built: 128 and 216 bytes here.

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `HostPort.parse` | `HostPort` (128 / 216) | 0 | 3,016 / 6,488 | |
| `HostPort.tryParse` | `Optional<HostPort>` | 16: the `Optional` | | 0 |
| `HostPort.isValid` | `boolean` | 0 | | 0, `[v1.x]:80` included |
| a validating `Boolean` parser with `allowIdn`, `allowNoPort` and `minPort` set, `.parse` of text / of a `byte[]` | `TRUE` / `FALSE` | 0 / 16: the octets' view | | 0, refused as text or by an option |

### URI Templates

`https://example.com/users{/id}{?fields,page}`, refused `…{?fields,page:0}`; expanded with three strings, and
`/search{?tags}{&filter*}` with a list and a map. A template is read once, so its parse is not held to nothing; its
expansion is.

| Entry point | Returns | Allocates | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `UriTemplate.parse` | `UriTemplate` | 1,672: the value, its text, its literal runs and its expressions | 2,936 | |
| `UriTemplate.tryParse`, `UriTemplate.isValid` | `Optional<UriTemplate>`, `boolean` | as `parse`, plus the `Optional` / 0 | | 0 |
| a validating `Boolean` parser, `.parse` | `TRUE` / `FALSE` | 0 | | 0 |
| `expand(variables, builder)` of strings, into a builder with room | nothing | 0 | | |
| the same of a list and a map | nothing | 88: the walk of the map's entries through its unmodifiable view | | |
| `expand(variables)` / `expand(map)` of strings | `String` | 200 / 216: the builder, the `String`, and for a map the lookup | | |

### URI and IRI references

URI `https://user@example.com:8443/a/b?q=1#frag`, refused `https://example.com/a b`; IRI `https://例え.jp/パス?q=値#節`,
refused `https://例え.jp/パ ス`. Figures are URI / IRI.

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `Iri.parse` | `Iri` (528 / 496), its components substrings of the text | 0 | 3,040 / 3,048 | |
| `Iri.tryParse` | `Optional<Iri>` | 16 | | 0 |
| `Iri.isValid` | `boolean` | 0 | | 0 |
| `IriReferenceParser.URI_REFERENCE` / `IRI_REFERENCE` `.parse` | `Iri` | 0 | 3,040 (URI) | |
| `IriReferenceParser.URI_REFERENCE` / `IRI_REFERENCE` `.tryParse` | `Optional<Iri>` | 16 | | 0 (URI) |
| `IriReferenceParser.URI_REFERENCE` / `IRI_REFERENCE` `.isValid` | `boolean` | 0 | | 0 (URI) |
| a validating `Boolean` parser, `.parse` of text / of a `byte[]` | `TRUE` / `FALSE` | 0 / 16: the octets' view | | 0 |
| `schemes(https)`, `allowRelative(false)`, `allowFragment(false)`, `.parse` of `https://example.com/a?q=1` | `Iri` (336) | 0 | 2,896, `http://example.com/a?q=1` | |
| the same parser, `.tryParse` | `Optional<Iri>` | 16 | | 0: the options are judged on the boundaries |
| the same parser, `.isValid` | `boolean` | 0 | | 0 |
| `Iri.toJavaUri` of the IRI / of `https://例え.jp/a` U+3000 `b` | `java.net.URI` | 0 / 192: the percent-encoded text's builder, and the character's UTF-8 bytes | | |
| `Iri.tryToJavaUri` of the same | `Optional<URI>` | 16 / 208 | | |
| `Iri.fromJavaUri` of the `URI` read from each, under its grammar | `Iri` (528 / 496) | 0 | 6,024, the IRI's `URI` under the URI grammar: the conversion's refusal and its cause | |
| `Iri.tryFromJavaUri` of the same | `Optional<Iri>` | 16 | | 0 |

A conversion's value is `new URI` over the text it gives `URI`, so its figure is what the conversion adds to `URI`'s
own reading: nothing where no character is encoded. A reference `URI` refuses is not measured. The reverse reads the
text a `URI` read from text holds, so it costs what `Iri.parse` costs.

## Building

```
scripts/fetch-suite.sh           # fetches the project's conformance suite, which the tests read
./gradlew build                  # compiles, generates the Javadoc and runs the tests
./gradlew publishToMavenLocal    # installs io.ltr8:ltr8-internet:1.0.2-SNAPSHOT in ~/.m2
```

The build compiles for Java 21 on whichever JDK runs it, 21 or later, and the tests run on that JDK. To test on
another, run the build with `JAVA_HOME` set to it.

The tests include the project's conformance suite, which `scripts/fetch-suite.sh` copies into `.suite/` at the hub
commit the file `SUITE_PIN` names: from a clone of the hub beside this repository, `../ltr8-internet`, when it holds
that commit, and otherwise from GitHub. Without it the tests fail, saying to run the script.

## Issues and contributions

Every port of the project answers the same questions, and the ports agree on a version's `MAJOR.MINOR`, which means the
same answers in each, but for the
[differences the hub lists](https://github.com/ltr8-io/ltr8-internet/blob/main/docs/differences.md). The patch is each
port's own: a fix to that port alone, which changes no answer the suite asks for and moves no other port's number. The
hub keeps the project's conformance suite, texts and the answers every port must give, and this library passes every
case of it at the hub commit its file `SUITE_PIN` names. The suite at version `MAJOR.MINOR` is the hub at the tag
`vMAJOR.MINOR.0`.

A problem with this library, or with the project, is reported at the hub's
[issues](https://github.com/ltr8-io/ltr8-internet/issues), whichever port it concerns. Pull requests are not accepted
here: the ports must answer alike, so a change is made by the project across every port at once, from an issue at the
hub, which a pull request to one port cannot do. The hub's
[CONTRIBUTING.md](https://github.com/ltr8-io/ltr8-internet/blob/main/CONTRIBUTING.md) gives the policy in full.

## Origin

ltr8-internet is written for [TSON](https://tson.io) (Typed Schema Object Notation), whose values include URIs,
addresses, host names and mailboxes. It knows nothing of TSON and is useful without it.

## Licence

Copyright (c) 2026, [Litterat Pty Ltd](https://litterat.io).

Apache License 2.0; see [LICENSE](LICENSE).
