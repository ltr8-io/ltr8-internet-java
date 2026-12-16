package io.ltr8.internet;

/**
 * A refusal of each format made by its {@code of} from a function of the text's syntax alone, for a read the test
 * knows refuses nothing else: a length or a constraint it is handed fails the test.
 */
final class SyntaxRefusals {

    private SyntaxRefusals() {
    }

    private static AssertionError unexpected(Object refusal) {
        return new AssertionError("refused for " + refusal, null);
    }

    static <T> Inet4AddressRefusal<T> inet4(Inet4AddressRefusal.SyntaxFunction<T> syntax) {
        return Inet4AddressRefusal.of(syntax, (text, from, to, constraint, address) -> {
            throw unexpected(constraint);
        });
    }

    static <T> Inet6AddressRefusal<T> inet6(Inet6AddressRefusal.SyntaxFunction<T> syntax) {
        return Inet6AddressRefusal.of(syntax, (text, from, to, constraint, high, low) -> {
            throw unexpected(constraint);
        });
    }

    static <T> CidrInet4NetworkRefusal<T> cidr4(CidrInet4NetworkRefusal.SyntaxFunction<T> syntax) {
        return CidrInet4NetworkRefusal.of(syntax, (text, from, to, constraint, address, prefixLength) -> {
            throw unexpected(constraint);
        });
    }

    static <T> CidrInet6NetworkRefusal<T> cidr6(CidrInet6NetworkRefusal.SyntaxFunction<T> syntax) {
        return CidrInet6NetworkRefusal.of(syntax, (text, from, to, constraint, high, low, prefixLength) -> {
            throw unexpected(constraint);
        });
    }

    static <T> HostNameRefusal<T> hostName(HostRefusal<T> syntax) {
        return HostNameRefusal.of(syntax, (text, from, to, constraint) -> {
            throw unexpected(constraint);
        });
    }

    static <T> HostPortRefusal<T> hostPort(HostPortRefusal.SyntaxFunction<T> syntax) {
        return HostPortRefusal.of(syntax, (text, from, to, constraint) -> {
            throw unexpected(constraint);
        });
    }

    static <T> IriRefusal<T> iri(IriRefusal.SyntaxFunction<T> syntax) {
        return IriRefusal.of(syntax, (text, from, to, constraint, limit) -> {
            throw unexpected(constraint);
        }, (text, from, to, constraint, schemeEnd) -> {
            throw unexpected(constraint);
        });
    }

    static <T> MailboxRefusal<T> mailbox(MailboxRefusal.SyntaxFunction<T> syntax) {
        return MailboxRefusal.of(syntax, (text, from, to, constraint, limit) -> {
            throw unexpected(constraint);
        });
    }

    static <T> UriTemplateRefusal<T> template(UriTemplateRefusal.SyntaxFunction<T> syntax) {
        return UriTemplateRefusal.of(syntax, (text, from, to, constraint, limit) -> {
            throw unexpected(constraint);
        }, (text, from, to, constraint, level) -> {
            throw unexpected(constraint);
        });
    }
}
