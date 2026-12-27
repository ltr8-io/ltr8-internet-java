package io.ltr8.internet;

/**
 * Each format's write refusal answering one exception it holds, so that a refused write allocates nothing of its own
 * but what the library makes to hand the refusal: the text a write of a value would have appended, where the value has
 * one.
 */
final class HeldWriteRefusals {

    private HeldWriteRefusals() {
    }

    static EuiFormat.WriteRefusal mac(RuntimeException held) {
        return new EuiFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, EuiFormat format,
                    MacAddressSyntaxException.Reason reason, int index) {
                return held;
            }

            @Override
            public RuntimeException unwritable(EuiFormat format, InternetTextException.Reason reason) {
                return held;
            }
        };
    }

    static Ipv4AddressFormat.WriteRefusal inet4(RuntimeException held) {
        return new Ipv4AddressFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, Ipv4AddressFormat format,
                    InternetAddressSyntaxException.Reason reason, int index) {
                return held;
            }

            @Override
            public RuntimeException constraint(CharSequence text, Ipv4AddressFormat format,
                    InternetAddressConstraintException.Constraint constraint) {
                return held;
            }
        };
    }

    static Ipv6AddressFormat.WriteRefusal inet6(RuntimeException held) {
        return new Ipv6AddressFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, Ipv6AddressFormat format,
                    InternetAddressSyntaxException.Reason reason, int index) {
                return held;
            }

            @Override
            public RuntimeException constraint(CharSequence text, Ipv6AddressFormat format,
                    InternetAddressConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException unwritable(Ipv6AddressFormat format, InternetTextException.Reason reason) {
                return held;
            }
        };
    }

    static Ipv4NetworkFormat.WriteRefusal cidr4(RuntimeException held) {
        return new Ipv4NetworkFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, Ipv4NetworkFormat format,
                    CidrSyntaxException.Reason reason, int index) {
                return held;
            }

            @Override
            public RuntimeException constraint(CharSequence text, Ipv4NetworkFormat format,
                    CidrConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException hostBits(CharSequence text, Ipv4NetworkFormat format, long prefixLength) {
                return held;
            }

            @Override
            public RuntimeException bound(CharSequence text, Ipv4NetworkFormat format,
                    CidrConstraintException.Constraint constraint, long prefixLength, long bound) {
                return held;
            }

            @Override
            public RuntimeException unwritable(Ipv4NetworkFormat format, InternetTextException.Reason reason) {
                return held;
            }
        };
    }

    static Ipv6NetworkFormat.WriteRefusal cidr6(RuntimeException held) {
        return new Ipv6NetworkFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, Ipv6NetworkFormat format,
                    CidrSyntaxException.Reason reason, int index) {
                return held;
            }

            @Override
            public RuntimeException constraint(CharSequence text, Ipv6NetworkFormat format,
                    CidrConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException hostBits(CharSequence text, Ipv6NetworkFormat format, long prefixLength) {
                return held;
            }

            @Override
            public RuntimeException bound(CharSequence text, Ipv6NetworkFormat format,
                    CidrConstraintException.Constraint constraint, long prefixLength, long bound) {
                return held;
            }

            @Override
            public RuntimeException unwritable(Ipv6NetworkFormat format, InternetTextException.Reason reason) {
                return held;
            }
        };
    }

    static HostNameFormat.WriteRefusal hostName(RuntimeException held) {
        return new HostNameFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, HostNameFormat format, HostSyntaxException.Reason reason,
                    int index) {
                return held;
            }

            @Override
            public RuntimeException constraint(CharSequence text, HostNameFormat format,
                    HostNameConstraintException.Constraint constraint) {
                return held;
            }
        };
    }

    static HostFormat.WriteRefusal host(RuntimeException held) {
        return new HostFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, HostFormat format, HostSyntaxException.Reason reason,
                    int index) {
                return held;
            }

            @Override
            public RuntimeException unwritable(HostFormat format, InternetTextException.Reason reason) {
                return held;
            }
        };
    }

    static HostPortFormat.WriteRefusal hostPort(RuntimeException held) {
        return new HostPortFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, HostPortFormat format,
                    HostPortSyntaxException.Reason reason, int index) {
                return held;
            }

            @Override
            public RuntimeException constraint(CharSequence text, HostPortFormat format,
                    HostPortConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException bound(CharSequence text, HostPortFormat format,
                    HostPortConstraintException.Constraint constraint, int port, int bound) {
                return held;
            }

            @Override
            public RuntimeException unwritable(HostPortFormat format, InternetTextException.Reason reason) {
                return held;
            }
        };
    }

    static MailboxFormat.WriteRefusal mailbox(RuntimeException held) {
        return new MailboxFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, MailboxFormat format,
                    MailboxSyntaxException.Reason reason, int index) {
                return held;
            }

            @Override
            public RuntimeException length(MailboxFormat format, MailboxConstraintException.Constraint constraint,
                    long count, long bound) {
                return held;
            }
        };
    }

    static IriFormat.WriteRefusal iri(RuntimeException held) {
        return new IriFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, IriFormat format, IriSyntaxException.Reason reason,
                    int index) {
                return held;
            }

            @Override
            public RuntimeException length(IriFormat format, IriConstraintException.Constraint constraint, long count,
                    long bound) {
                return held;
            }

            @Override
            public RuntimeException constraint(CharSequence text, IriFormat format,
                    IriConstraintException.Constraint constraint, int schemeEnd) {
                return held;
            }
        };
    }

    static UriTemplateFormat.WriteRefusal template(RuntimeException held) {
        return new UriTemplateFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, UriTemplateFormat format,
                    UriTemplateSyntaxException.Reason reason, int index) {
                return held;
            }

            @Override
            public RuntimeException length(UriTemplateFormat format,
                    UriTemplateConstraintException.Constraint constraint, long count, long bound) {
                return held;
            }

            @Override
            public RuntimeException bound(CharSequence text, UriTemplateFormat format,
                    UriTemplateConstraintException.Constraint constraint, long level, long bound) {
                return held;
            }
        };
    }
}
