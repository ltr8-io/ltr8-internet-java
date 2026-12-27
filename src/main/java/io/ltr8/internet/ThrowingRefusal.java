package io.ltr8.internet;

import io.ltr8.internet.InternetAddressConstraintException.Constraint;
import io.ltr8.internet.InternetAddressSyntaxException.Reason;

/**
 * Each format's {@code throwing()}: the one place the library's exceptions are built from a refusal, so that their
 * constructors stay out of the public surface and a caller wanting them passes this refusal. One per family, since a
 * refusal's arguments do not name the family its message does.
 */
final class ThrowingRefusal {

    static final Inet4AddressRefusal<Object> INET4 = new Inet4AddressRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
            throw new InternetAddressSyntaxException(AddressFamily.IPV4, reason, index);
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, Constraint constraint, int address) {
            throw new InternetAddressConstraintException(constraint);
        }
    };

    static final Inet6AddressRefusal<Object> INET6 = new Inet6AddressRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
            throw new InternetAddressSyntaxException(AddressFamily.IPV6, reason, index);
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, Constraint constraint, long high, long low) {
            throw new InternetAddressConstraintException(constraint);
        }
    };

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

    static final MacAddressRefusal<Object> MAC = (text, from, to, bits, reason, index) -> {
        throw new MacAddressSyntaxException(reason, index, bits / 8);
    };

    /** Serves {@link Host} too, whose refusals are a host name's and three of its own, all worded by the reason. */
    static final HostNameRefusal<Object> HOST_NAME = new HostNameRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, HostSyntaxException.Reason reason, int index) {
            throw HostSyntaxException.of(text, from, to, reason, index);
        }

        @Override
        public Object constraint(CharSequence text, int from, int to,
                HostNameConstraintException.Constraint constraint) {
            throw new HostNameConstraintException(constraint);
        }
    };

    static final IriRefusal<Object> URI = iri(Iri.Grammar.URI);
    static final IriRefusal<Object> IRI = iri(Iri.Grammar.IRI);

    private static IriRefusal<Object> iri(Iri.Grammar grammar) {
        return new IriRefusal<>() {
            @Override
            public Object syntax(CharSequence text, int from, int to, IriSyntaxException.Reason reason, int index) {
                throw IriSyntaxException.of(text, from, to, grammar, reason, index);
            }

            @Override
            public Object length(CharSequence text, int from, int to, IriConstraintException.Constraint constraint,
                    int bound) {
                throw new IriConstraintException(constraint, bound);
            }

            @Override
            public Object constraint(CharSequence text, int from, int to, IriConstraintException.Constraint constraint,
                    int schemeEnd) {
                throw new IriConstraintException(constraint, schemeEnd >= 0);
            }
        };
    }

    static final MailboxRefusal<Object> MAILBOX = new MailboxRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, MailboxSyntaxException.Reason reason, int index) {
            throw new MailboxSyntaxException(reason, index);
        }

        @Override
        public Object length(CharSequence text, int from, int to, MailboxConstraintException.Constraint constraint,
                int bound) {
            throw new MailboxConstraintException(constraint, bound);
        }
    };

    static final HostPortRefusal<Object> HOST_PORT = new HostPortRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, HostPortSyntaxException.Reason reason, int index) {
            throw HostPortSyntaxException.of(text, from, to, reason, index);
        }

        @Override
        public Object constraint(CharSequence text, int from, int to,
                HostPortConstraintException.Constraint constraint, int port) {
            throw new HostPortConstraintException(constraint);
        }
    };

    static final UriTemplateRefusal<Object> TEMPLATE = template(4);

    /**
     * The template's refusal of a parser of {@code maxLevel}, which its message names: a {@link UriTemplateParser} given
     * {@link #TEMPLATE} refuses with this one in its place, since a refusal's arguments name the template's level and
     * not the parser's.
     */
    static UriTemplateRefusal<Object> template(int maxLevel) {
        return new UriTemplateRefusal<>() {
            @Override
            public Object syntax(CharSequence text, int from, int to, UriTemplateSyntaxException.Reason reason,
                    int index) {
                throw new UriTemplateSyntaxException(reason, index);
            }

            @Override
            public Object length(CharSequence text, int from, int to,
                    UriTemplateConstraintException.Constraint constraint, int bound) {
                throw new UriTemplateConstraintException(constraint, bound);
            }

            @Override
            public Object constraint(CharSequence text, int from, int to,
                    UriTemplateConstraintException.Constraint constraint, int level) {
                throw new UriTemplateConstraintException(maxLevel, level);
            }
        };
    }

    private ThrowingRefusal() {
    }
}
