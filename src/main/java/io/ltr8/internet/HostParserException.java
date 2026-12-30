package io.ltr8.internet;

/**
 * A refusal of a host or a host name by a read or a write of {@link HostFormat} or {@link HostNameFormat} with its
 * default refusal: a {@link HostSyntaxException}, the one kind, since no option of either format judges the value read.
 * A caller catches this one type and switches over it, and the switch needs no {@code default}, as the permitted kinds
 * are all there are:
 *
 * <pre>{@code
 * try {
 *     return format.readHostName(text);
 * } catch (HostParserException e) {
 *     throw switch (e) {
 *         case HostSyntaxException s -> new BadRequest("not a host name: " + s.reason());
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
        permits HostSyntaxException {

    HostParserException(String message) {
        super(message);
    }
}
