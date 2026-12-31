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
A read returns a value or refuses the text; it never rewrites the text into something it would accept.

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

| Format | Read by, into | Standard |
|---|---|---|
| URI-reference, IRI-reference | `IriFormat`, an `Iri` | RFC 3986 Appendix A, RFC 3987 §2.2 |
| IPv4 address | `Ipv4AddressFormat`, the JDK's `Inet4Address` | RFC 3986's `IPv4address` |
| IPv6 address | `Ipv6AddressFormat`, the JDK's `Inet6Address` | RFC 4291 §2.2, written back in RFC 5952's form |
| CIDR network | `Ipv4NetworkFormat`, `Ipv6NetworkFormat`, a `CidrInet4Network` or `CidrInet6Network` | RFC 4632, RFC 4291 §2.3 |
| EUI-48, EUI-64 address | `EuiFormat`, a `byte[]` or a `long` | RFC 9542 §1.1's hexadecimal notation, hyphen-separated; `:` also read |
| Host name | `HostNameFormat`, a `HostName` | RFC 1123 §2.1, IDNA2008 (RFC 5890 to 5893), Punycode (RFC 3492) |
| Host | `HostFormat`, a `Host` | RFC 3987's `ihost` with a DNS name: a host name, an IPv4 or an IPv6 address |
| Host and port | `HostPortFormat`, a `HostPort` | RFC 3986 §3.2.2 and §3.2.3's `host [":" port]`, the host `Host`'s and the port 0 to 65535 (RFC 6335 §6) |
| Mailbox | `MailboxFormat`, a `Mailbox` | RFC 5321 §4.1.2's `Mailbox` with a `Dot-string` local part; options for RFC 5322 §3.4.1's `addr-spec` and RFC 6531 (below) |
| URI Template | `UriTemplateFormat`, a `UriTemplate` | RFC 6570, all four levels, read by §2's Level 4 grammar and expanded by §3 (below) |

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
  read 256 code points of it at most, the library's own limit, and answer empty past it. `encodePunycode` answers
  empty too for a text holding a lone surrogate, which no Punycode holds: a text of more than 256 code points is
  refused for its length first, then one holding a lone surrogate, before any of it is encoded, and then one whose
  Punycode passes 256 code points. `Idna.readPunycode` and `writePunycode` read and write the same, and throw where
  those answer empty: a `PunycodeSyntaxException` with a reason and an index of a text that is no Punycode
  (`NOT_BASIC`, `DIGIT`, `TRUNCATED`, `OVERFLOW`, `CODE_POINT`), a `PunycodeLimitException` past the limit, and an
  `InternetTextException` of `CODE_POINT` of a text written that holds a lone surrogate.
- **Hosts with a port.** The host is `Host`'s, a DNS name or an address, never RFC 3986's wider `reg-name` (any
  `unreserved`, `sub-delims` or percent-encoding, and empty) or an IPvFuture literal (`[v1.x]`). An IPv6 address is
  bracketed: bare, its `:` and the port's are one character, so `::1` and `2001:db8::1:443` are refused, the message
  naming the brackets. An empty host (`:8080`, "every interface" to several tools) is refused, since `Host` has no
  empty value. The port is digits read as a number, leading zeros included, at most 65535 even though RFC 3986's
  `port = *DIGIT` is unbounded; an empty port is no port, so `example.com:` is `example.com` (RFC 3986 §6.2.3).
  `java.net.InetSocketAddress` is not the value: it has no absent port, compares an unresolved name by
  `equalsIgnoreCase` (so `bücher.example` and its A-label differ), never equals a resolved instance, and its
  `(String, int)` constructor resolves through DNS.

A refusal is a `…SyntaxException` with a `reason()` and an `index()`; a value a format's options refuse is a
`…ConstraintException` naming the option. These are what a format's default refusals throw. The two kinds of each
format share a sealed base, which permits them and no other, and which extends `IllegalArgumentException`:

| Base | Kinds |
|---|---|
| `InternetAddressParserException` | `InternetAddressSyntaxException`, `InternetAddressConstraintException` |
| `CidrNetworkParserException` | `CidrSyntaxException`, `CidrConstraintException` |
| `HostParserException`, of a host and a host name | `HostSyntaxException` |
| `HostPortParserException` | `HostPortSyntaxException`, `HostPortConstraintException` |
| `IriReferenceParserException` | `IriSyntaxException`, `IriConstraintException` |
| `MailboxParserException` | `MailboxSyntaxException`, `MailboxConstraintException` |
| `UriTemplateParserException` | `UriTemplateSyntaxException`, `UriTemplateConstraintException` |
| `PunycodeParserException`, of `Idna.readPunycode` and `writePunycode` | `PunycodeSyntaxException`, `PunycodeLimitException` |

A host and a host name have no option that judges a value, so their base permits the one kind, their syntax. Punycode
has no option, and its second kind is the limit (The limit).

A value written that no form has text for is no text refused, and is an `InternetTextException`, with a `reason()` and
no index, the same in every format that can meet it: `SCOPED_ADDRESS`, an IPv6 address with a scope, in
`Ipv6AddressFormat`, `HostFormat` and `HostPortFormat`; `EUI_WIDTH`, an EUI of another width than the format's;
`PREFIX_LENGTH`, a prefix length outside 0 to the family's width; `PORT`, a port outside 0 to 65535 that is not -1;
and `CODE_POINT`, a text holding a lone surrogate, which `Idna.writePunycode` refuses.
It extends `IllegalArgumentException`, and no base of a read's refusals permits it.

A caller catches the one base and switches over it with no `default`, or catches `IllegalArgumentException`:

```java
try {
    return format.readIri(text);
} catch (IriReferenceParserException e) {
    throw switch (e) {
        case IriSyntaxException s -> new BadRequest("not a reference: " + s.reason());
        case IriConstraintException c -> new BadRequest("not admitted: " + c.constraint());
    };
}
```

An EUI is refused by its syntax alone, a `MacAddressSyntaxException` with no base. What is no read's refusal stands
outside every base: `UriTemplateExpansionException` and `JavaUriConversionException`. Refusals are not meant to be
serialized; no serialized form is kept between versions.

A minor version may add a reason or a constraint; a caller that matches every reason, or every
constraint, keeps a default arm. A new kind of refusal, a new subtype a base permits, is a change a caller sees: it
breaks a switch with no `default`.

**The limit.** One bound of the library's own is a limit, which no option moves: a caller whose text meets it stores
the value another way, or uses another reader. Punycode read or written by `Idna.decodePunycode` and `encodePunycode`
is 256 code points at most, counted in the Punycode, and either answers empty past it, as it answers any other text
that is not Punycode. `Idna.readPunycode` and `writePunycode` throw a `PunycodeLimitException` past it: its `limit()`
is `TOO_LONG`, its `bound()` 256, and its `index()` 0 of a text read, refused before any of it is read, and -1 of a
text written, whose Punycode the index could not point into. `PunycodeParserException` is sealed over it and
`PunycodeSyntaxException`, so a switch over the two needs no `default`.

