package io.ltr8.internet;

/**
 * A refusal of an IPv4 or IPv6 address by {@link InternetAddress}'s reads and an {@link InternetAddressParser}'s: a
 * {@link InternetAddressSyntaxException} where the text is not an address, or a {@link InternetAddressConstraintException}
 * where a parser's options do not admit it. A caller catches this one type and switches over it, and the switch needs no
 * {@code default}, as the permitted kinds are all there are:
 *
 * <pre>{@code
 * try {
 *     return parser.parse(text);
 * } catch (InternetAddressParserException e) {
 *     throw switch (e) {
 *         case InternetAddressSyntaxException s -> new BadRequest("not an address: " + s.reason());
 *         case InternetAddressConstraintException c -> new BadRequest("not admitted: " + c.constraint());
 *     };
 * }
 * }</pre>
 *
 * A caller may catch {@link IllegalArgumentException} instead, which this extends. A new kind of refusal, a new
 * permitted subtype, is a change a caller sees: it breaks a switch with no {@code default}.
 *
 * <p>Refusals are not meant to be serialized; no serialized form is kept between versions.
 */
public sealed abstract class InternetAddressParserException extends IllegalArgumentException
        permits InternetAddressSyntaxException, InternetAddressConstraintException {

    InternetAddressParserException(String message) {
        super(message);
    }
}
