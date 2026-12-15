# Changelog

What each version of `ltr8-internet` changed. The versions are the project's, the same in every
port.

## Unreleased

The first release. It reads the text forms of network identifiers, each to its standard: URI and IRI
references, IPv4 and IPv6 addresses, CIDR networks, EUI-48 and EUI-64 addresses, host names, hosts,
hosts with a port, mailboxes and URI Templates. It depends on ltr8-unicode-identifier 1.0.0 and on
ltr8-unicode-units 1.0.0, by which it counts a text's code points and its UTF-8, those of octets that are
no UTF-8 one a maximal subpart, names a code point and quotes the text in a refusal's message. The
length limits of its own, a reference's, a URI Template's and a dot-atom mailbox's, count code
points; those a standard states in octets, a label's, a name's and a local part's, count octets. A
quotation of a URI or IRI reference masks what follows a userinfo's first `:` (RFC 3986 section
3.2.1), and no refusal's cause is the JDK's exception, which would hold the text whole:
`JavaUriConversionException` gives `java.net.URI`'s reason and index and has no cause.