```java
try {
    return Idna.readPunycode(rest);
} catch (PunycodeParserException e) {
    throw switch (e) {
        case PunycodeSyntaxException s -> new BadRequest("not Punycode: " + s.reason() + " at " + s.index());
        case PunycodeLimitException l -> new BadRequest("Punycode past " + l.bound() + " code points");
    };
}
```

No format's read meets it: a host name's label is at most 63 octets as an A-label, the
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
refuses one. A `MailboxFormat` widens the language by two options, each off by default and the two coherent together:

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
its words in `detail()`), then under `refuseNoPort` a port's absence (`MISSING_PORT`), then the port's characters
(`PORT`), then its value (`PORT_RANGE`, at its first digit). A `HostPortFormat`'s options are `refuseIdn` and
`refuseNoPort` ([below](#the-options-that-narrow-a-read)), and `minPort` and `maxPort`, judged after the text; a port
bound admits a value with no port, and `build()` refuses a bound outside 0 to 65535 or `minPort` above `maxPort`.

## The options that narrow a read

Four options refuse what the standard admits. Each is false until set, and false is the standard's reading. Each
narrows what the grammar reads, so a text it refuses is a `…SyntaxException`, with a reason and an index, judged in its
place in the format's order; none is a constraint. A text with a length bound is held to its length first, and each of
the four comes before every constraint of its format.

| Option | Format | Refuses | Reason | Index |
|---|---|---|---|---|
| `refuseIdn` | `HostNameFormat` | a name with an internationalized label | `INTERNATIONALIZED_LABEL` | the label's start |
| `refuseIdn` | `HostPortFormat` | a host that is such a name | `HOST`, its cause the name's `INTERNATIONALIZED_LABEL` | the label's start |
| `refuseNoPort` | `HostPortFormat` | no `:` after the host, or nothing after the `:` | `MISSING_PORT` | the text's length |
| `refuseRelative` | `IriFormat` | a reference with no scheme | `MISSING_SCHEME` | 0 |
| `refuseFragment` | `IriFormat` | a reference with a fragment, an empty one included | `FRAGMENT` | the first `#` |

A label is internationalized where it holds a character beyond ASCII, a lone surrogate and a maximal subpart of
ill-formed UTF-8 among them, or where it begins `xn--`, in any case. `--` in a label's third and fourth places alone
does not make it one, so `ab--c.example` is `RESERVED_HYPHENS` at 2. Labels are judged from the left, so the text's
own checks and the labels before come first, and the labels after it do not: `bücher..a` is
`INTERNATIONALIZED_LABEL` at 0, not `EMPTY_LABEL` at 7. Within a label it is judged first of the label's checks, but
for `LABEL_TOO_LONG` where the label's size alone tells, and IDNA2008 does not judge a label it refuses:
`BÜCHER.example` and `xn--a.example` are `INTERNATIONALIZED_LABEL` at 0. A label of 58 `a` and an `é` is
`INTERNATIONALIZED_LABEL`, and one of 60 `é` is `LABEL_TOO_LONG`. A `HostFormat` never refuses for it.

Under `refuseNoPort` the host is judged first, then the port's absence, then its characters: `example.com:x` is
`PORT` at 12. `MISSING_SCHEME` is at 0 for every reference with no scheme, judged once the delimiters are found and
before every component; under the URI grammar `NON_ASCII` comes first. `FRAGMENT` comes after every fault before the
`#` and before every fault after it, but under the URI grammar `NON_ASCII` comes first wherever it stands: `s:#é` is
`NON_ASCII` at 3 under the URI grammar and `FRAGMENT` at 2 under the IRI grammar. `#f` under both is
`MISSING_SCHEME`, and under `schemes` and `refuseFragment` it is `FRAGMENT` at 0.

A write refuses a value as the read of its text would, through the format's `WriteRefusal`'s `syntax`, handed the text
the write would have appended and the index into it: a host name's U-label form under `refuseIdn`, and a host and
port's canonical text under its options, `refuseIdn` first.

## URI Templates

`UriTemplateFormat` reads RFC 6570 §2's Level 4 grammar, whatever level the template is, as §2 recommends; `level()`
is the lowest of §1.2's levels that holds it, and the format's option `maxLevel` refuses a template above a level as a
`UriTemplateConstraintException`. A template is read once and expanded many times: the read keeps its
literal runs encoded as §3.1 copies them and its expressions read, so an expansion looks up and encodes values and
nothing else, and into a builder with room allocates nothing for string values. Matching, expansion's reverse, is not
offered (§1.4).

A variable's value is a `UriTemplate.Value`: `Value.of(String)`, `Value.of(List<String>)` or
`Value.of(SequencedMap<String, String>)`, the map's order being the order its pairs expand in (a `HashMap` has none to
give). Variables reach `expand` through a function, null where one is undefined, or a `Map`. An empty list or map is
undefined (§2.3), a pair with a null value is left out (§2.4.2), and a list holding null is refused, since §2.3's list
holds strings. Values are expanded as given and never normalised (§1.6's NFC is the caller's).

```java
UriTemplate users = UriTemplateFormat.STANDARD.readUriTemplate("https://example.com/users{/id}{?fields*}");
String uri = users.expand(Map.of("id", Value.of("ada"), "fields", Value.of(List.of("name", "email"))));
// "https://example.com/users/ada?fields=name&fields=email"
users.expand(variables::get, builder);                                 // appended; left as it was if refused
Iri iri = users.expand(variables, IriFormat.STANDARD);                 // the expansion judged by the caller's format
```

The expansion is US-ASCII and is not judged: RFC 6570 does not promise a URI reference (a literal may hold `[`, and
`{+x}` passes reserved characters), so `expand` returns a `String`, and the overload taking an `IriFormat` returns
the `Iri` that format reads, refused as it refuses. A refusal is whole, a `UriTemplateExpansionException`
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
| a URI-reference or an IRI-reference | 8,192 | 0 to 65,536 | `IriFormat` |
| a URI Template | 8,192 | 0 to 65,536 | `UriTemplateFormat` |
| a mailbox under `allowDotAtomDomain` | 1,024 | 1 to 8,192 | `MailboxFormat` |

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
1,024 for a mailbox; and its `count()` is the text's length the bound was held to, in code points, each ill-formed
subpart of octets counting one. The message states the bound, as `the text is longer than maxLength, 8192 code
points`.

A constraint exception's `bound()`, a `long`, answers the figure of the option that was broken wherever that figure is
a whole number: a length's, a template's `maxLevel` (`UriTemplateConstraintException`), a port's `minPort` or
`maxPort` (`HostPortConstraintException`) and a network's `minPrefix` or `maxPrefix` (`CidrConstraintException`),
each the figure the format's refusal function is handed as `bound`. It answers -1 for a constraint with no such
figure: a set (`schemes`, `within`, `excluding`) and a network's host bits. `count()` is a length's alone, and -1 for
every other constraint. An `InternetAddressConstraintException`, whose two constraints are sets, has neither. No
accessor and no message holds a figure read from the text: not the port, the prefix length or the template's level.

**To tell a text too long from one that is malformed** where `tryRead` is empty or `isValid` false, read the text
and catch the one exception or the other, or build the format with a `ReadRefusal` of the caller's own
([below](#the-callers-functions)): its `length` is called for the one and its `syntax` for the other.

**To raise it**, a caller builds a format, up to the greatest bound of the table:

```java
IriFormat longer = IriFormat.builder().grammar(Iri.Grammar.URI).maxLength(20_000).build();
Iri search = longer.readIri("https://example.com/?q=" + "a".repeat(10_000));   // 10,023 code points, which IriFormat.STANDARD refuses
MailboxFormat any = MailboxFormat.builder().allowDotAtomDomain(true).maxLength(4_096).build();
```

A format's `maxLength()` answers the bound in force, the default until one is set, and its `minLength()` the least in
force, 0 until one is set. The builders take each as a `long`. Lengths no text could meet, or past the greatest, are
refused by `build()` with an `IllegalArgumentException`; so is either length given to a mailbox format without
`allowDotAtomDomain`, whose two sides have bounds of their own. Such a format's `maxLength()` still answers 1,024: the
sides' bounds, 64 octets and a host name's 253, keep every mailbox it admits within 318 code points, so a longer text
is refused for the side too long, as syntax, and never for its length. There is no way to say no bound: a longer text
takes a reader of the caller's own.

A format's `maxLengthCeiling()`, a `long`, answers the greatest `maxLength` its builder takes, the table's: 65,536 for
a reference under either grammar and for a template, and 8,192 for a mailbox in every mode, as its `maxLength()` is
1,024 in every mode. A `MAX_LENGTH` refusal whose `bound()` is the format's `maxLengthCeiling()` cannot be moved by
raising the option.

**What is made and not read is not bounded**: an expansion and a value built from its parts. `expand` into an `Iri`
reads the expansion by the format it is given, and holds it to that format's bound, and `Iri.fromJavaUri` reads the
`URI`'s text by the format it is given, and holds it to that bound too. A write of a value, and `isWritable` of one,
judge its length by the format's bound, as a read does.

## Formats

Each type has a format, which reads it and writes it under one set of options. A format is made by its builder, and
`STANDARD` is the format of no option set. It is immutable and not generic, and its options are readable from it.
An accessor answers what holds in the format: the value in force of an option with a default, a boolean, `width`,
`grammar`, `maxLevel`, `minLength` and `maxLength` among them, and an empty `Optional`, `OptionalInt` or
`OptionalLong` for an option whose absence restricts nothing, `within`, `excluding`, `schemes`, the prefix bounds and
the port bounds. A length or a prefix length is a `long`; a port and a level are `int`s.

| Format | Reads and writes | Options | Writes a value as |
|---|---|---|---|
| `EuiFormat` | an EUI as `byte[]` or `long` | `width`: `EUI_48`, `EUI_64` | uppercase hex, `-` between octets |
| `Ipv4AddressFormat` | `Inet4Address`, or its bits | `within`, `excluding` | the dotted quad |
| `Ipv6AddressFormat` | `Inet6Address`, or its halves | `within`, `excluding` | RFC 5952's text |
| `Ipv4NetworkFormat` | `CidrInet4Network`, or its bits and prefix length | `minPrefix`, `maxPrefix`, `within`, `excluding` | the dotted quad, `/`, the prefix length |
| `Ipv6NetworkFormat` | `CidrInet6Network`, or its halves and prefix length | as the IPv4 network's | RFC 5952's text, `/`, the prefix length |
| `HostNameFormat` | `HostName` | `refuseIdn` | its U-label form, ASCII's letters lowercase |
| `HostFormat` | `Host`, a `Host.Address`, or an address's bits | none | its member's canonical text, an IPv6 address unbracketed |
| `HostPortFormat` | `HostPort`, or an address's bits and a port | `refuseIdn`, `refuseNoPort`, `minPort`, `maxPort` | its canonical text, an IPv6 address bracketed |
| `MailboxFormat` | `Mailbox` | `allowDotAtomDomain`, `allowInternationalized`, `minLength`, `maxLength` | its text |
| `IriFormat` | `Iri` | `grammar`: `IRI`, `URI`; `minLength`, `maxLength`, `schemes`, `refuseRelative`, `refuseFragment` | its text |
| `UriTemplateFormat` | `UriTemplate` | `minLength`, `maxLength`, `maxLevel` | its text |

Every format reads in the same five ways, each of a whole `CharSequence`, a range `[from, to)` of one, and a range of a
`byte[]` read as UTF-8, but a template's, which the library reads from no octets:

- `read` and the type's name, `readInet4Address`, answers the library's value, and `readBytes` and `readLong` an
  EUI's;
- `readValue` answers what the caller's value function, given at the read, makes of what the read found;
- `readString` answers the text as given, where the read would admit it;
- `tryRead` and the same names answer an `Optional` in place of refusing;
- `isValid` answers a `boolean`, and makes no exception; `isWritable` of a text answers whether `write` of it as a
  `String` would succeed, which is the same for every format.

A refused read throws what the format's `ReadRefusal` answers, which is the library's exception until the builder is
given another. A refusal function answers the exception to throw and never a value, and is called only where a read
refuses: no `tryRead` and no `isValid` calls it.

A write appends to a `StringBuilder` the text that the format's read gives back as the same value, and refuses where
that read would refuse it, through the format's `WriteRefusal`; a refused write appends nothing. `write` of the value
writes it in the spelling the table names, and `write` of its parts, the numbers a value function is handed, writes the
same. `isWritable` of the value, or of its parts, answers whether that write would succeed: it never throws, false for
null, and calls no refusal. `write` of a `String` judges the text as `readString` does and appends it as given, and
`isWritable(CharSequence)` is its check, so a caller who wants another spelling, a host name's A-label form or a
bracketed host, writes it as text. An address and an EUI are also written into a `byte[]`. A mailbox, a reference and a
template are their text, so each has one spelling, and a write of one read under other options judges it again.

A value a format's read answers is a value the same format's write writes, under every option. A bound on the text's
length is the one option under which that could fail, where a write chose a shorter or a longer spelling than the one
read; the three formats with one, of a mailbox, a reference and a template, write a value as the text it was read from,
so the rule holds here without exception, and `readString` with `write(String)` goes both ways for every format.

Every method of a `ReadRefusal` and a `WriteRefusal` is handed the format that refused, after the text it is handed
and before why it refused, so that a caller's refusal can read the options back from it. A refusal is handed text and
not a value, and the figures a bound needs, so that a caller's refusal can word its own message:

- a read's refusal is handed the very sequence the read was given, the same reference, with the range, so that a
  caller may know its call by it; a read of a `byte[]` hands a `CharSequence` view of the octets, one character for
  each octet, made only for the refusal: one small object over the array, which copies none of it;
- a write of a `String` hands the caller's own `String`;
- a write of a value, or of its parts, hands the text the write would have appended had it not been refused: the
  format's own spelling, the table's, with the format's bounds set aside. It spells that text only once the write is
  refused, and hands the refusal what a write of that `String` would. A host name, a mailbox, a reference and a
  template hand the text they hold, and make none;
- a value the form has no text for, an IPv6 address with a scope, a prefix length outside 0 to the width, a port
  outside -1 to 65535, or an EUI of another width, is handed nothing of it: `unwritable(format, reason)` is handed
  the format and an `InternetTextException.Reason`, the library's one enum for what the value holds that no form
  spells, so that one fault has one reason in every format; the library's own exception for it is an
  `InternetTextException` of that reason. `isWritable` is false for such a value.

An index a refusal is handed is into the text it is handed, counted from its start and not from `from`. A bound's
refusal, `bound`, is handed the figure the text has and the bound it broke: a network's prefix length and its
`minPrefix` or `maxPrefix`, a host and port's port and its `minPort` or `maxPort`, a template's level and its
`maxLevel`. A length's refusal, `length`, is handed the text's length in code points, counted only once the text is
refused, and the bound; a write's `length` is handed no text, since the text may be large, but the format, the
constraint, the count and the bound. A network with a bit set past its prefix is refused at `hostBits`, handed the text
and its prefix length: host bits break no bound, so no bound is handed. Every other constraint is handed to
`constraint`, with the text alone, and a reference's also with where its scheme ends. The library's own refusal still
holds nothing of what it is handed.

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
template's `expand`. `Iri.fromJavaUri(uri, format)` reads the `URI`'s text through the format it is given.

## What the formats replace

The parsers, their builders, `reading`, the refusal interfaces and the statics that read, wrote or built a parser are
removed, and each type is read and written by its format alone. Each removed name has its equal on a format:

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

## Use

Each format reads in the five ways [above](#formats): a throwing read of the type, of a value function's result or of
the text as given, a `tryRead` answering an `Optional`, and `isValid` answering a `boolean`. Each takes a whole
`CharSequence`, a range `[from, to)` of a larger one, read in place, or a range of a `byte[]`; a template takes no
octets. Octets are read as UTF-8, and for octet input every index, in a refusal or handed to a function, counts
octets; for a `CharSequence` it counts UTF-16 units. Octets that are no UTF-8 are read as ltr8-unicode-units reads
them, each maximal subpart of an ill-formed sequence (Unicode §3.9) one character that no format admits, the one
U+FFFD a decoder puts in its place: the octet BF alone is one character, and `E2 82`, a character cut short, is one.
A host name's label counts them so, of the 59 characters a label beyond ASCII may hold.

A refusal holds nothing of the text, and is safe to log: its message states the reason, the index and a length or a
bound, and neither it, an accessor nor a cause holds a character of the text or a value read from it, so a password
in a reference's userinfo is never shown. A host's, a reference's and a host and port's message also words what is
wrong, naming a label by its number and a character by its index. A refusal's cause, where it has one, is another
refusal of the library's, holding nothing either, and none has a suppressed exception. A `JavaUriConversionException`
has no cause: `java.net.URI`'s own exception holds the text whole, and its words and index are the refusal's
`reason()` and `index()`. A caller that would show the text quotes it itself, with ltr8-unicode-units'
`io.ltr8.unicode.units.Quote`.

```java
Inet4Address address = Ipv4AddressFormat.STANDARD.readInet4Address("192.0.2.1");  // InternetAddressSyntaxException if not
Optional<Inet6Address> maybe = Ipv6AddressFormat.STANDARD.tryReadInet6Address("2001:db8::1");
boolean isOne = Ipv4AddressFormat.STANDARD.isValid(buffer, from, to);               // a range of a larger CharSequence

HostName name = HostNameFormat.STANDARD.readHostName("bücher.example");
name.ascii();                                                                       // "xn--bcher-kva.example"
IriFormat uri = IriFormat.builder().grammar(Iri.Grammar.URI).build();
Iri reference = uri.readIri("https://example.com/a?q=1");
URI legacy = reference.toJavaUri();                                    // for an API that takes a java.net.URI
Iri back = Iri.fromJavaUri(legacy, uri);                               // and from one: here toJavaUri() is equal
EuiFormat eui64 = EuiFormat.builder().width(EuiFormat.Width.EUI_64).build();
byte[] octets = eui64.readBytes("02-00-5E-10-00-00-00-01");            // eight octets

int end = Ipv6AddressFormat.STANDARD.write(out, at, high, low);        // RFC 5952's text, as octets at `at`
Ipv4AddressFormat.STANDARD.write(builder, bits);                       // appended, no String made
end = CidrInet4Network.writeText(bits, 24, out, end);                  // "192.0.2.0/24", its host bits as given
end = EuiFormat.STANDARD.write(out, end, 0x00005E005301L);             // "00-00-5E-00-53-01"
```

An address, a network and an EUI are written from their numbers too, as the value functions receive them (below), so
a caller holding them builds no value and no `String` to write one: an IPv6 address in RFC 5952's form, as `text`
writes it, and an EUI in RFC 9542 §1.1's notation, uppercase and hyphen-separated. Each write into a `byte[]` returns
the index after what it wrote, and refuses an array too short from the offset with an `IndexOutOfBoundsException`
before writing anything. A write into a `StringBuilder` appends, and the builder grows. A format's write refuses a
value its options refuse; `CidrInet4Network.writeText` and `CidrInet6Network.writeText`, which judge no option, write
a network's host bits as given.

`toJavaUri()` gives a `java.net.URI` for an API that takes one, percent-encoding the few space-like characters an
IRI may hold and `URI` refuses, and throws a `JavaUriConversionException` for a reference `URI` cannot hold
(`https://`, `a:`); `tryToJavaUri()` answers an `Optional` instead. `Iri.fromJavaUri(uri, format)` is the reverse:
the format's read of the `URI`'s `toString()`, so that `toJavaUri()` gives back an equal `URI`, but in one case. A
`URI` with no scheme whose first path segment holds a colon, as `relativize` gives (`a:b`), would read as a reference
of the scheme `a`, and is read with `./` before it, as RFC 3986 §4.2 writes such a reference: the `Iri` is `./a:b`, and
its `toJavaUri()` is the `URI` `./a:b`, which `URI.equals` holds apart from `a:b`. By RFC 3986 §5.2 the two resolve to
one target against every base. `URI.resolve` agrees against every hierarchical base with a scheme, but not against an
opaque base (`urn:x`) or some relative ones (`a`, the empty `URI`). The `./` is part of the text read: it counts
toward `maxLength`, so that such a `URI` of 8,191 code points is refused under `IriFormat.STANDARD`, and a refusal's
index and the text a caller's `ReadRefusal` is handed are of `./a:b` and not of the `URI`'s own text (`é:x` under the
URI grammar is refused as `NON_ASCII` at 2). The format's grammar, options and bound apply, and it refuses as the
format's `ReadRefusal` answers, `tryFromJavaUri` answering an
`Optional`: a zone identifier (`http://[fe80::1%eth0]/`), a port that is not digits and a bracket in the query, which
RFC 2396 admits and RFC 3986 does not, and under the URI grammar a character beyond US-ASCII. That character is not
percent-encoded, as `URI.toASCIIString()` would: `URI.equals` holds a character and its escaped octets apart, so the
encoded text reads back to another `URI`. A non-ASCII registered name is refused on the same terms; its
percent-encoding (`b%C3%BCcher.example`) is a different `URI`, and its A-label a different name.

A format's builder narrows what it reads by its options, and the format refuses what they exclude: with a constraint
exception where an option judges the value, and as syntax where it narrows the grammar, as the four `refuse` options
do:

```java
Ipv4AddressFormat internal = Ipv4AddressFormat.builder()
        .within(List.of(CidrInet4Network.parse("10.0.0.0/8")))
        .excluding(List.of(CidrInet4Network.parse("10.255.0.0/16")))
        .build();
internal.readInet4Address("10.1.2.3");                 // an Inet4Address
internal.tryReadInet4Address("192.0.2.1");             // Optional.empty()

IriFormat https = IriFormat.builder().grammar(Iri.Grammar.URI).schemes(List.of("https")).refuseRelative(true).build();
Ipv6NetworkFormat routes = Ipv6NetworkFormat.builder().minPrefix(32).maxPrefix(64).build();
HostNameFormat ascii = HostNameFormat.builder().refuseIdn(true).build();
HostPortFormat listener = HostPortFormat.builder().refuseNoPort(true).minPort(1024).build();
UriTemplateFormat simple = UriTemplateFormat.builder().maxLevel(2).build();
```

Each format's `STANDARD` is the format with no option set, a reference's and a template's holding its text to 8,192 code
points; `IriFormat.STANDARD` reads an IRI-reference, and `EuiFormat.STANDARD` an EUI-48 address. A list is the
set it holds: an unset `within` or `schemes` admits every value, and an empty one admits none, so `build()` refuses it;
an empty `excluding` excludes nothing, and `excluding()` answers it as unset, empty. A format is immutable, and safe to
share between threads where its refusals are, as the library's own are.

## The caller's functions

The library scans and judges; the caller can decide what is built, and what is thrown. A format's `readValue` and
`tryReadValue` make their result with the value function given at the read, of the format's own function type and a
result `T` the caller chooses; a format holds no value function, so one format serves every value and is not generic.
A format's builder takes its refusals, `readRefusal(...)` and `writeRefusal(...)`, which answer the exception a
refused read or write throws, so that the caller owns its type and its wording. A format built without them throws
the library's exceptions, its `ReadRefusal.throwing()` and `WriteRefusal.throwing()`. A null value function or
refusal is refused with a `NullPointerException`.

An address format's value function is an `Inet4AddressValue<T>`, which makes the result from the address's 32 bits as an
`int`, or an `Inet6AddressValue<T>`, from its two 64-bit halves, and its `ReadRefusal` answers text that is not an
address (with the reason and the index `InternetAddressSyntaxException` would carry) or an address the options refuse
(with the constraint). A network's value function receives the address's numbers and the prefix length, and its
refusal a prefix bound broken at `bound`, with the prefix length and the bound; an EUI's value function receives the
address as a `long`. A refusal is handed the text and the range given and the format that
refused, whose options it may read, an EUI's width among them, and answers the exception to throw, which must not be
null. The options are judged on the numbers before the value function is called, so a refused address or network is
never built.

`tryReadValue` makes its value with the value function and answers a refusal empty itself, never calling the
format's refusal; `isValid` calls neither. A value function may not answer null: every read through it, `readValue`
and `tryReadValue` alike, throws a `NullPointerException` whose message is `the value function answered null`. So a
read never answers null, and an empty `tryReadValue` is always a refusal.

```java
// The caller's own exception: one exception per refusal, not two.
Ipv4AddressFormat internal = Ipv4AddressFormat.builder()
        .within(List.of(CidrInet4Network.parse("10.0.0.0/8")))
        .readRefusal(new Ipv4AddressFormat.ReadRefusal() {
            public RuntimeException syntax(CharSequence text, int from, int to, Ipv4AddressFormat format,
                    Reason reason, int index) {
                return new BadRequest("not an IPv4 address at " + index);
            }

            public RuntimeException constraint(CharSequence text, int from, int to, Ipv4AddressFormat format,
                    Constraint constraint) {
                return new BadRequest("not an address of " + format.within().orElseThrow());
            }
        })
        .build();
int read = internal.readValue(text, address -> address);
int inPlace = internal.readValue(utf8, from, to, address -> address);  // read from octets in place
long eui = EuiFormat.STANDARD.readLong(text);
```

A host name, a host, a reference, a mailbox, a host and port and a URI Template are read the same way, and their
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

Their refusals receive the reason and the index the exception would carry, and a constraint refusal the option and, for
a reference, where its scheme ends. A host and port's syntax refusal is also handed, last, the host's reason, as an
`Optional<HostSyntaxException.Reason>`: for `HOST` and `HOST_TOO_LONG` the reason of the exception's cause, the host's
own refusal under the format's options (`xn--zz:80` is `NOT_AN_A_LABEL`, and under `refuseIdn`
`INTERNATIONALIZED_LABEL`, at the one index), and empty for every other reason, so that a caller learns why the host
was refused without reading the text again. A bound broken is refused at `bound`, with the figure and the bound: a template's
level and `maxLevel`, a host and port's port and `minPort` or `maxPort`. A network of host bits set is refused at
`hostBits`, with its prefix length. `HostSyntaxException.detail(...)`, `IriSyntaxException.detail(...)` and
`HostPortSyntaxException.detail(...)` word a refusal as the exception's `detail()` does, reading the text again; a host
and port's is handed what its refusal is, `detail(text, from, to, reason, index, host)`. Outside a refusal function
the host's reason is the exception's cause's, `e.getCause() instanceof HostSyntaxException cause ?
Optional.of(cause.reason()) : Optional.empty()`; a caller that holds only the text, the reason and the index of a
`HOST` has no host's reason, and reads the text again to get it. A refusal that hands its `syntax` on to
`ReadRefusal.throwing()` or `WriteRefusal.throwing()` hands it the `host` it was handed. The
`ReadRefusal` of an `IriFormat`, a `MailboxFormat` and a `UriTemplateFormat` also answers a text of a length the options
refuse, at `length`, with the constraint, the text's length in code points and the bound, each a `long`. The read counts
the text whole only once it has refused it. No option refuses a mailbox that was read, so a mailbox's `ReadRefusal` has
no other constraint.

```java
// A reference's scheme, compared in place, without building the reference.
IriValue<Boolean> secure = (text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo, kind, portAt, pathFrom,
        queryAt, fragmentAt) -> schemeEnd - from == 5 && text.charAt(from + 4) == 's';
boolean https = uri.tryReadValue(buffer, start, end, secure).orElse(false);  // false too past 8,192 code points
boolean inOctets = uri.readValue(utf8, start, end, secure);                  // refused as the format's refusal answers
```

A refusal has no default method, so that none is left to throw where the caller meant to answer. Each
`ReadRefusal.throwing()` and `WriteRefusal.throwing()` throws the format's syntax and constraint exceptions, and a
write's `unwritable` an `InternetTextException`, worded from the format it is handed: a reference's syntax exception for
its grammar, and a template's constraint exception for its greatest level.
Over octets the refusal is handed them as a `CharSequence` whose every character is the octet of its value, made only
for a refusal and only for the caller's own function.

No form here admits an IPv6 address's zone (`fe80::1%eth0`), so the functions carry none, and a write of an address
with a scope is refused at `unwritable`, as `InternetTextException.Reason.SCOPED_ADDRESS` in each format that writes
one. A read's refusal is handed a syntax reason alone, and an `unwritable` an `InternetTextException.Reason` alone, so
a switch over either has no arm that never arrives.

## Speed

An address, a network and an EUI are read in one pass that admits only well-formed text and yields its numbers: IPv4
digit by digit, IPv6 group by group through a table of ASCII's hexadecimal digits, an EUI by the separator at each
third position and the same table. Anything that pass does not admit goes to the scanner, one character at a time,
which alone names a refusal's reason and index. `readInet6Address`, which builds the JDK's `Inet6Address` from
octets, is the one read that runs the scanner first, writing the octets as it goes. The JDK's own readers are not used, since
their verdicts are not the RFCs': `Inet4Address.ofLiteral` takes `0177.0.0.1` (as 177.0.0.1), `1.2.3` and
`3221225985`; `Inet6Address.ofLiteral` takes `[::1]`, `::00001`, `::0177.0.0.1` and `fe80::1%1`, and answers
`::ffff:192.0.2.1` with an `Inet4Address`; `HexFormat` reads one separator it is told and no other.

Nanoseconds a call, median of 7 timed runs in each of two JVMs, cycling through 1,024 distinct texts, JDK 25.0.2,
Apple M3 Max, JIT warmed, with the JDK's own call beside each where it has one. They were measured through the
statics and parsers the formats replace, which ran the engine each format's read runs now; the formats were not timed
apart.

| | IPv4 | IPv6 | The JDK's |
|---|---|---|---|
| `Ipv4AddressFormat.STANDARD.readInet4Address` / `Ipv6AddressFormat`'s `readInet6Address` | 16 | 58 | `ofLiteral`: 15 / 69 |
| `tryReadInet4Address` / `tryReadInet6Address` | 16 | 61 | |
| `isValid` | 17 | 46 | |
| `readValue` of a `String` / UTF-8 octets | 18 / 25 | 45 / 40 | |
| `write` of the bits into a `byte[]` | 10 | 30 | |
| `write` of the bits into a `StringBuilder` | 16 | | `append(text(address))`: 23 |
| `text` | 18 | 52 | `getHostAddress`: 11 / 78 |
| `CidrInet4Network.parse` / `CidrInet6Network.parse` | 21 | 39 | |
| `isWellFormed` | 21 | 40 | |
| `Ipv4NetworkFormat` / `Ipv6NetworkFormat` `readValue` of a `String` / UTF-8 octets | 23 / 18 | 43 / 37 | |
| `writeText` into a `byte[]` | 10 | 31 | |
| `CidrInet4Network.writeText` into a `StringBuilder` | 20 | | `append(network.text())`: 30 / 43 |

| | EUI-48 | EUI-64 | The JDK's |
|---|---|---|---|
| `EuiFormat`'s `readBytes`, of each width | 11 | 14 | `HexFormat.ofDelimiter` the text's separator, `parseHex`: 23 |
| `isValid` | 11 | 15 | |
| `readValue` of a `String` / UTF-8 octets | 12 / 10 | 14 | |
| `write` of the number into a `byte[]` | 7.8 | | `HexFormat.formatHex` into a `StringBuilder`: 10 |

`getHostAddress` writes an IPv6 address's eight groups uncompressed, not RFC 5952's form. A format's write of an
IPv6 address, an IPv6 network or an EUI into a `StringBuilder` was not timed.

A host name of letters, digits and hyphens is admitted in one pass, and a read builds its value from that pass; any
other name is judged label by label, which alone names a refusal, and an internationalized label through IDNA2008's
checks and Punycode. A reference is read in one pass that records its components' boundaries, each character tested
once against its component's set, and a mailbox's domain is judged as a host name. Texts are
`www1.example1.com`, `bücher1.example`, `https://user@example1.com:8443/a/b1?q=1#frag`,
`https://例え1.jp/パス1?q=値#節` and `ada.lovelace1@example1.com`, each with its number running to 1,023:

| | Name / URI / mailbox | IDN / IRI | The JDK's |
|---|---|---|---|
| `HostNameFormat.STANDARD.readHostName` | 37 | 522 | `IDN.toASCII`: 200 / 683 |
| `HostNameFormat.STANDARD.isValid` | 30 | 465 | |
| `HostFormat.STANDARD.readHost` / `isValid` | 25 / 31 | | |
| `HostNameFormat`'s `readValue` of a `String` / UTF-8 octets | 26 / 54 | — / 529 | |
| `IriFormat`'s `readIri`, of the URI grammar / the IRI grammar | 112 | 86 | `new URI`: 246 / 176 |
| `IriFormat`'s `isValid` | 56 | 43 | |
| `IriFormat`'s `readValue` of a `String` / UTF-8 octets | 58 / 70 | 44 / 80 | |
| `MailboxFormat.STANDARD.readMailbox` / `isValid` | 36 / 37 | | |
| an `allowDotAtomDomain` format's `readMailbox` / `isValid` | 22 / 21 | | |
| `MailboxFormat`'s `readValue` of a `String` / UTF-8 octets | 39 / 45 | | |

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

## What a read allocates

Bytes allocated per call, for the input named. **Beyond the value** is what a successful call allocates and drops:
its bytes less the bytes of building the same value directly, by its constructor or factory over fresh copies of the
same strings. A `tryRead`'s `Optional` (16 bytes) is counted beyond the value. For a form that returns a `boolean`,
the figure is everything it allocates. A thrown refusal is the exception, its message and its stack trace, most of
it the stack trace, which grows with the caller's stack: these were measured with the read called from a frame 103 deep.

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
and `UriTemplateParseAllocationTest` hold the mailbox, the host and port and the template on the same terms,
`LengthParseAllocationTest` a text refused for its length, and `FormatParseAllocationTest` the formats' writes.

**A text refused for its length** allocates nothing by `tryRead`, `tryReadValue` or `isValid`, 16 bytes by a
`readValue` of octets whose refusal answers an exception it holds, the octets' view, and 2,904 bytes by a throwing
read, whatever its length: the exception holds none of the text.

**Every format reads the text by index, in place**, and copies it only into a value or a refusal: a whole `String`
is the value's own text, and a range or another `CharSequence` is copied once into the value (56 bytes for
`www.example.com`). A host-name label beyond ASCII or an A-label is the exception, decoded to a `String` for
IDNA2008. Read from a `byte[]`, a function is handed the octets as a `CharSequence`, 16 bytes a call.

**A read captures nothing per call**: a `readValue` through a value function that builds nothing allocates nothing,
and so does one refused through a refusal that answers an exception it holds, but for that view of octets. A
validating read, whose value function answers `TRUE` and whose refusal records the reason and index in fields of the
caller's and answers an exception it holds, allocates nothing either; so does `tryReadValue` refused, which calls no
refusal. A `tryRead` or an `isValid` of an ASCII text refused allocates nothing, of its characters and of its octets,
in every format, but where IDNA2008 judges an A-label. Where IDNA2008 judges a label, one beyond ASCII or an A-label,
of a host name, a host, a host and port or a mailbox's domain, before the read refuses the text, the read allocates the
strings the judgement reads, and of octets up to a few hundred bytes more than of the characters, since the octets are
decoded first: under `-Xint`, 2,480 bytes for the octets of `bücher.example:9001` refused by `maxPort` against 2,368
for its characters on JDK 21, and 2,456 against 2,344 on JDK 27; 280 bytes against none for a U-label too long, on
both; and for the A-label `xn--bcher-kva.example:9001`, 2,616 bytes for each on JDK 21, and 2,616 against 2,592 on JDK
27. The allocation test holds each such case to at most 320 bytes more for its octets. `refuseIdn` refuses a label
before IDNA2008 judges it: `bücher.example` refused by it allocates nothing of its characters and 112 bytes of its
octets, on both, and its A-label nothing of either.

**A refused write**, through a refusal that answers an exception it holds, allocates nothing where it is of a
`String`, which the refusal is handed as itself, or of a host name, a mailbox, a reference or a template, which hand
the text they hold. A write of another value spells the text it would have appended only once it is refused, and that
text is what it allocates: 112 bytes of an IPv4 address's bits, 136 of an IPv6 address's halves, 120 and 144 of an IPv4
and an IPv6 network's parts, 120 and 152 of a host and port's parts, and 64 of a `HostPort` of a name, its text. A JDK
address or a network adds the octets it copies, as a write that succeeds does: 136 bytes in all of an `Inet4Address`,
168 of an `Inet6Address`, 144 of a `CidrInet4Network` and 176 of a `CidrInet6Network`. A value with no text, refused at
`unwritable`, allocates nothing. A host name, or its text, that `refuseIdn` refuses is refused before IDNA2008 judges
a label, and allocates nothing either.

**`isWritable`** allocates nothing, of a text or of a value, but where IDNA2008 judges a host-name label: of a text,
2,368 bytes for `bücher.example` and 2,616 for `xn--bcher-kva.example`, as a host name, a host, a host and port or a
mailbox's domain; and of a `Mailbox`, whose text it reads again, as much for such a domain. Of a `HostName`, a
`HostPort` and an `Iri` it allocates nothing, since none of them is judged again.

### Addresses

IPv4 `192.0.2.1`, refused `192.0.2.256`; IPv6 `2001:db8::1`, refused `2001:db8::g`. Figures are IPv4 / IPv6.

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `Ipv4AddressFormat.STANDARD.readInet4Address` / `Ipv6AddressFormat.STANDARD.readInet6Address` | `Inet4Address` (56) / `Inet6Address` (120) | 24 / 32: the octet array the JDK's factory takes | 3,000 / 3,056 | |
| `tryReadInet4Address` / `tryReadInet6Address` | `Optional` of the address | 40 / 48 | | 0 |
| `isValid` | `boolean` | 0 | | 0 |
| a format with `within` and `excluding` set, `readInet4Address` / `readInet6Address` | the address | 24 / 32: the octet array | 2,792 / 2,824, `198.51.100.1` / `2001:db9::1` outside `within` | |
| the same format, `tryReadInet4Address` / `tryReadInet6Address` | `Optional` of the address | 40 / 48 | | 0 |
| the same format, `isValid` | `boolean` | 0 | | 0 |
| the same options, `readValue` with a value function that builds nothing | what it returns | 0 | | 0, refused as text or by an option, through a refusal that answers an exception it holds |
| the same, of a `byte[]` | what it returns | 0 | | 16 for text refused: the octets' view the refusal is handed |
| a validating format, `readValue` | `TRUE` | 0 | | 0 |
| `write` of the bits into a `byte[]`; IPv4's into a `StringBuilder` with room | the end / nothing | 0 | | |

### CIDR networks

IPv4 `192.0.2.0/24`, refused `192.0.2.0/33`; IPv6 `2001:db8::/32`, refused `2001:db8::/129`. Figures are IPv4 / IPv6.

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `CidrInet4Network.parse` / `CidrInet6Network.parse` | `CidrInet4Network` (48) / `CidrInet6Network` (56) | 24 / 32: the prefix octets, which the record's constructor copies | 2,920 / 2,920 | |
| `CidrInet4Network.tryParse` / `CidrInet6Network.tryParse` | `Optional` of the network | 40 / 48 | | 0 |
| `CidrInet4Network.isWellFormed` / `CidrInet6Network.isWellFormed` | `boolean` | 0 | | 0 |
| `Ipv4NetworkFormat.STANDARD.readCidrInet4Network` / `Ipv6NetworkFormat.STANDARD.readCidrInet6Network` | the network | 24 / 32: the prefix octets | 2,920 / 2,920 | |
| `tryReadCidrInet4Network` / `tryReadCidrInet6Network` | `Optional` of the network | 40 / 48 | | 0 |
| `isValid` | `boolean` | 0 | | 0 |
| a format with `minPrefix`, `maxPrefix`, `within` and `excluding` set, its read of `10.2.0.0/16` / `2001:db8:1::/48` | the network | 24 / 32: the prefix octets | 2,872 / 2,872, `10.1.2.0/24` / `2001:db8:ffff::/56` excluded | |
| the same format, its `tryRead` | `Optional` of the network | 40 / 48 | | 0 |
| the same format, `isValid` | `boolean` | 0 | | 0 |
| the same options, `readValue` with a value function that builds nothing, of text or a `byte[]` | what it returns | 0 | | 0, refused as text or by an option, through a refusal that answers an exception it holds |
| a validating format, `readValue` | `TRUE` | 0 | | 0 |
| `CidrInet4Network.writeText` / `CidrInet6Network.writeText`, into a `byte[]`; IPv4's into a `StringBuilder` with room | the end / nothing | 0 | | |

### EUI-48 and EUI-64

EUI-48 `00:00:5e:00:53:01`, refused `00:00:5e:00:53:0g`; EUI-64 `02:00:5e:10:00:00:00:01`, refused
`02:00:5e:10:00:00:00:0g`. Figures are EUI-48 / EUI-64, read by `EuiFormat.STANDARD` and by the EUI-64 format.

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `readBytes` | `byte[]` (24 / 24) | 0 | 2,904 / 2,904 | |
| `tryReadBytes` | `Optional<byte[]>` | 16: the `Optional` | | 0 |
| `isValid` | `boolean` | 0 | | 0 |
| `readValue` with a value function that builds nothing, of text or a `byte[]` | what it returns | 0 | | 0, through a refusal that answers an exception it holds |
| a validating EUI-48 format, `readValue` | `TRUE` | 0 | | 0 |
| `write` of the number into a `byte[]` | the end | 0 | | |

### Mailbox

`ada.lovelace@example.com`, refused `ada..lovelace@example.com`. A mailbox's value is its text: a `String` taken
whole is the value's own, and a range or another `CharSequence` is copied once into it (64 bytes here), which is
counted in the value.

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `MailboxFormat.STANDARD.readMailbox`, an `allowDotAtomDomain` format's | `Mailbox` (24; 88 with the copy) | 0 | 2,944 | |
| `tryReadMailbox` | `Optional<Mailbox>` | 16: the `Optional` | | 0 |
| `isValid` | `boolean` | 0 | | 0 |
| `readValue` of a `Boolean` value function, of text / of a `byte[]` | `TRUE` | 0 / 16: the octets' view | | 0, by `tryReadValue` |

### Host names and hosts

`www.example.com`, refused `www..example.com` (an empty label). A name of letters, digits and hyphens is judged in
place, and its value holds the text's `String`: the caller's own where the text is one, which is safe to share since
a `String` cannot change. A name with a label beyond ASCII or an A-label is judged label by label, through a `String`
per label, and its value holds names the read builds.

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `HostNameFormat.STANDARD.readHostName` | `HostName` (24; 80 with the copy) | 0 | 3,056 | |
| `readHostName` of `bücher.example` | `HostName` (144) | 2,752: the IDNA2008 checks of the label and its Punycode encoding, a `String` per label | | |
| `tryReadHostName` | `Optional<HostName>` | 16: the `Optional` | | 0 |
| `isValid` | `boolean` | 0 | | 0 |
| `readValue` of a `Boolean` value function, of text / of a `byte[]` | `TRUE` | 0 / 16: the octets' view | | 0, by `tryReadValue` |
| a `refuseIdn(true)` format's `readHostName` | `HostName` (24) | 0 | 3,256, `bücher.example`: refused at its label's start | |
| the same format's `tryReadHostName`, `isValid` | as `STANDARD`'s | 16, 0 | | 0: refused before IDNA2008 judges the label |
| `HostFormat.STANDARD.readHost` | `HostName` (24) | 0 | 3,056 | |
| `readHost` of `192.0.2.1` / `[2001:db8::1]` | `Host.Address` (72 / 136) | 24 / 32: the octet array | 3,048, `192.0.2.256` | |
| `tryReadHost` of the three | `Optional<Host>` | 16, 40, 48 | | 0 |
| `isValid` of the three | `boolean` | 0 | | 0 |
| `HostFormat`'s `readValue` of a `Boolean` value function | `TRUE` | 0 | | 0, by `tryReadValue` |

### Hosts and ports

`example.com:8080` and `[2001:db8::1]:443`, refused `example.com:8a` (the port) and `exa mple.com:80` (the host,
whose own refusal is the cause). A host and port is judged in place, and its value is a `HostPort` over the host and
an `OptionalInt`, with the host name copied out of the text or the address built: 128 and 216 bytes here.

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `HostPortFormat.STANDARD.readHostPort` | `HostPort` (128 / 216) | 0 | 3,016 / 6,488 | |
| `tryReadHostPort` | `Optional<HostPort>` | 16: the `Optional` | | 0 |
| `isValid` | `boolean` | 0 | | 0, `[v1.x]:80` included |
| a format with `refuseIdn`, `refuseNoPort` and `minPort` set, `readValue` of a `Boolean` value function, of text / of a `byte[]` | `TRUE` | 0 / 16: the octets' view | | 0, by `tryReadValue`, refused as text or by an option |

### URI Templates

`https://example.com/users{/id}{?fields,page}`, refused `…{?fields,page:0}`; expanded with three strings, and
`/search{?tags}{&filter*}` with a list and a map. A template is read once, so its read is not held to nothing; its
expansion is.

| Entry point | Returns | Allocates | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `UriTemplateFormat.STANDARD.readUriTemplate` | `UriTemplate` | 1,672: the value, its text, its literal runs and its expressions | 2,936 | |
| `tryReadUriTemplate`, `isValid` | `Optional<UriTemplate>`, `boolean` | as `readUriTemplate`, plus the `Optional` / 0 | | 0 |
| `readValue` of a `Boolean` value function | `TRUE` | 0 | | 0, by `tryReadValue` |
| `expand(variables, builder)` of strings, into a builder with room | nothing | 0 | | |
| the same of a list and a map | nothing | 88: the walk of the map's entries through its unmodifiable view | | |
| `expand(variables)` / `expand(map)` of strings | `String` | 200 / 216: the builder, the `String`, and for a map the lookup | | |

### URI and IRI references

URI `https://user@example.com:8443/a/b?q=1#frag`, refused `https://example.com/a b`; IRI `https://例え.jp/パス?q=値#節`,
refused `https://例え.jp/パ ス`. Figures are URI / IRI, read by the URI format, `IriFormat.builder().grammar(URI)`, and
by `IriFormat.STANDARD`.

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `readIri` | `Iri` (528 / 496), its components substrings of the text | 0 | 3,040 / 3,048 | |
| `tryReadIri` | `Optional<Iri>` | 16 | | 0 |
| `isValid` | `boolean` | 0 | | 0 |
| `readValue` of a `Boolean` value function, of text / of a `byte[]` | `TRUE` | 0 / 16: the octets' view | | 0, by `tryReadValue` |
| `schemes(https)`, `refuseRelative(true)`, `refuseFragment(true)`, `readIri` of `https://example.com/a?q=1` | `Iri` (336) | 0 | 2,904, `http://example.com/a?q=1` | |
| the same format's `tryReadIri` | `Optional<Iri>` | 16 | | 0: the options are judged on the boundaries |
| the same format's `isValid` | `boolean` | 0 | | 0 |
| `Iri.toJavaUri` of the IRI / of `https://例え.jp/a` U+3000 `b` | `java.net.URI` | 0 / 192: the percent-encoded text's builder, and the character's UTF-8 bytes | | |
| `Iri.tryToJavaUri` of the same | `Optional<URI>` | 16 / 208 | | |
| `Iri.fromJavaUri` of the `URI` read from each, by its grammar's format | `Iri` (528 / 496) | 0 | 3,064, the IRI's `URI` by the URI format: the format's refusal | |
| `Iri.tryFromJavaUri` of the same | `Optional<Iri>` | 16 | | 0 |

A conversion's value is `new URI` over the text it gives `URI`, so its figure is what the conversion adds to `URI`'s
own reading: nothing where no character is encoded. A reference `URI` refuses is not measured. The reverse reads the
text a `URI` read from text holds, so it costs what `readIri` costs.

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
that commit, and otherwise from GitHub. Without it the tests fail, saying to run the script. The suite is written to
version 3 of the case format, and every case of it is asked of every read, check and write of its format. Each text
an accepted case states as written is read back by the format that wrote it, to the value read.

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
