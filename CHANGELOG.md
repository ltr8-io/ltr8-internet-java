# Changelog

What each version of `ltr8-internet` changed. The versions are the project's, the same in every
port.

## Unreleased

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
  each states the reason, the index, a label by its number, a length or a limit. The masking of a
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
length limits of its own, a reference's, a URI Template's and a dot-atom mailbox's, count code
points; those a standard states in octets, a label's, a name's and a local part's, count octets. A
refusal holds nothing of the text, and no refusal's cause is the JDK's exception, which would hold
the text whole: `JavaUriConversionException` gives `java.net.URI`'s reason and index and has no
cause.
