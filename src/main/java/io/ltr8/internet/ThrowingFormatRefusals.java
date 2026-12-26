package io.ltr8.internet;

/**
 * Each format's {@code throwing()} refusals: the one place a format's default exceptions are built, so that their
 * constructors stay out of the public surface. Each answers the exception a parser's {@code throwing()} refusal throws,
 * with the same reason, index, constraint and message, and holds nothing of the text.
 */
final class ThrowingFormatRefusals {

    static final MacAddressFormat.ReadRefusal MAC_READ = (text, from, to, bits, reason, index) ->
            new MacAddressSyntaxException(reason, index, bits / 8);

    static final MacAddressFormat.WriteRefusal MAC_WRITE = (text, bits, reason, index) ->
            new MacAddressSyntaxException(reason, index, bits / 8);

    private ThrowingFormatRefusals() {
    }
}
