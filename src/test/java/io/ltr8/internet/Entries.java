package io.ltr8.internet;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.CharBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Every question the runner asks the library, asked by its name: the class, the method's own name and its parameter
 * types, and the site, what it is asked of. {@link #ask} finds the method by that name and calls it, so the name told
 * is always the method called: a call cannot be swapped for a sibling without its name changing, and the case's names
 * then fall short of what its shape requires ({@link HubVectorsTest#required}). The methods a name may give are each
 * class's public ones, found by reflection, so no public form is asked under another's name.
 *
 * <p>A test may plant one entry point wrong, by its full name with its site ({@link #plant}): its value, its quiet
 * answer, a part of its refusal, the range it is handed, the sink a refused write leaves, or the telling of its name.
 * The runner must see each.
 */
final class Entries {

    /** How a planted entry point answers wrongly. */
    enum Plant {
        /** A value or a text other than the one read or written, a check turned over, an end one longer. */
        VALUE,
        /** A quiet read that answers where it refused, or nothing where it read; a check turned over. */
        QUIET,
        /** A refusal's reason, its index, its constraint, its count, its bound, or its kind. */
        REASON, INDEX, CONSTRAINT, COUNT, BOUND, KIND,
        /** A refused write that writes into its sink or its array. */
        SINK,
        /**
         * A write that answered and wrote outside the place it was given: into octets before its offset, or over what its
         * sink held.
         */
        OUTSIDE,
        /** A ranged read asked from 0, or to the end of the text about the range. */
        FROM_ZERO, TO_END,
        /** The name left untold, or told twice. */
        DROP, TWICE
    }

    /** The planted entry point, by its full name, and how it answers. */
    record Planted(String name, Plant plant) {
    }

    /** A refusal with a plant on it, which {@link HubAnswers#refused} answers wrongly. */
    static final class Spoiled extends RuntimeException {

        final transient RuntimeException refusal;
        final transient Plant plant;

        Spoiled(RuntimeException refusal, Plant plant) {
            super(null, null, false, false);
            this.refusal = refusal;
            this.plant = plant;
        }
    }

    /** A value that no read answers, which a quiet read planted to answer gives. */
    static final Object FILLER = "a planted answer";

    private static Planted planted;
    /** The names the case being judged was asked through; null outside a case. */
    private static Set<String> asked;
    /** How often each name was asked since {@link #reset}. */
    private static final Map<String, Integer> COUNTED = new TreeMap<>();
    private static final Map<Class<?>, Map<String, Method>> METHODS = new HashMap<>();

    private Entries() {
    }

    static void plant(Planted plant) {
        planted = plant;
    }

    /** What a call answered, as {@link #outcomes} records it: what a plant needs to be seen. */
    enum Outcome {
        /** An answer that is no empty {@code Optional}. */
        PRESENT,
        /** An {@code Optional}, an {@code OptionalLong} or a boolean. */
        QUIET,
        /** A refusal of a reason: of the syntax, or of the writer. */
        REASON,
        /** A refusal with an index. */
        INDEX,
        /** A refusal for a constraint. */
        CONSTRAINT,
        /** A refusal for a limit, of its figure. */
        LIMIT,
        /** Any refusal. */
        REFUSED,
        /** A refusal of a write into a sink or octets. */
        SINK,
        /** A write into octets or a sink that answered. */
        WRITTEN,
        /**
         * A call of a range of a larger text or of larger octets, from after its start, that answered a value or true,
         * or refused with an index: an answer that a range moved changes.
         */
        FROM,
        /** As {@link #FROM}, to before the larger text's end. */
        TO
    }

    /** Of each name, the cases that answered each outcome, in the order judged; recorded where it is not null. */
    static Map<String, Map<Outcome, List<String>>> outcomes;
    private static String judged;

    /** Starts the names of a case. */
    static void begin(String id) {
        asked = new TreeSet<>();
        judged = id;
    }

    /** Ends the case, answering the names it was asked through. */
    static Set<String> end() {
        Set<String> names = asked == null ? Set.of() : asked;
        asked = null;
        return names;
    }

    static Map<String, Integer> counted() {
        return new TreeMap<>(COUNTED);
    }

    static void reset() {
        COUNTED.clear();
    }

    /** The name of a class as a signature gives it: a nested class after its enclosing one. */
    static String typeName(Class<?> type) {
        if (type.isArray()) {
            return typeName(type.getComponentType()) + "[]";
        }
        Class<?> enclosing = type.getEnclosingClass();
        return enclosing == null ? type.getSimpleName() : typeName(enclosing) + "." + type.getSimpleName();
    }

    /** {@code Owner.method(Type, Type)}, the name of {@code method} without its site. */
    /**
     * Holds a call to what its site names: the text of a site of a place is of the place's class, a {@code String}, a
     * {@code StringBuilder}, a {@code CharBuffer} or octets, and the format of a {@code STANDARD} site is the class's
     * {@code STANDARD} itself, not one built alike.
     */
    static void held(String site, Object target, Class<?> owner, Object[] args) {
        String place = site.startsWith("STANDARD ") || site.startsWith("built ") || site.startsWith("caller ")
                ? site.substring(site.indexOf(' ') + 1) : site;
        Class<?> text = switch (place) {
            case "String" -> String.class;
            case "StringBuilder" -> StringBuilder.class;
            case "CharBuffer" -> CharBuffer.class;
            case "octets", "octets ranged" -> byte[].class;
            default -> null;
        };
        if (text != null && (args.length == 0 || !text.isInstance(args[0]))) {
            throw new IllegalStateException("fault of the reader: the site " + site + " is asked of "
                    + (args.length == 0 || args[0] == null ? "nothing" : args[0].getClass().getName()));
        }
        if (site.equals("STANDARD") || site.startsWith("STANDARD ")) {
            Object standard;
            try {
                standard = owner.getField("STANDARD").get(null);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("fault of the reader: " + owner + " has no STANDARD", e);
            }
            if (target != standard) {
                throw new IllegalStateException("fault of the reader: the site " + site + " is asked of a format that"
                        + " is not " + typeName(owner) + ".STANDARD");
            }
        }
    }

    static String name(Method method) {
        return typeName(method.getDeclaringClass()) + "." + method.getName() + "("
                + Arrays.stream(method.getParameterTypes()).map(Entries::typeName).collect(Collectors.joining(", "))
                + ")";
    }

    /** The methods of {@code owner} a name may give: its public ones. */
    static Map<String, Method> methods(Class<?> owner) {
        return METHODS.computeIfAbsent(owner, o -> {
            Map<String, Method> methods = new TreeMap<>();
            for (Method m : o.getDeclaredMethods()) {
                if (!m.isSynthetic() && Modifier.isPublic(m.getModifiers())) {
                    methods.put(name(m), m);
                }
            }
            return methods;
        });
    }

    /**
     * The answer of the method {@code signature} names, {@code name(Type, Type)}, of {@code target}, a class for a static
     * method, given {@code args}; a refusal is thrown as it is, or {@link Spoiled} where a refusal plant is on it.
     */
    static Object ask(String site, Object target, String signature, Object... args) {
        Class<?> owner = target instanceof Class<?> type ? type : target.getClass();
        String key = typeName(owner) + "." + signature;
        Method method = methods(owner).get(key);
        if (method == null) {
            throw new IllegalStateException("fault of the reader: " + key + " is no method of " + owner);
        }
        // The name told is the method's own, made from the method called, and the one it is looked up under.
        if (!name(method).equals(key)) {
            throw new IllegalStateException("fault of the reader: " + key + " is looked up as " + name(method));
        }
        held(site, target, owner, args);
        String name = name(method) + "[" + site + "]";
        Plant plant = planted != null && planted.name().equals(name) ? planted.plant() : null;
        if (plant != Plant.DROP) {
            tell(name);
        }
        if (plant == Plant.TWICE) {
            tell(name);
        }
        Object[] given = plant == Plant.FROM_ZERO || plant == Plant.TO_END ? ranged(method, args, plant) : args;
        boolean from = ranged(method, args) && (Integer) args[1] > 0;
        boolean to = ranged(method, args) && (Integer) args[2] < length(args[0]);
        Object answer;
        try {
            answer = method.invoke(Modifier.isStatic(method.getModifiers()) ? null : target, given);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException refusal) {
                if (outcomes != null) {
                    record(name, refusal, method);
                    if (HubAnswers.outcome(refusal).index() != null) {
                        ranged(name, from, to);
                    }
                }
                if (plant == Plant.SINK) {
                    spoil(given);
                }
                throw plant == null || plant.ordinal() < Plant.REASON.ordinal() || plant.ordinal() > Plant.KIND.ordinal()
                        ? refusal : new Spoiled(refusal, plant);
            }
            if (e.getCause() instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("fault of the reader: " + key + " cannot be called", e);
        }
        boolean intoOctets = method.getName().startsWith("write") && answer instanceof Integer
                && Arrays.stream(given).anyMatch(a -> a instanceof byte[]);
        StringBuilder sink = method.getName().startsWith("write") || method.getName().equals("expand")
                ? (StringBuilder) Arrays.stream(given).filter(a -> a instanceof StringBuilder).findFirst().orElse(null)
                : null;
        boolean intoSink = sink != null;
        if (plant == Plant.OUTSIDE && intoOctets) {
            Arrays.stream(given).filter(a -> a instanceof byte[]).forEach(a -> ((byte[]) a)[0] = 'x');
        }
        if (plant == Plant.OUTSIDE && intoSink && !sink.isEmpty()) {
            sink.setCharAt(0, 'x');
        }
        if (outcomes != null) {
            if (intoOctets || intoSink) {
                record(name, Outcome.WRITTEN);
            }
            if (answer instanceof Optional<?> || answer instanceof OptionalLong || answer instanceof Boolean) {
                record(name, Outcome.QUIET);
            }
            if (!(answer instanceof Optional<?> o && o.isEmpty() || answer instanceof OptionalLong l && l.isEmpty())) {
                record(name, Outcome.PRESENT);
                if (!Boolean.FALSE.equals(answer)) {
                    ranged(name, from, to);
                }
            }
        }
        return plant == Plant.VALUE ? wrong(method, answer, given) : plant == Plant.QUIET ? quiet(answer) : answer;
    }

    private static void ranged(String name, boolean from, boolean to) {
        if (from) {
            record(name, Outcome.FROM);
        }
        if (to) {
            record(name, Outcome.TO);
        }
    }

    private static void record(String name, RuntimeException refusal, Method method) {
        HubAnswers.Answer answer = HubAnswers.outcome(refusal);
        record(name, Outcome.REFUSED);
        if (answer.kind() == HubAnswers.Kind.SYNTAX || answer.kind() == HubAnswers.Kind.UNWRITABLE
                || answer.kind() == HubAnswers.Kind.LIMIT) {
            record(name, Outcome.REASON);
        }
        if (answer.kind() == HubAnswers.Kind.LIMIT) {
            record(name, Outcome.LIMIT);
        }
        if (answer.kind() == HubAnswers.Kind.CONSTRAINT) {
            record(name, Outcome.CONSTRAINT);
        }
        if (answer.index() != null) {
            record(name, Outcome.INDEX);
        }
        List<Class<?>> types = Arrays.asList(method.getParameterTypes());
        if (method.getName().startsWith("write") || method.getName().equals("expand")) {
            if (types.contains(StringBuilder.class) || types.contains(byte[].class)) {
                record(name, Outcome.SINK);
            }
        }
    }

    private static void record(String name, Outcome outcome) {
        if (outcomes != null) {
            List<String> ids = outcomes.computeIfAbsent(name, n -> new EnumMap<>(Outcome.class))
                    .computeIfAbsent(outcome, o -> new ArrayList<>());
            if (ids.isEmpty() || !ids.getLast().equals(judged)) {
                ids.add(judged);
            }
        }
    }

    private static void tell(String name) {
        COUNTED.merge(name, 1, Integer::sum);
        if (asked != null) {
            asked.add(name);
        }
    }

    /** Whether the method reads a range: of a text or of octets, its start and its end first, and no write. */
    static boolean ranged(Method method, Object[] args) {
        Class<?>[] types = method.getParameterTypes();
        return types.length >= 3 && types[1] == int.class && types[2] == int.class && !method.getName().startsWith("write")
                && (args[0] instanceof CharSequence || args[0] instanceof byte[]);
    }

    /** {@code args} of a ranged read, the text, its start and its end first, with the start 0 or the end the last. */
    private static Object[] ranged(Method method, Object[] args, Plant plant) {
        if (!ranged(method, args)) {
            return args;
        }
        Object[] given = args.clone();
        if (plant == Plant.FROM_ZERO) {
            given[1] = 0;
        } else {
            given[2] = length(args[0]);
        }
        return given;
    }

    private static int length(Object text) {
        return text instanceof byte[] octets ? octets.length : ((CharSequence) text).length();
    }

    /** A refused write's destination written into: a sink appended to, an array's octets overwritten. */
    private static void spoil(Object[] args) {
        if (args.length > 0 && args[0] instanceof StringBuilder sink) {
            sink.append('!');
        } else if (args.length > 0 && args[0] instanceof byte[] octets && octets.length > 0) {
            Arrays.fill(octets, (byte) '!');
        } else if (args.length > 0 && args[args.length - 1] instanceof StringBuilder sink) {
            sink.append('!');
        } else if (args.length > 2 && args[args.length - 2] instanceof byte[] octets && octets.length > 0) {
            Arrays.fill(octets, (byte) '!');
        }
    }

    /** A quiet answer turned over. */
    private static Object quiet(Object answer) {
        return switch (answer) {
            case Optional<?> o -> o.isPresent() ? Optional.empty() : Optional.of(FILLER);
            case OptionalLong o -> o.isPresent() ? OptionalLong.empty() : OptionalLong.of(-1);
            case Boolean b -> !b;
            default -> answer;
        };
    }

    /**
     * An answer other than {@code answer}, of the same type where one can be made: a value one octet, a character or a
     * figure off; a text one character longer; a check turned over; an end one longer; a write that appends one more
     * character to its sink.
     */
    static Object wrong(Method method, Object answer, Object[] args) {
        if (method.getReturnType().isEnum()) {
            Object[] constants = method.getReturnType().getEnumConstants();
            return answer == constants[0] ? constants[1] : constants[0];
        }
        return wrong(answer, args);
    }

    private static Object wrong(Object answer, Object[] args) {
        if (answer == null) {
            for (Object arg : args) {
                if (arg instanceof StringBuilder sink) {
                    sink.append('A');
                    return null;
                }
            }
            return null;
        }
        return switch (answer) {
            case Optional<?> o -> o.map(v -> wrong(v, args));
            case OptionalLong o -> o.isPresent() ? OptionalLong.of(o.getAsLong() ^ 1) : o;
            case Boolean b -> !b;
            case Integer end -> end + 1;
            case Long bits -> bits ^ 1;
            case String text -> text + "A";
            case byte[] octets -> Arrays.copyOf(octets, octets.length + 1);
            case Inet4Address a -> address(a);
            case Inet6Address a -> address(a);
            case CidrInet4Network n -> new CidrInet4Network(n.prefix(), n.prefixLength() == 0 ? 1 : n.prefixLength() - 1);
            case CidrInet6Network n -> new CidrInet6Network(n.prefix(), n.prefixLength() == 0 ? 1 : n.prefixLength() - 1);
            case HostName n -> HostNameFormat.STANDARD.readHostName(n.ascii().equals("planted.invalid")
                    ? "other.invalid" : "planted.invalid");
            case Host.Address a -> new Host.Address(address(a.address()));
            case Host h -> new Host.Address(address(InternetAddress.inet4Address(0)));
            case HostPort p -> HostPort.of(p.host(), p.port().isPresent() && p.port().getAsInt() == 1 ? 2 : 1);
            case Mailbox m -> MailboxFormat.STANDARD.readMailbox(m.localPart() + "a@" + m.domain());
            case Iri i -> IriFormat.STANDARD.readIri(i.text().equals("planted:a") ? "planted:b" : "planted:a");
            case UriTemplate t -> UriTemplateFormat.STANDARD.readUriTemplate(t.text() + "a");
            case HubKits.Seen s -> new HubKits.Seen(Map.of("planted", List.of(s.value())));
            default -> FILLER;
        };
    }

    private static InetAddress address(InetAddress address) {
        byte[] octets = address.getAddress();
        octets[octets.length - 1] ^= 1;
        try {
            return octets.length == 4 ? InetAddress.getByAddress(octets) : Inet6Address.getByAddress(null, octets, -1);
        } catch (UnknownHostException e) {
            throw new IllegalStateException(e);
        }
    }
}
