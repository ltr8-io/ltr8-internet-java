package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

import io.ltr8.internet.MacAddressFormat.Width;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.OptionalLong;
import java.util.Random;
import java.util.function.Function;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * Every read agrees with the scan of one character at a time that judges every refusal: the same value as numbers,
 * the same refusal with the same reason, index, sequence and range, and the same constraint as the networks' own
 * containment gives, over valid texts, every single-character change of them, texts of the wrong length, random texts
 * near the form, ranges inside larger buffers, and every kind of input. Octets are held against the scan of the same
 * octets read as Latin-1, where each is a character at its own index, and against the scan of the characters they
 * encode, whose verdict and reason are the same and whose index moves only by what the text before the range encodes
 * to.
 */
class AdmitOracleTest {

    /** Characters other than ASCII, some with a digit, a separator or a hexadecimal digit in their low bits. */
    private static final String OTHERS = "\u00B0\u00AE\u00BA\u00E1\u0130\u0131\u0141\u012E\u012F\u2010\u2011\uFF10"
            + "\uFF41\uFF1A\u0660\uD835\uDFCF\u00E9\uFFFF";

    /** Text before the range and after it: characters that would continue a form, and ones not ASCII. */
    private static final List<List<String>> PADDING = List.of(List.of("", ""), List.of("1", "1"),
            List.of("a:", ":f"), List.of("\u00E9", "\u00E9"), List.of("[", "/8]"), List.of("-", "-0"));

    /** The one recording every format below that records is built with, told before each read what to expect. */
    private static final Recording RECORDING = new Recording();

    /** Each set of options, as a builder still to be given its refusal. */
    private static final List<Supplier<Inet4AddressFormat.Builder>> V4_OPTIONS = List.of(Inet4AddressFormat::builder,
            () -> Inet4AddressFormat.builder().within(List.of(CidrInet4Network.parse("192.0.2.0/24"),
                    CidrInet4Network.parse("10.0.0.0/8"))).excluding(List.of(CidrInet4Network.parse("10.128.0.0/9"),
                    CidrInet4Network.parse("192.0.2.7/32"))));
    private static final List<Supplier<Inet6AddressFormat.Builder>> V6_OPTIONS = List.of(Inet6AddressFormat::builder,
            () -> Inet6AddressFormat.builder().within(List.of(CidrInet6Network.parse("2001:db8::/32"),
                    CidrInet6Network.parse("::/96"))).excluding(List.of(CidrInet6Network.parse("2001:db8:8000::/33"),
                    CidrInet6Network.parse("::1/128"))));
    private static final List<Supplier<CidrInet4NetworkFormat.Builder>> NET4_OPTIONS = List.of(
            CidrInet4NetworkFormat::builder, () -> CidrInet4NetworkFormat.builder().minPrefix(4).maxPrefix(28)
                    .within(List.of(CidrInet4Network.parse("10.0.0.0/8"), CidrInet4Network.parse("128.0.0.0/1")))
                    .excluding(List.of(CidrInet4Network.parse("10.16.0.0/12"))));
    private static final List<Supplier<CidrInet6NetworkFormat.Builder>> NET6_OPTIONS = List.of(
            CidrInet6NetworkFormat::builder, () -> CidrInet6NetworkFormat.builder().minPrefix(16).maxPrefix(120)
                    .within(List.of(CidrInet6Network.parse("2001:db8::/32"), CidrInet6Network.parse("8000::/1")))
                    .excluding(List.of(CidrInet6Network.parse("2001:db8:ff00::/40"))));

