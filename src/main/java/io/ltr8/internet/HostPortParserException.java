package io.ltr8.internet;

/**
 * A refusal of a host and port by {@link HostPort}'s reads and a {@link HostPortParser}'s: a {@link HostPortSyntaxException}
 * where the text is not a host and port, or a {@link HostPortConstraintException} where a parser's options do not admit it.
 * A caller catches this one type and switches over it, and the switch needs no {@code default}, as the permitted kinds are
 * all there are:
 *
 * <pre>{@code
 * try {
 *     return parser.parse(text);
 * } catch (HostPortParserException e) {
 *     throw switch (e) {
 *         case HostPortSyntaxException s -> new BadRequest("not a host and port: " + s.reason());
 *         case HostPortConstraintException c -> new BadRequest("not admitted: " + c.constraint());
 *     };
 * }
 * }</pre>
 *
 * A caller may catch {@link IllegalArgumentException} instead, which this extends. A new kind of refusal, a new
 * permitted subtype, is a change a caller sees: it breaks a switch with no {@code default}.
 *
 * <p>Refusals are not meant to be serialized; no serialized form is kept between versions.
 */
public sealed abstract class HostPortParserException extends IllegalArgumentException
        permits HostPortSyntaxException, HostPortConstraintException {

    HostPortParserException(String message) {
        super(message);
    }

    HostPortParserException(String message, Throwable cause) {
        super(message, cause);
    }
}
