package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The reader's faults of a case, judged by planted files: what it must find before any port is asked the case. */
class HubSuiteCaseFaultsTest {

    private static final Map<String, HubSuite.Format> FORMATS = Map.of("media-type",
            new HubSuite.Format(Set.of("max_length", "types"), Map.of("TYPE_CHARACTER", true),
                    Set.of("max_length", "types"), Set.of(), Set.of("QUOTED_CHARACTER"), Set.of(), false, true));

    private static List<String> faults(Path dir, String refused) throws IOException {
        return caseFaults(dir, "\"input\": \"a/b\", \"refused\": " + refused);
    }

    /** The faults of a file of one media type case, of the keys after its id and format. */
    private static List<String> caseFaults(Path dir, String keys) throws IOException {
        Path file = dir.resolve("fam.json");
        Files.writeString(file, "{\"family\": \"fam\", \"about\": \"A test.\", \"cases\": [\n"
                + "{\"id\": \"fam.1\", \"format\": \"media-type\", " + keys + "}\n"
                + "]}\n", StandardCharsets.US_ASCII);
        return HubSuite.read(file, FORMATS, c -> List.of(), new HashMap<>()).faults();
    }

    /** A count beside a refusal for a length alone, and always there; a writer's reason never beside a text read. */
    @Test
    void aCountAndAWritersReasonAreHeldToTheirPlace(@TempDir Path dir) throws IOException {
        String bounded = "\"options\": {\"max_length\": 2}, \"input\": \"a/b\", \"refused\": ";
        assertEquals(List.of(), caseFaults(dir, bounded + "{\"constraint\": \"max_length\", \"count\": 3}"));
        assertEquals(1, caseFaults(dir, bounded + "{\"constraint\": \"max_length\"}").size(), "a length with no count");
        String types = "\"options\": {\"types\": [\"a\"]}, \"input\": \"a/b\", \"refused\": ";
        assertEquals(List.of(), caseFaults(dir, types + "{\"constraint\": \"types\"}"));
        assertEquals(1, caseFaults(dir, types + "{\"constraint\": \"types\", \"count\": 3}").size(),
                "a count beside a bound on the value");
        assertEquals(1, faults(dir, "{\"reason\": \"QUOTED_CHARACTER\"}").size(),
                "a writer's reason beside a text read");
    }

    /**
     * The layout the README fixes, which the file written back shows: keys of a case out of order, a second space, and a
     * string not escaped as the README writes it each give a fault, and the file in its layout none.
     */
    @Test
    void aFileOutOfItsLayoutIsAFault(@TempDir Path dir) throws IOException {
        String refused = "\"refused\": {\"reason\": \"TYPE_CHARACTER\", \"index\": 1}";
        assertEquals(List.of(), caseFaults(dir, "\"input\": \"a\\u00e9/b\", " + refused));
        for (String keys : List.of("\"input\": \"a/b\",  " + refused, refused + ", \"input\": \"a/b\"",
                "\"input\": \"a\\u00E9/b\", " + refused, "\"input\": \"a\\/b\", " + refused,
                "\"input\": \"a/b\", \"refused\": {\"index\": 1, \"reason\": \"TYPE_CHARACTER\"}")) {
            List<String> faults = caseFaults(dir, keys);
            assertTrue(faults.stream().anyMatch(f -> f.contains("not in the layout the README fixes")), keys + " "
                    + faults);
        }
        assertEquals(List.of(), caseFaults(dir, "\"options\": {\"max_length\": 9, \"types\": [\"a\"]}, \"input\":"
                + " \"a/b\", " + refused));
        assertTrue(caseFaults(dir, "\"options\": {\"types\": [\"a\"], \"max_length\": 9}, \"input\": \"a/b\", "
                + refused).stream().anyMatch(f -> f.contains("not in the layout")), "options out of their order");
    }

    /** An index counts the text's code points and its end is its length: an index past it is the case's fault. */
    @Test
    void anIndexPastTheEndOfItsTextIsAFaultOfTheCase(@TempDir Path dir) throws IOException {
        assertEquals(List.of(), faults(dir, "{\"reason\": \"TYPE_CHARACTER\", \"index\": 3}"));
        List<String> past = faults(dir, "{\"reason\": \"TYPE_CHARACTER\", \"index\": 4}");
        assertTrue(past.size() == 1 && past.get(0).contains("past the end of its text"), past.toString());
    }
}
