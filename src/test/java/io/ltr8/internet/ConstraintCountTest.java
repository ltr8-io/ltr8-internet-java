package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * A refusal of the library's own for a text's length carries the text's code points as {@code count()}, beside the
 * bound, read and written, of a whole text, a range and octets; and every other constraint carries -1.
 */
class ConstraintCountTest {

    private static final String WIDE = "\uD83D\uDE00\u00E9a\uD800";

    @Test
    void aReferenceRefusedForItsLengthCarriesItsCodePoints() {
        IriFormat longest = IriFormat.builder().maxLength(3).build();
        IriConstraintException read = assertThrows(IriConstraintException.class, () -> longest.readIri(WIDE));
        assertEquals(IriConstraintException.Constraint.MAX_LENGTH, read.constraint());
        assertEquals(3, read.bound());
        assertEquals(4, read.count());
        String text = "xyz" + "a".repeat(9) + "xyz";
        assertEquals(9, assertThrows(IriConstraintException.class, () -> longest.readIri(text, 3, 12)).count());
        byte[] octets = ("a\u00E9\uD83D\uDE00b").getBytes(StandardCharsets.UTF_8);
        assertEquals(4, assertThrows(IriConstraintException.class,
                () -> longest.readIri(octets, 0, octets.length)).count());
        // an octet that is no UTF-8 counts one
        byte[] broken = {'a', 'b', 'c', (byte) 0xE2, (byte) 0x82};
        assertEquals(4, assertThrows(IriConstraintException.class,
                () -> longest.readIri(broken, 0, broken.length)).count());
        IriFormat least = IriFormat.builder().minLength(5).build();
        IriConstraintException shorter = assertThrows(IriConstraintException.class, () -> least.readIri("\u00E9\u00E9"));
        assertEquals(IriConstraintException.Constraint.MIN_LENGTH, shorter.constraint());
        assertEquals(5, shorter.bound());
        assertEquals(2, shorter.count());
        assertEquals(7, assertThrows(IriConstraintException.class,
                () -> longest.write(new StringBuilder(), "abcdefg")).count());
        Iri read7 = IriFormat.STANDARD.readIri("a\u00E9cdefg");
        assertEquals(7, assertThrows(IriConstraintException.class, () -> longest.write(new StringBuilder(), read7))
                .count());
        IriFormat schemes = IriFormat.builder().schemes(List.of("https")).allowRelative(false).build();
        IriConstraintException scheme = assertThrows(IriConstraintException.class, () -> schemes.readIri("http://a"));
        assertEquals(-1, scheme.count());
        assertEquals(-1, scheme.bound());
        assertEquals(-1, assertThrows(IriConstraintException.class, () -> schemes.readIri("a")).count());
    }

    @Test
    void aMailboxRefusedForItsLengthCarriesItsCodePoints() {
        MailboxFormat longest = MailboxFormat.builder().allowDotAtomDomain(true).allowInternationalized(true)
                .maxLength(5).build();
        MailboxConstraintException read = assertThrows(MailboxConstraintException.class,
                () -> longest.readMailbox("\u00E9\u00E9@b.c"));
        assertEquals(MailboxConstraintException.Constraint.MAX_LENGTH, read.constraint());
        assertEquals(5, read.bound());
        assertEquals(6, read.count());
        MailboxFormat least = MailboxFormat.builder().allowDotAtomDomain(true).minLength(9).build();
        MailboxConstraintException shorter = assertThrows(MailboxConstraintException.class,
                () -> least.readMailbox("xa@b.cx", 1, 6));
        assertEquals(MailboxConstraintException.Constraint.MIN_LENGTH, shorter.constraint());
        assertEquals(5, shorter.count());
        assertEquals(6, assertThrows(MailboxConstraintException.class,
                () -> longest.write(new StringBuilder(), "ab@c.d")).count());
    }

    @Test
    void aTemplateRefusedForItsLengthCarriesItsCodePoints() {
        UriTemplateFormat longest = UriTemplateFormat.builder().maxLength(2).build();
        UriTemplateConstraintException read = assertThrows(UriTemplateConstraintException.class,
                () -> longest.readUriTemplate(WIDE));
        assertEquals(UriTemplateConstraintException.Constraint.MAX_LENGTH, read.constraint());
        assertEquals(2, read.bound());
        assertEquals(4, read.count());
        UriTemplateFormat least = UriTemplateFormat.builder().minLength(4).build();
        assertEquals(3, assertThrows(UriTemplateConstraintException.class, () -> least.readUriTemplate("{a}"))
                .count());
        assertEquals(3, assertThrows(UriTemplateConstraintException.class,
                () -> longest.write(new StringBuilder(), "{a}")).count());
        UriTemplateFormat level = UriTemplateFormat.builder().maxLevel(1).build();
        UriTemplateConstraintException above = assertThrows(UriTemplateConstraintException.class,
                () -> level.readUriTemplate("{+a}"));
        assertEquals(UriTemplateConstraintException.Constraint.MAX_LEVEL, above.constraint());
        assertEquals(-1, above.count());
        UriTemplate two = UriTemplateFormat.STANDARD.readUriTemplate("{+a}");
        assertEquals(-1, assertThrows(UriTemplateConstraintException.class, () -> level.write(new StringBuilder(), two))
                .count());
    }
}
