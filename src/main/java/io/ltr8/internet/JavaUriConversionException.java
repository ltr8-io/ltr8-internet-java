package io.ltr8.internet;

import java.net.URISyntaxException;

/**
 * Thrown by {@link Iri#toJavaUri} when {@code java.net.URI}, which implements RFC 2396, cannot hold a reference that
 * RFC 3986 or RFC 3987 admits -- {@code https://} with its empty host, {@code a:} with its empty path, an IPvFuture
 * literal. The reference is valid: this is the target type's refusal, not an {@link IriSyntaxException}.
 * {@link #iri()} is the reference refused, and {@link #reason()} and {@link #index()} what {@code java.net.URI}
 * objected to and where; the message is for reading, and may change.
 *
 * <p>It has no cause. {@code java.net.URI}'s own exception holds the text whole, a userinfo's password included,
 * in its message and its input, so that a logged stack trace would show what the message masks (RFC 3986 §3.2.1).
 */
public final class JavaUriConversionException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    private final transient Iri iri;
    private final String reason;
    private final int index;

    JavaUriConversionException(Iri iri, URISyntaxException refused) {
        super(Userinfo.quote(iri.text(), 0, iri.text().length()) + " cannot be held by java.net.URI");
        this.iri = iri;
        this.reason = refused.getReason();
        this.index = refused.getIndex();
    }

    public Iri iri() {
        return iri;
    }

    /**
     * {@link URISyntaxException#getReason()}: what {@code java.net.URI} objected to, in the JDK's words, each a fixed
     * phrase that holds none of the text.
     */
    public String reason() {
        return reason;
    }

    /**
     * {@link URISyntaxException#getIndex()}: where {@code java.net.URI} objected, or -1 where it said nowhere. It counts
     * into the text {@link Iri#toJavaUri} gave {@code java.net.URI}, which is longer than {@code iri().text()} where a
     * space-like {@code ucschar} was percent-encoded.
     */
    public int index() {
        return index;
    }
}
