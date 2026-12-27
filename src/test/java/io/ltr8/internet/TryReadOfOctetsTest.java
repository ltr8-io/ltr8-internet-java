package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * Each {@code tryRead} of octets answers what the read of the same octets answers, and is empty exactly where that read
 * refuses, over generated texts and generated octets, of each format built with options and without. Where the octets
 * are UTF-8, it is present exactly where the {@code tryRead} of their text is. The hub's suite asks the same of its
 * cases ({@link HubVectorsTest}).
 */
class TryReadOfOctetsTest {

    private static final int PER_SEED = 60;

    /** A format, the texts its inputs are made from, and the characters a change may put into them. */
    private record Subject(String name, Object format, List<String> seeds) {
    }

    private static final String ALPHABET = "0123456789abcdefABCDEFxn-.:/[]@%{}+*?#=,;_ \u00FC\u00DF\u0301\uD83D\uDE00";

    private static List<Subject> subjects() {
        List<String> macs = List.of("00-00-5E-00-53-01", "00:00:5e:00:53:01", "00-00-5E-00-53-01-02-03", "");
        List<String> v4 = List.of("192.0.2.1", "198.51.100.7", "0.0.0.0", "1.2.3");
        List<String> v6 = List.of("2001:db8::1", "::", "::ffff:192.0.2.1", "fe80::1%3", "1:2:3:4:5:6:7:8");
        List<String> cidr4 = List.of("10.0.0.0/8", "192.0.2.0/24", "10.0.0.1/8", "0.0.0.0/0", "10.0.0.0/33");
        List<String> cidr6 = List.of("2001:db8::/32", "::/0", "2001:db8::1/32", "2001:db8::/129");
        List<String> names = List.of("www.example.com", "b\u00FCcher.example", "xn--bcher-kva.example", "a..b", "a.");
        List<String> hosts = List.of("www.example.com", "192.0.2.1", "[2001:db8::1]", "[v1.x]", "b\u00FCcher.example");
        List<String> hostPorts = List.of("www.example.com:8080", "[::1]:80", "192.0.2.1", "b\u00FCcher.example:443",
                "a:0080");
        List<String> mailboxes = List.of("user@example.com", "\"a b\"@example.com", "\u00FC@b\u00FCcher.example",
                "a@[192.0.2.1]", "a.b@c");
        List<String> references = List.of("https://user@www.example.com:8080/a/b?q=1#f", "a/b", "//h", "?q",
                "http://b\u00FCcher.example/\u00E9", "mailto:a@b", "a:b", "http://[::1]/");
        List<Subject> subjects = new ArrayList<>();
        subjects.add(new Subject("EUI-48", MacAddressFormat.STANDARD, macs));
        subjects.add(new Subject("EUI-64", MacAddressFormat.builder().width(MacAddressFormat.Width.EUI_64).build(),
                macs));
        subjects.add(new Subject("IPv4", Inet4AddressFormat.STANDARD, v4));
        subjects.add(new Subject("IPv4 within", Inet4AddressFormat.builder().within(List.of(CidrInet4Network.parse(
                "192.0.2.0/24"))).build(), v4));
        subjects.add(new Subject("IPv6", Inet6AddressFormat.STANDARD, v6));
        subjects.add(new Subject("IPv6 excluding", Inet6AddressFormat.builder().excluding(List.of(
                CidrInet6Network.parse("2001:db8::/32"))).build(), v6));
        subjects.add(new Subject("IPv4 network", CidrInet4NetworkFormat.STANDARD, cidr4));
        subjects.add(new Subject("IPv4 network bounded", CidrInet4NetworkFormat.builder().minPrefix(8).maxPrefix(24)
                .build(), cidr4));
        subjects.add(new Subject("IPv6 network", CidrInet6NetworkFormat.STANDARD, cidr6));
        subjects.add(new Subject("IPv6 network bounded", CidrInet6NetworkFormat.builder().maxPrefix(48).build(),
                cidr6));
        subjects.add(new Subject("host name", HostNameFormat.STANDARD, names));
        subjects.add(new Subject("host name of ASCII", HostNameFormat.builder().allowIdn(false).build(), names));
        subjects.add(new Subject("host", HostFormat.STANDARD, hosts));
        subjects.add(new Subject("host and port", HostPortFormat.STANDARD, hostPorts));
        subjects.add(new Subject("host and port bounded", HostPortFormat.builder().allowNoPort(false).minPort(1)
                .maxPort(9000).allowIdn(false).build(), hostPorts));
        subjects.add(new Subject("mailbox", MailboxFormat.STANDARD, mailboxes));
        subjects.add(new Subject("mailbox internationalized", MailboxFormat.builder().allowInternationalized(true)
                .allowDotAtomDomain(true).maxLength(20).build(), mailboxes));
        subjects.add(new Subject("IRI", IriFormat.STANDARD, references));
        subjects.add(new Subject("URI of https, absolute", IriFormat.builder().grammar(Iri.Grammar.URI)
                .schemes(List.of("https", "mailto")).allowRelative(false).allowFragment(false).maxLength(40).build(),
                references));
        return subjects;
    }

