package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigInteger;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * The write rule over generated texts: a value a format's own read answers is a value its write writes, and the read of
 * what it wrote answers an equal value. And {@code isWritable} answers exactly whether the write succeeds, for a format
 * of every option, of a value read under wider options, and of parts out of range. The texts are seeded, so a failure
 * names a text that fails again.
 */
class WriteRuleTest {

    private static final long SEED = 20_261_226L;
    private static final int TEXTS = 3_000;
    private static final HexFormat HEX = HexFormat.of();

    // The characters of an internationalized label, each a PVALID code point of IDNA2008 in a left-to-right script.
    private static final String[] U_LABEL_PARTS = {"é", "ü", "ñ", "ç", "ø", "å", "ж", "д", "β", "λ", "日本", "中文",
        "한", "ภ", "ä"};
    private static final String LDH = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";

    private final Random random = new Random(SEED);

    /** What one family's run found: each text that broke the rule, and how many texts the format admitted. */
    private static final class Run {

        final String family;
        final List<String> broken = new ArrayList<>();
        int admitted;

        Run(String family) {
            this.family = family;
        }

        void check(int least) {
            assertEquals(List.of(), broken.subList(0, Math.min(broken.size(), 20)), family + ": " + broken.size()
                    + " texts break the rule");
            assertTrue(admitted >= least, family + ": only " + admitted + " texts admitted, of " + least + " wanted");
        }
    }

    /**
     * Holds the write rule of one format over {@code texts}: for each text its read admits, {@code isWritable} of the
     * value is true, the write succeeds, and the read of what it wrote is equal, by {@code key}.
     */
    private static <T> void rule(Run run, List<String> texts, Function<String, Optional<T>> read,
            Predicate<T> writable, BiConsumer<StringBuilder, T> write, Function<T, Object> key) {
        for (String text : texts) {
            Optional<T> value = read.apply(text);
            if (value.isEmpty()) {
                continue;
            }
            run.admitted++;
            if (!writable.test(value.get())) {
                run.broken.add(describe(text) + ": isWritable answered false");
                continue;
            }
            StringBuilder sink = new StringBuilder();
            try {
                write.accept(sink, value.get());
            } catch (RuntimeException e) {
                run.broken.add(describe(text) + ": the write refused it: " + e);
                continue;
            }
            Optional<T> back = read.apply(sink.toString());
            if (back.isEmpty()) {
                run.broken.add(describe(text) + ": the read refused the text written, " + describe(sink.toString()));
            } else if (!key.apply(back.get()).equals(key.apply(value.get()))) {
                run.broken.add(describe(text) + ": the text written, " + describe(sink.toString()) + ", reads "
                        + key.apply(back.get()) + ", not " + key.apply(value.get()));
            }
        }
    }

    /**
     * Holds that {@code isWritable} of each value answers whether the write succeeds, and that a value written reads
     * back to an equal value, through the same format.
     */
    private static <T> void agreement(Run run, List<T> values, Predicate<T> writable,
            BiConsumer<StringBuilder, T> write, Function<String, Optional<T>> read, Function<T, Object> key) {
        for (T value : values) {
            boolean answered = writable.test(value);
            StringBuilder sink = new StringBuilder();
            boolean wrote;
            try {
                write.accept(sink, value);
                wrote = true;
            } catch (RuntimeException e) {
                wrote = false;
                if (!sink.isEmpty()) {
                    run.broken.add(key.apply(value) + ": the write refused and left " + describe(sink.toString()));
                }
            }
            if (answered != wrote) {
                run.broken.add(key.apply(value) + ": isWritable answered " + answered + ", and the write "
                        + (wrote ? "wrote " + describe(sink.toString()) : "refused"));
                continue;
            }
            run.admitted += wrote ? 1 : 0;
            if (wrote && read != null) {
                Optional<T> back = read.apply(sink.toString());
                if (back.isEmpty() || !key.apply(back.get()).equals(key.apply(value))) {
                    run.broken.add(key.apply(value) + ": the text written, " + describe(sink.toString())
                            + ", reads " + back.map(key));
                }
            }
        }
    }

