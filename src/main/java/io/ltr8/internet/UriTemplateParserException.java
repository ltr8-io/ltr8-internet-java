package io.ltr8.internet;

/**
 * A refusal of a URI Template by a read or a write of {@link UriTemplateFormat} with its default refusal: a
 * {@link UriTemplateSyntaxException} where the text is not a template, or a {@link UriTemplateConstraintException} where
 * a format's options do not admit it. A caller catches this one type and switches over it, and the switch needs no
 * {@code default}, as the permitted kinds are all there are:
 *
 * <pre>{@code
 * try {
 *     return format.readUriTemplate(text);
 * } catch (UriTemplateParserException e) {
 *     throw switch (e) {
 *         case UriTemplateSyntaxException s -> new BadRequest("not a template: " + s.reason());
 *         case UriTemplateConstraintException c -> new BadRequest("not admitted: " + c.constraint());
 *     };
 * }
 * }</pre>
 *
 * A caller may catch {@link IllegalArgumentException} instead, which this extends. A new kind of refusal, a new
 * permitted subtype, is a change a caller sees: it breaks a switch with no {@code default}.
 *
 * <p>Refusals are not meant to be serialized; no serialized form is kept between versions.
 */
public sealed abstract class UriTemplateParserException extends IllegalArgumentException
        permits UriTemplateSyntaxException, UriTemplateConstraintException {

    UriTemplateParserException(String message) {
        super(message);
    }
}
