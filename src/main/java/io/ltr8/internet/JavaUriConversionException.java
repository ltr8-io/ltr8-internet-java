package io.ltr8.internet;

import java.net.URISyntaxException;

/**
 * Thrown by {@link Iri#toJavaUri} when {@code java.net.URI}, which implements RFC 2396, cannot hold a reference that
 * RFC 3986 or RFC 3987 admits -- {@code https://} with its empty host, {@code a:} with its empty path, an IPvFuture
 * literal. The reference is valid: this is the target type's refusal, not an {@link IriSyntaxException}.
 * {@link #reason()} and {@link #index()} are what {@code java.net.URI} objected to and where; the message is for
 * reading, and may change.
 *
 * <p>It has no cause: {@code java.net.URI}'s own exception holds the text whole, in its message and its input.
 */
public final class JavaUriConversionException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    private final String reason;
    private final int index;

    JavaUriConversionException(URISyntaxException refused) {
        super("java.net.URI cannot hold the reference: " + refused.getReason()
                + (refused.getIndex() < 0 ? "" : " at index " + refused.getIndex()));
        this.reason = refused.getReason();
        this.index = refused.getIndex();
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
     * into the text {@link Iri#toJavaUri} gave {@code java.net.URI}, which is longer than the reference's text where a
     * space-like {@code ucschar} was percent-encoded.
     */
    public int index() {
        return index;
    }
}