    /** Whether {@code isWritable} of parts answers whether their write succeeds, over every such parts. */
    private static void parts(Run run, String name, boolean answered, Runnable write) {
        boolean wrote;
        try {
            write.run();
            wrote = true;
        } catch (RuntimeException e) {
            wrote = false;
        }
        if (answered != wrote) {
            run.broken.add(name + ": isWritable answered " + answered + ", and the write " + (wrote ? "wrote"
                    : "refused"));
        }
        run.admitted += wrote ? 1 : 0;
    }

    private static String describe(String text) {
        StringBuilder out = new StringBuilder("\"");
        text.codePoints().forEach(c -> {
            if (c >= 0x20 && c < 0x7F && c != '"' && c != '\\') {
                out.appendCodePoint(c);
            } else {
                out.append(String.format("\\u{%X}", c));
            }
        });
        return out.append('"').toString();
    }

    private List<String> texts(Supplier<String> generate) {
        List<String> texts = new ArrayList<>(TEXTS);
        for (int i = 0; i < TEXTS; i++) {
            texts.add(generate.get());
        }
        return texts;
    }

    // The generators. Each makes texts of the shapes its type takes, most of them admitted, some not.

    private int pick(int bound) {
        return random.nextInt(bound);
    }

    private boolean chance(int percent) {
        return random.nextInt(100) < percent;
    }

