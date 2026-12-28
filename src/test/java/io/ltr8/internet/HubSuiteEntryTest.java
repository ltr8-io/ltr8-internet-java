package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.opentest4j.AssertionFailedError;

/**
 * The suite's entry point over a planted suite: that it calls each check of the whole suite, and not only that each
 * check, called alone, holds.
 */
class HubSuiteEntryTest {

    private static final Map<String, HubSuite.Format> FORMATS = Map.of("media-type",
            new HubSuite.Format(Set.of(), Map.of("TYPE_CHARACTER", true), Set.of()));

    private static final String NO_WRITER = """

            ## The writer's reasons

            No format of this library has a writer's reason.

            ## The writer's options

            No option of this library is a writer's.
            """;

    private static Path suite(Path dir, int octets) throws IOException {
        return suite(dir, octets, NO_WRITER);
    }

    private static Path suite(Path dir, int octets, String writer) throws IOException {
        Files.writeString(dir.resolve("README.md"), """
                # A planted suite

                The cases are written to version 3 of the case format.

                <!-- common: begin -->
                <!-- common: end -->

                ## The capabilities

                | Capability | Cases | What |
                |---|---|---|
                | `octets` | %d | its read takes no octets |
                | `write_reasons` | 0 | its write's refusal carries no reason |
                | `count` | 0 | its length refusal carries no count |
                """.formatted(octets) + writer, StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("fam.json"), "{\"family\": \"fam\", \"about\": \"A test.\", \"cases\": [\n"
                + "{\"id\": \"fam.1\", \"format\": \"media-type\", \"octets\": \"612f62\", \"refused\": {\"reason\":"
                + " \"TYPE_CHARACTER\", \"index\": 1}}\n]}\n", StandardCharsets.US_ASCII);
        return dir;
    }

    /** Runs every test the entry point makes, in order, and answers the last's failure, or null. */
    private static Throwable run(Path cases) throws Throwable {
        return run(cases, Set.of(), new HubSuite.Counts(1, Map.of()));
    }

    private static Throwable run(Path cases, Set<String> lacks, HubSuite.Counts counts) throws Throwable {
        List<DynamicTest> tests = HubSuite.tests(cases, "planted", FORMATS, c -> List.of(), lacks, counts,
                c -> List.of());
        for (DynamicTest test : tests.subList(0, tests.size() - 1)) {
            test.getExecutable().execute();
        }
        try {
            tests.get(tests.size() - 1).getExecutable().execute();
            return null;
        } catch (AssertionFailedError e) {
            return e;
        }
    }

    /**
     * The entry point refuses a suite written to another version of the case format, in one test that names the
     * version, and judges none of its cases.
     */
    @Test
    void theEntryPointRefusesASuiteOfAnotherVersion(@TempDir Path dir) throws Throwable {
        suite(dir, 1);
        String readme = Files.readString(dir.resolve("README.md"), StandardCharsets.UTF_8);
        for (int version : new int[] {1, 2, 4}) {
            Files.writeString(dir.resolve("README.md"), readme.replace("version 3 of", "version " + version + " of"),
                    StandardCharsets.UTF_8);
            List<DynamicTest> tests = HubSuite.tests(dir, "planted", FORMATS, c -> List.of(), Set.of(),
                    new HubSuite.Counts(1, Map.of()), c -> List.of());
            AssertionFailedError refused = assertThrows(AssertionFailedError.class,
                    () -> tests.get(0).getExecutable().execute(), "version " + version);
            assertTrue(tests.size() == 1 && refused.getMessage().contains("it is written to version " + version
                    + " of the case format"), tests.size() + " " + refused.getMessage());
        }
    }

    @Test
    void theEntryPointHoldsTheReadmesCapabilitiesToTheMarks(@TempDir Path dir) throws Throwable {
        assertDoesNotThrow(() -> {
            Throwable none = run(suite(dir, 1));
            if (none != null) {
                throw none;
            }
        });
        Throwable wrong = run(suite(dir, 5));
        assertTrue(wrong != null && wrong.getMessage().contains("the README's capabilities say octets marks 5 cases"),
                String.valueOf(wrong));
        assertThrows(AssertionFailedError.class, () -> {
            throw run(suite(dir, 0));
        });
    }

    /**
     * The entry point holds the README's writer's reasons and writer's options to the formats' lists, each way, over
     * the suite it is given: a row the formats do not hold, a section missing, and a section that both lists rows and
     * says there are none each fail it.
     */
    @Test
    void theEntryPointHoldsTheReadmesWritersTablesToTheFormats(@TempDir Path dir) throws Throwable {
        String reason = NO_WRITER.replace("No format of this library has a writer's reason.",
                "| Reason | Formats | What |\n|---|---|---|\n| `TOO_LONG` | `media-type` | a planted row |");
        Throwable row = run(suite(dir, 1, reason));
        assertTrue(row != null && row.getMessage().contains("the README's writer's reasons of media-type are [TOO_LONG]"),
                String.valueOf(row));
        String option = NO_WRITER.replace("No option of this library is a writer's.",
                "| Option | Formats | What |\n|---|---|---|\n| `upper` | `media-type` | a planted row |");
        Throwable taken = run(suite(dir, 1, option));
        assertTrue(taken != null && taken.getMessage().contains("the README's writer's options of media-type are [upper]"),
                String.valueOf(taken));
        Throwable missing = run(suite(dir, 1, NO_WRITER.substring(0, NO_WRITER.indexOf("## The writer's options"))));
        assertTrue(missing != null && missing.getMessage().contains("has no section The writer's options"),
                String.valueOf(missing));
        Throwable both = run(suite(dir, 1, reason.replace("a planted row |",
                "a planted row |\n\nNo format of this library has a writer's reason.")));
        assertTrue(both != null && both.getMessage().contains("has rows and says"), String.valueOf(both));
    }

    /** The entry point holds the cases run to the figure at the pin, and a declaration to a case it marks. */
    @Test
    void theEntryPointHoldsTheCountsAndTheDeclarations(@TempDir Path dir) throws Throwable {
        Path cases = suite(dir, 1);
        Throwable counted = run(cases, Set.of(), new HubSuite.Counts(2, Map.of()));
        assertTrue(counted != null && counted.getMessage().contains("the suite at the pin comes to"),
                String.valueOf(counted));
        Throwable declared = run(cases, Set.of("lone_surrogates"), new HubSuite.Counts(1, Map.of()));
        assertTrue(declared != null && declared.getMessage().contains("which marks no case of the suite"),
                String.valueOf(declared));
    }
}
