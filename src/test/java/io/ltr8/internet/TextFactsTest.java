package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.unicode.units.CodePoints;
import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * What a window knows of its range once a lexer has measured it: each fact against what the units are, over octets and
 * over UTF-16 units alike, and that nothing but the window's own measuring read can make it know anything.
 */
class TextFactsTest {

    /** Octets around each edge of UTF-8's Table 3-7 and of the three bounds, in every string of up to four. */
    private static final int[] OCTETS = {0x00, 0x23, 0x41, 0x7F, 0x80, 0x8F, 0x90, 0x9F, 0xA0, 0xBF, 0xC0, 0xC1, 0xC2,
        0xC3, 0xC4, 0xCB, 0xCC, 0xDF, 0xE0, 0xE1, 0xED, 0xEF, 0xF0, 0xF4, 0xF5, 0xFF};

    /** UTF-16 units around each bound and each kind of surrogate, in every string of up to four. */
    private static final char[] UNITS = {'a', '#', 0x7F, 0x80, 0xFF, 0x100, 0x2FF, 0x300, 0xD7FF, 0xD800, 0xDBFF, 0xDC00,
        0xDFFF, 0xE000, 0xFFFF};

    @Test
    void asciiIsKnownAsAscii() {
        byte[] octets = "zzhttp://a/b?c=1zz".getBytes(StandardCharsets.US_ASCII);
        for (Input window : List.of(Measured.measured(Input.of(octets, 2, 16)),
                Measured.measured(Input.of("zzhttp://a/b?c=1zz", 2, 16)))) {
            assertEquals(0x7F, window.bound());
            assertTrue(window.isWellFormed());
            assertEquals(14, window.codePoints());
            long word = window.mayOccur(2, 16);
            assertTrue(TextFacts.isAscii(word));
            for (char c : "h:/?=1a".toCharArray()) {
                assertTrue(TextFacts.mayOccur(word, c), String.valueOf(c));
            }
            for (char c : "#@[]%A ".toCharArray()) {
                assertFalse(TextFacts.mayOccur(word, c), String.valueOf(c));
            }
        }
    }

    @Test
    void eachAsciiCharacterIsOfItsOwnClassOrItsKind() {
        for (int c = 0; c < 128; c++) {
            for (Input window : List.of(Measured.measured(Input.of(new byte[] {(byte) c}, 0, 1)),
                    Measured.measured(Input.of(String.valueOf((char) c))))) {
                long word = window.mayOccur(0, 1);
                assertTrue(TextFacts.isAscii(word));
                for (int d = 0; d < 128; d++) {
                    assertEquals(sameClass(c, d), TextFacts.mayOccur(word, d), c + " and " + d);
                }
            }
        }
    }

    @Test
    void theBoundsAreExactAtTheirEdges() {
        int[][] edges = {{0x7F, 0x7F}, {0x80, 0xFF}, {0xFF, 0xFF}, {0x100, 0x2FF}, {0x2FF, 0x2FF}, {0x300, 0x10FFFF},
            {0x20AC, 0x10FFFF}, {0x1F600, 0x10FFFF}};
        for (int[] edge : edges) {
            String text = "a" + Character.toString(edge[0]);
            byte[] octets = text.getBytes(StandardCharsets.UTF_8);
            Input ofOctets = Measured.measured(Input.of(octets, 0, octets.length));
            Input ofChars = Measured.measured(Input.of(text));
            String label = Integer.toHexString(edge[0]);
            assertEquals(edge[1], ofOctets.bound(), label);
            assertEquals(edge[1], ofChars.bound(), label);
            assertEquals(2, ofOctets.codePoints(), label);
            assertEquals(2, ofChars.codePoints(), label);
            assertTrue(ofOctets.isWellFormed() && ofChars.isWellFormed(), label);
            assertEquals(edge[0] < 0x80, TextFacts.isAscii(ofOctets.mayOccur(0, octets.length)), label);
            assertEquals(edge[0] < 0x80, TextFacts.isAscii(ofChars.mayOccur(0, text.length())), label);
        }
    }

    @Test
    void aCountDiffersFromTheUnits() {
        String text = "é日😀";
        byte[] octets = text.getBytes(StandardCharsets.UTF_8);
        assertEquals(9, octets.length);
        assertEquals(3, Measured.measured(Input.of(octets, 0, octets.length)).codePoints());
        assertEquals(4, text.length());
        assertEquals(3, Measured.measured(Input.of(text)).codePoints());
    }

