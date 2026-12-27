package io.ltr8.internet;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every index a refusal is handed is into the text as it was given, counted from its start and not from {@code from}:
 * a refused text read whole and read as the range {@code [k, k + n)} of the same text, with {@code k} characters or
 * octets before and after it, hands the same reason and an index {@code k} greater. A write of a {@code String} hands
 * the index the whole read hands, and a write of a value an index into the value's own text. An index of -1, which a
 * mailbox's refusal and a reference's {@code schemeEnd} may be, stays -1.
 */
final class RefusalIndexTest {

    /** What a refusal was handed: its kind, the reason or constraint, an index, -2 where it has none, and the rest. */
    private record Seen(String kind, Object why, long index, Object figure) {

        Seen shifted(int k) {
            return index < 0 ? this : new Seen(kind, why, index + k, figure);
        }
    }

    /** What a recording refusal throws: it carries what it was handed, and no stack. */
    private static final class Refused extends RuntimeException {

        final transient Seen seen;

        Refused(Object format, Object expected, String kind, Object why, long index, Object figure) {
            super(null, null, false, false);
            if (format != expected) {
                throw new AssertionError("a refusal was handed another format than the one that refused");
            }
            this.seen = new Seen(kind, why, index, figure);
        }
    }

    private static final long NONE = -2;

    /** One format, read and written through refusals that record what they are handed. */
    private interface Reader {

        void read(CharSequence text, int from, int to);

        /** False where the format has no read of octets. */
        boolean readBytes(byte[] text, int from, int to);

        void write(String text);
    }

    private static Seen seen(Runnable call) {
        try {
            call.run();
            return null;
        } catch (Refused refused) {
            return refused.seen;
        }
    }

    private static final String[] CHAR_FILLERS = {"@", "%%%", "\uD83D\uDE00"};
    private static final String[] OCTET_FILLERS = {"@", "\u00E9", "\u20AC", "\uD83D\uDE00", "%%%"};

    private final List<String> faults = new ArrayList<>();
    private int compared;

    /**
     * Reads {@code text} whole and ranged, by characters and by octets, and writes it, holding every difference; true
     * where the whole read refused.
     */
    private boolean judge(String what, Reader reader, String text, byte[] octets) {
        boolean refused = false;
        if (text != null) {
            Seen whole = seen(() -> reader.read(text, 0, text.length()));
            if (whole != null) {
                refused = true;
                compared++;
                for (String filler : CHAR_FILLERS) {
                    String around = filler + text + filler;
                    int k = filler.length();
                    Seen ranged = seen(() -> reader.read(around, k, k + text.length()));
                    if (!whole.shifted(k).equals(ranged)) {
                        faults.add(what + " read from " + k + ": " + ranged + ", whole: " + whole);
                    }
                }
                Seen written = seen(() -> reader.write(text));
                Seen expected = new Seen(whole.kind, whole.why, whole.index, null);
                Seen got = written == null ? null : new Seen(written.kind, written.why, written.index, null);
                if (!expected.equals(got)) {
                    faults.add(what + " written: " + written + ", read: " + whole);
                }
            }
        }
        byte[] bytes = octets != null ? octets : text.getBytes(StandardCharsets.UTF_8);
        Seen whole = seen(() -> reader.readBytes(bytes, 0, bytes.length));
        if (whole == null) {
            return refused;
        }
        compared++;
        for (String filler : OCTET_FILLERS) {
            byte[] around = filler.getBytes(StandardCharsets.UTF_8);
            int k = around.length;
            byte[] all = new byte[bytes.length + 2 * k];
            System.arraycopy(around, 0, all, 0, k);
            System.arraycopy(bytes, 0, all, k, bytes.length);
            System.arraycopy(around, 0, all, k + bytes.length, k);
            Seen ranged = seen(() -> reader.readBytes(all, k, k + bytes.length));
            if (!whole.shifted(k).equals(ranged)) {
                faults.add(what + " octets from " + k + ": " + ranged + ", whole: " + whole);
            }
        }
        return true;
    }

    // The readers, one a format, each built with recording refusals.

