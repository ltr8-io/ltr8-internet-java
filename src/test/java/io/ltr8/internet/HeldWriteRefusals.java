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
            public RuntimeException syntax(CharSequence text, Inet4AddressFormat format,
                    InternetAddressSyntaxException.Reason reason, int index) {
                return held;
            }

            @Override
            public RuntimeException constraint(Inet4Address address, Inet4AddressFormat format,
                    InternetAddressConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException constraint(long address, Inet4AddressFormat format,
                    InternetAddressConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException constraint(CharSequence text, Inet4AddressFormat format,
                    InternetAddressConstraintException.Constraint constraint) {
                return held;
            }
        };
    }

    static Inet6AddressFormat.WriteRefusal inet6(RuntimeException held) {
        return new Inet6AddressFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, Inet6AddressFormat format,
                    InternetAddressSyntaxException.Reason reason, int index) {
                return held;
            }

            @Override
            public RuntimeException constraint(Inet6Address address, Inet6AddressFormat format,
                    InternetAddressConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException constraint(long high, long low, Inet6AddressFormat format,
                    InternetAddressConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException constraint(CharSequence text, Inet6AddressFormat format,
                    InternetAddressConstraintException.Constraint constraint) {
                return held;
            }
        };
    }

    static CidrInet4NetworkFormat.WriteRefusal cidr4(RuntimeException held) {
        return new CidrInet4NetworkFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, CidrInet4NetworkFormat format,
                    CidrSyntaxException.Reason reason, int index) {
                return held;
            }

            @Override
            public RuntimeException constraint(CidrInet4Network network, CidrInet4NetworkFormat format,
                    CidrConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException constraint(long address, long prefixLength, CidrInet4NetworkFormat format,
                    CidrConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException constraint(CharSequence text, CidrInet4NetworkFormat format,
                    CidrConstraintException.Constraint constraint) {
                return held;
            }
        };
    }

    static CidrInet6NetworkFormat.WriteRefusal cidr6(RuntimeException held) {
        return new CidrInet6NetworkFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, CidrInet6NetworkFormat format,
                    CidrSyntaxException.Reason reason, int index) {
                return held;
            }

            @Override
            public RuntimeException constraint(CidrInet6Network network, CidrInet6NetworkFormat format,
                    CidrConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException constraint(long high, long low, long prefixLength, CidrInet6NetworkFormat format,
                    CidrConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException constraint(CharSequence text, CidrInet6NetworkFormat format,
                    CidrConstraintException.Constraint constraint) {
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
            public RuntimeException constraint(HostName name, HostNameFormat format,
                    HostNameConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException constraint(CharSequence text, HostNameFormat format,
                    HostNameConstraintException.Constraint constraint) {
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
            public RuntimeException constraint(HostPort hostPort, HostPortFormat format,
                    HostPortConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException constraint(long address, long port, HostPortFormat format,
                    HostPortConstraintException.Constraint constraint) {
                return held;
            }

            @Override
            public RuntimeException constraint(long high, long low, long port, HostPortFormat format,
                    HostPortConstraintException.Constraint constraint) {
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
            public RuntimeException length(CharSequence text, MailboxFormat format,
                    MailboxConstraintException.Constraint constraint, long bound) {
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
            public RuntimeException length(CharSequence text, IriFormat format,
                    IriConstraintException.Constraint constraint, long bound) {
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
            public RuntimeException length(CharSequence text, UriTemplateFormat format,
                    UriTemplateConstraintException.Constraint constraint, long bound) {
                return held;
            }

            @Override
            public RuntimeException constraint(CharSequence text, UriTemplateFormat format,
                    UriTemplateConstraintException.Constraint constraint, long level) {
                return held;
            }
        };
    }
}
