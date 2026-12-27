package io.ltr8.internet;

/**
 * The refusals of {@link CidrInet4Network#parse(CharSequence)} and {@link CidrInet6Network#parse(CharSequence)}, the
 * reads outside a format that an engine refuses for: one per family, since a refusal's arguments do not name the
 * family its message does.
 *
 * <p>An engine's internal type, which no caller sees: a format's {@code throwing()} answers from
 * {@link ThrowingFormatRefusals}.
 */
final class ThrowingRefusal {

    static final CidrInet4NetworkRefusal<Object> CIDR4 = new CidrInet4NetworkRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, CidrSyntaxException.Reason reason, int index) {
            throw new CidrSyntaxException(AddressFamily.IPV4, reason, index, text, from, to);
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, CidrConstraintException.Constraint constraint,
                int address, int prefixLength) {
            throw new CidrConstraintException(constraint);
        }
    };

    static final CidrInet6NetworkRefusal<Object> CIDR6 = new CidrInet6NetworkRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, CidrSyntaxException.Reason reason, int index) {
            throw new CidrSyntaxException(AddressFamily.IPV6, reason, index, text, from, to);
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, CidrConstraintException.Constraint constraint,
                long high, long low, int prefixLength) {
            throw new CidrConstraintException(constraint);
        }
    };

    private ThrowingRefusal() {
    }
}