    @Test
    void everyStringOfUpToFourOctetsIsMeasuredAsItDecodes() {
        CharsetDecoder strict = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        int measured = 0;
        for (int length = 0; length <= 4; length++) {
            int[] at = new int[length];
            do {
                byte[] octets = new byte[length + 2];
                octets[0] = 'z';
                octets[length + 1] = (byte) 0x80;
                for (int i = 0; i < length; i++) {
                    octets[i + 1] = (byte) OCTETS[at[i]];
                }
                String decoded = decode(strict, octets, 1, length);
                String label = Arrays.toString(Arrays.copyOfRange(octets, 1, length + 1));
                for (Input window : List.of(Measured.measured(Input.of(octets, 1, length + 1)),
                        Measured.lexed(octets, 1, length + 1), Measured.ranged(Input.of(octets, 1, length + 1)))) {
                    if (length == 0) {
                        assertEmptyOrUnknown(window);
                        continue;
                    }
                    assertEquals(CodePoints.length(octets, 1, length + 1), window.codePoints(), label);
                    assertEquals(decoded != null, window.isWellFormed(), label);
                    assertEquals(decoded == null ? 0x10FFFF : bound(decoded), window.bound(), label);
                    boolean ascii = true;
                    for (int i = 1; i <= length; i++) {
                        ascii &= octets[i] >= 0;
                    }
                    assertEquals(ascii, TextFacts.isAscii(window.mayOccur(1, length + 1)), label);
                }
                measured++;
            } while (next(at, OCTETS.length));
        }
        assertTrue(measured > 450_000, "measured " + measured);
    }

    @Test
    void everyStringOfUpToFourUnitsIsMeasuredAsItReads() {
        int measured = 0;
        for (int length = 0; length <= 4; length++) {
            int[] at = new int[length];
            do {
                StringBuilder text = new StringBuilder("z");
                for (int i = 0; i < length; i++) {
                    text.append(UNITS[at[i]]);
                }
                String range = text.substring(1);
                text.append('\uDC00');
                String label = range.chars().mapToObj(Integer::toHexString).collect(Collectors.joining(" "));
                for (Input window : List.of(Measured.measured(Input.of(text.toString(), 1, length + 1)),
                        Measured.measured(Input.of(text, 1, length + 1)), Measured.lexed(text, 1, length + 1),
                        Measured.ranged(Input.of(text, 1, length + 1)))) {
                    if (length == 0) {
                        assertEmptyOrUnknown(window);
                        continue;
                    }
                    assertEquals(CodePoints.length(text, 1, length + 1), window.codePoints(), label);
                    assertEquals(!hasLoneSurrogate(range), window.isWellFormed(), label);
                    assertEquals(bound(range), window.bound(), label);
                    assertEquals(range.chars().allMatch(c -> c < 0x80), TextFacts.isAscii(window.mayOccur(1,
                            length + 1)), label);
                }
                measured++;
            } while (next(at, UNITS.length));
        }
        assertTrue(measured > 50_000, "measured " + measured);
    }

    @Test
    void illFormedOctetsAndLoneSurrogatesAreNotWellFormed() {
        int[][] illFormed = {{0x80}, {0xBF}, {0xC0, 0x80}, {0xC1, 0xBF}, {0xE0, 0x80, 0x80}, {0xED, 0xA0, 0x80},
            {0xF0, 0x80, 0x80, 0x80}, {0xF4, 0x90, 0x80, 0x80}, {0xF5, 0x80, 0x80, 0x80}, {0xFF}, {0xE2, 0x82},
            {0xF0, 0x9F, 0x98}, {0xC3, 0x41}, {0xE2, 0x82, 0xE2, 0x82, 0xAC}};
        for (int[] sequence : illFormed) {
            byte[] octets = new byte[sequence.length + 2];
            octets[0] = 'a';
            for (int i = 0; i < sequence.length; i++) {
                octets[i + 1] = (byte) sequence[i];
            }
            octets[octets.length - 1] = 'b';
            Input window = Measured.measured(Input.of(octets, 0, octets.length));
            String label = Arrays.toString(sequence);
            assertFalse(window.isWellFormed(), label);
            assertEquals(0x10FFFF, window.bound(), label);
            assertEquals(CodePoints.length(octets, 0, octets.length), window.codePoints(), label);
        }
        for (String text : List.of("\uD800", "\uDC00", "a\uD800b", "a\uDC00b", "\uDC00\uD800", "\uD83D\uD83D\uDE00")) {
            Input window = Measured.measured(Input.of(text));
            assertFalse(window.isWellFormed(), text);
            assertEquals(CodePoints.length(text), window.codePoints(), text);
        }
        Input pair = Measured.measured(Input.of("\uD83D\uDE00"));
        assertTrue(pair.isWellFormed());
        assertEquals(1, pair.codePoints());
        Input cut = Measured.measured(Input.of("\uD83D\uDE00", 0, 1));
        assertFalse(cut.isWellFormed());
        assertEquals(1, cut.codePoints());
    }

