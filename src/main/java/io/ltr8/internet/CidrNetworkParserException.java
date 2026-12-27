package io.ltr8.internet;

/**
 * A refusal of a CIDR network by {@link CidrInet4Network}'s and {@link CidrInet6Network}'s reads, and by a read or a
 * write of {@link CidrInet4NetworkFormat} or {@link CidrInet6NetworkFormat} with its default refusal: a
 * {@link CidrSyntaxException} where the text is not a network, or a {@link CidrConstraintException} where a format's
 * options do not admit it. A caller catches this one type and switches over it, and the switch needs no
 * {@code default}, as the permitted kinds are all there are:
 *
 * <pre>{@code
 * try {
 *     return format.readCidrInet4Network(text);
 * } catch (CidrNetworkParserException e) {
 *     throw switch (e) {
 *         case CidrSyntaxException s -> new BadRequest("not a network: " + s.reason());
 *         case CidrConstraintException c -> new BadRequest("not admitted: " + c.constraint());
 *     };
 * }
 * }</pre>
 *
 * A caller may catch {@link IllegalArgumentException} instead, which this extends. A new kind of refusal, a new
 * permitted subtype, is a change a caller sees: it breaks a switch with no {@code default}.
 *
 * <p>Refusals are not meant to be serialized; no serialized form is kept between versions.
 */
public sealed abstract class CidrNetworkParserException extends IllegalArgumentException
        permits CidrSyntaxException, CidrConstraintException {

    CidrNetworkParserException(String message) {
        super(message);
    }

    CidrNetworkParserException(String message, Throwable cause) {
        super(message, cause);
    }
}