    private String ipv4() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            if (i > 0) {
                text.append('.');
            }
            int octet = chance(30) ? pick(11) : chance(3) ? 256 + pick(50) : pick(256);
            text.append(chance(2) ? "0" + octet : Integer.toString(octet));
        }
        return text.toString();
    }

    private String group() {
        String hex = Integer.toHexString(chance(30) ? 0 : chance(20) ? pick(16) : pick(0x10000));
        if (chance(10)) {
            hex = "0".repeat(Math.max(0, 4 - hex.length())) + hex;
        }
        return chance(20) ? hex.toUpperCase(java.util.Locale.ROOT) : hex;
    }

    /** RFC 4291's text forms: eight groups, a compressed run, an IPv4 tail, IPv4-mapped, and a few zones. */
    private String ipv6() {
        int shape = pick(10);
        if (shape == 0) {
            return "::ffff:" + ipv4();
        }
        if (shape == 1) {
            return "::" + (chance(50) ? "" : group());
        }
        boolean tail = shape == 2;
        int groups = tail ? 6 : 8;
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < groups; i++) {
            parts.add(group());
        }
        String text;
        if (chance(60)) {
            int start = pick(groups);
            int length = 1 + pick(groups - start);
            String head = String.join(":", parts.subList(0, start));
            String rest = String.join(":", parts.subList(start + length, groups));
            text = head + "::" + rest;
            if (tail) {
                text += (rest.isEmpty() ? "" : ":") + ipv4();
            }
        } else {
            text = String.join(":", parts) + (tail ? ":" + ipv4() : "");
        }
        return chance(2) ? text + "%eth0" : text;
    }

    private String hexOctets(int count, char separator, boolean upper) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                text.append(separator);
            }
            String pair = HEX.toHexDigits((byte) pick(256));
            text.append(upper ? pair.toUpperCase(java.util.Locale.ROOT) : pair);
        }
        return text.toString();
    }

    private String mac() {
        int octets = chance(50) ? 6 : 8;
        String text = hexOctets(octets, chance(50) ? '-' : ':', chance(50));
        return chance(3) ? text.substring(1) : text;
    }

    private String ldhLabel() {
        int length = 1 + pick(chance(5) ? 63 : 12);
        StringBuilder label = new StringBuilder();
        for (int i = 0; i < length; i++) {
            boolean edge = i == 0 || i == length - 1;
            label.append(!edge && chance(8) ? '-' : LDH.charAt(pick(LDH.length())));
        }
        return label.toString();
    }

    private String uLabel() {
        StringBuilder label = new StringBuilder();
        int parts = 1 + pick(3);
        for (int i = 0; i < parts; i++) {
            if (chance(60)) {
                label.append((char) ('a' + pick(26)));
            }
            label.append(U_LABEL_PARTS[pick(U_LABEL_PARTS.length)]);
        }
        return label.toString();
    }

    private String hostName() {
        int labels = 1 + pick(4);
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < labels; i++) {
            parts.add(chance(25) ? uLabel() : ldhLabel());
        }
        if (chance(40)) {
            parts.add(LDH.substring(0, 26).substring(pick(20), 22 + pick(4)));
        }
        String name = String.join(".", parts);
        if (chance(15)) {
            // An A-label form of the same name, where the name is one.
            Optional<HostName> read = HostNameFormat.STANDARD.tryReadHostName(name);
            if (read.isPresent()) {
                name = read.get().ascii();
            }
        }
        return chance(2) ? name + "." : name;
    }

    private String host() {
        return switch (pick(4)) {
            case 0 -> ipv4();
            case 1 -> "[" + ipv6() + "]";
            case 2 -> ipv6();
            default -> hostName();
        };
    }

    private String hostPort() {
        String host = switch (pick(4)) {
            case 0 -> ipv4();
            case 1 -> "[" + ipv6() + "]";
            default -> hostName();
        };
        int shape = pick(10);
        if (shape == 0) {
            return host;
        }
        if (shape == 1) {
            return host + ":";
        }
        int port = chance(3) ? 65_536 + pick(1000) : chance(30) ? pick(1024) : pick(65_536);
        return host + ":" + (chance(3) ? "0" + port : Integer.toString(port));
    }

    private String atom(boolean internationalized) {
        StringBuilder atom = new StringBuilder();
        int length = 1 + pick(8);
        String specials = "!#$%&'*+-/=?^_`{|}~";
        for (int i = 0; i < length; i++) {
            if (internationalized && chance(10)) {
                atom.append(U_LABEL_PARTS[pick(U_LABEL_PARTS.length)]);
            } else if (chance(10)) {
                atom.append(specials.charAt(pick(specials.length())));
            } else {
                atom.append(LDH.charAt(pick(LDH.length())));
            }
        }
        return atom.toString();
    }

    private String mailbox() {
        boolean internationalized = chance(30);
        int atoms = 1 + pick(3);
        List<String> local = new ArrayList<>();
        for (int i = 0; i < atoms; i++) {
            local.add(atom(internationalized));
        }
        String domain = chance(20) ? atom(internationalized) + "." + atom(false) : hostName();
        return String.join(".", local) + (chance(2) ? "" : "@") + domain;
    }

    private static final String UNRESERVED = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-._~";
    private static final String SUB_DELIMS = "!$&'()*+,;=";
    private static final String[] UCSCHARS = {"é", "ü", "日本", "ж", "β", "\uD83D\uDE00"};

    private String referencePart(boolean iri, String extra) {
        StringBuilder part = new StringBuilder();
        int length = pick(10);
        for (int i = 0; i < length; i++) {
            int kind = pick(20);
            if (kind == 0) {
                part.append('%').append(HEX.toHexDigits((byte) pick(256)));
            } else if (kind == 1) {
                part.append('%').append(HEX.toHexDigits((byte) pick(256)).toUpperCase(java.util.Locale.ROOT));
            } else if (kind == 2 && iri) {
                part.append(UCSCHARS[pick(UCSCHARS.length)]);
            } else if (kind == 3) {
                part.append(SUB_DELIMS.charAt(pick(SUB_DELIMS.length())));
            } else if (kind == 4 && !extra.isEmpty()) {
                part.append(extra.charAt(pick(extra.length())));
            } else if (kind == 5 && chance(5)) {
                part.append(chance(50) ? "%G1" : " ");
            } else {
                part.append(UNRESERVED.charAt(pick(UNRESERVED.length())));
            }
        }
        return part.toString();
    }

    private String reference() {
        boolean iri = chance(50);
        StringBuilder text = new StringBuilder();
        boolean absolute = chance(70);
        if (absolute) {
            text.append(List.of("http", "https", "urn", "mailto", "a+b.c-d", "HTTP").get(pick(6))).append(':');
        }
        if (chance(60)) {
            text.append("//");
            if (chance(20)) {
                text.append(referencePart(iri, ":")).append('@');
            }
            text.append(switch (pick(5)) {
                case 0 -> ipv4();
                case 1 -> "[" + ipv6() + "]";
                case 2 -> "[v1.fe" + (chance(50) ? "" : ":x") + "]";
                default -> chance(30) ? referencePart(iri, "") : hostName();
            });
            if (chance(30)) {
                text.append(':').append(chance(10) ? "" : Integer.toString(pick(70_000)));
            }
            text.append('/');
        }
        int segments = pick(4);
        for (int i = 0; i < segments; i++) {
            text.append(i > 0 ? "/" : "").append(referencePart(iri, ":@"));
        }
        if (chance(30)) {
            text.append('?').append(referencePart(iri, ":@/?"));
        }
        if (chance(30)) {
            text.append('#').append(referencePart(iri, ":@/?"));
        }
        return text.toString();
    }

    private String template() {
        StringBuilder text = new StringBuilder();
        int pieces = 1 + pick(5);
        String operators = "+#./;?&";
        for (int i = 0; i < pieces; i++) {
            if (chance(50)) {
                text.append(referencePart(chance(30), "/:?"));
                continue;
            }
            text.append('{');
            if (chance(60)) {
                text.append(operators.charAt(pick(operators.length())));
            }
            int names = 1 + pick(3);
            for (int n = 0; n < names; n++) {
                text.append(n > 0 ? "," : "").append(chance(10) ? "%41b" : "v" + pick(100));
                if (chance(20)) {
                    text.append(':').append(1 + pick(9999));
                } else if (chance(20)) {
                    text.append('*');
                }
            }
            text.append(chance(3) ? "" : "}");
        }
        return text.toString();
    }

    private static String hex(byte[] octets) {
        return HEX.formatHex(octets);
    }

    private static int bits(InetAddress address) {
        return new BigInteger(1, address.getAddress()).intValue();
    }

    private static long high(byte[] octets) {
        return octets.length == 16 ? new BigInteger(1, octets).shiftRight(64).longValue() : 0;
    }

    private static long low(byte[] octets) {
        return new BigInteger(1, octets).longValue();
    }

    @Test
    void anAddressReadIsWrittenAndReadBack() {
        Run four = new Run("IPv4");
        List<String> v4 = texts(this::ipv4);
        rule(four, v4, Inet4AddressFormat.STANDARD::tryReadInet4Address, Inet4AddressFormat.STANDARD::isWritable,
                Inet4AddressFormat.STANDARD::write, InetAddress::getHostAddress);
        rule(four, v4, Inet4AddressFormat.STANDARD::tryReadInet4Address,
                a -> Inet4AddressFormat.STANDARD.isWritable(bits(a)),
                (sink, a) -> Inet4AddressFormat.STANDARD.write(sink, bits(a)), InetAddress::getHostAddress);
        four.check(TEXTS);
        Run six = new Run("IPv6");
        List<String> v6 = texts(this::ipv6);
        rule(six, v6, Inet6AddressFormat.STANDARD::tryReadInet6Address, Inet6AddressFormat.STANDARD::isWritable,
                Inet6AddressFormat.STANDARD::write, a -> hex(a.getAddress()));
        rule(six, v6, Inet6AddressFormat.STANDARD::tryReadInet6Address,
                a -> Inet6AddressFormat.STANDARD.isWritable(high(a.getAddress()), low(a.getAddress())),
                (sink, a) -> Inet6AddressFormat.STANDARD.write(sink, high(a.getAddress()), low(a.getAddress())),
                a -> hex(a.getAddress()));
        six.check(TEXTS);
    }

    @Test
    void anAddressOfEveryOptionIsWritableExactlyWhereItIsWritten() throws Exception {
        Inet4AddressFormat four = Inet4AddressFormat.builder()
                .within(List.of(CidrInet4Network.parse("10.0.0.0/8"), CidrInet4Network.parse("192.0.2.0/24")))
                .excluding(List.of(CidrInet4Network.parse("10.1.0.0/16"))).build();
        Run run = new Run("IPv4 of options");
        List<String> v4 = texts(this::ipv4);
        rule(run, v4, four::tryReadInet4Address, four::isWritable, four::write, InetAddress::getHostAddress);
        List<Inet4Address> values = v4.stream().flatMap(t -> Inet4AddressFormat.STANDARD.tryReadInet4Address(t)
                .stream()).toList();
        agreement(run, values, four::isWritable, four::write, four::tryReadInet4Address, InetAddress::getHostAddress);
        for (Inet4Address value : values) {
            parts(run, value.getHostAddress(), four.isWritable(bits(value)),
                    () -> four.write(new StringBuilder(), bits(value)));
            parts(run, value.getHostAddress() + " into octets", four.isWritable(bits(value)),
                    () -> four.write(new byte[15], 0, bits(value)));
        }
        run.check(100);
        Inet6AddressFormat six = Inet6AddressFormat.builder()
                .within(List.of(CidrInet6Network.parse("::/1"))).excluding(List.of(CidrInet6Network.parse("::/96")))
                .build();
        Run sixRun = new Run("IPv6 of options");
        List<String> v6 = texts(this::ipv6);
        rule(sixRun, v6, six::tryReadInet6Address, six::isWritable, six::write, a -> hex(a.getAddress()));
        List<Inet6Address> sixes = new ArrayList<>(v6.stream().flatMap(t -> Inet6AddressFormat.STANDARD
                .tryReadInet6Address(t).stream()).toList());
        sixes.add(Inet6Address.getByAddress(null, new byte[16], 3));
        agreement(sixRun, sixes, six::isWritable, six::write, six::tryReadInet6Address, a -> hex(a.getAddress())
                + "%" + a.getScopeId());
        for (Inet6Address value : sixes) {
            byte[] octets = value.getAddress();
            parts(sixRun, hex(octets), six.isWritable(high(octets), low(octets)),
                    () -> six.write(new StringBuilder(), high(octets), low(octets)));
            parts(sixRun, hex(octets) + " into octets", six.isWritable(high(octets), low(octets)),
                    () -> six.write(new byte[45], 0, high(octets), low(octets)));
        }
        sixRun.check(100);
    }

    private String network(boolean four) {
        int width = four ? 32 : 128;
        int prefixLength = pick(width + 1);
        String address = four ? ipv4() : ipv6();
        Optional<byte[]> octets = four ? Inet4AddressFormat.STANDARD.tryReadInet4Address(address)
                .map(InetAddress::getAddress) : Inet6AddressFormat.STANDARD.tryReadInet6Address(address)
                .map(InetAddress::getAddress);
        if (octets.isPresent() && chance(85)) {
            BigInteger bits = new BigInteger(1, octets.get());
            BigInteger mask = BigInteger.ONE.shiftLeft(width).subtract(BigInteger.ONE)
                    .xor(BigInteger.ONE.shiftLeft(width - prefixLength).subtract(BigInteger.ONE));
            byte[] masked = bits.and(mask).add(BigInteger.ONE.shiftLeft(width)).toByteArray();
            byte[] prefix = java.util.Arrays.copyOfRange(masked, masked.length - width / 8, masked.length);
            address = four ? new CidrInet4Network(prefix, prefixLength).text().split("/")[0]
                    : new CidrInet6Network(prefix, prefixLength).text().split("/")[0];
        }
        return address + "/" + (chance(2) ? width + 1 + pick(10) : prefixLength);
    }

    @Test
    void aNetworkOfEveryPrefixLengthIsWrittenAndReadBack() {
        for (boolean four : new boolean[] {true, false}) {
            Run run = new Run(four ? "IPv4 networks" : "IPv6 networks");
            List<String> texts = texts(() -> network(four));
            int width = four ? 32 : 128;
            for (int prefixLength = 0; prefixLength <= width; prefixLength++) {
                texts.add((four ? "0.0.0.0/" : "::/") + prefixLength);
                texts.add((four ? "255.255.255.255/" : "ffff:ffff:ffff:ffff:ffff:ffff:ffff:ffff/") + prefixLength);
            }
            if (four) {
                CidrInet4NetworkFormat format = CidrInet4NetworkFormat.STANDARD;
                rule(run, texts, format::tryReadCidrInet4Network, format::isWritable, format::write,
                        CidrInet4Network::text);
                rule(run, texts, format::tryReadCidrInet4Network,
                        n -> format.isWritable((int) low(n.prefix()), n.prefixLength()),
                        (sink, n) -> format.write(sink, (int) low(n.prefix()), n.prefixLength()),
                        CidrInet4Network::text);
            } else {
                CidrInet6NetworkFormat format = CidrInet6NetworkFormat.STANDARD;
                rule(run, texts, format::tryReadCidrInet6Network, format::isWritable, format::write,
                        CidrInet6Network::text);
                rule(run, texts, format::tryReadCidrInet6Network,
                        n -> format.isWritable(high(n.prefix()), low(n.prefix()), n.prefixLength()),
                        (sink, n) -> format.write(sink, high(n.prefix()), low(n.prefix()), n.prefixLength()),
                        CidrInet6Network::text);
            }
            run.check(TEXTS / 2);
        }
    }

    @Test
    void aNetworkOfEveryOptionIsWritableExactlyWhereItIsWritten() {
        CidrInet4NetworkFormat four = CidrInet4NetworkFormat.builder().minPrefix(8).maxPrefix(28)
                .within(List.of(CidrInet4Network.parse("0.0.0.0/1"))).excluding(List.of(CidrInet4Network.parse(
                        "10.0.0.0/8"))).build();
        CidrInet6NetworkFormat six = CidrInet6NetworkFormat.builder().minPrefix(16).maxPrefix(112)
                .within(List.of(CidrInet6Network.parse("::/1"))).excluding(List.of(CidrInet6Network.parse("::/96")))
                .build();
        Run run = new Run("networks of options");
        List<String> v4 = texts(() -> network(true));
        List<String> v6 = texts(() -> network(false));
        rule(run, v4, four::tryReadCidrInet4Network, four::isWritable, four::write, CidrInet4Network::text);
        rule(run, v6, six::tryReadCidrInet6Network, six::isWritable, six::write, CidrInet6Network::text);
        // The value types read host bits set too, which no format writes.
        List<CidrInet4Network> fours = v4.stream().flatMap(t -> CidrInet4Network.tryParse(t).stream()).toList();
        List<CidrInet6Network> sixes = v6.stream().flatMap(t -> CidrInet6Network.tryParse(t).stream()).toList();
        agreement(run, fours, four::isWritable, four::write, four::tryReadCidrInet4Network, CidrInet4Network::text);
        agreement(run, sixes, six::isWritable, six::write, six::tryReadCidrInet6Network, CidrInet6Network::text);
        agreement(run, fours, CidrInet4NetworkFormat.STANDARD::isWritable, CidrInet4NetworkFormat.STANDARD::write,
                CidrInet4NetworkFormat.STANDARD::tryReadCidrInet4Network, CidrInet4Network::text);
        for (CidrInet4Network network : fours) {
            int address = (int) low(network.prefix());
            for (int prefixLength : new int[] {network.prefixLength(), -1, 33, Integer.MIN_VALUE}) {
                parts(run, network.text() + " as /" + prefixLength, four.isWritable(address, prefixLength),
                        () -> four.write(new StringBuilder(), address, prefixLength));
                parts(run, network.text() + " as /" + prefixLength + " into octets",
                        four.isWritable(address, prefixLength),
                        () -> four.write(new byte[18], 0, address, prefixLength));
            }
        }
        for (CidrInet6Network network : sixes) {
            long high = high(network.prefix());
            long low = low(network.prefix());
            for (int prefixLength : new int[] {network.prefixLength(), -1, 129}) {
                parts(run, network.text() + " as /" + prefixLength, six.isWritable(high, low, prefixLength),
                        () -> six.write(new StringBuilder(), high, low, prefixLength));
                parts(run, network.text() + " as /" + prefixLength + " into octets",
                        six.isWritable(high, low, prefixLength),
                        () -> six.write(new byte[49], 0, high, low, prefixLength));
            }
        }
        run.check(100);
    }

    @Test
    void aMacAddressOfEitherWidthIsWrittenAndReadBack() {
        MacAddressFormat eui48 = MacAddressFormat.STANDARD;
        MacAddressFormat eui64 = MacAddressFormat.builder().width(MacAddressFormat.Width.EUI_64).build();
        List<String> texts = texts(this::mac);
        for (MacAddressFormat format : List.of(eui48, eui64)) {
            Run run = new Run("MAC " + format.width());
            rule(run, texts, format::tryReadBytes, format::isWritable, format::write, WriteRuleTest::hex);
            rule(run, texts, format::tryReadBytes, b -> format.isWritable(low(b)),
                    (sink, b) -> format.write(sink, low(b)), WriteRuleTest::hex);
            // Each width is asked the other's octets and numbers, which it does not write.
            List<byte[]> octets = new ArrayList<>();
            for (MacAddressFormat other : List.of(eui48, eui64)) {
                texts.forEach(t -> other.tryReadBytes(t).ifPresent(octets::add));
            }
            agreement(run, octets, format::isWritable, format::write, format::tryReadBytes, WriteRuleTest::hex);
            for (byte[] address : octets) {
                parts(run, hex(address), format.isWritable(low(address)),
                        () -> format.write(new StringBuilder(), low(address)));
                parts(run, hex(address) + " into octets", format.isWritable(low(address)),
                        () -> format.write(new byte[23], 0, low(address)));
            }
            parts(run, "every bit", format.isWritable(-1L), () -> format.write(new StringBuilder(), -1L));
            run.check(TEXTS / 4);
        }
    }

    @Test
    void aHostNameIsWrittenAndReadBack() {
        HostNameFormat ascii = HostNameFormat.builder().allowIdn(false).build();
        List<String> texts = texts(this::hostName);
        Run run = new Run("host names");
        rule(run, texts, HostNameFormat.STANDARD::tryReadHostName, HostNameFormat.STANDARD::isWritable,
                HostNameFormat.STANDARD::write, HostName::ascii);
        rule(run, texts, ascii::tryReadHostName, ascii::isWritable, ascii::write, HostName::ascii);
        List<HostName> names = texts.stream().flatMap(t -> HostNameFormat.STANDARD.tryReadHostName(t).stream())
                .toList();
        agreement(run, names, ascii::isWritable, ascii::write, ascii::tryReadHostName, HostName::ascii);
        run.check(TEXTS / 2);
        assertTrue(names.stream().anyMatch(HostName::isIdn), "no internationalized name was generated");
    }

    @Test
    void aHostIsWrittenAndReadBack() throws Exception {
        HostFormat format = HostFormat.STANDARD;
        Run run = new Run("hosts");
        List<String> texts = texts(this::host);
        rule(run, texts, format::tryReadHost, format::isWritable, format::write, Host::text);
        List<Host> hosts = new ArrayList<>(texts.stream().flatMap(t -> format.tryReadHost(t).stream()).toList());
        hosts.add(new Host.Address(Inet6Address.getByAddress(null, new byte[16], 2)));
        agreement(run, hosts, format::isWritable, format::write, format::tryReadHost, h -> h instanceof Host.Address(
                Inet6Address six) ? h.text() + "%" + six.getScopeId() : h.text());
        for (Host host : hosts) {
            if (host instanceof Host.Address(Inet4Address address)) {
                parts(run, host.text(), format.isWritable(bits(address)),
                        () -> format.write(new StringBuilder(), bits(address)));
            } else if (host instanceof Host.Address(Inet6Address address)) {
                byte[] octets = address.getAddress();
                parts(run, host.text(), format.isWritable(high(octets), low(octets)),
                        () -> format.write(new StringBuilder(), high(octets), low(octets)));
            }
        }
        run.check(TEXTS / 2);
    }

    @Test
    void aHostAndPortOfEveryOptionIsWrittenAndReadBack() {
        HostPortFormat narrow = HostPortFormat.builder().allowIdn(false).allowNoPort(false).minPort(1024)
                .maxPort(49_151).build();
        List<String> texts = texts(this::hostPort);
        Run run = new Run("hosts and ports");
        rule(run, texts, HostPortFormat.STANDARD::tryReadHostPort, HostPortFormat.STANDARD::isWritable,
                HostPortFormat.STANDARD::write, HostPort::text);
        rule(run, texts, narrow::tryReadHostPort, narrow::isWritable, narrow::write, HostPort::text);
        List<HostPort> values = texts.stream().flatMap(t -> HostPortFormat.STANDARD.tryReadHostPort(t).stream())
                .toList();
        for (HostPortFormat format : List.of(HostPortFormat.STANDARD, narrow)) {
            agreement(run, values, format::isWritable, format::write, format::tryReadHostPort, HostPort::text);
            for (HostPort value : values) {
                for (int port : new int[] {value.port().orElse(-1), -2, 65_536, 0, 80, 1024, 49_151, 49_152}) {
                    if (value.host() instanceof Host.Address(Inet4Address address)) {
                        parts(run, value.text() + " as port " + port, format.isWritable(bits(address), port),
                                () -> format.write(new StringBuilder(), bits(address), port));
                    } else if (value.host() instanceof Host.Address(Inet6Address address)) {
                        byte[] octets = address.getAddress();
                        parts(run, value.text() + " as port " + port, format.isWritable(high(octets), low(octets),
                                port), () -> format.write(new StringBuilder(), high(octets), low(octets), port));
                    }
                }
            }
        }
        run.check(TEXTS / 2);
    }

    @Test
    void aMailboxOfEveryOptionIsWrittenAndReadBack() {
        MailboxFormat wide = MailboxFormat.builder().allowDotAtomDomain(true).allowInternationalized(true).build();
        MailboxFormat bounded = MailboxFormat.builder().allowDotAtomDomain(true).minLength(12).maxLength(30).build();
        MailboxFormat international = MailboxFormat.builder().allowInternationalized(true).build();
        MailboxFormat tight = MailboxFormat.builder().allowDotAtomDomain(true).allowInternationalized(true)
                .minLength(18).maxLength(22).build();
        List<String> texts = texts(this::mailbox);
        Run run = new Run("mailboxes");
        List<MailboxFormat> formats = List.of(MailboxFormat.STANDARD, wide, bounded, international, tight);
        for (MailboxFormat format : formats) {
            rule(run, texts, format::tryReadMailbox, format::isWritable, format::write, Mailbox::toString);
        }
        List<Mailbox> values = texts.stream().flatMap(t -> wide.tryReadMailbox(t).stream()).toList();
        for (MailboxFormat format : formats) {
            agreement(run, values, format::isWritable, format::write, format::tryReadMailbox, Mailbox::toString);
        }
        run.check(TEXTS / 2);
    }

    @Test
    void aReferenceOfEveryOptionIsWrittenAndReadBack() {
        IriFormat uri = IriFormat.builder().grammar(Iri.Grammar.URI).build();
        IriFormat narrow = IriFormat.builder().schemes(List.of("http", "https")).allowRelative(false)
                .allowFragment(false).minLength(10).maxLength(60).build();
        IriFormat narrowUri = IriFormat.builder().grammar(Iri.Grammar.URI).schemes(List.of("urn")).build();
        IriFormat tight = IriFormat.builder().minLength(20).maxLength(24).build();
        List<String> texts = texts(this::reference);
        Run run = new Run("references");
        List<IriFormat> formats = List.of(IriFormat.STANDARD, uri, narrow, narrowUri, tight);
        for (IriFormat format : formats) {
            rule(run, texts, format::tryReadIri, format::isWritable, format::write, Iri::text);
        }
        List<Iri> values = texts.stream().flatMap(t -> IriFormat.STANDARD.tryReadIri(t).stream()).toList();
        for (IriFormat format : formats) {
            agreement(run, values, format::isWritable, format::write, format::tryReadIri, Iri::text);
        }
        run.check(TEXTS / 2);
        assertTrue(values.stream().anyMatch(v -> v.text().contains("%")), "no percent-encoding was generated");
    }

    @Test
    void aTemplateOfEveryOptionIsWrittenAndReadBack() {
        UriTemplateFormat narrow = UriTemplateFormat.builder().maxLevel(2).minLength(3).maxLength(25).build();
        UriTemplateFormat one = UriTemplateFormat.builder().maxLevel(1).build();
        UriTemplateFormat tight = UriTemplateFormat.builder().minLength(14).maxLength(18).build();
        List<String> texts = texts(this::template);
        Run run = new Run("templates");
        List<UriTemplateFormat> formats = List.of(UriTemplateFormat.STANDARD, narrow, one, tight);
        for (UriTemplateFormat format : formats) {
            rule(run, texts, format::tryReadUriTemplate, format::isWritable, format::write, UriTemplate::text);
        }
        List<UriTemplate> values = texts.stream().flatMap(t -> UriTemplateFormat.STANDARD.tryReadUriTemplate(t)
                .stream()).toList();
        for (UriTemplateFormat format : formats) {
            agreement(run, values, format::isWritable, format::write, format::tryReadUriTemplate, UriTemplate::text);
        }
        run.check(TEXTS / 2);
    }
}