    @Test
    void aWindowMeasuredOfNothingButItsRangeKnowsNothing() {
        byte[] octets = "http://a/b".getBytes(StandardCharsets.US_ASCII);
        assertUnknown(Input.of(octets, 0, octets.length));
        assertUnknown(Input.of("http://a/b"));
        assertUnknown(Input.of(ByteBuffer.allocateDirect(4).put(octets, 0, 4).flip(), 0, 4));

        Utf8Array part = Input.of(octets, 0, octets.length);
        for (int i = 0; i < octets.length - 1; i++) {
            part.measure(i);
        }
        assertUnknown(part);

        Utf8Array outOfTurn = Input.of(octets, 0, octets.length);
        outOfTurn.measure(1);
        for (int i = 0; i < octets.length; i++) {
            outOfTurn.measure(i);
        }
        assertUnknown(outOfTurn);

        Chars twice = Input.of("http://a/b");
        twice.measure(0);
        twice.measure(0);
        for (int i = 1; i < 10; i++) {
            twice.measure(i);
        }
        assertUnknown(twice);

        Utf8Array pastItsEnd = Input.of(octets, 0, octets.length);
        for (int i = 0; i < octets.length; i++) {
            pastItsEnd.measure(i);
        }
        assertUnknown(pastItsEnd.end(5));
    }

    @Test
    void reAimingForgetsWhatWasMeasured() {
        byte[] octets = "http://a/b".getBytes(StandardCharsets.US_ASCII);
        Utf8Array ofOctets = (Utf8Array) Measured.measured(Input.of(octets, 0, octets.length));
        Chars ofChars = (Chars) Measured.measured(Input.of("http://a/b"));
        assertEquals(10, ofOctets.codePoints());
        assertEquals(10, ofChars.codePoints());
        assertUnknown(ofOctets.window(0, octets.length));
        assertUnknown(ofChars.window(0, 10));
        assertUnknown(((Utf8Array) Measured.measured(ofOctets)).window(2, 6));
        assertUnknown(((Chars) Measured.measured(ofChars)).window(2, 6));
    }

    @Test
    void aPartOfTheRangeInheritsOnlyTheClassesThatCannotOccur() {
        String text = "http://h/a?q";
        byte[] octets = text.getBytes(StandardCharsets.US_ASCII);
        for (Input window : List.of(Measured.measured(Input.of(octets, 0, octets.length)),
                Measured.measured(Input.of(text)))) {
            long whole = window.mayOccur(0, 12);
            // "h/a": a clear bit of the whole holds for it, and a set one claims nothing it does not hold.
            long part = window.mayOccur(7, 10);
            assertEquals(whole, part);
            assertFalse(TextFacts.mayOccur(part, '#'));
            assertFalse(TextFacts.mayOccur(part, '@'));
            assertTrue(TextFacts.mayOccur(part, '?'));
            assertTrue(TextFacts.mayOccur(part, ':'));
            assertEquals(TextFacts.ANY, window.mayOccur(7, 13));
            assertEquals(TextFacts.ANY, window.mayOccur(8, 7));
            assertEquals(TextFacts.ANY, window.mayOccur(-1, 3));
        }
        // A part of measured octets may cut a character, and so the bound of the whole is not a part's: no fact but
        // the classes takes a range.
        for (String name : List.of("codePoints", "bound", "isWellFormed")) {
            for (Class<?> type : List.of(Input.class, Utf8Array.class, Chars.class)) {
                for (Method method : type.getDeclaredMethods()) {
                    if (method.getName().equals(name)) {
                        assertEquals(0, method.getParameterCount(), type.getSimpleName() + "." + name);
                    }
                }
            }
        }
    }

