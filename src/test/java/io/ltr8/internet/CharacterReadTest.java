package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Main code reads a character of a {@link CharSequence} through {@link Octets#at} alone. The sources are read, since no
 * answer shows it: a {@code charAt} on the sequence itself is right, and several times slower where a program passes
 * other sequences than a {@code String}. A {@code String} of the library's own is read as it is.
 */
class CharacterReadTest {

    private static final Pattern SEQUENCE = Pattern.compile("\\bCharSequence (\\w+)");

    /** What ends a member of a top-level type, and so the reach of any name declared in it. */
    private static final String END = "\n    }\n";

    @Test
    void everyCharacterOfASequenceIsReadThroughTheOneMethod() throws IOException {
        List<String> found = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path source : files.filter(file -> file.toString().endsWith(".java")).sorted().toList()) {
                String text = Files.readString(source);
                for (Matcher declared = SEQUENCE.matcher(text); declared.find(); ) {
                    int end = text.indexOf(END, declared.end());
                    String reach = text.substring(declared.end(), end < 0 ? text.length() : end);
                    Pattern direct = Pattern.compile("\\b" + declared.group(1) + "(\\.charAt\\(|::charAt|\\.chars\\(|"
                            + "\\.codePoints\\()|Character\\.codePoint(At|Before)\\(" + declared.group(1) + "\\b");
                    for (Matcher read = direct.matcher(reach); read.find(); ) {
                        found.add(source.getFileName() + ": " + read.group());
                    }
                }
                for (Matcher cast = Pattern.compile("\\(\\(CharSequence\\) \\w+\\)\\.charAt").matcher(text);
                        cast.find(); ) {
                    found.add(source.getFileName() + ": " + cast.group());
                }
            }
        }
        assertEquals(List.of("Octets.java: ((CharSequence) text).charAt"), found);
    }
}
