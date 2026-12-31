package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.function.LongFunction;
import org.junit.jupiter.api.Test;

/**
 * Each format with a {@code maxLength} answers its ceiling, by each of its forms: its builder takes the ceiling and
 * refuses one more, and a text of one code point more than the ceiling, under a {@code maxLength} at the ceiling, is
 * refused for {@code MAX_LENGTH} with the ceiling as its {@code bound()}.
 */
class MaxLengthCeilingTest {

    /** {@code build} takes {@code ceiling} and refuses one more, naming the ceiling. */
    private static void builderTakesTheCeiling(long ceiling, LongFunction<Object> build) {
        build.apply(ceiling);
        assertEquals("maxLength is " + (ceiling + 1) + ", and is from " + (ceiling == 8_192 ? 1 : 0) + " to " + ceiling,
                assertThrows(IllegalArgumentException.class, () -> build.apply(ceiling + 1)).getMessage());
    }

    @Test
    void aReferencesCeilingIsEightTimesItsDefaultUnderEitherGrammar() {
        for (Iri.Grammar grammar : Iri.Grammar.values()) {
            assertEquals(65_536, IriFormat.builder().grammar(grammar).build().maxLengthCeiling(), grammar::toString);
            IriFormat atCeiling = IriFormat.builder().grammar(grammar).maxLength(65_536).build();
            assertEquals(65_536, atCeiling.maxLengthCeiling());
            builderTakesTheCeiling(65_536, n -> IriFormat.builder().grammar(grammar).maxLength(n).build());
            assertEquals(65_536, atCeiling.readIri("a".repeat(65_536)).text().length());
            IriConstraintException past = assertThrows(IriConstraintException.class,
                    () -> atCeiling.readIri("a".repeat(65_537)));
            assertEquals(IriConstraintException.Constraint.MAX_LENGTH, past.constraint());
            assertEquals(atCeiling.maxLengthCeiling(), past.bound());
            assertEquals(65_537, past.count());
        }
    }

    @Test
    void aTemplatesCeilingIsEightTimesItsDefault() {
        assertEquals(65_536, UriTemplateFormat.STANDARD.maxLengthCeiling());
        UriTemplateFormat atCeiling = UriTemplateFormat.builder().maxLength(65_536).build();
        assertEquals(65_536, atCeiling.maxLengthCeiling());
        builderTakesTheCeiling(65_536, n -> UriTemplateFormat.builder().maxLength(n).build());
        atCeiling.readUriTemplate("a".repeat(65_536));
        UriTemplateConstraintException past = assertThrows(UriTemplateConstraintException.class,
                () -> atCeiling.readUriTemplate("a".repeat(65_537)));
        assertEquals(UriTemplateConstraintException.Constraint.MAX_LENGTH, past.constraint());
        assertEquals(atCeiling.maxLengthCeiling(), past.bound());
    }

    @Test
    void aMailboxsCeilingIsEightTimesItsDefaultInEveryMode() {
        for (boolean internationalized : new boolean[] {false, true}) {
            assertEquals(8_192, MailboxFormat.builder().allowInternationalized(internationalized).build()
                    .maxLengthCeiling());
            MailboxFormat atCeiling = MailboxFormat.builder().allowDotAtomDomain(true)
                    .allowInternationalized(internationalized).maxLength(8_192).build();
            assertEquals(8_192, atCeiling.maxLengthCeiling());
            builderTakesTheCeiling(8_192, n -> MailboxFormat.builder().allowDotAtomDomain(true)
                    .allowInternationalized(internationalized).maxLength(n).build());
            atCeiling.readMailbox("a@" + "b".repeat(8_190));
            MailboxConstraintException past = assertThrows(MailboxConstraintException.class,
                    () -> atCeiling.readMailbox("a@" + "b".repeat(8_191)));
            assertEquals(MailboxConstraintException.Constraint.MAX_LENGTH, past.constraint());
            assertEquals(atCeiling.maxLengthCeiling(), past.bound());
        }
    }
}
