package io.ltr8.internet;

/**
 * A refusal of a URI or IRI reference by a read or a write of {@link IriFormat} with its default refusal: a
 * {@link IriSyntaxException} where the text is not a reference, or a {@link IriConstraintException} where a format's
 * options do not admit it. A caller catches this one type and switches over it, and the switch needs no
 * {@code default}, as the permitted kinds are all there are:
 *
 * <pre>{@code
 * try {
 *     return format.readIri(text);
 * } catch (IriReferenceParserException e) {
 *     throw switch (e) {
 *         case IriSyntaxException s -> new BadRequest("not a reference: " + s.reason());
 *         case IriConstraintException c -> new BadRequest("not admitted: " + c.constraint());
 *     };
 * }
 * }</pre>
 *
 * A caller may catch {@link IllegalArgumentException} instead, which this extends. A new kind of refusal, a new
 * permitted subtype, is a change a caller sees: it breaks a switch with no {@code default}.
 *
 * <p>Refusals are not meant to be serialized; no serialized form is kept between versions.
 */
public sealed abstract class IriReferenceParserException extends IllegalArgumentException
        permits IriSyntaxException, IriConstraintException {

    IriReferenceParserException(String message) {
        super(message);
    }
}
