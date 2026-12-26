package io.ltr8.internet;

import java.net.Inet4Address;
import java.net.Inet6Address;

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
        public RuntimeException constraint(Inet4Address address, InternetAddressConstraintException.Constraint constraint) {
            return new InternetAddressConstraintException(constraint);
        }

        @Override
        public RuntimeException constraint(long address, InternetAddressConstraintException.Constraint constraint) {
            return new InternetAddressConstraintException(constraint);
        }

        @Override
        public RuntimeException constraint(CharSequence text, InternetAddressConstraintException.Constraint constraint) {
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
        public RuntimeException constraint(Inet6Address address, InternetAddressConstraintException.Constraint constraint) {
            return new InternetAddressConstraintException(constraint);
        }

        @Override
        public RuntimeException constraint(long high, long low, InternetAddressConstraintException.Constraint constraint) {
            return new InternetAddressConstraintException(constraint);
        }

        @Override
        public RuntimeException constraint(CharSequence text, InternetAddressConstraintException.Constraint constraint) {
            return new InternetAddressConstraintException(constraint);
        }
    };

    static final CidrInet4NetworkFormat.ReadRefusal CIDR4_READ = new CidrInet4NetworkFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, CidrSyntaxException.Reason reason,
                int index) {
            return new CidrSyntaxException(AddressFamily.IPV4, reason, index, text, from, to);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to,
                CidrConstraintException.Constraint constraint, int address, int prefixLength) {
            return new CidrConstraintException(constraint);
        }
    };

    static final CidrInet4NetworkFormat.WriteRefusal CIDR4_WRITE = new CidrInet4NetworkFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, CidrSyntaxException.Reason reason, int index) {
            return new CidrSyntaxException(AddressFamily.IPV4, reason, index, text, 0, text.length());
        }

        @Override
        public RuntimeException constraint(CidrInet4Network network, CidrConstraintException.Constraint constraint) {
            return new CidrConstraintException(constraint);
        }

        @Override
        public RuntimeException constraint(long address, long prefixLength, CidrConstraintException.Constraint constraint) {
            return new CidrConstraintException(constraint);
        }

        @Override
        public RuntimeException constraint(CharSequence text, CidrConstraintException.Constraint constraint) {
            return new CidrConstraintException(constraint);
        }
    };

    static final CidrInet6NetworkFormat.ReadRefusal CIDR6_READ = new CidrInet6NetworkFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, CidrSyntaxException.Reason reason,
                int index) {
            return new CidrSyntaxException(AddressFamily.IPV6, reason, index, text, from, to);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to,
                CidrConstraintException.Constraint constraint, long high, long low, int prefixLength) {
            return new CidrConstraintException(constraint);
        }
    };

    static final CidrInet6NetworkFormat.WriteRefusal CIDR6_WRITE = new CidrInet6NetworkFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, CidrSyntaxException.Reason reason, int index) {
            return new CidrSyntaxException(AddressFamily.IPV6, reason, index, text, 0, text.length());
        }

        @Override
        public RuntimeException constraint(CidrInet6Network network, CidrConstraintException.Constraint constraint) {
            return new CidrConstraintException(constraint);
        }

        @Override
        public RuntimeException constraint(long high, long low, long prefixLength,
                CidrConstraintException.Constraint constraint) {
            return new CidrConstraintException(constraint);
        }

        @Override
        public RuntimeException constraint(CharSequence text, CidrConstraintException.Constraint constraint) {
            return new CidrConstraintException(constraint);
        }
    };

    static final HostNameFormat.ReadRefusal HOST_NAME_READ = new HostNameFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, HostSyntaxException.Reason reason,
                int index) {
            return HostSyntaxException.of(text, from, to, reason, index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to,
                HostNameConstraintException.Constraint constraint) {
            return new HostNameConstraintException(constraint);
        }
    };

    static final HostNameFormat.WriteRefusal HOST_NAME_WRITE = new HostNameFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, HostSyntaxException.Reason reason, int index) {
            return HostSyntaxException.of(text, 0, text.length(), reason, index);
        }

        @Override
        public RuntimeException constraint(HostName name, HostNameConstraintException.Constraint constraint) {
            return new HostNameConstraintException(constraint);
        }

        @Override
        public RuntimeException constraint(CharSequence text, HostNameConstraintException.Constraint constraint) {
            return new HostNameConstraintException(constraint);
        }
    };

    static final HostFormat.ReadRefusal HOST_READ = HostSyntaxException::of;

    static final HostFormat.WriteRefusal HOST_WRITE = (text, reason, index) -> HostSyntaxException.of(text, 0,
            text.length(), reason, index);

    static final HostPortFormat.ReadRefusal HOST_PORT_READ = new HostPortFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, HostPortSyntaxException.Reason reason,
                int index) {
            return HostPortSyntaxException.of(text, from, to, reason, index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to,
                HostPortConstraintException.Constraint constraint) {
            return new HostPortConstraintException(constraint);
        }
    };

    static final HostPortFormat.WriteRefusal HOST_PORT_WRITE = new HostPortFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, HostPortSyntaxException.Reason reason, int index) {
            return HostPortSyntaxException.of(text, 0, text.length(), reason, index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, HostPortConstraintException.Constraint constraint) {
            return new HostPortConstraintException(constraint);
        }

        @Override
        public RuntimeException constraint(HostPort hostPort, HostPortConstraintException.Constraint constraint) {
            return new HostPortConstraintException(constraint);
        }

        @Override
        public RuntimeException constraint(long address, long port, HostPortConstraintException.Constraint constraint) {
            return new HostPortConstraintException(constraint);
        }

        @Override
        public RuntimeException constraint(long high, long low, long port,
                HostPortConstraintException.Constraint constraint) {
            return new HostPortConstraintException(constraint);
        }
    };

    static final MailboxFormat.ReadRefusal MAILBOX_READ = new MailboxFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, MailboxSyntaxException.Reason reason,
                int index) {
            return new MailboxSyntaxException(reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to,
                MailboxConstraintException.Constraint constraint, int bound) {
            return new MailboxConstraintException(constraint, bound);
        }
    };

    static final MailboxFormat.WriteRefusal MAILBOX_WRITE = new MailboxFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, MailboxSyntaxException.Reason reason, int index) {
            return new MailboxSyntaxException(reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, MailboxConstraintException.Constraint constraint,
                int bound) {
            return new MailboxConstraintException(constraint, bound);
        }
    };

    private static final IriFormat.ReadRefusal URI_READ = iriReadOf(Iri.Grammar.URI);
    private static final IriFormat.ReadRefusal IRI_READ = iriReadOf(Iri.Grammar.IRI);
    private static final IriFormat.WriteRefusal URI_WRITE = iriWriteOf(Iri.Grammar.URI);
    private static final IriFormat.WriteRefusal IRI_WRITE = iriWriteOf(Iri.Grammar.IRI);

    static IriFormat.ReadRefusal iriRead(Iri.Grammar grammar) {
        return grammar == Iri.Grammar.IRI ? IRI_READ : URI_READ;
    }

    static IriFormat.WriteRefusal iriWrite(Iri.Grammar grammar) {
        return grammar == Iri.Grammar.IRI ? IRI_WRITE : URI_WRITE;
    }

    private static IriFormat.ReadRefusal iriReadOf(Iri.Grammar grammar) {
        return new IriFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, IriSyntaxException.Reason reason,
                    int index) {
                return IriSyntaxException.of(text, from, to, grammar, reason, index);
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to,
                    IriConstraintException.Constraint constraint, int bound) {
                return new IriConstraintException(constraint, bound);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to,
                    IriConstraintException.Constraint constraint, int schemeEnd) {
                return new IriConstraintException(constraint, schemeEnd >= 0);
            }
        };
    }

    private static IriFormat.WriteRefusal iriWriteOf(Iri.Grammar grammar) {
        return new IriFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, IriSyntaxException.Reason reason, int index) {
                return IriSyntaxException.of(text, 0, text.length(), grammar, reason, index);
            }

            @Override
            public RuntimeException length(CharSequence text, IriConstraintException.Constraint constraint,
                    int bound) {
                return new IriConstraintException(constraint, bound);
            }

            @Override
            public RuntimeException constraint(CharSequence text, IriConstraintException.Constraint constraint,
                    int schemeEnd) {
                return new IriConstraintException(constraint, schemeEnd >= 0);
            }
        };
    }

    /** The template's refusals by the maximum level, which the message names: index 0 is unused. */
    private static final UriTemplateFormat.ReadRefusal[] TEMPLATE_READ = new UriTemplateFormat.ReadRefusal[5];
    private static final UriTemplateFormat.WriteRefusal[] TEMPLATE_WRITE = new UriTemplateFormat.WriteRefusal[5];

    static {
        for (int level = 1; level <= 4; level++) {
            TEMPLATE_READ[level] = templateReadOf(level);
            TEMPLATE_WRITE[level] = templateWriteOf(level);
        }
    }

    /** As the parser's refusal of {@code maxLevel}; a level outside 1 to 4 is refused where the format is built. */
    static UriTemplateFormat.ReadRefusal templateRead(int maxLevel) {
        return maxLevel >= 1 && maxLevel <= 4 ? TEMPLATE_READ[maxLevel] : templateReadOf(maxLevel);
    }

    static UriTemplateFormat.WriteRefusal templateWrite(int maxLevel) {
        return maxLevel >= 1 && maxLevel <= 4 ? TEMPLATE_WRITE[maxLevel] : templateWriteOf(maxLevel);
    }

    private static UriTemplateFormat.ReadRefusal templateReadOf(int maxLevel) {
        return new UriTemplateFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to,
                    UriTemplateSyntaxException.Reason reason, int index) {
                return new UriTemplateSyntaxException(reason, index);
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to,
                    UriTemplateConstraintException.Constraint constraint, int bound) {
                return new UriTemplateConstraintException(constraint, bound);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to,
                    UriTemplateConstraintException.Constraint constraint, int level) {
                return new UriTemplateConstraintException(maxLevel, level);
            }
        };
    }

    private static UriTemplateFormat.WriteRefusal templateWriteOf(int maxLevel) {
        return new UriTemplateFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, UriTemplateSyntaxException.Reason reason, int index) {
                return new UriTemplateSyntaxException(reason, index);
            }

            @Override
            public RuntimeException length(CharSequence text, UriTemplateConstraintException.Constraint constraint,
                    int bound) {
                return new UriTemplateConstraintException(constraint, bound);
            }

            @Override
            public RuntimeException constraint(CharSequence text,
                    UriTemplateConstraintException.Constraint constraint, int level) {
                return new UriTemplateConstraintException(maxLevel, level);
            }
        };
    }

    private ThrowingFormatRefusals() {
    }
}
