package io.ltr8.internet;

import io.ltr8.internet.HubSuite.Case;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.math.BigInteger;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Each of the suite's formats as the library reads and writes it: the class whose methods answer it, the stem of its
 * read of a value, how a format is built from a case's options, how a value it answers is seen as the suite writes
 * it, how a case's {@code value} is made into one, and the writes of such a value. The runner asks each through
 * {@link Entries}, by name.
 */
final class HubKits {

    private HubKits() {
    }

    /** What the caller's own value functions answer: the value they are handed, as the suite writes it. */
    record Seen(Object value) {
    }

    /** How a write is asked: into a sink, into octets, as a check, or as the text it answers. */
    enum Way {
        SINK, ARRAY, CHECK, RETURN
    }

    /**
     * One write or check of a value: of {@code target}, by {@code signature}, given {@code args}, of which a
     * {@link Way#SINK}'s first or last is the sink and an {@link Way#ARRAY}'s the octets and the offset, each left null
     * for the runner to give.
     */
    record Form(Object target, String signature, Way way, Object... args) {
    }

    /** A format of the suite. */
    abstract static class Kit {

        /** The class whose methods read and write it. */
        final Class<?> owner;
        /** The stem of its reads of a value: {@code read} and {@code tryRead} with it. */
        final String type;
        /** The type of its value function, the last parameter of {@code readValue}. */
        final String function;
        /** Its options that judge the value read, which a read again leaves out. */
        final Set<String> onValue;

        Kit(Class<?> owner, String type, String function, Set<String> onValue) {
            this.owner = owner;
            this.type = type;
            this.function = function;
            this.onValue = onValue;
        }

        /** The stems of the reads it is asked. */
        List<String> reads() {
            return List.of("read" + type, "readValue", "readString", "tryRead" + type, "tryReadValue",
                    "tryReadString", "isValid");
        }

        /** Whether it reads octets. */
        boolean octets() {
            return true;
        }

        /** Whether it is the format's own class, which has a {@code STANDARD}, a builder and the write of a text. */
        boolean format() {
            return true;
        }

        /** The options every format of it is built with, beyond the case's: a grammar or a width. */
        Map<String, Object> fixed(Case c) {
            return Map.of();
        }

        /** Whether the format's {@code STANDARD} is a parser of the case made with no option. */
        boolean standard(Case c) {
            return format();
        }

        /** The value function given to {@code readValue}, which answers a {@link Seen}. */
        abstract Object function();

        /** A value the library answers, as the suite writes it. */
        abstract Object json(Object value);

        /** A case's {@code value}, made into the library's value. */
        abstract Object make(Object json);

        /** The writes and checks of a value of the format, of {@code format}. */
        abstract List<Form> writes(Object format, Object value);

        /** The plain writes of a value, which take no option and are asked of a case of none. */
        List<Form> plain(Object value) {
            return List.of();
        }

        /** The text a value read writes, where the case states none: a value whose text is the text given. */
        boolean asGiven() {
            return false;
        }

        /** The text again with the case's options that judge no value, as a value for its write again; or null. */
        Object reread(Case c) {
            Map<String, Object> kept = new LinkedHashMap<>();
            if (c.options() != null) {
                c.options().forEach((option, v) -> {
                    if (!onValue.contains(option)) {
                        kept.put(option, v);
                    }
                });
            }
            Object format = build(owner, fixed(c), kept, null, null);
            return Entries.ask("again", format, "read" + type + "(CharSequence)", c.input());
        }

        /** The bound a length the case names is held to: the option, or its default. */
        Long bound(Case c, String constraint) {
            return c.option(constraint) instanceof BigInteger n ? n.longValueExact() : null;
        }
    }

    // Building a format