    @Test
    void ipv4() {
        Random random = new Random(3986);
        List<String> valid = new ArrayList<>(List.of("0.0.0.0", "255.255.255.255", "192.0.2.7", "10.200.3.4",
                "9.99.100.249"));
        for (int i = 0; i < 6; i++) {
            valid.add((random.nextInt(256)) + "." + random.nextInt(256) + "." + random.nextInt(256) + "."
                    + random.nextInt(256));
        }
        every(valid, random, "0123456789.:/ a", text -> {
            for (Supplier<Inet4AddressFormat.Builder> options : V4_OPTIONS) {
                Inet4AddressFormat format = options.get().build();
                Inet4AddressFormat recorded = options.get().readRefusal(RECORDING).build();
                for (List<String> padding : PADDING) {
                    agree(text, padding, sequence -> ipv4Judge(format, sequence),
                            (input, from, to) -> recorded(() -> input instanceof byte[] octets
                                    ? recorded.readValue(octets, from, to, RECORDING)
                                    : recorded.readValue((CharSequence) input, from, to, RECORDING)),
                            whole -> outcome(() -> {
                                byte[] octets = format.readInet4Address(whole).getAddress();
                                return "value " + (int) Networks.low(octets);
                            }), format::isValid, true);
                }
            }
        });
    }

    @Test
    void ipv6() {
        Random random = new Random(4291);
        List<String> valid = new ArrayList<>(List.of("::", "::1", "1::", "2001:db8::7", "::ffff:192.0.2.7",
                "1:2:3:4:5:6:7:8", "1:2:3:4:5:6:1.2.3.4", "::1.2.3.4", "1::2:3:4:5:6:7", "ABCD:EF01::2345:6789",
                "fe80:0000:0000:0000:0204:61ff:fe9d:f156", "2001:DB8:0:0:8:800:200C:417A", "8000::"));
        for (int i = 0; i < 6; i++) {
            byte[] octets = new byte[16];
            random.nextBytes(octets);
            for (int g = random.nextInt(8), end = Math.min(8, g + random.nextInt(6)); g < end; g++) {
                octets[2 * g] = 0;
                octets[2 * g + 1] = 0;
            }
            valid.add(InternetAddress.ipv6Text(octets));
        }
        every(valid, random, "0123456789abcdefABCDEF:.:/ g", text -> {
            for (Supplier<Inet6AddressFormat.Builder> options : V6_OPTIONS) {
                Inet6AddressFormat format = options.get().build();
                Inet6AddressFormat recorded = options.get().readRefusal(RECORDING).build();
                for (List<String> padding : PADDING) {
                    agree(text, padding, sequence -> ipv6Judge(format, sequence),
                            (input, from, to) -> recorded(() -> input instanceof byte[] octets
                                    ? recorded.readValue(octets, from, to, RECORDING)
                                    : recorded.readValue((CharSequence) input, from, to, RECORDING)),
                            whole -> outcome(() -> {
                                byte[] octets = format.readInet6Address(whole).getAddress();
                                return "value " + Networks.high(octets) + " " + Networks.low(octets);
                            }), format::isValid, true);
                }
            }
        });
    }

