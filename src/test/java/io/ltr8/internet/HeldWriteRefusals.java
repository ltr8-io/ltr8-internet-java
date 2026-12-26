package io.ltr8.internet;

import java.net.Inet4Address;
import java.net.Inet6Address;

/** Each format's write refusal answering one exception it holds, so that a refused write allocates nothing of its own. */
final class HeldWriteRefusals {

    private HeldWriteRefusals() {
    }

    static Inet4AddressFormat.WriteRefusal inet4(RuntimeException held) {
        return new Inet4AddressFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, InternetAddressSyntaxException.Reason reason, int index) {
                return held;
            }

            @Override
            public RuntimeException constraint(Inet4Address address,
                    InternetAddressConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException constraint(long address, InternetAddressConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException constraint(CharSequence text,
                    InternetAddressConstraintException.Constraint constraint) {
                return held;
            }
        };
    }

    static Inet6AddressFormat.WriteRefusal inet6(RuntimeException held) {
        return new Inet6AddressFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, InternetAddressSyntaxException.Reason reason, int index) {
                return held;
            }

            @Override
            public RuntimeException constraint(Inet6Address address,
                    InternetAddressConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException constraint(long high, long low,
                    InternetAddressConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException constraint(CharSequence text,
                    InternetAddressConstraintException.Constraint constraint) {
                return held;
            }
        };
    }

    static CidrInet4NetworkFormat.WriteRefusal cidr4(RuntimeException held) {
        return new CidrInet4NetworkFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, CidrSyntaxException.Reason reason, int index) {
                return held;
            }

            @Override
            public RuntimeException constraint(CidrInet4Network network, CidrConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException constraint(long address, long prefixLength,
                    CidrConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException constraint(CharSequence text, CidrConstraintException.Constraint constraint) {
                return held;
            }
        };
    }

    static CidrInet6NetworkFormat.WriteRefusal cidr6(RuntimeException held) {
        return new CidrInet6NetworkFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, CidrSyntaxException.Reason reason, int index) {
                return held;
            }

            @Override
            public RuntimeException constraint(CidrInet6Network network, CidrConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException constraint(long high, long low, long prefixLength,
                    CidrConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException constraint(CharSequence text, CidrConstraintException.Constraint constraint) {
                return held;
            }
        };
    }

    static HostNameFormat.WriteRefusal hostName(RuntimeException held) {
        return new HostNameFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, HostSyntaxException.Reason reason, int index) {
                return held;
            }

            @Override
            public RuntimeException constraint(HostName name, HostNameConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException constraint(CharSequence text, HostNameConstraintException.Constraint constraint) {
                return held;
            }
        };
    }

    static HostPortFormat.WriteRefusal hostPort(RuntimeException held) {
        return new HostPortFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, HostPortSyntaxException.Reason reason, int index) {
                return held;
            }

            @Override
            public RuntimeException constraint(CharSequence text, HostPortConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException constraint(HostPort hostPort, HostPortConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException constraint(long address, long port,
                    HostPortConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException constraint(long high, long low, long port,
                    HostPortConstraintException.Constraint constraint) {
                return held;
            }
        };
    }

    static MailboxFormat.WriteRefusal mailbox(RuntimeException held) {
        return new MailboxFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, MailboxSyntaxException.Reason reason, int index) {
                return held;
            }

            @Override
            public RuntimeException length(CharSequence text, MailboxConstraintException.Constraint constraint,
                    int bound) {
                return held;
            }
        };
    }

    static IriFormat.WriteRefusal iri(RuntimeException held) {
        return new IriFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, IriSyntaxException.Reason reason, int index) {
                return held;
            }

            @Override
            public RuntimeException length(CharSequence text, IriConstraintException.Constraint constraint,
                    int bound) {
                return held;
            }

            @Override
            public RuntimeException constraint(CharSequence text, IriConstraintException.Constraint constraint,
                    int schemeEnd) {
                return held;
            }
        };
    }

    static UriTemplateFormat.WriteRefusal template(RuntimeException held) {
        return new UriTemplateFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, UriTemplateSyntaxException.Reason reason, int index) {
                return held;
            }

            @Override
            public RuntimeException length(CharSequence text, UriTemplateConstraintException.Constraint constraint,
                    int bound) {
                return held;
            }

            @Override
            public RuntimeException constraint(CharSequence text,
                    UriTemplateConstraintException.Constraint constraint, int level) {
                return held;
            }
        };
    }
}