    /** The format's reads of octets that have a {@code tryRead} beside them, by name, one of each. */
    private static List<Method> octetTries(Class<?> format) {
        List<Method> tries = new ArrayList<>();
        for (Method method : format.getMethods()) {
            Class<?>[] types = method.getParameterTypes();
            if (method.getName().startsWith("tryRead") && types.length >= 3 && types[0] == byte[].class
                    && !Modifier.isStatic(method.getModifiers())) {
                tries.add(method);
            }
        }
        tries.sort((a, b) -> a.getName().compareTo(b.getName()));
        return tries;
    }

    private static Method read(Method tryRead) throws NoSuchMethodException {
        String name = "r" + tryRead.getName().substring("tryR".length());
        return tryRead.getDeclaringClass().getMethod(name, tryRead.getParameterTypes());
    }

    private static Method ofCharacters(Method tryRead) throws NoSuchMethodException {
        Class<?>[] types = tryRead.getParameterTypes().clone();
        types[0] = CharSequence.class;
        return tryRead.getDeclaringClass().getMethod(tryRead.getName(), types);
    }

    /**
     * A value function of the type {@code type}, which answers what it is handed: each text as the characters of its
     * range, so that a function handed a view of octets and one handed a {@code String} are compared by what they hold.
     */
    private static Object recording(Class<?> type) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            List<Object> handed = new ArrayList<>();
            handed.add(method.getName());
            for (Object arg : args) {
                handed.add(arg instanceof CharSequence text ? new StringBuilder(text).toString() : arg);
            }
            return handed;
        });
    }

    /** The read's answer, or empty where it throws a refusal. */
    private static Optional<Object> read(Method read, Object format, Object[] args) throws IllegalAccessException {
        try {
            return Optional.of(read.invoke(format, args));
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException refusal && !(refusal instanceof NullPointerException)
                    && !(refusal instanceof IndexOutOfBoundsException)) {
                return Optional.empty();
            }
            throw new AssertionError(read + " threw what is no refusal", e.getCause());
        }
    }

    /** What a {@code tryRead} answered, as an {@link Optional} of the value, whichever optional it is. */
    private static Optional<Object> tried(Object answer) {
        if (answer instanceof OptionalLong number) {
            return number.isPresent() ? Optional.of(number.getAsLong()) : Optional.empty();
        }
        return ((Optional<?>) answer).map(value -> value);
    }

    private static void assertSame(String what, Optional<Object> read, Optional<Object> tried) {
        assertEquals(read.isPresent(), tried.isPresent(), what + (read.isPresent() ? " was refused by tryRead"
                : " was read by tryRead"));
        if (read.isPresent()) {
            if (read.get() instanceof byte[] octets) {
                assertArrayEquals(octets, (byte[]) tried.get(), what);
            } else {
                assertEquals(read.get(), tried.get(), what);
            }
        }
    }

    private static String changed(String seed, Random random) {
        StringBuilder text = new StringBuilder(seed);
        for (int edits = 1 + random.nextInt(3); edits > 0; edits--) {
            int at = text.isEmpty() ? 0 : random.nextInt(text.length() + 1);
            int choice = random.nextInt(3);
            if (choice == 0 && at < text.length()) {
                text.deleteCharAt(at);
            } else {
                char c = ALPHABET.charAt(random.nextInt(ALPHABET.length()));
                if (Character.isSurrogate(c)) {
                    text.insert(at, "\uD83D\uDE00");
                } else if (choice == 1 && at < text.length()) {
                    text.setCharAt(at, c);
                } else {
                    text.insert(at, c);
                }
            }
        }
        return text.toString();
    }

    @Test
    void aTryReadOfOctetsAnswersAsTheReadOfThemAndAsTheTryReadOfTheirText() throws Exception {
        Random random = new Random(29);
        byte[] before = "x[".getBytes(StandardCharsets.US_ASCII);
        byte[] after = {']', (byte) 0x80};
        int compared = 0;
        int empty = 0;
        for (Subject subject : subjects()) {
            List<Method> tries = octetTries(subject.format().getClass());
            assertFalse(tries.isEmpty(), subject.name());
            List<byte[]> inputs = new ArrayList<>();
            List<String> texts = new ArrayList<>();
            for (String seed : subject.seeds()) {
                texts.add(seed);
                for (int i = 0; i < PER_SEED; i++) {
                    texts.add(changed(seed, random));
                }
            }
            for (String text : texts) {
                inputs.add(StandardCharsets.UTF_8.newEncoder().canEncode(text) ? text.getBytes(StandardCharsets.UTF_8)
                        : null);
            }
            for (int i = 0; i < PER_SEED; i++) {
                byte[] noise = subject.seeds().get(i % subject.seeds().size()).getBytes(StandardCharsets.UTF_8);
                noise = Arrays.copyOf(noise, noise.length + 1);
                noise[random.nextInt(noise.length)] = (byte) (0x80 + random.nextInt(0x80));
                texts.add(null);
                inputs.add(noise);
            }
            for (int n = 0; n < inputs.size(); n++) {
                byte[] octets = inputs.get(n);
                if (octets == null) {
                    continue;
                }
                byte[] buffer = new byte[before.length + octets.length + after.length];
                System.arraycopy(before, 0, buffer, 0, before.length);
                System.arraycopy(octets, 0, buffer, before.length, octets.length);
                System.arraycopy(after, 0, buffer, before.length + octets.length, after.length);
                for (Method tryRead : tries) {
                    Class<?>[] types = tryRead.getParameterTypes();
                    Object value = types.length == 4 ? recording(types[3]) : null;
                    Object[] whole = types.length == 4 ? new Object[] {octets, 0, octets.length, value}
                            : new Object[] {octets, 0, octets.length};
                    Object[] ranged = types.length == 4 ? new Object[] {buffer, before.length,
                        before.length + octets.length, value} : new Object[] {buffer, before.length,
                        before.length + octets.length};
                    String what = subject.name() + " " + tryRead.getName() + " of " + Arrays.toString(octets);
                    Optional<Object> answer = read(read(tryRead), subject.format(), whole);
                    Optional<Object> tried = tried(tryRead.invoke(subject.format(), whole));
                    assertSame(what, answer, tried);
                    assertSame(what + ", ranged", read(read(tryRead), subject.format(), ranged),
                            tried(tryRead.invoke(subject.format(), ranged)));
                    String text = texts.get(n);
                    if (text != null) {
                        Object[] characters = whole.clone();
                        characters[0] = text;
                        characters[2] = text.length();
                        Optional<Object> ofText = tried(ofCharacters(tryRead).invoke(subject.format(), characters));
                        assertEquals(ofText.isPresent(), tried.isPresent(), what + " and its text " + text);
                    }
                    compared++;
                    empty += tried.isPresent() ? 0 : 1;
                }
            }
        }
        assertTrue(compared > 20_000, compared + " compared");
        assertTrue(empty > compared / 10 && empty < compared * 9 / 10, empty + " of " + compared + " empty");
    }

    @Test
    void eachReadOfOctetsHasATryReadOfOctetsBesideIt() throws Exception {
        for (Subject subject : subjects()) {
            Class<?> format = subject.format().getClass();
            Set<String> reads = new TreeSet<>();
            Set<String> tries = new TreeSet<>();
            for (Method method : format.getMethods()) {
                Class<?>[] types = method.getParameterTypes();
                if (types.length >= 3 && types[0] == byte[].class && types[1] == int.class && types[2] == int.class) {
                    if (method.getName().startsWith("read")) {
                        reads.add(method.getName().substring("read".length()));
                    } else if (method.getName().startsWith("tryRead")) {
                        tries.add(method.getName().substring("tryRead".length()));
                    }
                }
            }
            assertFalse(reads.isEmpty(), subject.name());
            assertEquals(reads, tries, subject.name());
            for (Method tryRead : octetTries(format)) {
                assertEquals(ofCharacters(tryRead).getGenericReturnType().getTypeName(),
                        tryRead.getGenericReturnType().getTypeName(), tryRead.toString());
            }
        }
    }
}