    /**
     * Each format of networks, and the networks' own statics, which admit host bits and judge no option: those read no
     * octets and take no caller's functions, so they are held to the scan through what they answer and throw.
     */
    @Test
    void cidr() {
        Random random = new Random(4632);
        List<String> valid4 = new ArrayList<>(List.of("0.0.0.0/0", "10.0.0.0/8", "10.16.0.0/12", "10.1.2.3/32",
                "192.0.2.128/25", "128.0.0.0/1", "10.0.0.0/08"));
        List<String> valid6 = new ArrayList<>(List.of("::/0", "2001:db8::/32", "2001:db8:ff00::/40", "::1/128",
                "2001:db8::1/64", "8000::/1", "::ffff:10.0.0.0/104", "1:2:3:4:5:6:7:8/127"));
        for (int i = 0; i < 4; i++) {
            valid4.add(random.nextInt(256) + "." + random.nextInt(256) + ".0.0/" + random.nextInt(33));
            byte[] octets = new byte[16];
            random.nextBytes(octets);
            valid6.add(InternetAddress.ipv6Text(octets) + "/" + random.nextInt(129));
        }
        every(valid4, random, "0123456789./:a ", text -> {
            for (Supplier<CidrInet4NetworkFormat.Builder> options : NET4_OPTIONS) {
                CidrInet4NetworkFormat format = options.get().build();
                CidrInet4NetworkFormat recorded = options.get().readRefusal(RECORDING).build();
                Options judged = new Options(format.minPrefix(), format.maxPrefix(),
                        format.within().orElse(List.of()), format.excluding().orElse(List.of()));
                for (List<String> padding : PADDING) {
                    agree(text, padding, sequence -> cidrJudge(judged, AddressFamily.IPV4, sequence),
                            (input, from, to) -> recorded(() -> input instanceof byte[] octets
                                    ? recorded.readValue(octets, from, to, RECORDING)
                                    : recorded.readValue((CharSequence) input, from, to, RECORDING)),
                            whole -> outcome(() -> value4(format.readCidrInet4Network(whole))), format::isValid,
                            true);
                }
            }
            for (List<String> padding : PADDING) {
                agree(text, padding, sequence -> cidrJudge(null, AddressFamily.IPV4, sequence),
                        (input, from, to) -> outcome(() -> value4(CidrInet4Network.parse((CharSequence) input, from,
                                to))),
                        whole -> outcome(() -> value4(CidrInet4Network.parse(whole))), CidrInet4Network::isWellFormed,
                        false);
            }
        });
        every(valid6, random, "0123456789abcdef:./ g", text -> {
            for (Supplier<CidrInet6NetworkFormat.Builder> options : NET6_OPTIONS) {
                CidrInet6NetworkFormat format = options.get().build();
                CidrInet6NetworkFormat recorded = options.get().readRefusal(RECORDING).build();
                Options judged = new Options(format.minPrefix(), format.maxPrefix(),
                        format.within().orElse(List.of()), format.excluding().orElse(List.of()));
                for (List<String> padding : PADDING) {
                    agree(text, padding, sequence -> cidrJudge(judged, AddressFamily.IPV6, sequence),
                            (input, from, to) -> recorded(() -> input instanceof byte[] octets
                                    ? recorded.readValue(octets, from, to, RECORDING)
                                    : recorded.readValue((CharSequence) input, from, to, RECORDING)),
                            whole -> outcome(() -> value6(format.readCidrInet6Network(whole))), format::isValid,
                            true);
                }
            }
            for (List<String> padding : PADDING) {
                agree(text, padding, sequence -> cidrJudge(null, AddressFamily.IPV6, sequence),
                        (input, from, to) -> outcome(() -> value6(CidrInet6Network.parse((CharSequence) input, from,
                                to))),
                        whole -> outcome(() -> value6(CidrInet6Network.parse(whole))), CidrInet6Network::isWellFormed,
                        false);
            }
        });
    }

    private static String value4(CidrNetwork network) {
        return "value " + (int) Networks.low(network.prefix()) + " " + network.prefixLength();
    }

    private static String value6(CidrNetwork network) {
        return "value " + Networks.high(network.prefix()) + " " + Networks.low(network.prefix()) + " "
                + network.prefixLength();
    }

