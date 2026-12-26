package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.internet.HostNameConstraintException.Constraint;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * {@link HostNameFormat}: what it writes reads back to the same name, it reads as the parser of the same option does,
 * and a name the option refuses is not written.
 */
class HostNameFormatTest {

    private static final List<String> LABELS = List.of("bücher", "xn--bcher-kva", "münchen", "日本", "xn--wgv71a",
            "παράδειγμα", "пример", "Example", "a-b", "x9");
    private static final List<String> TEXTS = List.of("example.com", "Example.COM", "bücher.example",
            "xn--bcher-kva.example", "BÜCHER.example", "example.com.", "1.2.3.4", "a..b", "-a.b", "a%41.b",
            "xn--zz.example", "日本.jp", "a".repeat(64) + ".b", "");
    private static final HostNameFormat ASCII = HostNameFormat.builder().allowIdn(false).build();

    @Test
    void aWriteReadsBackToTheSameName() {
        SplittableRandom random = new SplittableRandom(1123);
        String ldh = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        for (int i = 0; i < 3_000; i++) {
            StringBuilder text = new StringBuilder();
            int labels = 1 + random.nextInt(4);
            for (int l = 0; l < labels; l++) {
                if (l > 0) {
                    text.append('.');
                }
                if (random.nextInt(4) == 0) {
                    text.append(LABELS.get(random.nextInt(LABELS.size())));
                    continue;
                }
                int length = 1 + random.nextInt(12);
                for (int k = 0; k < length; k++) {
                    // No hyphen first, last, or third and fourth, which RFC 5891 reserves.
                    boolean edge = k == 0 || k == length - 1 || k == 2 || k == 3;
                    text.append(!edge && random.nextInt(8) == 0 ? '-' : ldh.charAt(random.nextInt(l == labels - 1
                            && k == 0 ? 52 : ldh.length())));
                }
            }
            HostName name = HostNameFormat.STANDARD.readHostName(text);
            StringBuilder sink = new StringBuilder();
            HostNameFormat.STANDARD.write(sink, name);
            String written = sink.toString();
            assertEquals(name.unicode(), written, "the format writes the name's canonical text");
            assertEquals(name, HostNameFormat.STANDARD.readHostName(written), written);
            StringBuilder ascii = new StringBuilder();
            HostNameFormat.STANDARD.write(ascii, name.ascii());
            assertEquals(name, HostNameFormat.STANDARD.readHostName(ascii), "the A-label form, written as text");
            byte[] octets = ("[" + written + "]").getBytes(StandardCharsets.UTF_8);
            assertEquals(name, HostNameFormat.STANDARD.readHostName(octets, 1, octets.length - 1));
            if (!name.isIdn()) {
                StringBuilder plain = new StringBuilder();
                ASCII.write(plain, name);
                assertEquals(written, plain.toString());
            }
        }
    }

    @Test
    void aNameIsWrittenAsItsUnicodeFormAndAStringAsGiven() {
        assertEquals("example.com", written(HostNameFormat.STANDARD.readHostName("Example.COM")));
        assertEquals("bücher.example", written(HostNameFormat.STANDARD.readHostName("xn--bcher-kva.example")));
        assertEquals("bücher.example", written(HostNameFormat.STANDARD.readHostName("XN--BCHER-KVA.Example")));
        assertEquals("Example.COM", HostNameFormat.STANDARD.readString("Example.COM"));
        StringBuilder sink = new StringBuilder();
        HostNameFormat.STANDARD.write(sink, "XN--BCHER-KVA.Example");
        assertEquals("XN--BCHER-KVA.Example", sink.toString());
    }

    private static String written(HostName name) {
        StringBuilder sink = new StringBuilder();
        HostNameFormat.STANDARD.write(sink, name);
        return sink.toString();
    }

