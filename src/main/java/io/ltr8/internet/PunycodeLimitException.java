package io.ltr8.internet;

/**
 * Thrown by {@link Idna#readPunycode} and {@link Idna#writePunycode} where Punycode passes a limit of this library's,
 * which no option moves: the text needs another reader or writer. {@link #limit()} names the limit, {@link #bound()}
 * its figure and {@link #index()} where the text passes it, each the same in every port of this library; the message
 * is for reading, and may change. It states the limit and its figure, and nothing of the text, so that a refusal is
 * safe to log.
 */
public final class PunycodeLimitException extends PunycodeParserException {

    /**
     * The limit the Punycode passed. A minor version may add a limit; a caller that matches every limit keeps a
     * default arm. A new kind of refusal is a change a caller sees too (see {@link PunycodeParserException}).
     */
    public enum Limit {

        /**
         * Punycode of more than 256 code points, read or written, where RFC 3492 sets no bound: decoding and encoding
         * take time that grows with the square of the text. Read, the text given is counted, a lone surrogate as one,
         * before any of it is read, and the index is 0. Written, the Punycode the text would give is counted, and a
         * text of more than 256 code points is refused before any of it is encoded, since each takes one or more; the
         * index is -1, since the text written is not the Punycode. The bound is 256.
         */
        TOO_LONG
    }

    private final Limit limit;
    private final long bound;
    private final int index;

    PunycodeLimitException(Limit limit, long bound, int index) {
        super(switch (limit) {
            case TOO_LONG -> (index < 0 ? "the text's Punycode would be more than " : "the Punycode is more than ")
                    + bound + " code points, the library's limit, which no option moves";
        });
        this.limit = limit;
        this.bound = bound;
        this.index = index;
    }

    /** The limit the Punycode passed. */
    public Limit limit() {
        return limit;
    }

    /** The figure the Punycode passed, as {@link Limit} gives each: 256 code points for {@link Limit#TOO_LONG}. */
    public long bound() {
        return bound;
    }

    /**
     * The index, from 0, the {@link Limit} names, or -1 where it names none: 0 of a text read, and -1 of a text
     * written.
     */
    public int index() {
        return index;
    }
}