    @Test
    void eui() {
        Random random = new Random(9542);
        for (int octets : new int[] {6, 8}) {
            List<String> valid = new ArrayList<>(List.of(octets == 6 ? "00:00:5e:00:53:01" : "02-00-5E-10-00-00-00-01",
                    octets == 6 ? "FF-FF-FF-FF-FF-FF" : "ff:ff:ff:ff:ff:ff:ff:ff"));
            for (int i = 0; i < 6; i++) {
                byte[] bytes = new byte[octets];
                random.nextBytes(bytes);
                String text = HexFormat.ofDelimiter(i % 2 == 0 ? ":" : "-").formatHex(bytes);
                valid.add(i % 3 == 0 ? text.toUpperCase() : text);
            }
            Width width = octets == 6 ? Width.EUI_48 : Width.EUI_64;
            MacAddressFormat format = MacAddressFormat.builder().width(width).build();
            MacAddressFormat recorded = MacAddressFormat.builder().width(width).readRefusal(RECORDING).build();
            every(valid, random, "0123456789abcdefABCDEF:-- g", text -> {
                for (List<String> padding : PADDING) {
                    agree(text, padding, sequence -> macJudge(octets, sequence),
                            (input, from, to) -> recorded(() -> input instanceof byte[] bytes
                                    ? recorded.readValue(bytes, from, to, RECORDING)
                                    : recorded.readValue((CharSequence) input, from, to, RECORDING)),
                            whole -> outcome(() -> "value " + number(format.readBytes(whole)))
                                    .replace("syntax ", "syntax " + octets * 8 + " "),
                            format::isValid, true);
                }
            });
        }
    }

    /** Valid texts, every single-character change, wrong lengths, and random texts near them. */
    private static void every(List<String> valid, Random random, String alphabet, java.util.function.Consumer<String>
            check) {
        for (String text : valid) {
            check.accept(text);
            for (int at = 0; at < text.length(); at++) {
                for (char c = 0; c < 0x80; c++) {
                    check.accept(text.substring(0, at) + c + text.substring(at + 1));
                }
                for (int i = 0; i < OTHERS.length(); i++) {
                    check.accept(text.substring(0, at) + OTHERS.charAt(i) + text.substring(at + 1));
                }
                check.accept(text.substring(0, at) + text.substring(at + 1));
                for (String inserted : List.of("0", "1", "f", ":", ".", "-", "/", "::", " ", "\u00E9")) {
                    check.accept(text.substring(0, at) + inserted + text.substring(at));
                }
                check.accept(text.substring(0, at));
                check.accept(text.substring(at));
            }
            for (String extra : List.of("0", ":", ".", "/", "-", " ", "::", "\u00E9", "%eth0", "/24")) {
                check.accept(text + extra);
                check.accept(extra + text);
            }
        }
        for (int n = 0; n < 4_000; n++) {
            StringBuilder text = new StringBuilder(valid.get(random.nextInt(valid.size())));
            for (int changes = 1 + random.nextInt(3); changes > 0 && text.length() > 0; changes--) {
                int at = random.nextInt(text.length());
                char c = alphabet.charAt(random.nextInt(alphabet.length()));
                switch (random.nextInt(3)) {
                    case 0 -> text.setCharAt(at, c);
                    case 1 -> text.insert(at, c);
                    default -> text.deleteCharAt(at);
                }
            }
            check.accept(text.toString());
        }
    }

    /** What a read with the recording answered, or the refusal the recording answered in place of a value. */
    private static String recorded(Supplier<String> read) {
        try {
            return read.get();
        } catch (Recorded refusal) {
            return refusal.getMessage();
        }
    }

    interface Read {
        String apply(Object input, int from, int to);
    }

    interface Test3 {
        boolean apply(CharSequence text, int from, int to);
    }

