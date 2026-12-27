package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.internet.HostSyntaxException.Reason;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * RFC 5891 §4.2.3.1 keeps {@code --} out of a U-label's third and fourth <em>characters</em>, and U+20BB7 is one
 * character in two {@code char}s and four octets. Every answer here is stated, since {@code HostEquivalenceTest}'s
 * oracle is of this project.
 */
class ReservedHyphensTest {

    private static final MailboxFormat INTERNATIONALIZED = MailboxFormat.builder().allowInternationalized(true).build();

    /**
     * A name, and its A-label form where it is one; otherwise {@code ascii} is null, and the index of the label's
     * third character counts {@code char}s and octets.
     */
    private record Row(String text, String ascii, int index, int octetIndex) {

        private static Row admitted(String text, String ascii) {
            return new Row(text, ascii, -1, -1);
        }

        private static Row refused(String text, int index, int octetIndex) {
            return new Row(text, null, index, octetIndex);
        }

        /** What a read answers, its indexes {@code from} past those of the name alone. */
        private Object answer(Object reason, int from, boolean octets) {
            return ascii != null ? ascii : List.of(reason, from + (octets ? octetIndex : index));
        }
    }

    static Stream<Row> rows() {
        return Stream.of(
                Row.refused("𠮷a--b.example", 3, 5),
                Row.admitted("𠮷--a.example", "xn----a-1m15b.example"),
                Row.refused("xn--a--b-zy06c.example", 0, 0),
                Row.admitted("xn----a-1m15b.example", "xn----a-1m15b.example"),
                Row.refused("𠮷---", 3, 5),
                Row.refused("a𠮷--b.example", 3, 5),
                Row.refused("𠮷𠮷--a.example", 4, 8),
                Row.refused("x.𠮷a--b", 5, 7),
                Row.refused("例a--b.example", 2, 4),
                Row.admitted("例--a.example", "xn----a-uc0e.example"));
    }

    /** One format's read of a range of text or of octets: the name's A-label form, or the reason and the index. */
    private interface Read {

        Object of(CharSequence text, byte[] octets, int from, int to);
    }

    /**
     * {@code reading}, a format's read that throws its default refusal, answering the reason and the index of a
     * host's, a host and port's or a mailbox's refusal in place of throwing it.
     */
    private static Read refusedAs(Read reading) {
        return (text, octets, from, to) -> {
            try {
                return reading.of(text, octets, from, to);
            } catch (HostSyntaxException e) {
                return List.of(e.reason(), e.index());
            } catch (HostPortSyntaxException e) {
                return List.of(e.reason(), e.index());
            } catch (MailboxSyntaxException e) {
                return List.of(e.reason(), e.index());
            }
        };
    }

    @ParameterizedTest
    @MethodSource("rows")
    void aHostName(Row row) {
        HostNameValue<Object> value = ReservedHyphensTest::ascii;
        HostNameFormat format = HostNameFormat.STANDARD;
        each(row, Reason.RESERVED_HYPHENS, "", "", refusedAs((text, octets, from, to) -> text != null
                ? format.readValue(text, from, to, value) : format.readValue(octets, from, to, value)));
    }

    @ParameterizedTest
    @MethodSource("rows")
    void aHost(Row row) {
        HostValue<Object> value = HostValue.of(ReservedHyphensTest::ascii, address -> "IPv4", (high, low) -> "IPv6");
        HostFormat format = HostFormat.STANDARD;
        each(row, Reason.RESERVED_HYPHENS, "", "", refusedAs((text, octets, from, to) -> text != null
                ? format.readValue(text, from, to, value) : format.readValue(octets, from, to, value)));
    }

    @ParameterizedTest
    @MethodSource("rows")
    void aHostAndPort(Row row) {
        HostPortValue<Object> value = new HostPortValue<>() {
            @Override
            public Object name(CharSequence text, int from, int to, boolean idn, int port) {
                return ascii(text, from, to, idn);
            }

            @Override
            public Object ipv4(int address, int port) {
                return "IPv4";
            }

            @Override
            public Object ipv6(long high, long low, int port) {
                return "IPv6";
            }
        };
        HostPortFormat format = HostPortFormat.STANDARD;
        each(row, HostPortSyntaxException.Reason.HOST, "", ":80", refusedAs((text, octets, from, to) -> text != null
                ? format.readValue(text, from, to, value) : format.readValue(octets, from, to, value)));
    }

    @ParameterizedTest
    @MethodSource("rows")
    void anInternationalizedMailbox(Row row) {
        MailboxValue<Object> value = (text, from, to, at) -> ascii(text, at + 1, to, true);
        each(row, MailboxSyntaxException.Reason.DOMAIN, "a@", "", refusedAs((text, octets, from, to) -> text != null
                ? INTERNATIONALIZED.readValue(text, from, to, value)
                : INTERNATIONALIZED.readValue(octets, from, to, value)));
    }

    /** The exceptions are worded by judging the text again, which agrees on the index or throws of itself. */
    @Test
    void theExceptionsCarryTheIndex() {
        String name = "𠮷a--b.example";
        for (HostSyntaxException thrown : List.of(
                assertThrows(HostSyntaxException.class, () -> HostNameFormat.STANDARD.readHostName(name)),
                assertThrows(HostSyntaxException.class, () -> HostFormat.STANDARD.readHost(name)),
                (HostSyntaxException) assertThrows(HostPortSyntaxException.class,
                        () -> HostPortFormat.STANDARD.readHostPort(name + ":80")).getCause())) {
            assertEquals(List.of(Reason.RESERVED_HYPHENS, 3), List.of(thrown.reason(), thrown.index()));
            assertEquals("has label 1, which has hyphens in its third and fourth places (RFC 5891 §4.2.3.1)",
                    thrown.detail());
        }
    }

    /** The name between {@code before} and {@code after}, whole and over a range, as text and as octets. */
    private static void each(Row row, Object reason, String before, String after, Read read) {
        String whole = before + row.text + after;
        String ranged = "é" + whole + "-";
        byte[] octets = whole.getBytes(StandardCharsets.UTF_8);
        byte[] rangedOctets = ranged.getBytes(StandardCharsets.UTF_8);
        int from = before.length();
        assertAll(
                () -> assertEquals(row.answer(reason, from, false), read.of(whole, null, 0, whole.length()), "whole"),
                () -> assertEquals(row.answer(reason, from + 1, false), read.of(new StringBuilder(ranged), null, 1,
                        ranged.length() - 1), "a range"),
                () -> assertEquals(row.answer(reason, from, true), read.of(null, octets, 0, octets.length), "octets"),
                () -> assertEquals(row.answer(reason, from + 2, true), read.of(null, rangedOctets, 2,
                        rangedOctets.length - 1), "a range of octets"));
    }

    private static Object ascii(CharSequence text, int from, int to, boolean idn) {
        return HostName.value().of(text, from, to, idn).ascii();
    }
}
