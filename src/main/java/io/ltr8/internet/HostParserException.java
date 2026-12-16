package io.ltr8.internet;

/**
 * A refusal of a host or a host name by {@link Host}'s and {@link HostName}'s reads, a {@link HostParser}'s and a
 * {@link HostNameParser}'s: a {@link HostSyntaxException} where the text is not one, or a
 * {@link HostNameConstraintException} where a parser's options do not admit it. A caller catches this one type and switches
 * over it, and the switch needs no {@code default}, as the permitted kinds are all there are:
 *
 * <pre>{@code
 * try {
 *     return parser.parse(text);
 * } catch (HostParserException e) {
 *     throw switch (e) {
 *         case HostSyntaxException s -> new BadRequest("not a host name: " + s.reason());
 *         case HostNameConstraintException c -> new BadRequest("not admitted: " + c.constraint());
 *     };
 * }
 * }</pre>
 *
 * A caller may catch {@link IllegalArgumentException} instead, which this extends. A new kind of refusal, a new
 * permitted subtype, is a change a caller sees: it breaks a switch with no {@code default}.
 *
 * <p>Refusals are not meant to be serialized; no serialized form is kept between versions.
 */
public sealed abstract class HostParserException extends IllegalArgumentException
        permits HostSyntaxException, HostNameConstraintException {

    HostParserException(String message) {
        super(message);
    }
}