    /**
     * The format {@code owner} builds from {@code fixed} and {@code options}, each given to the builder's method of
     * its name in camel case, with the caller's refusals where they are given. A builder or {@code build()} that refuses
     * throws its {@link IllegalArgumentException}.
     */
    static Object build(Class<?> owner, Map<String, Object> fixed, Map<String, Object> options, Object read,
            Object write) {
        try {
            Object builder = owner.getMethod("builder").invoke(null);
            Map<String, Object> all = new LinkedHashMap<>(fixed);
            if (options != null) {
                all.putAll(options);
            }
            for (Map.Entry<String, Object> option : all.entrySet()) {
                Method setter = setter(builder.getClass(), camel(option.getKey()));
                setter.invoke(builder, argument(option.getValue(), setter.getParameterTypes()[0]));
            }
            if (read != null) {
                setter(builder.getClass(), "readRefusal").invoke(builder, read);
                setter(builder.getClass(), "writeRefusal").invoke(builder, write);
            }
            return builder.getClass().getMethod("build").invoke(builder);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException refused) {
                throw refused;
            }
            throw new IllegalStateException(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("fault of the reader: " + owner + " has no builder of the options", e);
        }
    }

    /** The format of the case's options built with the caller's own refusals. */
    static Object caller(Kit kit, Case c) {
        Class<?> builder;
        try {
            builder = kit.owner.getMethod("builder").getReturnType();
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
        Object read = HubAnswers.refusal(setter(builder, "readRefusal").getParameterTypes()[0]);
        Object write = HubAnswers.refusal(setter(builder, "writeRefusal").getParameterTypes()[0]);
        return build(kit.owner, kit.fixed(c), c.options(), read, write);
    }

    private static Method setter(Class<?> builder, String name) {
        for (Method m : builder.getMethods()) {
            if (m.getName().equals(name) && m.getParameterCount() == 1) {
                return m;
            }
        }
        throw new IllegalStateException("fault of the reader: the builder " + builder + " has no " + name);
    }

    private static String camel(String option) {
        StringBuilder name = new StringBuilder();
        boolean up = false;
        for (char ch : option.toCharArray()) {
            if (ch == '_') {
                up = true;
            } else {
                name.append(up ? Character.toUpperCase(ch) : ch);
                up = false;
            }
        }
        return name.toString();
    }

    /**
     * An option's value as the builder takes it: a boolean, a {@code long}, an {@code int}, which takes a figure
     * beyond its range as the nearest it holds, that being outside every bound such an option admits, a list of
     * networks or of texts.
     */
    private static Object argument(Object value, Class<?> type) {
        if (type == long.class) {
            return ((BigInteger) value).longValueExact();
        }
        if (type == int.class) {
            long figure = ((BigInteger) value).longValueExact();
            return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, figure));
        }
        if (type == List.class) {
            List<CidrNetwork> networks = new ArrayList<>();
            for (Object text : (List<?>) value) {
                String network = (String) text;
                // A network of the other family is passed as it is, for build() to refuse.
                networks.add(network.indexOf(':') >= 0 ? CidrInet6Network.parse(network)
                        : CidrInet4Network.parse(network));
            }
            return networks;
        }
        if (type == java.util.Collection.class) {
            return ((List<?>) value).stream().map(String.class::cast).toList();
        }
        return value;
    }

    // Values as the suite writes them

    static String hex(byte[] octets) {
        return HexFormat.of().formatHex(octets);
    }

    /** The low {@code octets} octets of {@code bits}. */
    static String hex(long bits, int octets) {
        return HexFormat.of().toHexDigits(bits, octets * 2);
    }

    static byte[] unhex(Object hex) {
        return HexFormat.of().parseHex((String) hex);
    }

    /** The first eight of 16 octets as a number. */
    static long high(byte[] octets) {
        return new BigInteger(1, octets).shiftRight(64).longValue();
    }

    /** The last eight octets, or all of fewer, as a number. */
    static long low(byte[] octets) {
        return new BigInteger(1, octets).longValue();
    }

    private static InetAddress address(byte[] octets) {
        try {
            // The JDK's getByAddress answers an Inet4Address for an IPv4-mapped address; this factory does not.
            return octets.length == 4 ? InetAddress.getByAddress(octets) : Inet6Address.getByAddress(null, octets, -1);
        } catch (UnknownHostException e) {
            throw new IllegalArgumentException(e);
        }
    }

    static Object network(String address, int prefixLength) {
        return Map.of("address", address, "prefix_length", BigInteger.valueOf(prefixLength));
    }

    static Object addressValue(String kind, String octets) {
        return Map.of("kind", kind, "octets", octets);
    }

    static Object name(HostName name, boolean kind) {
        Map<String, Object> value = new HashMap<>(Map.of("ascii", name.ascii(), "unicode", name.unicode()));
        if (kind) {
            value.put("kind", "name");
        }
        return value;
    }

    static Object host(Object host) {
        if (host instanceof HostName name) {
            return name(name, true);
        }
        InetAddress address = ((Host.Address) host).address();
        return addressValue(address instanceof Inet4Address ? "ipv4" : "ipv6", hex(address.getAddress()));
    }

    static Object hostPort(Object host, int port) {
        return port < 0 ? Map.of("host", host) : Map.of("host", host, "port", BigInteger.valueOf(port));
    }

    static Object reference(Iri iri) {
        Map<String, Object> value = new LinkedHashMap<>();
        iri.scheme().ifPresent(s -> value.put("scheme", s));
        iri.authority().ifPresent(a -> {
            a.userinfo().ifPresent(u -> value.put("userinfo", u));
            value.put("host", a.host().text());
            value.put("host_kind", a.host().kind().name().toLowerCase(Locale.ROOT).replace('_', '-'));
            a.port().ifPresent(p -> value.put("port", p));
        });
        value.put("path", iri.path());
        iri.query().ifPresent(q -> value.put("query", q));
        iri.fragment().ifPresent(f -> value.put("fragment", f));
        value.put("relative", iri.isRelative());
        return value;
    }

    /**
     * A host name made from the suite's value, read from its {@code unicode} and held to its {@code ascii}: the one
     * public way a name is made. A value whose {@code ascii} another name reads is no value of the suite.
     */
    static HostName hostName(Object json) {
        Map<?, ?> value = (Map<?, ?>) json;
        HostName name = HostNameFormat.STANDARD.readHostName((String) value.get("unicode"));
        if (!name.ascii().equals(value.get("ascii"))) {
            throw new IllegalArgumentException("fault of the suite: the host name " + value.get("unicode")
                    + " reads with the A-labels " + name.ascii() + ", not " + value.get("ascii"));
        }
        return name;
    }

    static Host hostOf(Object json) {
        Map<?, ?> value = (Map<?, ?>) json;
        return value.get("kind").equals("name") ? hostName(value) : new Host.Address(address(unhex(value.get("octets"))));
    }

    // The kits

    static final Map<String, Kit> KITS = kits();

    private static Map<String, Kit> kits() {
        Map<String, Kit> kits = new HashMap<>();
        kits.put("ipv4", new Kit(Ipv4AddressFormat.class, "Inet4Address", "Inet4AddressValue",
                Set.of("within", "excluding")) {
            @Override
            Object function() {
                return (Inet4AddressValue<Object>) bits -> new Seen(hex(bits, 4));
            }

            @Override
            Object json(Object value) {
                return hex(((Inet4Address) value).getAddress());
            }

            @Override
            Object make(Object json) {
                return address(unhex(json));
            }

            @Override
            List<Form> writes(Object format, Object value) {
                int bits = (int) low(((Inet4Address) value).getAddress());
                return List.of(new Form(format, "write(StringBuilder, Inet4Address)", Way.SINK, null, value),
                        new Form(format, "write(StringBuilder, int)", Way.SINK, null, bits),
                        new Form(format, "write(byte[], int, int)", Way.ARRAY, null, null, bits),
                        new Form(format, "isWritable(Inet4Address)", Way.CHECK, value),
                        new Form(format, "isWritable(int)", Way.CHECK, bits));
            }

            @Override
            List<Form> plain(Object value) {
                return List.of(new Form(InternetAddress.class, "text(Inet4Address)", Way.RETURN, value));
            }
        });
        kits.put("ipv6", new Kit(Ipv6AddressFormat.class, "Inet6Address", "Inet6AddressValue",
                Set.of("within", "excluding")) {
            @Override
            Object function() {
                return (Inet6AddressValue<Object>) (high, low) -> new Seen(hex(high, 8) + hex(low, 8));
            }

            @Override
            Object json(Object value) {
                return hex(((Inet6Address) value).getAddress());
            }

            @Override
            Object make(Object json) {
                return address(unhex(json));
            }

            @Override
            List<Form> writes(Object format, Object value) {
                byte[] octets = ((Inet6Address) value).getAddress();
                long high = high(octets);
                long low = low(octets);
                return List.of(new Form(format, "write(StringBuilder, Inet6Address)", Way.SINK, null, value),
                        new Form(format, "write(StringBuilder, long, long)", Way.SINK, null, high, low),
                        new Form(format, "write(byte[], int, long, long)", Way.ARRAY, null, null, high, low),
                        new Form(format, "isWritable(Inet6Address)", Way.CHECK, value),
                        new Form(format, "isWritable(long, long)", Way.CHECK, high, low));
            }

            @Override
            List<Form> plain(Object value) {
                return List.of(new Form(InternetAddress.class, "text(Inet6Address)", Way.RETURN, value));
            }
        });
        kits.put("cidr4-network", new NetworkKit(Ipv4NetworkFormat.class, "CidrInet4Network", 4));
        kits.put("cidr6-network", new NetworkKit(Ipv6NetworkFormat.class, "CidrInet6Network", 16));
        kits.put("cidr4", new StaticsKit(CidrInet4Network.class, 4));
        kits.put("cidr6", new StaticsKit(CidrInet6Network.class, 16));
        kits.put("eui48", new EuiKit(EuiFormat.Width.EUI_48));
        kits.put("eui64", new EuiKit(EuiFormat.Width.EUI_64));
        kits.put("host-name", new Kit(HostNameFormat.class, "HostName", "HostNameValue", Set.of("allow_idn")) {
            @Override
            Object function() {
                return (HostNameValue<Object>) (text, from, to, idn) ->
                        new Seen(name(HostName.value().of(text, from, to, idn), false));
            }

            @Override
            Object json(Object value) {
                return name((HostName) value, false);
            }

            @Override
            Object make(Object json) {
                return hostName(json);
            }

            @Override
            List<Form> writes(Object format, Object value) {
                return List.of(new Form(format, "write(StringBuilder, HostName)", Way.SINK, null, value),
                        new Form(format, "isWritable(HostName)", Way.CHECK, value));
            }
        });
        kits.put("host", new Kit(HostFormat.class, "Host", "HostValue", Set.of()) {
            @Override
            Object function() {
                return HostValue.of(
                        (text, from, to, idn) -> new Seen(name(HostName.value().of(text, from, to, idn), true)),
                        bits -> new Seen(addressValue("ipv4", hex(bits, 4))),
                        (high, low) -> new Seen(addressValue("ipv6", hex(high, 8) + hex(low, 8))));
            }

            @Override
            Object json(Object value) {
                return host(value);
            }

            @Override
            Object make(Object json) {
                return hostOf(json);
            }

            @Override
            List<Form> writes(Object format, Object value) {
                List<Form> forms = new ArrayList<>(List.of(new Form(format, "write(StringBuilder, Host)", Way.SINK,
                        null, value), new Form(format, "isWritable(Host)", Way.CHECK, value)));
                if (value instanceof Host.Address a) {
                    forms.add(new Form(format, "write(StringBuilder, Host.Address)", Way.SINK, null, a));
                    forms.add(new Form(format, "isWritable(Host.Address)", Way.CHECK, a));
                    byte[] octets = a.address().getAddress();
                    if (octets.length == 4) {
                        forms.add(new Form(format, "write(StringBuilder, int)", Way.SINK, null, (int) low(octets)));
                        forms.add(new Form(format, "isWritable(int)", Way.CHECK, (int) low(octets)));
                    } else {
                        forms.add(new Form(format, "write(StringBuilder, long, long)", Way.SINK, null, high(octets),
                                low(octets)));
                        forms.add(new Form(format, "isWritable(long, long)", Way.CHECK, high(octets), low(octets)));
                    }
                }
                return forms;
            }
        });
        kits.put("host-port", new Kit(HostPortFormat.class, "HostPort", "HostPortValue",
                Set.of("allow_idn", "allow_no_port", "min_port", "max_port")) {
            @Override
            Object function() {
                return new HostPortValue<Object>() {
                    @Override
                    public Object name(CharSequence text, int from, int to, boolean idn, int port) {
                        return new Seen(hostPort(HubKits.name(HostName.value().of(text, from, to, idn), true), port));
                    }

                    @Override
                    public Object ipv4(int bits, int port) {
                        return new Seen(hostPort(addressValue("ipv4", hex(bits, 4)), port));
                    }

                    @Override
                    public Object ipv6(long high, long low, int port) {
                        return new Seen(hostPort(addressValue("ipv6", hex(high, 8) + hex(low, 8)), port));
                    }
                };
            }

            @Override
            Object json(Object value) {
                HostPort hostPort = (HostPort) value;
                return hostPort(host(hostPort.host()), hostPort.port().orElse(-1));
            }

            @Override
            Object make(Object json) {
                Map<?, ?> value = (Map<?, ?>) json;
                Host host = hostOf(value.get("host"));
                return value.get("port") instanceof BigInteger port ? HostPort.of(host, port.intValueExact())
                        : HostPort.of(host);
            }

            @Override
            List<Form> writes(Object format, Object value) {
                HostPort hostPort = (HostPort) value;
                int port = hostPort.port().orElse(-1);
                List<Form> forms = new ArrayList<>(List.of(new Form(format, "write(StringBuilder, HostPort)", Way.SINK,
                        null, value), new Form(format, "isWritable(HostPort)", Way.CHECK, value)));
                if (hostPort.host() instanceof Host.Address a) {
                    byte[] octets = a.address().getAddress();
                    if (octets.length == 4) {
                        forms.add(new Form(format, "write(StringBuilder, int, int)", Way.SINK, null, (int) low(octets),
                                port));
                        forms.add(new Form(format, "isWritable(int, int)", Way.CHECK, (int) low(octets), port));
                    } else {
                        forms.add(new Form(format, "write(StringBuilder, long, long, int)", Way.SINK, null,
                                high(octets), low(octets), port));
                        forms.add(new Form(format, "isWritable(long, long, int)", Way.CHECK, high(octets), low(octets),
                                port));
                    }
                }
                return forms;
            }
        });
        kits.put("mailbox", new Kit(MailboxFormat.class, "Mailbox", "MailboxValue", Set.of()) {
            @Override
            Object function() {
                return (MailboxValue<Object>) (text, from, to, at) -> new Seen(json(Mailbox.value().of(text, from, to,
                        at)));
            }

            @Override
            Object json(Object value) {
                Mailbox mailbox = (Mailbox) value;
                return Map.of("domain", mailbox.domain(), "local_part", mailbox.localPart());
            }

            @Override
            Object make(Object json) {
                throw new IllegalStateException("fault of the suite: a mailbox has no value case");
            }

            @Override
            List<Form> writes(Object format, Object value) {
                return List.of(new Form(format, "write(StringBuilder, Mailbox)", Way.SINK, null, value),
                        new Form(format, "isWritable(Mailbox)", Way.CHECK, value));
            }

            @Override
            boolean asGiven() {
                return true;
            }

            @Override
            Long bound(Case c, String constraint) {
                Long set = super.bound(c, constraint);
                return set != null || !constraint.equals("max_length") ? set : 1_024L;
            }
        });
        kits.put("uri-reference", new ReferenceKit(Iri.Grammar.URI));
        kits.put("iri-reference", new ReferenceKit(Iri.Grammar.IRI));
        kits.put("uri-template", new Kit(UriTemplateFormat.class, "UriTemplate", "UriTemplateValue",
                Set.of("max_level")) {
            @Override
            boolean octets() {
                return false;
            }

            @Override
            Object function() {
                return (UriTemplateValue<Object>) (text, from, to, level) ->
                        new Seen(json(UriTemplate.NEW.of(text, from, to, level)));
            }

            @Override
            Object json(Object value) {
                UriTemplate template = (UriTemplate) value;
                return Map.of("level", BigInteger.valueOf(template.level()), "variables", template.variables());
            }

            @Override
            Object make(Object json) {
                throw new IllegalStateException("fault of the suite: a template has no value case");
            }

            @Override
            List<Form> writes(Object format, Object value) {
                return List.of(new Form(format, "write(StringBuilder, UriTemplate)", Way.SINK, null, value),
                        new Form(format, "isWritable(UriTemplate)", Way.CHECK, value));
            }

            @Override
            boolean asGiven() {
                return true;
            }

            @Override
            Long bound(Case c, String constraint) {
                Long set = super.bound(c, constraint);
                return set != null || !constraint.equals("max_length") ? set : 8_192L;
            }
        });
        return Map.copyOf(kits);
    }

    /** A network's format, which holds every network to zero host bits. */
    private static final class NetworkKit extends Kit {

        private final int width;

        NetworkKit(Class<?> owner, String type, int width) {
            super(owner, type, type + "Value", Set.of("min_prefix", "max_prefix", "within", "excluding"));
            this.width = width;
        }

        @Override
        Object function() {
            return width == 4
                    ? (CidrInet4NetworkValue<Object>) (bits, length) -> new Seen(network(hex(bits, 4), length))
                    : (CidrInet6NetworkValue<Object>) (high, low, length) ->
                            new Seen(network(hex(high, 8) + hex(low, 8), length));
        }

        @Override
        Object json(Object value) {
            CidrNetwork network = (CidrNetwork) value;
            return network(hex(network.prefix()), network.prefixLength());
        }

        @Override
        Object make(Object json) {
            Map<?, ?> value = (Map<?, ?>) json;
            byte[] prefix = unhex(value.get("address"));
            int length = ((BigInteger) value.get("prefix_length")).intValueExact();
            return width == 4 ? new CidrInet4Network(prefix, length) : new CidrInet6Network(prefix, length);
        }

        @Override
        List<Form> writes(Object format, Object value) {
            CidrNetwork network = (CidrNetwork) value;
            byte[] prefix = network.prefix();
            int length = network.prefixLength();
            if (width == 4) {
                int bits = (int) low(prefix);
                return List.of(new Form(format, "write(StringBuilder, CidrInet4Network)", Way.SINK, null, value),
                        new Form(format, "write(StringBuilder, int, int)", Way.SINK, null, bits, length),
                        new Form(format, "write(byte[], int, int, int)", Way.ARRAY, null, null, bits, length),
                        new Form(format, "isWritable(CidrInet4Network)", Way.CHECK, value),
                        new Form(format, "isWritable(int, int)", Way.CHECK, bits, length));
            }
            long high = high(prefix);
            long low = low(prefix);
            return List.of(new Form(format, "write(StringBuilder, CidrInet6Network)", Way.SINK, null, value),
                    new Form(format, "write(StringBuilder, long, long, int)", Way.SINK, null, high, low, length),
                    new Form(format, "write(byte[], int, long, long, int)", Way.ARRAY, null, null, high, low, length),
                    new Form(format, "isWritable(CidrInet6Network)", Way.CHECK, value),
                    new Form(format, "isWritable(long, long, int)", Way.CHECK, high, low, length));
        }

        /**
         * A network refused by an option or for its host bits, read by the value type's {@code parse}, which admits
         * host bits: the format holds every network to zero host bits, so no format reads one again, and every
         * option of a network judges the value.
         */
        @Override
        Object reread(Case c) {
            return Entries.ask("again", width == 4 ? CidrInet4Network.class : CidrInet6Network.class,
                    "parse(CharSequence)", c.input());
        }
    }

    /**
     * A network read by the value type's statics, which admit host bits, and written by its {@code writeText}: the
     * suite's {@code cidr4} and {@code cidr6}. No format reads such a network; one of octets that are no UTF-8, which
     * no static reads, is asked of the network format of no option, whose reads of octets refuse every such text as the
     * suite states, before any host bit is judged.
     */
    static final class StaticsKit extends Kit {

        private final int width;
        private final NetworkKit format;

        StaticsKit(Class<?> owner, int width) {
            super(owner, width == 4 ? "CidrInet4Network" : "CidrInet6Network", null, Set.of());
            this.width = width;
            this.format = new NetworkKit(width == 4 ? Ipv4NetworkFormat.class : Ipv6NetworkFormat.class, type, width);
        }

        NetworkKit octetsKit() {
            return format;
        }

        @Override
        List<String> reads() {
            return List.of("parse", "tryParse", "isWellFormed");
        }

        @Override
        boolean octets() {
            return false;
        }

        @Override
        boolean format() {
            return false;
        }

        @Override
        Object function() {
            return null;
        }

        @Override
        Object json(Object value) {
            return format.json(value);
        }

        @Override
        Object make(Object json) {
            return format.make(json);
        }

        @Override
        List<Form> writes(Object ignored, Object value) {
            return List.of();
        }

        @Override
        List<Form> plain(Object value) {
            CidrNetwork network = (CidrNetwork) value;
            byte[] prefix = network.prefix();
            int length = network.prefixLength();
            if (width == 4) {
                int bits = (int) low(prefix);
                return List.of(new Form(owner, "writeText(int, int, byte[], int)", Way.ARRAY, bits, length, null, null),
                        new Form(owner, "writeText(int, int, StringBuilder)", Way.SINK, bits, length, null));
            }
            return List.of(new Form(owner, "writeText(long, long, int, byte[], int)", Way.ARRAY, high(prefix),
                    low(prefix), length, null, null));
        }

        @Override
        Object reread(Case c) {
            return null;
        }
    }

    private static final class EuiKit extends Kit {

        private final EuiFormat.Width width;
        private final int octets;

        EuiKit(EuiFormat.Width width) {
            super(EuiFormat.class, "Bytes", "MacAddressValue", Set.of());
            this.width = width;
            this.octets = width.bits() / 8;
        }

        @Override
        List<String> reads() {
            return List.of("readBytes", "readLong", "readValue", "readString", "tryReadBytes", "tryReadLong",
                    "tryReadValue", "tryReadString", "isValid");
        }

        @Override
        Map<String, Object> fixed(Case c) {
            return Map.of("width", width);
        }

        @Override
        boolean standard(Case c) {
            return width == EuiFormat.Width.EUI_48;
        }

        @Override
        Object function() {
            return (MacAddressValue<Object>) address -> new Seen(hex(address, octets));
        }

        @Override
        Object json(Object value) {
            return value instanceof Long address ? hex(address, octets) : hex((byte[]) value);
        }

        @Override
        Object make(Object json) {
            return unhex(json);
        }

        @Override
        List<Form> writes(Object format, Object value) {
            byte[] address = (byte[]) value;
            long bits = low(address);
            return List.of(new Form(format, "write(StringBuilder, byte[])", Way.SINK, null, address),
                    new Form(format, "write(StringBuilder, long)", Way.SINK, null, bits),
                    new Form(format, "write(byte[], int, long)", Way.ARRAY, null, null, bits),
                    new Form(format, "isWritable(byte[])", Way.CHECK, address),
                    new Form(format, "isWritable(long)", Way.CHECK, bits));
        }
    }

    private static final class ReferenceKit extends Kit {

        private final Iri.Grammar grammar;

        ReferenceKit(Iri.Grammar grammar) {
            super(IriFormat.class, "Iri", "IriValue", Set.of("schemes", "allow_relative", "allow_fragment"));
            this.grammar = grammar;
        }

        @Override
        Map<String, Object> fixed(Case c) {
            return Map.of("grammar", grammar);
        }

        @Override
        boolean standard(Case c) {
            return grammar == Iri.Grammar.IRI;
        }

        @Override
        Object function() {
            return (IriValue<Object>) (text, from, to, schemeEnd, userinfoEnd, hostFrom, hostTo, kind, portAt, pathFrom,
                    queryAt, fragmentAt) -> new Seen(reference(Iri.of(text, from, to, schemeEnd, userinfoEnd, hostFrom,
                    hostTo, kind, portAt, pathFrom, queryAt, fragmentAt)));
        }

        @Override
        Object json(Object value) {
            return reference((Iri) value);
        }

        @Override
        Object make(Object json) {
            throw new IllegalStateException("fault of the suite: a reference has no value case");
        }

        @Override
        List<Form> writes(Object format, Object value) {
            return List.of(new Form(format, "write(StringBuilder, Iri)", Way.SINK, null, value),
                    new Form(format, "isWritable(Iri)", Way.CHECK, value));
        }

        @Override
        boolean asGiven() {
            return true;
        }

        @Override
        Long bound(Case c, String constraint) {
            Long set = super.bound(c, constraint);
            return set != null || !constraint.equals("max_length") ? set : 8_192L;
        }
    }

    /** {@link Kit#json}, of a value or of what a value function answered. */
    static Object seen(Kit kit, Object answer) {
        return answer instanceof Seen seen ? seen.value() : kit.json(answer);
    }
}