    /**
     * Nothing but a window's measuring read sets what it knows: every field it measures into is private, no member
     * its types offer takes a fact, and {@link TextFacts} has no instance. A member added to these types fails this
     * until it is listed here, which is the point at which to ask whether it lets a caller assert a fact.
     */
    @Test
    void noFactCanBeSetFromOutsideTheWindow() {
        for (Class<?> window : List.of(Utf8Array.class, Chars.class, Utf8Buffer.class)) {
            for (Field field : window.getDeclaredFields()) {
                if (!field.isSynthetic()) {
                    assertTrue(Modifier.isPrivate(field.getModifiers()), window.getSimpleName() + "." + field.getName());
                }
            }
        }
        for (Class<?> window : List.of(Utf8Array.class, Chars.class)) {
            for (Class<?> nested : window.getDeclaredClasses()) {
                assertTrue(Modifier.isPrivate(nested.getModifiers()), nested.getName());
            }
        }
        for (Field field : TextFacts.class.getDeclaredFields()) {
            assertTrue(Modifier.isStatic(field.getModifiers()) && Modifier.isFinal(field.getModifiers()),
                    field.getName());
        }
        for (Constructor<?> constructor : TextFacts.class.getDeclaredConstructors()) {
            assertTrue(Modifier.isPrivate(constructor.getModifiers()));
        }
        String reads = "from();to();unit(int);codePointAt(int);next(int);indexOf(int,int,int);text();"
                + "mayOccur(int,int);codePoints();bound();isWellFormed()";
        assertEquals(members("<init>(byte[],int,int,int);window(int,int);measure(int);measureRange();end(int);" + reads
                + ";static codePointAt(byte[],int,int);static continuations(int);static secondLeast(int);"
                + "static secondMost(int)"), offered(Utf8Array.class));
        assertEquals(members("<init>(CharSequence,int,int);window(int,int);measure(int);measureRange();end(int);" + reads),
                offered(Chars.class));
        assertEquals(members(reads + ";static of(CharSequence);static of(CharSequence,int,int);"
                + "static of(byte[],int,int);static of(ByteBuffer,int,int);static of(Object,int,int)"),
                offered(Input.class));
        assertEquals(members("static classOf(int);static mayOccur(long,int);static isAscii(long)"),
                offered(TextFacts.class));
    }

    private static Set<String> members(String list) {
        return new TreeSet<>(List.of(list.split(";")));
    }

    /** The members of {@code type} that code beside it may call, by name and parameter types. */
    private static Set<String> offered(Class<?> type) {
        Set<String> offered = new TreeSet<>();
        List<Executable> members = new java.util.ArrayList<>(List.of(type.getDeclaredMethods()));
        members.addAll(List.of(type.getDeclaredConstructors()));
        for (Executable member : members) {
            if (member.isSynthetic() || Modifier.isPrivate(member.getModifiers())) {
                continue;
            }
            String name = member instanceof Constructor<?> ? "<init>" : member.getName();
            String parameters = Arrays.stream(member.getParameterTypes()).map(Class::getSimpleName)
                    .collect(Collectors.joining(","));
            offered.add((Modifier.isStatic(member.getModifiers()) ? "static " : "") + name + "(" + parameters + ")");
        }
        return offered;
    }

    /** An empty range measured by no read is known only where the window has measured before: then it is empty. */
    private static void assertEmptyOrUnknown(Input window) {
        if (window.codePoints() < 0) {
            assertUnknown(window);
            return;
        }
        assertEquals(0, window.codePoints());
        assertEquals(0L, window.mayOccur(window.from(), window.to()));
        assertEquals(0x7F, window.bound());
        assertTrue(window.isWellFormed());
    }

    private static void assertUnknown(Input window) {
        String label = window.getClass().getSimpleName();
        assertEquals(-1, window.codePoints(), label);
        assertEquals(0x10FFFF, window.bound(), label);
        assertFalse(window.isWellFormed(), label);
        assertEquals(TextFacts.ANY, window.mayOccur(window.from(), window.to()), label);
    }

    /** Whether {@code a} and {@code b} are of one class: one punctuation character, or both of one kind. */
    private static boolean sameClass(int a, int b) {
        return a == b || kind(a) >= 0 && kind(a) == kind(b);
    }

    private static int kind(int c) {
        if (c >= '0' && c <= '9') {
            return 0;
        }
        if (c >= 'A' && c <= 'Z') {
            return 1;
        }
        if (c >= 'a' && c <= 'z') {
            return 2;
        }
        if (c == ' ' || c == '\t') {
            return 3;
        }
        return c < 0x20 || c == 0x7F ? 4 : -1;
    }

    /** The bound a window answers of a text whose greatest code point is the text's. */
    private static int bound(String text) {
        int most = text.codePoints().max().orElse(0);
        return most < 0x80 ? 0x7F : most < 0x100 ? 0xFF : most < 0x300 ? 0x2FF : 0x10FFFF;
    }

    private static boolean hasLoneSurrogate(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isHighSurrogate(c) && i + 1 < text.length() && Character.isLowSurrogate(text.charAt(i + 1))) {
                i++;
            } else if (Character.isSurrogate(c)) {
                return true;
            }
        }
        return false;
    }

    /** The octets decoded, or null where they are no UTF-8. */
    private static String decode(CharsetDecoder strict, byte[] octets, int from, int length) {
        try {
            CharBuffer decoded = strict.reset().decode(ByteBuffer.wrap(octets, from, length));
            return decoded.toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }

    /** The next string of indices into an alphabet of {@code size}, or false after the last. */
    private static boolean next(int[] at, int size) {
        for (int i = at.length - 1; i >= 0; i--) {
            if (++at[i] < size) {
                return true;
            }
            at[i] = 0;
        }
        return false;
    }
}