    private static Reader mac(MacAddressFormat.Width width) {
        MacAddressFormat[] self = new MacAddressFormat[1];
        self[0] = MacAddressFormat.builder().width(width)
                .readRefusal((text, from, to, format, reason, index) ->
                        new Refused(format, self[0], "syntax", reason, index, null))
                .writeRefusal(new MacAddressFormat.WriteRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, MacAddressFormat format,
                            MacAddressSyntaxException.Reason reason, int index) {
                        return new Refused(format, self[0], "syntax", reason, index, null);
                    }

                    @Override
                    public RuntimeException unwritable(MacAddressFormat format, InternetTextException.Reason reason) {
                        return new Refused(format, self[0], "unwritable", reason, NONE, null);
                    }
                })
                .build();
        MacAddressFormat f = self[0];
        return new Reader() {
            public void read(CharSequence text, int from, int to) {
                f.readString(text, from, to);
            }

            public boolean readBytes(byte[] text, int from, int to) {
                f.readString(text, from, to);
                return true;
            }

            public void write(String text) {
                f.write(new StringBuilder(), text);
            }
        };
    }

    private static Reader inet4() {
        Inet4AddressFormat[] self = new Inet4AddressFormat[1];
        self[0] = Inet4AddressFormat.builder().readRefusal(new Inet4AddressFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, Inet4AddressFormat format,
                    InternetAddressSyntaxException.Reason reason, int index) {
                return new Refused(format, self[0], "syntax", reason, index, null);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, Inet4AddressFormat format,
                    InternetAddressConstraintException.Constraint constraint) {
                return new Refused(format, self[0], "constraint", constraint, NONE, null);
            }
        }).writeRefusal(new Inet4AddressFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, Inet4AddressFormat format,
                    InternetAddressSyntaxException.Reason reason, int index) {
                return new Refused(format, self[0], "syntax", reason, index, null);
            }

            @Override
            public RuntimeException constraint(CharSequence text, Inet4AddressFormat format,
                    InternetAddressConstraintException.Constraint constraint) {
                return new Refused(format, self[0], "constraint", constraint, NONE, null);
            }
        }).build();
        Inet4AddressFormat f = self[0];
        return new Reader() {
            public void read(CharSequence text, int from, int to) {
                f.readString(text, from, to);
            }

            public boolean readBytes(byte[] text, int from, int to) {
                f.readString(text, from, to);
                return true;
            }

            public void write(String text) {
                f.write(new StringBuilder(), text);
            }
        };
    }

    private static Reader inet6() {
        Inet6AddressFormat[] self = new Inet6AddressFormat[1];
        self[0] = Inet6AddressFormat.builder().readRefusal(new Inet6AddressFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, Inet6AddressFormat format,
                    InternetAddressSyntaxException.Reason reason, int index) {
                return new Refused(format, self[0], "syntax", reason, index, null);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, Inet6AddressFormat format,
                    InternetAddressConstraintException.Constraint constraint) {
                return new Refused(format, self[0], "constraint", constraint, NONE, null);
            }
        }).writeRefusal(new Inet6AddressFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, Inet6AddressFormat format,
                    InternetAddressSyntaxException.Reason reason, int index) {
                return new Refused(format, self[0], "syntax", reason, index, null);
            }

            @Override
            public RuntimeException unwritable(Inet6AddressFormat format, InternetTextException.Reason reason) {
                return new Refused(format, self[0], "unwritable", reason, NONE, null);
            }

            @Override
            public RuntimeException constraint(CharSequence text, Inet6AddressFormat format,
                    InternetAddressConstraintException.Constraint constraint) {
                return new Refused(format, self[0], "constraint", constraint, NONE, null);
            }
        }).build();
        Inet6AddressFormat f = self[0];
        return new Reader() {
            public void read(CharSequence text, int from, int to) {
                f.readString(text, from, to);
            }

            public boolean readBytes(byte[] text, int from, int to) {
                f.readString(text, from, to);
                return true;
            }

            public void write(String text) {
                f.write(new StringBuilder(), text);
            }
        };
    }

    private static Reader cidr4() {
        CidrInet4NetworkFormat[] self = new CidrInet4NetworkFormat[1];
        self[0] = CidrInet4NetworkFormat.builder().readRefusal(new CidrInet4NetworkFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                    CidrSyntaxException.Reason reason, int index) {
                return new Refused(format, self[0], "syntax", reason, index, null);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                    CidrConstraintException.Constraint constraint) {
                return new Refused(format, self[0], "constraint", constraint, NONE, null);
            }

            @Override
            public RuntimeException hostBits(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                    long prefixLength) {
                return new Refused(format, self[0], "hostBits", CidrConstraintException.Constraint.ZERO_HOST_BITS,
                        NONE, prefixLength);
            }

            @Override
            public RuntimeException bound(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                    CidrConstraintException.Constraint constraint, long prefixLength, long bound) {
                return new Refused(format, self[0], "bound", constraint, NONE, List.of(prefixLength, bound));
            }
        }).writeRefusal(new CidrInet4NetworkFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, CidrInet4NetworkFormat format,
                    CidrSyntaxException.Reason reason, int index) {
                return new Refused(format, self[0], "syntax", reason, index, null);
            }

            @Override
            public RuntimeException bound(CharSequence text, CidrInet4NetworkFormat format,
                    CidrConstraintException.Constraint constraint, long prefixLength, long bound) {
                return new Refused(format, self[0], "bound", constraint, NONE, List.of(prefixLength, bound));
            }

            @Override
            public RuntimeException unwritable(CidrInet4NetworkFormat format, InternetTextException.Reason reason) {
                return new Refused(format, self[0], "unwritable", reason, NONE, null);
            }

            @Override
            public RuntimeException constraint(CharSequence text, CidrInet4NetworkFormat format,
                    CidrConstraintException.Constraint constraint) {
                return new Refused(format, self[0], "constraint", constraint, NONE, null);
            }

            @Override
            public RuntimeException hostBits(CharSequence text, CidrInet4NetworkFormat format, long prefixLength) {
                return new Refused(format, self[0], "hostBits", CidrConstraintException.Constraint.ZERO_HOST_BITS,
                        NONE, prefixLength);
            }
        }).build();
        CidrInet4NetworkFormat f = self[0];
        return new Reader() {
            public void read(CharSequence text, int from, int to) {
                f.readString(text, from, to);
            }

            public boolean readBytes(byte[] text, int from, int to) {
                f.readString(text, from, to);
                return true;
            }

            public void write(String text) {
                f.write(new StringBuilder(), text);
            }
        };
    }

    private static Reader cidr6() {
        CidrInet6NetworkFormat[] self = new CidrInet6NetworkFormat[1];
        self[0] = CidrInet6NetworkFormat.builder().readRefusal(new CidrInet6NetworkFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                    CidrSyntaxException.Reason reason, int index) {
                return new Refused(format, self[0], "syntax", reason, index, null);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                    CidrConstraintException.Constraint constraint) {
                return new Refused(format, self[0], "constraint", constraint, NONE, null);
            }

            @Override
            public RuntimeException hostBits(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                    long prefixLength) {
                return new Refused(format, self[0], "hostBits", CidrConstraintException.Constraint.ZERO_HOST_BITS,
                        NONE, prefixLength);
            }

            @Override
            public RuntimeException bound(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                    CidrConstraintException.Constraint constraint, long prefixLength, long bound) {
                return new Refused(format, self[0], "bound", constraint, NONE, List.of(prefixLength, bound));
            }
        }).writeRefusal(new CidrInet6NetworkFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, CidrInet6NetworkFormat format,
                    CidrSyntaxException.Reason reason, int index) {
                return new Refused(format, self[0], "syntax", reason, index, null);
            }

            @Override
            public RuntimeException bound(CharSequence text, CidrInet6NetworkFormat format,
                    CidrConstraintException.Constraint constraint, long prefixLength, long bound) {
                return new Refused(format, self[0], "bound", constraint, NONE, List.of(prefixLength, bound));
            }

            @Override
            public RuntimeException unwritable(CidrInet6NetworkFormat format, InternetTextException.Reason reason) {
                return new Refused(format, self[0], "unwritable", reason, NONE, null);
            }

            @Override
            public RuntimeException constraint(CharSequence text, CidrInet6NetworkFormat format,
                    CidrConstraintException.Constraint constraint) {
                return new Refused(format, self[0], "constraint", constraint, NONE, null);
            }

            @Override
            public RuntimeException hostBits(CharSequence text, CidrInet6NetworkFormat format, long prefixLength) {
                return new Refused(format, self[0], "hostBits", CidrConstraintException.Constraint.ZERO_HOST_BITS,
                        NONE, prefixLength);
            }
        }).build();
        CidrInet6NetworkFormat f = self[0];
        return new Reader() {
            public void read(CharSequence text, int from, int to) {
                f.readString(text, from, to);
            }

            public boolean readBytes(byte[] text, int from, int to) {
                f.readString(text, from, to);
                return true;
            }

            public void write(String text) {
                f.write(new StringBuilder(), text);
            }
        };
    }

    private static Reader hostName() {
        HostNameFormat[] self = new HostNameFormat[1];
        self[0] = HostNameFormat.builder().readRefusal(new HostNameFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, HostNameFormat format,
                    HostSyntaxException.Reason reason, int index) {
                return new Refused(format, self[0], "syntax", reason, index, null);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, HostNameFormat format,
                    HostNameConstraintException.Constraint constraint) {
                return new Refused(format, self[0], "constraint", constraint, NONE, null);
            }
        }).writeRefusal(new HostNameFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, HostNameFormat format,
                    HostSyntaxException.Reason reason, int index) {
                return new Refused(format, self[0], "syntax", reason, index, null);
            }

            @Override
            public RuntimeException constraint(CharSequence text, HostNameFormat format,
                    HostNameConstraintException.Constraint constraint) {
                return new Refused(format, self[0], "constraint", constraint, NONE, null);
            }
        }).build();
        HostNameFormat f = self[0];
        return new Reader() {
            public void read(CharSequence text, int from, int to) {
                f.readString(text, from, to);
            }

            public boolean readBytes(byte[] text, int from, int to) {
                f.readString(text, from, to);
                return true;
            }

            public void write(String text) {
                f.write(new StringBuilder(), text);
            }
        };
    }

    private static Reader host() {
        HostFormat[] self = new HostFormat[1];
        self[0] = HostFormat.builder()
                .readRefusal((text, from, to, format, reason, index) ->
                        new Refused(format, self[0], "syntax", reason, index, null))
                .writeRefusal(new HostFormat.WriteRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, HostFormat format,
                            HostSyntaxException.Reason reason, int index) {
                        return new Refused(format, self[0], "syntax", reason, index, null);
                    }

                    @Override
                    public RuntimeException unwritable(HostFormat format, InternetTextException.Reason reason) {
                        return new Refused(format, self[0], "unwritable", reason, NONE, null);
                    }
                })
                .build();
        HostFormat f = self[0];
        return new Reader() {
            public void read(CharSequence text, int from, int to) {
                f.readString(text, from, to);
            }

            public boolean readBytes(byte[] text, int from, int to) {
                f.readString(text, from, to);
                return true;
            }

            public void write(String text) {
                f.write(new StringBuilder(), text);
            }
        };
    }

    private static Reader hostPort() {
        HostPortFormat[] self = new HostPortFormat[1];
        self[0] = HostPortFormat.builder().readRefusal(new HostPortFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, HostPortFormat format,
                    HostPortSyntaxException.Reason reason, int index) {
                return new Refused(format, self[0], "syntax", reason, index, null);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, HostPortFormat format,
                    HostPortConstraintException.Constraint constraint) {
                return new Refused(format, self[0], "constraint", constraint, NONE, null);
            }

            @Override
            public RuntimeException bound(CharSequence text, int from, int to, HostPortFormat format,
                    HostPortConstraintException.Constraint constraint, int port, int bound) {
                return new Refused(format, self[0], "bound", constraint, NONE, List.of((long) port, (long) bound));
            }
        }).writeRefusal(new HostPortFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, HostPortFormat format,
                    HostPortSyntaxException.Reason reason, int index) {
                return new Refused(format, self[0], "syntax", reason, index, null);
            }

            @Override
            public RuntimeException constraint(CharSequence text, HostPortFormat format,
                    HostPortConstraintException.Constraint constraint) {
                return new Refused(format, self[0], "constraint", constraint, NONE, null);
            }

            @Override
            public RuntimeException bound(CharSequence text, HostPortFormat format,
                    HostPortConstraintException.Constraint constraint, int port, int bound) {
                return new Refused(format, self[0], "bound", constraint, NONE, List.of((long) port, (long) bound));
            }

            @Override
            public RuntimeException unwritable(HostPortFormat format, InternetTextException.Reason reason) {
                return new Refused(format, self[0], "unwritable", reason, NONE, null);
            }
        }).build();
        HostPortFormat f = self[0];
        return new Reader() {
            public void read(CharSequence text, int from, int to) {
                f.readString(text, from, to);
            }

            public boolean readBytes(byte[] text, int from, int to) {
                f.readString(text, from, to);
                return true;
            }

            public void write(String text) {
                f.write(new StringBuilder(), text);
            }
        };
    }

    private static MailboxFormat.ReadRefusal mailboxRead(MailboxFormat[] self) {
        return new MailboxFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, MailboxFormat format,
                    MailboxSyntaxException.Reason reason, int index) {
                return new Refused(format, self[0], "syntax", reason, index, null);
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, MailboxFormat format,
                    MailboxConstraintException.Constraint constraint, long count, long bound) {
                return new Refused(format, self[0], "length", constraint, NONE, List.of(count, bound));
            }
        };
    }

    private static MailboxFormat.WriteRefusal mailboxWrite(MailboxFormat[] self) {
        return new MailboxFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, MailboxFormat format,
                    MailboxSyntaxException.Reason reason, int index) {
                return new Refused(format, self[0], "syntax", reason, index, null);
            }

            @Override
            public RuntimeException length(MailboxFormat format, MailboxConstraintException.Constraint constraint,
                    long count, long bound) {
                return new Refused(format, self[0], "length", constraint, NONE, List.of(count, bound));
            }
        };
    }

    private static MailboxFormat mailboxFormat(Map<?, ?> options) {
        MailboxFormat[] self = new MailboxFormat[1];
        MailboxFormat.Builder builder = MailboxFormat.builder().readRefusal(mailboxRead(self))
                .writeRefusal(mailboxWrite(self));
        for (Map.Entry<?, ?> option : options.entrySet()) {
            switch ((String) option.getKey()) {
                case "allow_dot_atom_domain" -> builder.allowDotAtomDomain((Boolean) option.getValue());
                case "allow_internationalized" -> builder.allowInternationalized((Boolean) option.getValue());
                case "min_length" -> builder.minLength(((BigInteger) option.getValue()).longValue());
                case "max_length" -> builder.maxLength(((BigInteger) option.getValue()).longValue());
                default -> {
                    return null;
                }
            }
        }
        try {
            self[0] = builder.build();
        } catch (IllegalArgumentException refused) {
            return null;
        }
        return self[0];
    }

    private static Reader mailbox(Map<?, ?> options) {
        MailboxFormat f = mailboxFormat(options);
        if (f == null) {
            return null;
        }
        return new Reader() {
            public void read(CharSequence text, int from, int to) {
                f.readString(text, from, to);
            }

            public boolean readBytes(byte[] text, int from, int to) {
                f.readString(text, from, to);
                return true;
            }

            public void write(String text) {
                f.write(new StringBuilder(), text);
            }
        };
    }

    private static IriFormat iriFormat(Iri.Grammar grammar, List<String> schemes, boolean allowRelative,
            boolean allowFragment) {
        IriFormat[] self = new IriFormat[1];
        IriFormat.Builder builder = IriFormat.builder().grammar(grammar).allowRelative(allowRelative)
                .allowFragment(allowFragment)
                .readRefusal(new IriFormat.ReadRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, int from, int to, IriFormat format,
                            IriSyntaxException.Reason reason, int index) {
                        return new Refused(format, self[0], "syntax", reason, index, null);
                    }

                    @Override
                    public RuntimeException length(CharSequence text, int from, int to, IriFormat format,
                            IriConstraintException.Constraint constraint, long count, long bound) {
                        return new Refused(format, self[0], "length", constraint, NONE, List.of(count, bound));
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, int from, int to, IriFormat format,
                            IriConstraintException.Constraint constraint, int schemeEnd) {
                        return new Refused(format, self[0], "constraint", constraint, schemeEnd, null);
                    }
                }).writeRefusal(new IriFormat.WriteRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, IriFormat format,
                            IriSyntaxException.Reason reason, int index) {
                        return new Refused(format, self[0], "syntax", reason, index, null);
                    }

                    @Override
                    public RuntimeException length(IriFormat format, IriConstraintException.Constraint constraint,
                            long count, long bound) {
                        return new Refused(format, self[0], "length", constraint, NONE, List.of(count, bound));
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, IriFormat format,
                            IriConstraintException.Constraint constraint, int schemeEnd) {
                        return new Refused(format, self[0], "constraint", constraint, schemeEnd, null);
                    }
                });
        if (schemes != null) {
            builder.schemes(schemes);
        }
        self[0] = builder.build();
        return self[0];
    }

    private static Reader iri(Iri.Grammar grammar, List<String> schemes, boolean allowRelative,
            boolean allowFragment) {
        IriFormat f = iriFormat(grammar, schemes, allowRelative, allowFragment);
        return new Reader() {
            public void read(CharSequence text, int from, int to) {
                f.readString(text, from, to);
            }

            public boolean readBytes(byte[] text, int from, int to) {
                f.readString(text, from, to);
                return true;
            }

            public void write(String text) {
                f.write(new StringBuilder(), text);
            }
        };
    }

    private static UriTemplateFormat templateFormat(int maxLevel) {
        UriTemplateFormat[] self = new UriTemplateFormat[1];
        self[0] = UriTemplateFormat.builder().maxLevel(maxLevel).readRefusal(new UriTemplateFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, UriTemplateFormat format,
                    UriTemplateSyntaxException.Reason reason, int index) {
                return new Refused(format, self[0], "syntax", reason, index, null);
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, UriTemplateFormat format,
                    UriTemplateConstraintException.Constraint constraint, long count, long bound) {
                return new Refused(format, self[0], "length", constraint, NONE, List.of(count, bound));
            }

            @Override
            public RuntimeException bound(CharSequence text, int from, int to, UriTemplateFormat format,
                    UriTemplateConstraintException.Constraint constraint, long level, long bound) {
                return new Refused(format, self[0], "bound", constraint, NONE, List.of(level, bound));
            }
        }).writeRefusal(new UriTemplateFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, UriTemplateFormat format,
                    UriTemplateSyntaxException.Reason reason, int index) {
                return new Refused(format, self[0], "syntax", reason, index, null);
            }

            @Override
            public RuntimeException length(UriTemplateFormat format,
                    UriTemplateConstraintException.Constraint constraint, long count, long bound) {
                return new Refused(format, self[0], "length", constraint, NONE, List.of(count, bound));
            }

            @Override
            public RuntimeException bound(CharSequence text, UriTemplateFormat format,
                    UriTemplateConstraintException.Constraint constraint, long level, long bound) {
                return new Refused(format, self[0], "bound", constraint, NONE, List.of(level, bound));
            }
        }).build();
        return self[0];
    }

    private static Reader template(int maxLevel) {
        UriTemplateFormat f = templateFormat(maxLevel);
        return new Reader() {
            public void read(CharSequence text, int from, int to) {
                f.readString(text, from, to);
            }

            public boolean readBytes(byte[] text, int from, int to) {
                return false;
            }

            public void write(String text) {
                f.write(new StringBuilder(), text);
            }
        };
    }

    /** The reader of a suite case's format and options, or null where this test does not read it. */
    private static Reader reader(String format, Map<?, ?> options) {
        if (format.equals("mailbox")) {
            return mailbox(options);
        }
        if (!options.isEmpty()) {
            return null;
        }
        return switch (format) {
            case "eui48" -> mac(MacAddressFormat.Width.EUI_48);
            case "eui64" -> mac(MacAddressFormat.Width.EUI_64);
            case "ipv4" -> inet4();
            case "ipv6" -> inet6();
            case "cidr4", "cidr4-network" -> cidr4();
            case "cidr6", "cidr6-network" -> cidr6();
            case "host-name" -> hostName();
            case "host" -> host();
            case "host-port" -> hostPort();
            case "iri-reference" -> iri(Iri.Grammar.IRI, null, true, true);
            case "uri-reference" -> iri(Iri.Grammar.URI, null, true, true);
            case "uri-template" -> template(4);
            default -> null;
        };
    }

    private static String text(Object input) {
        if (input instanceof String s) {
            return s;
        }
        List<?> list = (List<?>) input;
        StringBuilder text = new StringBuilder();
        for (Object codePoint : list) {
            text.appendCodePoint(((BigInteger) codePoint).intValue());
        }
        return text.toString();
    }

    @Test
    void everyRefusedCaseOfTheSuiteHandsTheSameIndexFromTheTextsStart() throws IOException {
        Path cases = HubSuite.casesDirectory("ltr8-internet");
        List<Path> files;
        try (Stream<Path> listed = Files.list(cases)) {
            files = listed.filter(p -> p.toString().endsWith(".json")).sorted().toList();
        }
        for (Path file : files) {
            Map<?, ?> suite = (Map<?, ?>) Json.parse(Files.readString(file));
            for (Object entry : (List<?>) suite.get("cases")) {
                Map<?, ?> c = (Map<?, ?>) entry;
                if (!c.containsKey("refused") || !(c.get("format") instanceof String format)) {
                    continue;
                }
                Map<?, ?> options = c.get("options") instanceof Map<?, ?> m ? m : Map.of();
                Reader reader = reader(format, options);
                if (reader == null) {
                    continue;
                }
                String what = format + " " + c.get("id");
                if (c.containsKey("octets")) {
                    judge(what, reader, null, HexFormat.of().parseHex((String) c.get("octets")));
                } else {
                    judge(what, reader, text(c.get("input")), null);
                }
            }
        }
        assertEquals(List.of(), faults, () -> faults.size() + " differ of " + compared + ":\n"
                + String.join("\n", faults.subList(0, Math.min(60, faults.size()))));
        assertTrue(compared > 5_000, "only " + compared + " refused reads were compared");
    }

    @Test
    void handPickedRefusalsHandTheSameIndexFromTheTextsStart() {
        // A text of each reason the suite's cases may not reach, and the indexes that may be -1.
        String[][] texts = {
            {"ipv4", "1.2.3"}, {"ipv4", "1.2.3.4.5"}, {"ipv4", "01.2.3.4"}, {"ipv4", "256.0.0.1"}, {"ipv4", ""},
            {"ipv6", "1:2:3:4:5:6:7"}, {"ipv6", "1::2::3"}, {"ipv6", "12345::"}, {"ipv6", "::1.2.3"}, {"ipv6", ""},
            {"cidr4", "10.0.0.0"}, {"cidr4", "10.0.0.0/"}, {"cidr4", "10.0.0.0/08"}, {"cidr4", "10.0.0.0/33"},
            {"cidr6", "::/"}, {"cidr6", "::/129"}, {"cidr6", "::/01"}, {"cidr6", "::"},
            {"eui48", "00-00-5E-00-53"}, {"eui48", "00-00-5E-00-53-0G"}, {"eui48", "00-00:5E-00-53-01"},
            {"host-name", "a..b"}, {"host-name", "-a.b"}, {"host-name", "a-.b"}, {"host-name", "xn--a.b"},
            {"host", "[::1"}, {"host", "[v1.x]"}, {"host", "a b"}, {"host-port", "a:x"}, {"host-port", "a:65536"},
            {"host-port", "[::1]x"}, {"host-port", ":80"}, {"host-port", "a:0x1"},
            {"mailbox", "a@"}, {"mailbox", "@b.example"}, {"mailbox", "a..b@c.example"}, {"mailbox", "a"},
            {"mailbox", "\u00E9@b.example"}, {"mailbox", "a@b..example"},
            {"iri-reference", "http://[::1"}, {"iri-reference", "%zz"}, {"iri-reference", "a b"},
            {"uri-reference", "http://ex/\u00E9"}, {"uri-reference", "1a:b"}, {"uri-reference", "http://a:x/"},
            {"uri-template", "{"}, {"uri-template", "{a"}, {"uri-template", "{a,}"}, {"uri-template", "}"},
            {"uri-template", "{a:0}"}, {"uri-template", "{a:10000}"}, {"uri-template", "{=a}"}, {"uri-template", "%z"},
        };
        for (String[] text : texts) {
            assertTrue(judge(text[0] + " " + text[1], Objects.requireNonNull(reader(text[0], Map.of())), text[1], null),
                    () -> text[0] + " admits " + text[1]);
        }
        assertTrue(judge("iri-reference schemes", iri(Iri.Grammar.IRI, List.of("https"), true, true), "http://ex",
                null));
        assertTrue(judge("iri-reference relative", iri(Iri.Grammar.IRI, null, false, true), "//ex/a", null));
        assertTrue(judge("iri-reference fragment", iri(Iri.Grammar.IRI, null, true, false), "http://ex#f", null));
        assertTrue(judge("iri-reference fragment", iri(Iri.Grammar.IRI, null, true, false), "a#f", null));
        assertTrue(judge("uri-template level", template(1), "{+a}", null));
        assertTrue(judge("mailbox length", mailbox(Map.of("allow_dot_atom_domain", true, "max_length",
                BigInteger.TEN)), "abcdefghij@k", null));
        assertEquals(List.of(), faults, () -> String.join("\n", faults));
    }

    @Test
    void aSchemeEndIsIntoTheTextAndMinusOneWhereThereIsNone() {
        IriFormat https = iriFormat(Iri.Grammar.IRI, List.of("https"), true, true);
        assertEquals(new Seen("constraint", IriConstraintException.Constraint.SCHEMES, 4, null),
                seen(() -> https.readString("http://ex")));
        assertEquals(new Seen("constraint", IriConstraintException.Constraint.SCHEMES, 7, null),
                seen(() -> https.readString("%%%http://ex%%%", 3, 12)));
        IriFormat absolute = iriFormat(Iri.Grammar.IRI, null, false, true);
        assertEquals(new Seen("constraint", IriConstraintException.Constraint.ALLOW_RELATIVE, -1, null),
                seen(() -> absolute.readString("%%%//ex%%%", 3, 7)));
    }

    @Test
    void aValueWriteHandsAnIndexIntoTheValuesOwnText() {
        Iri iri = IriFormat.STANDARD.readIri("http://ex/\u00E9");
        IriFormat uri = iriFormat(Iri.Grammar.URI, null, true, true);
        Seen read = seen(() -> uri.readString(iri.text()));
        assertEquals("syntax", read.kind());
        assertEquals(10, read.index());
        assertEquals(read, seen(() -> uri.write(new StringBuilder(), iri)));

        Mailbox mailbox = MailboxFormat.builder().allowInternationalized(true).build()
                .readMailbox("ab\u00E9@c.example");
        MailboxFormat ascii = mailboxFormat(Map.of());
        Seen mailboxRead = seen(() -> ascii.readString(mailbox.toString()));
        assertEquals("syntax", mailboxRead.kind());
        assertEquals(mailboxRead, seen(() -> ascii.write(new StringBuilder(), mailbox)));
        assertTrue(mailboxRead.index() == -1 || mailboxRead.index() < mailbox.toString().length(),
                () -> "the index " + mailboxRead.index() + " is not into the mailbox's text");

        // A template's every text reads under every format's grammar, so a value write refuses only its level or its
        // length, neither of which has an index.
        UriTemplate template = UriTemplateFormat.STANDARD.readUriTemplate("{+a}");
        UriTemplateFormat one = templateFormat(1);
        assertEquals(new Seen("bound", UriTemplateConstraintException.Constraint.MAX_LEVEL, NONE, List.of(2L, 1L)),
                seen(() -> one.write(new StringBuilder(), template)));
    }

}
