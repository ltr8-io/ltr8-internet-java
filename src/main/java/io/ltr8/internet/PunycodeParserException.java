package io.ltr8.internet;

/**
 * A refusal of Punycode by {@link Idna#readPunycode} or {@link Idna#writePunycode}: a {@link PunycodeSyntaxException}
 * of a text that is no Punycode, or a {@link PunycodeLimitException} of Punycode past the library's limit, read or
 * written. A caller catches this one type and switches over it, and the switch needs no {@code default}, as the
 * permitted kinds are all there are:
 *
 * <pre>{@code
 * try {
 *     return Idna.readPunycode(text);
 * } catch (PunycodeParserException e) {
 *     throw switch (e) {
 *         case PunycodeSyntaxException s -> new BadRequest("not Punycode: " + s.reason() + " at " + s.index());
 *         case PunycodeLimitException l -> new BadRequest("more than " + l.bound() + " code points");
 *     };
 * }
 * }</pre>
 *
 * A caller may catch {@link IllegalArgumentException} instead, which this extends. A new kind of refusal, a new
 * permitted subtype, is a change a caller sees: it breaks a switch with no {@code default}. A write's refusal of a text
 * holding a lone surrogate is an {@link InternetTextException}, which is neither.
 *
 * <p>Refusals are not meant to be serialized; no serialized form is kept between versions.
 */
public sealed abstract class PunycodeParserException extends IllegalArgumentException
        permits PunycodeSyntaxException, PunycodeLimitException {

    PunycodeParserException(String message) {
        super(message);
    }
}
