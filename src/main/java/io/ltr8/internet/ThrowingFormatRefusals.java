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

    static final Inet4AddressFormat.ReadRefusal INET4_READ = new Inet4AddressFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, InternetAddressSyntaxException.Reason reason,
                int index) {
            return new InternetAddressSyntaxException(AddressFamily.IPV4, reason, index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to,
                InternetAddressConstraintException.Constraint constraint, int address) {
            return new InternetAddressConstraintException(constraint);
        }
    };

    static final Inet4AddressFormat.WriteRefusal INET4_WRITE = new Inet4AddressFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, InternetAddressSyntaxException.Reason reason, int index) {
            return new InternetAddressSyntaxException(AddressFamily.IPV4, reason, index);
        }

        @Override
        public RuntimeException constraint(InternetAddressConstraintException.Constraint constraint, int address) {
            return new InternetAddressConstraintException(constraint);
        }
    };

    static final Inet6AddressFormat.ReadRefusal INET6_READ = new Inet6AddressFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, InternetAddressSyntaxException.Reason reason,
                int index) {
            return new InternetAddressSyntaxException(AddressFamily.IPV6, reason, index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to,
                InternetAddressConstraintException.Constraint constraint, long high, long low) {
            return new InternetAddressConstraintException(constraint);
        }
    };

    static final Inet6AddressFormat.WriteRefusal INET6_WRITE = new Inet6AddressFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, InternetAddressSyntaxException.Reason reason, int index) {
            return new InternetAddressSyntaxException(AddressFamily.IPV6, reason, index);
        }

        @Override
        public RuntimeException constraint(InternetAddressConstraintException.Constraint constraint, long high,
                long low) {
            return new InternetAddressConstraintException(constraint);
        }
    };

    private ThrowingFormatRefusals() {
    }
}