    /**
     * Holds the read to the judge for {@code text} in one padding, over every kind of input, and of octets too where
     * {@code ofOctets}.
     */
    private static void agree(String text, List<String> padding, Function<Ranged, String> judge, Read read,
            Function<String, String> throwing, Test3 isValid, boolean ofOctets) {
        String buffer = padding.get(0) + text + padding.get(1);
        int from = padding.get(0).length();
        int to = from + text.length();
        String expected = judge.apply(new Ranged(buffer, from, to));
        Supplier<String> where = () -> "\"" + text + "\" in \"" + buffer + "\"";
        for (CharSequence sequence : List.of(buffer, new StringBuilder(buffer),
                CharBuffer.wrap(buffer.toCharArray()))) {
            RECORDING.expect(sequence, from, to);
            String answered = read.apply(sequence, from, to);
            assertEquals(ofOctets ? expected : thrown(expected), answered,
                    () -> where.get() + " as " + sequence.getClass().getSimpleName());
        }
        assertEquals(expected.startsWith("value"), isValid.apply(buffer, from, to), where);
        if (from == 0 && to == buffer.length()) {
            assertEquals(thrown(expected), throwing.apply(buffer), where);
        }
        if (!ofOctets) {
            return;
        }
        for (Charset charset : List.of(StandardCharsets.UTF_8, StandardCharsets.ISO_8859_1)) {
            if (!charset.newEncoder().canEncode(buffer)) {
                continue;
            }
            byte[] octets = buffer.getBytes(charset);
            int octetFrom = padding.get(0).getBytes(charset).length;
            int octetTo = octetFrom + text.getBytes(charset).length;
            String expectedOfOctets = judge.apply(new Ranged(new String(octets, StandardCharsets.ISO_8859_1),
                    octetFrom, octetTo));
            RECORDING.expect(octets, octetFrom, octetTo);
            assertEquals(expectedOfOctets, read.apply(octets, octetFrom, octetTo), where);
            assertEquals(octetIndexed(expected, buffer, charset), expectedOfOctets, where);
        }
    }

    record Ranged(String text, int from, int to) {
    }

    /**
     * An outcome as the exception tells it: the constraint, without the prefix length and the bound a refusal of a
     * bound is handed.
     */
    private static String thrown(String outcome) {
        int figures = outcome.startsWith("constraint") ? outcome.indexOf(' ', 11) : -1;
        return figures < 0 ? outcome : outcome.substring(0, figures);
    }

    /** A syntax refusal's index as the octets count it: the characters before it, encoded. */
    private static String octetIndexed(String outcome, String buffer, Charset charset) {
        if (!outcome.startsWith("syntax")) {
            return outcome;
        }
        int at = outcome.lastIndexOf(' ');
        int index = Integer.parseInt(outcome.substring(at + 1));
        return outcome.substring(0, at + 1) + buffer.substring(0, index).getBytes(charset).length;
    }

    private static String outcome(Supplier<String> parse) {
        try {
            return parse.get();
        } catch (InternetAddressSyntaxException e) {
            return "syntax " + e.reason() + " at " + e.index();
        } catch (CidrSyntaxException e) {
            return "syntax " + e.reason() + " at " + e.index();
        } catch (MacAddressSyntaxException e) {
            return "syntax " + e.reason() + " at " + e.index();
        } catch (InternetAddressConstraintException e) {
            return "constraint " + e.constraint();
        } catch (CidrConstraintException e) {
            return "constraint " + e.constraint();
        }
    }

    private static long number(byte[] octets) {
        long number = 0;
        for (byte octet : octets) {
            number = number << 8 | octet & 0xFF;
        }
        return number;
    }

    /** The scan's verdict, and for an address it accepts, the constraint the networks' own containment gives. */
    private static String ipv4Judge(Inet4AddressFormat format, Ranged ranged) {
        byte[] octets = new byte[4];
        long scanned = AddressGrammar.ipv4(ranged.text, ranged.from, ranged.to, octets, 0);
        if (scanned != AddressGrammar.ACCEPTED) {
            return "syntax " + InternetAddressSyntaxException.Reason.values()[AddressGrammar.reason(scanned)] + " at "
                    + AddressGrammar.index(scanned);
        }
        String constraint = constraint(format.within().orElse(List.of()), format.excluding().orElse(List.of()), octets);
        return constraint == null ? "value " + (int) Networks.low(octets) : "constraint " + constraint;
    }

    private static String ipv6Judge(Inet6AddressFormat format, Ranged ranged) {
        byte[] octets = new byte[16];
        long scanned = AddressGrammar.ipv6(ranged.text, ranged.from, ranged.to, octets);
        if (scanned != AddressGrammar.ACCEPTED) {
            return "syntax " + InternetAddressSyntaxException.Reason.values()[AddressGrammar.reason(scanned)] + " at "
                    + AddressGrammar.index(scanned);
        }
        String constraint = constraint(format.within().orElse(List.of()), format.excluding().orElse(List.of()), octets);
        return constraint == null ? "value " + Networks.high(octets) + " " + Networks.low(octets)
                : "constraint " + constraint;
    }

