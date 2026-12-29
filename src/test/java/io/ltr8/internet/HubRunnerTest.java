package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.internet.Entries.Outcome;
import io.ltr8.internet.Entries.Plant;
import io.ltr8.internet.HubAnswers.Answer;
import io.ltr8.internet.HubAnswers.Answered;
import io.ltr8.internet.HubAnswers.Kind;
import io.ltr8.internet.HubKits.Form;
import io.ltr8.internet.HubKits.Kit;
import io.ltr8.internet.HubSuite.Case;
import io.ltr8.internet.HubSuite.Refusal;
import java.nio.CharBuffer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The runner's own tests: each comparison it makes is seen to fail of a wrong answer planted on the entry point it
 * asks, through {@link HubVectorsTest#judge} or {@link HubVectorsTest#suite}, over the suite's own cases.
 */
class HubRunnerTest {

    private static List<Case> cases;
    private static Map<String, Case> byId;
    /** Of each name, the cases that answered each outcome, from an unplanted judgment of every case. */
    private static Map<String, Map<Outcome, List<String>>> outcomes;

    @BeforeAll
    static void judgeEveryCase() {
        cases = HubSuite.cases(HubSuite.casesDirectory(HubVectorsTest.HUB), HubVectorsTest.FORMATS);
        byId = new LinkedHashMap<>();
        cases.forEach(c -> byId.put(c.id(), c));
        Entries.outcomes = new TreeMap<>();
        try {
            for (Case c : cases) {
                assertEquals(List.of(), HubVectorsTest.judge(c), c.id());
            }
            outcomes = Entries.outcomes;
        } finally {
            Entries.outcomes = null;
        }
    }

    @AfterEach
    void unplant() {
        Entries.plant(null);
        HubVectorsTest.Tally.planted = null;
    }

    /** What each plant needs a call to have answered, to be seen. */
    private static final Map<Plant, Set<Outcome>> TRIGGERS = triggers();

    private static Map<Plant, Set<Outcome>> triggers() {
        Map<Plant, Set<Outcome>> triggers = new EnumMap<>(Plant.class);
        triggers.put(Plant.VALUE, Set.of(Outcome.PRESENT));
        triggers.put(Plant.QUIET, Set.of(Outcome.QUIET));
        triggers.put(Plant.REASON, Set.of(Outcome.REASON));
        triggers.put(Plant.INDEX, Set.of(Outcome.INDEX));
        triggers.put(Plant.CONSTRAINT, Set.of(Outcome.CONSTRAINT));
        triggers.put(Plant.COUNT, Set.of(Outcome.CONSTRAINT));
        triggers.put(Plant.BOUND, Set.of(Outcome.CONSTRAINT));
        triggers.put(Plant.KIND, Set.of(Outcome.REFUSED));
        triggers.put(Plant.SINK, Set.of(Outcome.SINK));
        triggers.put(Plant.OUTSIDE, Set.of(Outcome.WRITTEN));
        triggers.put(Plant.FROM_ZERO, Set.of(Outcome.FROM));
        triggers.put(Plant.TO_END, Set.of(Outcome.TO));
        triggers.put(Plant.DROP, Set.of(Outcome.PRESENT, Outcome.REFUSED));
        return triggers;
    }

    /** Whether the case format compares the index of a refusal of the name: of a read, or of a write of a text. */
    private static boolean indexCompared(String name) {
        return !(name.contains(".write(") && !name.contains(".write(StringBuilder, String)")
                || name.contains(".writeText(") || name.contains(".expand("));
    }

    /**
     * Every name the suite asks, with every plant its answers can show, fails a case that asked it, and is named in
     * what the case found to differ: a value, a quiet answer, a refusal's reason, index, constraint, count, bound and
     * kind, a refused write that writes into its sink, a range read from 0 or to the end, and a name left untold. A
     * value read again to be written again is seen by the write of it, which is named for the write; its value is held
     * to nothing but that the write refuses it for the case's constraint, which a value planted wrong may also be
     * refused for, so no value is planted on it. A case's bound is the option or the default, by rule, so the bound is
     * planted on the answer alone.
     */
    @Test
    void everyNameWithEveryPlantItsAnswersShowFails() throws IOException {
        assertEquals(HubVectorsTest.asked().keySet(), outcomes.keySet(), "the names judged are the names asked");
        Map<Plant, Integer> planted = new EnumMap<>(Plant.class);
        Map<String, Set<Plant>> byName = new TreeMap<>();
        List<String> unseen = new ArrayList<>();
        for (Map.Entry<String, Map<Outcome, List<String>>> named : outcomes.entrySet()) {
            String name = named.getKey();
            for (Plant plant : TRIGGERS.keySet()) {
                if (plant == Plant.INDEX && !indexCompared(name)
                        || plant == Plant.VALUE && name.endsWith("[again]")) {
                    continue;
                }
                Set<String> ids = new java.util.LinkedHashSet<>();
                for (Outcome outcome : TRIGGERS.get(plant)) {
                    ids.addAll(named.getValue().getOrDefault(outcome, List.of()));
                }
                if (ids.isEmpty()) {
                    continue;
                }
                planted.merge(plant, 1, Integer::sum);
                byName.computeIfAbsent(name, n -> new TreeSet<>()).add(plant);
                Entries.plant(new Entries.Planted(name, plant));
                boolean seen = false;
                for (String id : ids) {
                    List<String> differences = judged(byId.get(id));
                    String told = plant == Plant.DROP ? "it did not ask [" : "";
                    if (name.endsWith("[again]") ? !differences.isEmpty()
                            : differences.stream().anyMatch(d -> d.contains(name) || d.contains(told + name))) {
                        seen = true;
                        break;
                    }
                }
                Entries.plant(null);
                if (!seen) {
                    unseen.add(name + " planted " + plant + ", over " + ids);
                }
            }
        }
        assertEquals(List.of(), unseen);
        System.out.println("the plants put on the names: " + planted);
        Path build = Path.of("build");
        if (Files.isDirectory(build)) {
            StringBuilder lines = new StringBuilder();
            byName.forEach((name, plants) -> lines.append(name).append('\t').append(plants).append('\n'));
            Files.writeString(build.resolve("hub-plants.txt"), lines, StandardCharsets.UTF_8);
        }
        for (Plant plant : TRIGGERS.keySet()) {
            assertTrue(planted.getOrDefault(plant, 0) > 0, "the plant " + plant + " is put on no name");
        }
        for (String id : List.of(cases.get(0).id(), cases.get(cases.size() - 1).id())) {
            assertEquals(List.of(), HubVectorsTest.judge(byId.get(id)), "unplanted again");
        }
    }

    /** Every name of a range is planted read from 0 and to the end, and the text about the range is not empty. */
    @Test
    void everyRangeIsPlantedAndTheTextAboutItIsNotEmpty() {
        long ranged = outcomes.entrySet().stream().filter(e -> e.getValue().containsKey(Outcome.FROM)
                && e.getValue().containsKey(Outcome.TO)).count();
        long rangedNames = outcomes.keySet().stream().filter(n -> n.contains(", int, int") && !n.contains(".write")
                && (n.contains(" ranged]") || n.contains("(CharSequence, int, int") && !n.contains("[again]"))).count();
        assertEquals(rangedNames, ranged, "the names of a range are those a plant of the range is put on");
        assertTrue(ranged > 100, "ranged names " + ranged);
        // Each class of text a range is read of, each with its plants, under every format it is asked of.
        for (String place : List.of(" String]", " CharBuffer]", " octets ranged]")) {
            for (String site : List.of("[STANDARD", "[built", "[caller")) {
                assertTrue(outcomes.entrySet().stream().anyMatch(e -> e.getKey().contains(site + place)
                        && e.getValue().containsKey(Outcome.FROM) && e.getValue().containsKey(Outcome.TO)
                        && e.getKey().contains(", int, int")), site + place);
            }
        }
        assertFalse(HubVectorsTest.BEFORE.isEmpty());
        assertFalse(HubVectorsTest.AFTER.isEmpty());
        // The octets about a range of octets are of a character cut by the range: a lead octet before, which a scan
        // from before the range would take, and continuation octets after, which a decode past its end would take.
        int lead = HubVectorsTest.LEADS[HubVectorsTest.LEADS.length - 1] & 0xFF;
        assertTrue(lead >= 0xC2 && lead <= 0xF4, "the last of LEADS is a lead octet: " + lead);
        assertTrue(HubVectorsTest.CONTINUATIONS.length >= 3);
        for (byte octet : HubVectorsTest.CONTINUATIONS) {
            assertEquals(0x80, octet & 0xC0, "a continuation octet: " + (octet & 0xFF));
        }
        // Each format with a range has characters that continue its grammar, set about the range in turn.
        for (Map.Entry<String, String> continuing : HubVectorsTest.CONTINUING.entrySet()) {
            assertFalse(continuing.getValue().isEmpty(), continuing.getKey());
            assertTrue(continuing.getValue().chars().allMatch(ch -> ch > 0x20 && ch < 0x7F), continuing.getKey());
        }
        assertTrue(HubVectorsTest.CONTINUING.get("ipv4").contains("0"));
        assertTrue(HubVectorsTest.CONTINUING.get("ipv6").contains(":"));
        assertTrue(HubVectorsTest.CONTINUING.get("uri-reference").contains("/"));
        assertFalse(HubVectorsTest.SINK.isEmpty());
        assertTrue(HubVectorsTest.OFFSET > 0);
    }

    /**
     * Each range asked between continuing characters has the character before it and after it, in the text and in its
     * octets, and once each of the format's continuing characters, for a text and for a {@code CharBuffer} alike; the
     * text inside is the case's, and its octets the case's UTF-8.
     */
    @Test
    void eachContinuingPlaceHasItsCharacterOnEitherSide() {
        int held = 0;
        for (Case c : cases) {
            if (c.input() == null || !HubVectorsTest.CONTINUING.containsKey(c.format())) {
                continue;
            }
            String continuing = HubVectorsTest.CONTINUING.get(c.format());
            Map<String, StringBuilder> seen = new TreeMap<>();
            for (HubVectorsTest.Place place : HubVectorsTest.places(c, true)) {
                if (place.about().isEmpty()) {
                    continue;
                }
                char before;
                char after;
                String inside;
                if (place.text() instanceof byte[] octets) {
                    before = (char) (octets[place.from() - 1] & 0xFF);
                    after = (char) (octets[place.to()] & 0xFF);
                    assertEquals(place.to() + 1, octets.length, c.id());
                    inside = new String(octets, place.from(), place.to() - place.from(), StandardCharsets.UTF_8);
                } else {
                    CharSequence text = (CharSequence) place.text();
                    before = text.charAt(place.from() - 1);
                    after = text.charAt(place.to());
                    assertEquals(place.to() + 1, text.length(), c.id());
                    inside = text.subSequence(place.from(), place.to()).toString();
                }
                assertEquals(1, place.from(), c.id());
                assertEquals(before, after, c.id() + " " + place.name());
                assertTrue(continuing.indexOf(before) >= 0, c.id() + " " + place.name() + " " + before);
                assertEquals(" between '" + before + "'s", place.about(), c.id());
                if (HubVectorsTest.utf8(c.input()) != null || !(place.text() instanceof byte[])) {
                    assertEquals(c.input(), inside, c.id() + " " + place.name());
                }
                seen.computeIfAbsent(place.name(), n -> new StringBuilder()).append(before);
                held++;
            }
            for (String name : List.of("String", "CharBuffer")) {
                assertEquals(continuing, seen.getOrDefault(name, new StringBuilder()).toString(), c.id() + " " + name);
            }
            if (HubVectorsTest.utf8(c.input()) != null && seen.containsKey("octets ranged")) {
                assertEquals(continuing, seen.get("octets ranged").toString(), c.id());
            }
        }
        assertTrue(held > 10_000, "continuing places held: " + held);
    }

    /** A planted name told twice, which the case's set of names cannot show, fails the names asked over the suite. */
    @Test
    void theEntryPointHoldsTheNamesAskedAndTheTallies() throws Throwable {
        String name = "Ipv4AddressFormat.write(byte[], int, int)[built]";
        Entries.plant(new Entries.Planted(name, Plant.TWICE));
        assertEquals(List.of("the names the suite asks, each as often as " + HubVectorsTest.ASKED + " holds"),
                failing(HubVectorsTest.suite(HubSuite.casesDirectory(HubVectorsTest.HUB), HubVectorsTest.TALLIES,
                        HubVectorsTest.asked())));
        Entries.plant(null);
        HubVectorsTest.Tally.planted = "counts";
        assertEquals(List.of("the comparisons the suite makes"), failing(HubVectorsTest.suite(
                HubSuite.casesDirectory(HubVectorsTest.HUB), HubVectorsTest.TALLIES, HubVectorsTest.asked())));
        HubVectorsTest.Tally.planted = null;
        // A form told at no site, though called, fails the public forms held inside the entry point.
        Entries.plant(new Entries.Planted("Idna.encodePunycode(String)[]", Plant.DROP));
        List<String> dropped = failing(HubVectorsTest.suite(HubSuite.casesDirectory(HubVectorsTest.HUB),
                HubVectorsTest.TALLIES, HubVectorsTest.asked()));
        Entries.plant(null);
        assertTrue(dropped.contains("every public form of the formats is asked, or named as no form the suite asks"),
                dropped.toString());
        Map<String, Integer> asked = new TreeMap<>(HubVectorsTest.asked());
        asked.remove("Punycode.refusal(String)[]");
        assertEquals(List.of("the names the suite asks, each as often as " + HubVectorsTest.ASKED + " holds"),
                failing(HubVectorsTest.suite(HubSuite.casesDirectory(HubVectorsTest.HUB), HubVectorsTest.TALLIES,
                        asked)));
    }

    /** What the judge found of the case, as the suite's run takes it: a judge that raises fails the case. */
    private static List<String> judged(Case c) {
        try {
            return HubVectorsTest.judge(c);
        } catch (RuntimeException e) {
            return List.of("judging raised " + e);
        }
    }

    /** The display names of the tests that fail, run in order. */
    private static List<String> failing(List<DynamicTest> tests) {
        List<String> failing = new ArrayList<>();
        for (DynamicTest test : tests) {
            try {
                test.getExecutable().execute();
            } catch (Throwable e) {
                failing.add(test.getDisplayName());
            }
        }
        return failing;
    }

    /** Every tally counted is one the suite's figures hold, each above zero. */
    @Test
    void everyTallyIsCounted() {
        assertEquals(Set.of("cases", "answers", "counts", "bounds", "checks", "writes", "texts", "again", "plain",
                "back"), HubVectorsTest.TALLIES.keySet());
        HubVectorsTest.TALLIES.forEach((kind, figure) -> assertTrue(figure > 0, kind));
        assertEquals(HubVectorsTest.COUNTS.run(), HubVectorsTest.TALLIES.get("cases"));
    }

    /** A public form of the formats left unasked, or named as unasked and asked, is a fault of the reader. */
    @Test
    void aPublicFormLeftUnaskedIsAFault() {
        Set<String> asked = HubVectorsTest.asked().keySet();
        assertEquals(List.of(), HubVectorsTest.unasked(asked));
        for (String drop : List.of("UriTemplate.expand(Map)[]", "CidrInet6Network.writeText(long, long, int, byte[], int)[]",
                "Idna.encodePunycode(String)[]")) {
            Set<String> fewer = new TreeSet<>(asked);
            fewer.remove(drop);
            assertEquals(1, HubVectorsTest.unasked(fewer).size(), drop);
        }
        Set<String> more = new TreeSet<>(asked);
        more.add("Idna.property(int)[]");
        assertEquals(1, HubVectorsTest.unasked(more).size());
    }

    /**
     * Each name is held to the method it is looked up under, as the method names itself: a sibling of the same type put
     * under another's name, as a check of a text under the other check's, is refused, and every method is under its own.
     */
    @Test
    void aMethodUnderAnothersNameIsRefused() throws NoSuchMethodException {
        for (Class<?> owner : HubVectorsTest.OWNERS) {
            Entries.methods(owner).forEach((name, method) -> assertEquals(name, Entries.name(method)));
        }
        Map<String, java.lang.reflect.Method> methods = Entries.methods(Ipv4AddressFormat.class);
        String writable = "Ipv4AddressFormat.isWritable(CharSequence)";
        java.lang.reflect.Method own = methods.get(writable);
        methods.put(writable, Ipv4AddressFormat.class.getMethod("isValid", CharSequence.class));
        try {
            assertThrows(IllegalStateException.class, () -> Entries.ask("t", Ipv4AddressFormat.STANDARD,
                    "isWritable(CharSequence)", "1.2.3.4"));
        } finally {
            methods.put(writable, own);
        }
        assertEquals(true, Entries.ask("t", Ipv4AddressFormat.STANDARD, "isWritable(CharSequence)", "1.2.3.4"));
    }

    /**
     * A site names what it is asked of, and is held to it: a site of a place to a text of the place's class, and a
     * {@code STANDARD} site to the class's {@code STANDARD} by identity, not a format built alike.
     */
    @Test
    void aSiteIsHeldToItsTextsClassAndStandardToTheConstant() {
        String check = "isValid(CharSequence)";
        Ipv4AddressFormat standard = Ipv4AddressFormat.STANDARD;
        assertEquals(true, Entries.ask("STANDARD String", standard, check, "1.2.3.4"));
        assertEquals(true, Entries.ask("built StringBuilder", standard, check, new StringBuilder("1.2.3.4")));
        assertEquals(true, Entries.ask("caller CharBuffer", standard, check, CharBuffer.wrap("1.2.3.4")));
        for (Object text : List.of("1.2.3.4", new StringBuilder("1.2.3.4"), CharBuffer.wrap("1.2.3.4"))) {
            for (String place : List.of("String", "StringBuilder", "CharBuffer")) {
                if (!place.equals(text.getClass().getSimpleName()) && !(place.equals("CharBuffer")
                        && text instanceof CharBuffer)) {
                    assertThrows(IllegalStateException.class, () -> Entries.ask("built " + place, standard, check,
                            text), place + " of " + text.getClass());
                }
            }
        }
        assertThrows(IllegalStateException.class, () -> Entries.ask("STANDARD octets", standard,
                "isValid(CharSequence)", "1.2.3.4"));
        Ipv4AddressFormat alike = Ipv4AddressFormat.builder().build();
        assertThrows(IllegalStateException.class, () -> Entries.ask("STANDARD", alike, check, "1.2.3.4"));
        assertThrows(IllegalStateException.class, () -> Entries.ask("STANDARD String", alike, check, "1.2.3.4"));
        assertEquals(true, Entries.ask("built String", alike, check, "1.2.3.4"));
    }

    /** The name told is the method called: a plant on one form is not seen of its sibling. */
    @Test
    void theNameToldIsTheMethodCalled() {
        Entries.plant(new Entries.Planted("Ipv4AddressFormat.isWritable(int)[t]", Plant.VALUE));
        Object format = Ipv4AddressFormat.STANDARD;
        assertEquals(true, Entries.ask("t", format, "isWritable(Inet4Address)", InternetAddress.inet4Address(1)));
        assertEquals(false, Entries.ask("t", format, "isWritable(int)", 1));
        assertEquals(true, Entries.ask("u", format, "isWritable(int)", 1), "another site");
        assertThrows(IllegalStateException.class, () -> Entries.ask("t", format, "isWritable(long)", 1L));
        assertThrows(IllegalStateException.class, () -> Entries.ask("t", Punycode.class, "encode(String)", "a"),
                "a package-private method other than the refusal");
        Entries.begin("t");
        Entries.ask("t", format, "isWritable(int)", 1);
        assertEquals(Set.of("Ipv4AddressFormat.isWritable(int)[t]"), Entries.end());
    }

    /**
     * The caller's refusal is the one thrown by every format built with it, of a read and of a write, and the library's
     * by one built without: an answer from the other is raised, so a format built without the caller's refusals, or a
     * pass of the library's asked of the caller's, fails.
     */
    @Test
    void theCallersRefusalIsTheOneThrownOfEveryFormat() {
        Set<String> reads = new TreeSet<>();
        Set<String> writes = new TreeSet<>();
        for (Case c : cases) {
            Kit kit = HubKits.KITS.get(c.format());
            if (kit == null || !kit.format() || c.refused() == null || c.refused().options() || c.octets() != null) {
                continue;
            }
            Object caller = HubKits.caller(kit, c);
            Object built = HubKits.build(kit.owner, kit.fixed(c), c.options(), null, null);
            if (c.input() != null && reads.add(c.format())) {
                assertThrows(Answered.class, () -> Entries.ask("", caller, "read" + kit.type + "(CharSequence)",
                        c.input()), c.id());
                RuntimeException own = assertThrows(RuntimeException.class, () -> Entries.ask("", built, "read"
                        + kit.type + "(CharSequence)", c.input()), c.id());
                assertFalse(own instanceof Answered, c.id());
                assertEquals(Kind.RAISED, HubAnswers.refused(own, true, i -> i, null).kind(), "the library's, of"
                        + " the caller's");
                assertEquals(Kind.RAISED, HubAnswers.refused(new Answered(Answer.NOTHING, 0, 0), false, i -> i, null)
                        .kind(), "the caller's, of the library's");
            }
            Object value = c.value() != null ? kit.make(c.value())
                    : HubVectorsTest.again(kit, c) ? kit.reread(c) : null;
            if (value != null && writes.add(c.format())) {
                for (Form form : kit.writes(caller, value)) {
                    if (form.way() != HubKits.Way.CHECK) {
                        Object[] args = form.args().clone();
                        fill(form, args);
                        assertThrows(Answered.class, () -> Entries.ask("", caller, form.signature(), args),
                                c.id() + " " + form.signature());
                    }
                }
            }
        }
        assertEquals(Set.of("cidr4-network", "cidr6-network", "eui48", "eui64", "host", "host-name", "host-port",
                "ipv4", "ipv6", "iri-reference", "mailbox", "uri-reference", "uri-template"), reads);
        assertEquals(Set.of("cidr4-network", "cidr6-network", "host-name", "host-port", "ipv4", "ipv6",
                "iri-reference", "uri-reference", "uri-template"), writes);
    }

    private static void fill(Form form, Object[] args) {
        if (form.way() == HubKits.Way.SINK) {
            args[args[0] == null ? 0 : args.length - 1] = new StringBuilder();
        } else if (form.way() == HubKits.Way.ARRAY) {
            int at = args[0] == null ? 0 : args.length - 2;
            args[at] = new byte[80];
            args[at + 1] = 0;
        }
    }

    /** A caller's refusal answers what it is handed, of a read its range, and a range other than the read's is raised. */
    @Test
    void aCallersRefusalAnswersWhatItIsHandedAndItsRange() {
        Object caller = HubKits.caller(HubKits.KITS.get("ipv4"), new Case("r.1", "ipv4", null, "1.2.3", null, null,
                null, null, null));
        Answered a = assertThrows(Answered.class, () -> Entries.ask("", caller, "readInet4Address(CharSequence, int, int)",
                "xx1.2.3yy", 2, 7));
        assertEquals(2, a.from);
        assertEquals(7, a.to);
        assertEquals(Kind.SYNTAX, a.answer.kind());
        assertTrue(a.answer.index() >= 2, a.answer.toString());
        assertEquals(Kind.RAISED, HubAnswers.refused(a, true, i -> i, new int[] {0, 9}).kind());
        assertEquals(Answer.syntax(a.answer.name(), a.answer.index() - 2), HubAnswers.refused(a, true, i -> i - 2,
                new int[] {2, 7}));
    }

    /** Each part of an answer compared wrong differs, the absent alike. */
    @Test
    void aWrongAnswerOfEachPartDiffers() {
        Answer max = Answer.constraint("MAX_LENGTH", 5L, 3L);
        assertNull(HubAnswers.differs("e", max, Answer.constraint("MAX_LENGTH", 5L, 3L)));
        for (Answer wrong : List.of(Answer.constraint("MIN_LENGTH", 5L, 3L), Answer.constraint("MAX_LENGTH", 4L, 3L),
                Answer.constraint("MAX_LENGTH", 5L, 4L), Answer.constraint("MAX_LENGTH", null, 3L),
                Answer.constraint("MAX_LENGTH", 5L, null), Answer.syntax("MAX_LENGTH", null),
                Answer.unwritable("MAX_LENGTH"))) {
            assertNotNull(HubAnswers.differs("e", max, wrong), wrong.toString());
        }
        Answer syntax = Answer.syntax("DIGIT", 2);
        for (Answer wrong : List.of(Answer.syntax("DIGIT", 1), Answer.syntax("DIGIT", null), Answer.syntax("SLASH", 2),
                Answer.NOTHING, Answer.NO, Answer.raised("x"))) {
            assertNotNull(HubAnswers.differs("e", syntax, wrong), wrong.toString());
        }
        assertNotNull(HubAnswers.differs("e", Answer.text("a"), Answer.value("a")));
        assertNotNull(HubAnswers.differs("e", Answer.text("a"), Answer.text("b")));
        assertNotNull(HubAnswers.differs("e", Answer.YES, Answer.NO));
        assertNotNull(HubAnswers.differs("e", Answer.value(Map.of("a", "b")), Answer.value(Map.of("a", "c"))));
    }

    /** A planted wrong answer of each kind the case format names, of the cases, is seen by the judge. */
    @Test
    void aCasePlantedWrongDiffers() {
        Map<String, Integer> planted = new TreeMap<>();
        for (Case c : cases) {
            for (Map.Entry<String, Function<Case, Case>> plant : CASE_PLANTS.entrySet()) {
                Case wrong = plant.getValue().apply(c);
                if (wrong != null && planted.merge(plant.getKey() + "|" + c.format(), 1, Integer::sum) <= 3) {
                    assertFalse(judged(wrong).isEmpty(), plant.getKey() + " of " + c.id());
                }
            }
        }
        Set<String> kinds = new TreeSet<>();
        planted.keySet().forEach(k -> kinds.add(k.substring(0, k.indexOf('|'))));
        assertEquals(CASE_PLANTS.keySet(), kinds);
    }

    private static final Map<String, Function<Case, Case>> CASE_PLANTS = casePlants();

    private static Map<String, Function<Case, Case>> casePlants() {
        Map<String, Function<Case, Case>> plants = new TreeMap<>();
        plants.put("verdict", c -> c.accepted() != null && c.written() != null && c.value() == null
                ? new Case(c.id(), c.format(), c.options(), c.input(), c.octets(), null,
                        new Refusal("DIGIT", 0, null, false), null, null) : null);
        // A Punycode read is held to its verdict alone, as the case format holds a format with no raising read.
        plants.put("reason", c -> c.format().equals("punycode") && c.input() != null ? null : refused(c,
                r -> r.reason() == null ? null
                : new Refusal(r.reason().equals("DIGIT") ? "SLASH" : "DIGIT", r.index(), null, false)));
        plants.put("index", c -> c.input() == null || c.format().equals("punycode") ? null : refused(c,
                r -> r.reason() == null ? null
                : new Refusal(r.reason(), r.index() == null ? 0 : r.index() + 1, null, false)));
        plants.put("constraint", c -> refused(c, r -> r.constraint() == null ? null
                : new Refusal(null, null, r.constraint().equals("within") ? "excluding" : "within", false, r.count())));
        plants.put("count", c -> refused(c, r -> r.count() == null ? null
                : new Refusal(null, null, r.constraint(), false, r.count() + 1)));
        plants.put("value read", c -> c.accepted() instanceof String text && !c.format().equals("punycode")
                ? new Case(c.id(), c.format(), c.options(), c.input(), c.octets(), c.value(), null, text + "0",
                        c.written()) : c.accepted() instanceof Map<?, ?> m && !m.isEmpty()
                ? new Case(c.id(), c.format(), c.options(), c.input(), c.octets(), c.value(), null, Map.of("x", "y"),
                        c.written()) : null);
        plants.put("text written", c -> c.written() == null ? null : new Case(c.id(), c.format(), c.options(),
                c.input(), c.octets(), c.value(), c.refused(), c.accepted(), c.written() + "0"));
        plants.put("value written", c -> c.value() == null || c.written() == null ? null : new Case(c.id(),
                c.format(), c.options(), null, null, c.value(), new Refusal(null, null, "within", false), null, null));
        return plants;
    }

    private static Case refused(Case c, Function<Refusal, Refusal> plant) {
        if (c.refused() == null || c.refused().options()) {
            return null;
        }
        Refusal wrong = plant.apply(c.refused());
        return wrong == null ? null : new Case(c.id(), c.format(), c.options(), c.input(), c.octets(), c.value(), wrong,
                c.accepted(), c.written());
    }

    /** The names each shape of case requires, of the classes' public methods. */
    @Test
    void eachShapeRequiresItsNames() {
        Map<String, Integer> sizes = new TreeMap<>();
        for (Case c : cases) {
            String shape = c.format() + " " + shape(c);
            if (SHAPES.containsKey(shape)) {
                sizes.putIfAbsent(shape, HubVectorsTest.required(c).size());
            }
        }
        assertEquals(SHAPES, sizes);
    }

    /** A case's shape: what it holds, its verdict, and whether it sets options. */
    private static String shape(Case c) {
        String holds = c.value() != null ? "value" : c.octets() != null ? "octets"
                : HubVectorsTest.utf8(c.input()) == null ? "surrogate" : c.input() != null ? "input" : "options";
        String verdict = c.refused() == null ? "accepted" : c.refused().options() ? "options refused"
                : c.refused().reason() != null ? "reason" : HubVectorsTest.again(HubVectorsTest.kit(c), c)
                ? "again" : "constraint";
        return holds + ", " + verdict + (c.options() == null ? "" : ", with options");
    }

    /**
     * Of a format and a shape, the names its first case requires: of a text, 7 reads, of a whole text in three types
     * and of a range in two, and the write of the text and its check, at each of three formats, or two where the case
     * sets options; of the octets of a text that is UTF-8, 7 reads, whole and of a range; the writes of the value; and
     * the read back of {@code written} at each format.
     */
    private static final Map<String, Integer> SHAPES = Map.ofEntries(
            Map.entry("ipv4 input, accepted", 3 * (7 * 5 + 2 + 7 * 2 + 5 + 1) + 1),
            Map.entry("ipv4 input, again, with options", 2 * (7 * 5 + 2 + 7 * 2 + 5) + 1),
            Map.entry("ipv4 value, constraint, with options", 2 * 5),
            Map.entry("ipv4 surrogate, options refused, with options", 0),
            Map.entry("host surrogate, reason", 3 * (7 * 5 + 2)),
            Map.entry("host input, accepted", 3 * (7 * 5 + 2 + 7 * 2 + 6 + 1)),
            Map.entry("cidr4 input, accepted", 3 * 5 + 2 + 1),
            Map.entry("cidr4 octets, reason", 3 * 7 * 2),
            Map.entry("eui48 input, accepted", 3 * (9 * 5 + 2 + 9 * 2 + 5 + 1)),
            Map.entry("uri-template input, accepted", 3 * (7 * 5 + 2 + 2)),
            Map.entry("punycode input, accepted", 4),
            Map.entry("uri-template-expansion value, accepted", 3));

    /** The suite's README written to another version of the case format is refused. */
    @Test
    void aSuiteOfAnotherVersionIsRefused(@TempDir Path dir) throws IOException {
        for (int version : new int[] {1, 2, 4}) {
            Files.writeString(dir.resolve("README.md"), "# Planted\n\nThe cases are written to version " + version
                    + " of the case format.\n", StandardCharsets.UTF_8);
            assertNotNull(HubSuite.version(dir), "version " + version);
        }
        Files.writeString(dir.resolve("README.md"), "# Planted\n\nThe cases are written to version 3 of the case"
                + " format.\n", StandardCharsets.UTF_8);
        assertNull(HubSuite.version(dir));
        assertNotEquals(Set.of(), HubSuite.READS);
    }
}
