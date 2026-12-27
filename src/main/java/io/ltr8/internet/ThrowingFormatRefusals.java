package io.ltr8.internet;

/**
 * Each format's {@code throwing()} refusals: the one place a format's default exceptions are built, so that their
 * constructors stay out of the public surface. Each answers the library's exception with the reason, index and
 * constraint it is handed, worded from the format where the wording names an option, and holds nothing of the text or
 * the value; what a method is handed beside those, the text, a count or a figure, it ignores, but where the wording is
 * read again from the text, which it does not keep.
 */
final class ThrowingFormatRefusals {

    static final MacAddressFormat.ReadRefusal MAC_READ = (text, from, to, format, reason, index) ->
            new MacAddressSyntaxException(reason, index, format.width().octets);

    static final MacAddressFormat.WriteRefusal MAC_WRITE = new MacAddressFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, MacAddressFormat format, MacAddressSyntaxException.Reason reason,
                int index) {
            return new MacAddressSyntaxException(reason, index, format.width().octets);
        }

        @Override
        public RuntimeException unwritable(MacAddressFormat format, InternetTextException.Reason reason) {
            return new InternetTextException(reason);
        }
    };

    static final Inet4AddressFormat.ReadRefusal INET4_READ = new Inet4AddressFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, Inet4AddressFormat format,
                InternetAddressSyntaxException.Reason reason, int index) {
            return new InternetAddressSyntaxException(AddressFamily.IPV4, reason, index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, Inet4AddressFormat format,
                InternetAddressConstraintException.Constraint constraint) {
            return new InternetAddressConstraintException(constraint);
        }
    };

    static final Inet4AddressFormat.WriteRefusal INET4_WRITE = new Inet4AddressFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, Inet4AddressFormat format,
                InternetAddressSyntaxException.Reason reason, int index) {
            return new InternetAddressSyntaxException(AddressFamily.IPV4, reason, index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, Inet4AddressFormat format,
                InternetAddressConstraintException.Constraint constraint) {
            return new InternetAddressConstraintException(constraint);
        }
    };

    static final Inet6AddressFormat.ReadRefusal INET6_READ = new Inet6AddressFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, Inet6AddressFormat format,
                InternetAddressSyntaxException.Reason reason, int index) {
            return new InternetAddressSyntaxException(AddressFamily.IPV6, reason, index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, Inet6AddressFormat format,
                InternetAddressConstraintException.Constraint constraint) {
            return new InternetAddressConstraintException(constraint);
        }
    };

    static final Inet6AddressFormat.WriteRefusal INET6_WRITE = new Inet6AddressFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, Inet6AddressFormat format,
                InternetAddressSyntaxException.Reason reason, int index) {
            return new InternetAddressSyntaxException(AddressFamily.IPV6, reason, index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, Inet6AddressFormat format,
                InternetAddressConstraintException.Constraint constraint) {
            return new InternetAddressConstraintException(constraint);
        }

        @Override
        public RuntimeException unwritable(Inet6AddressFormat format, InternetTextException.Reason reason) {
            return new InternetTextException(reason);
        }
    };

    static final CidrInet4NetworkFormat.ReadRefusal CIDR4_READ = new CidrInet4NetworkFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                CidrSyntaxException.Reason reason, int index) {
            return new CidrSyntaxException(AddressFamily.IPV4, reason, index, text, from, to);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                CidrConstraintException.Constraint constraint) {
            return new CidrConstraintException(constraint);
        }

        @Override
        public RuntimeException hostBits(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                long prefixLength) {
            return new CidrConstraintException(CidrConstraintException.Constraint.ZERO_HOST_BITS);
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                CidrConstraintException.Constraint constraint, long prefixLength, long bound) {
            return new CidrConstraintException(constraint);
        }
    };

    static final CidrInet4NetworkFormat.WriteRefusal CIDR4_WRITE = new CidrInet4NetworkFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, CidrInet4NetworkFormat format,
                CidrSyntaxException.Reason reason, int index) {
            return new CidrSyntaxException(AddressFamily.IPV4, reason, index, text, 0, text.length());
        }

        @Override
        public RuntimeException constraint(CharSequence text, CidrInet4NetworkFormat format,
                CidrConstraintException.Constraint constraint) {
            return new CidrConstraintException(constraint);
        }

        @Override
        public RuntimeException hostBits(CharSequence text, CidrInet4NetworkFormat format, long prefixLength) {
            return new CidrConstraintException(CidrConstraintException.Constraint.ZERO_HOST_BITS);
        }

        @Override
        public RuntimeException bound(CharSequence text, CidrInet4NetworkFormat format,
                CidrConstraintException.Constraint constraint, long prefixLength, long bound) {
            return new CidrConstraintException(constraint);
        }

        @Override
        public RuntimeException unwritable(CidrInet4NetworkFormat format, InternetTextException.Reason reason) {
            return new InternetTextException(reason);
        }
    };

    static final CidrInet6NetworkFormat.ReadRefusal CIDR6_READ = new CidrInet6NetworkFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                CidrSyntaxException.Reason reason, int index) {
            return new CidrSyntaxException(AddressFamily.IPV6, reason, index, text, from, to);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                CidrConstraintException.Constraint constraint) {
            return new CidrConstraintException(constraint);
        }

        @Override
        public RuntimeException hostBits(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                long prefixLength) {
            return new CidrConstraintException(CidrConstraintException.Constraint.ZERO_HOST_BITS);
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                CidrConstraintException.Constraint constraint, long prefixLength, long bound) {
            return new CidrConstraintException(constraint);
        }
    };

    static final CidrInet6NetworkFormat.WriteRefusal CIDR6_WRITE = new CidrInet6NetworkFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, CidrInet6NetworkFormat format,
                CidrSyntaxException.Reason reason, int index) {
            return new CidrSyntaxException(AddressFamily.IPV6, reason, index, text, 0, text.length());
        }

        @Override
        public RuntimeException constraint(CharSequence text, CidrInet6NetworkFormat format,
                CidrConstraintException.Constraint constraint) {
            return new CidrConstraintException(constraint);
        }

        @Override
        public RuntimeException hostBits(CharSequence text, CidrInet6NetworkFormat format, long prefixLength) {
            return new CidrConstraintException(CidrConstraintException.Constraint.ZERO_HOST_BITS);
        }

        @Override
        public RuntimeException bound(CharSequence text, CidrInet6NetworkFormat format,
                CidrConstraintException.Constraint constraint, long prefixLength, long bound) {
            return new CidrConstraintException(constraint);
        }

        @Override
        public RuntimeException unwritable(CidrInet6NetworkFormat format, InternetTextException.Reason reason) {
            return new InternetTextException(reason);
        }
    };

    static final HostNameFormat.ReadRefusal HOST_NAME_READ = new HostNameFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, HostNameFormat format,
                HostSyntaxException.Reason reason, int index) {
            return HostSyntaxException.of(text, from, to, reason, index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, HostNameFormat format,
                HostNameConstraintException.Constraint constraint) {
            return new HostNameConstraintException(constraint);
        }
    };

    static final HostNameFormat.WriteRefusal HOST_NAME_WRITE = new HostNameFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, HostNameFormat format, HostSyntaxException.Reason reason,
                int index) {
            return HostSyntaxException.of(text, 0, text.length(), reason, index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, HostNameFormat format,
                HostNameConstraintException.Constraint constraint) {
            return new HostNameConstraintException(constraint);
        }
    };

    static final HostFormat.ReadRefusal HOST_READ = (text, from, to, format, reason, index) ->
            HostSyntaxException.of(text, from, to, reason, index);

    static final HostFormat.WriteRefusal HOST_WRITE = new HostFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, HostFormat format, HostSyntaxException.Reason reason,
                int index) {
            return HostSyntaxException.of(text, 0, text.length(), reason, index);
        }

        @Override
        public RuntimeException unwritable(HostFormat format, InternetTextException.Reason reason) {
            return new InternetTextException(reason);
        }
    };

    static final HostPortFormat.ReadRefusal HOST_PORT_READ = new HostPortFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, HostPortFormat format,
                HostPortSyntaxException.Reason reason, int index) {
            return HostPortSyntaxException.of(text, from, to, reason, index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, HostPortFormat format,
                HostPortConstraintException.Constraint constraint) {
            return new HostPortConstraintException(constraint);
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, HostPortFormat format,
                HostPortConstraintException.Constraint constraint, int port, int bound) {
            return new HostPortConstraintException(constraint);
        }
    };

    static final HostPortFormat.WriteRefusal HOST_PORT_WRITE = new HostPortFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, HostPortFormat format, HostPortSyntaxException.Reason reason,
                int index) {
            return HostPortSyntaxException.of(text, 0, text.length(), reason, index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, HostPortFormat format,
                HostPortConstraintException.Constraint constraint) {
            return new HostPortConstraintException(constraint);
        }

        @Override
        public RuntimeException bound(CharSequence text, HostPortFormat format,
                HostPortConstraintException.Constraint constraint, int port, int bound) {
            return new HostPortConstraintException(constraint);
        }

        @Override
        public RuntimeException unwritable(HostPortFormat format, InternetTextException.Reason reason) {
            return new InternetTextException(reason);
        }
    };

    static final MailboxFormat.ReadRefusal MAILBOX_READ = new MailboxFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, MailboxFormat format,
                MailboxSyntaxException.Reason reason, int index) {
            return new MailboxSyntaxException(reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, MailboxFormat format,
                MailboxConstraintException.Constraint constraint, long count, long bound) {
            return new MailboxConstraintException(constraint, LengthBound.narrow(bound));
        }
    };

    static final MailboxFormat.WriteRefusal MAILBOX_WRITE = new MailboxFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, MailboxFormat format, MailboxSyntaxException.Reason reason,
                int index) {
            return new MailboxSyntaxException(reason, index);
        }

        @Override
        public RuntimeException length(MailboxFormat format, MailboxConstraintException.Constraint constraint,
                long count, long bound) {
            return new MailboxConstraintException(constraint, LengthBound.narrow(bound));
        }
    };

    static final IriFormat.ReadRefusal IRI_READ = new IriFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, IriFormat format,
                IriSyntaxException.Reason reason, int index) {
            return IriSyntaxException.of(text, from, to, format.grammar(), reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, IriFormat format,
                IriConstraintException.Constraint constraint, long count, long bound) {
            return new IriConstraintException(constraint, LengthBound.narrow(bound));
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, IriFormat format,
                IriConstraintException.Constraint constraint, int schemeEnd) {
            return new IriConstraintException(constraint, schemeEnd >= 0);
        }
    };

    static final IriFormat.WriteRefusal IRI_WRITE = new IriFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, IriFormat format, IriSyntaxException.Reason reason,
                int index) {
            return IriSyntaxException.of(text, 0, text.length(), format.grammar(), reason, index);
        }

        @Override
        public RuntimeException length(IriFormat format, IriConstraintException.Constraint constraint, long count,
                long bound) {
            return new IriConstraintException(constraint, LengthBound.narrow(bound));
        }

        @Override
        public RuntimeException constraint(CharSequence text, IriFormat format,
                IriConstraintException.Constraint constraint, int schemeEnd) {
            return new IriConstraintException(constraint, schemeEnd >= 0);
        }
    };

    static final UriTemplateFormat.ReadRefusal TEMPLATE_READ = new UriTemplateFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, UriTemplateFormat format,
                UriTemplateSyntaxException.Reason reason, int index) {
            return new UriTemplateSyntaxException(reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, UriTemplateFormat format,
                UriTemplateConstraintException.Constraint constraint, long count, long bound) {
            return new UriTemplateConstraintException(constraint, LengthBound.narrow(bound));
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, UriTemplateFormat format,
                UriTemplateConstraintException.Constraint constraint, long level, long bound) {
            return new UriTemplateConstraintException(LengthBound.narrow(bound), LengthBound.narrow(level));
        }
    };

    static final UriTemplateFormat.WriteRefusal TEMPLATE_WRITE = new UriTemplateFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, UriTemplateFormat format,
                UriTemplateSyntaxException.Reason reason, int index) {
            return new UriTemplateSyntaxException(reason, index);
        }

        @Override
        public RuntimeException length(UriTemplateFormat format, UriTemplateConstraintException.Constraint constraint,
                long count, long bound) {
            return new UriTemplateConstraintException(constraint, LengthBound.narrow(bound));
        }

        @Override
        public RuntimeException bound(CharSequence text, UriTemplateFormat format,
                UriTemplateConstraintException.Constraint constraint, long level, long bound) {
            return new UriTemplateConstraintException(LengthBound.narrow(bound), LengthBound.narrow(level));
        }
    };

    private ThrowingFormatRefusals() {
    }
}
