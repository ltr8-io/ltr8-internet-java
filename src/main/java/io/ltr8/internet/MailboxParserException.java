package io.ltr8.internet;

/**
 * A refusal of a mailbox by a read or a write of {@link MailboxFormat} with its default refusal: a
 * {@link MailboxSyntaxException} where the text is not a mailbox, or a {@link MailboxConstraintException} where a
 * format's options do not admit it. A caller catches this one type and switches over it, and the switch needs no
 * {@code default}, as the permitted kinds are all there are:
 *
 * <pre>{@code
 * try {
 *     return format.readMailbox(text);
 * } catch (MailboxParserException e) {
 *     throw switch (e) {
 *         case MailboxSyntaxException s -> new BadRequest("not a mailbox: " + s.reason());
 *         case MailboxConstraintException c -> new BadRequest("not admitted: " + c.constraint());
 *     };
 * }
 * }</pre>
 *
 * A caller may catch {@link IllegalArgumentException} instead, which this extends. A new kind of refusal, a new
 * permitted subtype, is a change a caller sees: it breaks a switch with no {@code default}.
 *
 * <p>Refusals are not meant to be serialized; no serialized form is kept between versions.
 */
public sealed abstract class MailboxParserException extends IllegalArgumentException
        permits MailboxSyntaxException, MailboxConstraintException {

    MailboxParserException(String message) {
        super(message);
    }
}