    private static String constraint(List<? extends CidrNetwork> within, List<? extends CidrNetwork> excluding,
            byte[] octets) {
        if (!within.isEmpty() && within.stream().noneMatch(n -> n.contains(octets))) {
            return "WITHIN";
        }
        return excluding.stream().anyMatch(n -> n.contains(octets)) ? "EXCLUDING" : null;
    }

    /** A network format's options, as its judge reads them. */
    private record Options(OptionalLong minPrefix, OptionalLong maxPrefix, List<? extends CidrNetwork> within,
            List<? extends CidrNetwork> excluding) {
    }

    /** The scan's verdict, and the constraint of {@code options}, or of none where they are null. */
    private static String cidrJudge(Options options, AddressFamily family, Ranged ranged) {
        long scanned = AddressGrammar.cidr(ranged.text, ranged.from, ranged.to, family);
        if (scanned < 0) {
            return "syntax " + AddressGrammar.cidrReason(scanned) + " at " + AddressGrammar.index(scanned);
        }
        byte[] octets = new byte[family.octets];
        family.scan(ranged.text, ranged.from, AddressGrammar.slash(ranged.text, ranged.from, ranged.to), octets);
        CidrNetwork network = CidrNetwork.of(octets, (int) scanned);
        String constraint = options == null ? null : constraint(options, network);
        if (constraint != null) {
            return "constraint " + constraint + (constraint.endsWith("_PREFIX") ? " " + scanned + " of "
                    + (constraint.equals("MIN_PREFIX") ? options.minPrefix() : options.maxPrefix()).getAsLong() : "");
        }
        return "value " + (family == AddressFamily.IPV4 ? "" + (int) Networks.low(octets)
                : Networks.high(octets) + " " + Networks.low(octets)) + " " + scanned;
    }

    private static String constraint(Options options, CidrNetwork network) {
        if (!network.hostBitsAreZero()) {
            return "ZERO_HOST_BITS";
        }
        if (options.minPrefix().isPresent() && network.prefixLength() < options.minPrefix().getAsLong()) {
            return "MIN_PREFIX";
        }
        if (options.maxPrefix().isPresent() && network.prefixLength() > options.maxPrefix().getAsLong()) {
            return "MAX_PREFIX";
        }
        if (!options.within().isEmpty() && options.within().stream().noneMatch(n -> n.contains(network))) {
            return "WITHIN";
        }
        return options.excluding().stream().anyMatch(n -> n.overlaps(network)) ? "EXCLUDING" : null;
    }

    private static String macJudge(int octets, Ranged ranged) {
        long scanned = MacAddress.scan(ranged.text, ranged.from, ranged.to, octets);
        if (scanned != -1L) {
            return "syntax " + octets * 8 + " " + MacAddressSyntaxException.Reason.values()[(int) (scanned >>> 32)]
                    + " at " + (int) scanned;
        }
        String digits = ranged.text.substring(ranged.from, ranged.to).replace(":", "").replace("-", "");
        return "value " + HexFormat.fromHexDigitsToLong(digits);
    }

    /** The refusal the recording answers, which carries in its message what the refusal was handed. */
    private static final class Recorded extends RuntimeException {

        Recorded(String outcome) {
            super(outcome, null, false, false);
        }
    }