    @Test
    void eachReadAnswersAndRefusesAsTheParserOfTheSameOptionDoes() {
        HostNameParser<HostName> ascii = HostName.parser().allowIdn(false).build();
        for (String text : TEXTS) {
            for (HostNameFormat format : List.of(HostNameFormat.STANDARD, ASCII)) {
                HostNameParser<HostName> parser = format == ASCII ? ascii : HostNameParser.ANY;
                InternetAddressFormatTest.same(text, parser::parse, parser::parse, parser::parse, parser::isValid,
                        format::readHostName, format::readHostName, format::readHostName, format::isValid,
                        format::readString, (sink, t) -> format.write(sink, t));
                assertEquals(outcome(() -> parser.parse(text)), outcome(() -> format.readHostName(text)));
                assertEquals(parser.tryParse(text), format.tryReadHostName(text), text);
            }
        }
        assertEquals(true, HostNameFormat.STANDARD.allowIdn());
        assertEquals(false, ASCII.allowIdn());
    }

    static String outcome(Supplier<Object> read) {
        try {
            return "value " + read.get();
        } catch (HostSyntaxException e) {
            return "syntax " + e.reason() + " at " + e.index() + ": " + e.getMessage() + ", caused by "
                    + e.getCause();
        } catch (HostNameConstraintException e) {
            return "constraint " + e.constraint() + ": " + e.getMessage();
        }
    }

    @Test
    void aWriteOfANameTheOptionRefusesAppendsNothing() {
        HostName idn = HostName.parse("bücher.example");
        StringBuilder sink = new StringBuilder("kept");
        assertEquals(Constraint.ALLOW_IDN, assertThrows(HostNameConstraintException.class,
                () -> ASCII.write(sink, idn)).constraint());
        assertEquals(Constraint.ALLOW_IDN, assertThrows(HostNameConstraintException.class,
                () -> ASCII.write(sink, idn.ascii())).constraint(), "an A-label is an internationalized label");
        assertEquals(HostSyntaxException.Reason.TRAILING_DOT, assertThrows(HostSyntaxException.class,
                () -> HostNameFormat.STANDARD.write(sink, "example.com.")).reason());
        assertEquals("kept", sink.toString());
        assertEquals(Optional.of(Constraint.ALLOW_IDN), ASCII.violation(idn));
        assertEquals(Optional.empty(), HostNameFormat.STANDARD.violation(idn));
    }

    @Test
    void aFormatThrowsWhatItsRefusalsAnswerAndItsQuietReadsCallNone() {
        RuntimeException answered = new RuntimeException();
        int[] range = new int[2];
        HostNameFormat format = HostNameFormat.builder().allowIdn(false)
                .readRefusal(new HostNameFormat.ReadRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, int from, int to,
                            HostSyntaxException.Reason reason, int index) {
                        throw new AssertionError("refused as syntax");
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint) {
                        range[0] = from;
                        range[1] = to;
                        return answered;
                    }
                })
                .writeRefusal(new HostNameFormat.WriteRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, HostSyntaxException.Reason reason, int index) {
                        return answered;
                    }

                    @Override
                    public RuntimeException constraint(HostName name, Constraint constraint) {
                        return answered;
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, Constraint constraint) {
                        return answered;
                    }
                }).build();
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.readHostName("[bücher.de]", 1, 10)));
        assertEquals(1, range[0]);
        assertEquals(10, range[1]);
        assertSame(answered, assertThrows(RuntimeException.class,
                () -> format.write(new StringBuilder(), HostName.parse("bücher.de"))));
        assertSame(answered, assertThrows(RuntimeException.class, () -> format.write(new StringBuilder(), "a..b")));
        assertFalse(format.isValid("bücher.de"));
        assertFalse(format.isValid("a..b"));
        assertEquals(Optional.empty(), format.tryReadValue("bücher.de", (text, from, to, idn) -> {
            throw new AssertionError("a value made of a name refused");
        }));
        assertEquals(Optional.empty(), format.tryReadString("bücher.de"));
        assertEquals(Optional.of("example.com"), format.tryReadString("example.com"));
    }
}