    /**
     * Every function, answering in words what each was given, a value as itself and a refusal as a {@link Recorded},
     * and failing the test unless a refusal is handed the caller's own sequence and range, or for octets a sequence
     * whose every character is the octet of its value.
     */
    static final class Recording implements Inet4AddressValue<String>, Inet6AddressValue<String>,
            Inet4AddressFormat.ReadRefusal, Inet6AddressFormat.ReadRefusal, CidrInet4NetworkValue<String>,
            CidrInet6NetworkValue<String>, CidrInet4NetworkFormat.ReadRefusal, CidrInet6NetworkFormat.ReadRefusal,
            MacAddressValue<String>, MacAddressFormat.ReadRefusal {

        private Object expected;
        private int from;
        private int to;

        /** What the next read is handed: {@code expected}'s range {@code [from, to)}. */
        void expect(Object expected, int from, int to) {
            this.expected = expected;
            this.from = from;
            this.to = to;
        }

        @Override
        public String of(int address) {
            return "value " + address;
        }

        @Override
        public String of(long high, long low) {
            return "value " + high + " " + low;
        }

        @Override
        public String of(int address, int prefixLength) {
            return "value " + address + " " + prefixLength;
        }

        @Override
        public String of(long high, long low, int prefixLength) {
            return "value " + high + " " + low + " " + prefixLength;
        }

        @Override
        public String of(long address) {
            return "value " + address;
        }

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, Inet4AddressFormat format,
                InternetAddressSyntaxException.Reason reason, int index) {
            check(text, from, to);
            return new Recorded("syntax " + reason + " at " + index);
        }

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, Inet6AddressFormat format,
                InternetAddressSyntaxException.Reason reason, int index) {
            check(text, from, to);
            return new Recorded("syntax " + reason + " at " + index);
        }

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                CidrSyntaxException.Reason reason, int index) {
            check(text, from, to);
            return new Recorded("syntax " + reason + " at " + index);
        }

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                CidrSyntaxException.Reason reason, int index) {
            check(text, from, to);
            return new Recorded("syntax " + reason + " at " + index);
        }

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, MacAddressFormat format,
                MacAddressSyntaxException.Reason reason, int index) {
            check(text, from, to);
            return new Recorded("syntax " + format.width().bits() + " " + reason + " at " + index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, Inet4AddressFormat format,
                InternetAddressConstraintException.Constraint constraint) {
            check(text, from, to);
            return new Recorded("constraint " + constraint);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, Inet6AddressFormat format,
                InternetAddressConstraintException.Constraint constraint) {
            check(text, from, to);
            return new Recorded("constraint " + constraint);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                CidrConstraintException.Constraint constraint) {
            check(text, from, to);
            return new Recorded("constraint " + constraint);
        }

        @Override
        public RuntimeException hostBits(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                long prefixLength) {
            check(text, from, to);
            return new Recorded("constraint " + CidrConstraintException.Constraint.ZERO_HOST_BITS);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                CidrConstraintException.Constraint constraint) {
            check(text, from, to);
            return new Recorded("constraint " + constraint);
        }

        @Override
        public RuntimeException hostBits(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                long prefixLength) {
            check(text, from, to);
            return new Recorded("constraint " + CidrConstraintException.Constraint.ZERO_HOST_BITS);
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, CidrInet4NetworkFormat format,
                CidrConstraintException.Constraint constraint, long prefixLength, long bound) {
            check(text, from, to);
            return new Recorded("constraint " + constraint + " " + prefixLength + " of " + bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, CidrInet6NetworkFormat format,
                CidrConstraintException.Constraint constraint, long prefixLength, long bound) {
            check(text, from, to);
            return new Recorded("constraint " + constraint + " " + prefixLength + " of " + bound);
        }

        private void check(CharSequence text, int from, int to) {
            if (from != this.from || to != this.to) {
                fail("the refusal was handed [" + from + ", " + to + ")");
            }
            if (expected instanceof byte[] octets) {
                assertEquals(octets.length, text.length());
                for (int i = 0; i < octets.length; i++) {
                    if (text.charAt(i) != (char) (octets[i] & 0xFF)) {
                        fail("the refusal's sequence holds another character at " + i);
                    }
                }
            } else if (text != expected) {
                fail("the refusal was handed another sequence");
            }
        }
    }
}
