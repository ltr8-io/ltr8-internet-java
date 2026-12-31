/*
 * Copyright (c) 2026, Litterat Pty Ltd. All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.ltr8.internet;

import java.time.Duration;
import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** RFC 3492's Punycode, against §7.1's sample strings. A literal's characters beyond ASCII are escapes. */
class PunycodeTest {

    private static void roundTrips(String unicode, String encoded) {
        assertEquals(encoded, Idna.encodePunycode(unicode).orElseThrow());
        assertEquals(unicode, Idna.decodePunycode(encoded).orElseThrow());
    }

    /** §7.1 (A), Arabic (Egyptian). */
    @Test
    void arabic() {
        roundTrips("\u0644\u064A\u0647\u0645\u0627\u0628\u062A\u0643\u0644\u0645\u0648\u0634\u0639\u0631\u0628"
                + "\u064A\u061F", "egbpdaj6bu4bxfgehfvwxn");
    }

    /** §7.1 (B), Chinese (simplified). */
    @Test
    void chinese() {
        roundTrips("\u4ED6\u4EEC\u4E3A\u4EC0\u4E48\u4E0D\u8BF4\u4E2D\u6587", "ihqwcrb4cv8a8dqg056pqjye");
    }

    /** §7.1 (L), mixing basic and non-basic code points, with uppercase basic ones kept as given. */
    @Test
    void mixedBasicAndNonBasic() {
        roundTrips("3\u5E74B\u7D44\u91D1\u516B\u5148\u751F", "3B-ww4c5e180e575a65lsy2b");
    }

    /** §7.1 (Q), a code point beyond the BMP-free samples: the Japanese "そのスピードで". */
    @Test
    void japanese() {
        roundTrips("\u305D\u306E\u30B9\u30D4\u30FC\u30C9\u3067", "d9juau41awczczp");
    }

    @Test
    void theCommonCase() {
        roundTrips("b\u00FCcher", "bcher-kva");
        roundTrips("\u00FC", "tda");
    }

    /** \u00A77.1 has no sample beyond the BMP: these encodings are those of CPython's {@code punycode} codec. */
    @Test
    void codePointsBeyondTheBmp() {
        roundTrips("a\uD83D\uDE00b", "ab-no82a");
        roundTrips("\uD842\uDFB7\u91CE\u5BB6", "fctt27jo60v");
        roundTrips("\uDBFF\uDFFDz\uD800\uDC00", "z-w10ix8852h");
    }

    /** RFC 3492 \u00A76.3 writes the delimiter after any basic code points, so all-ASCII text gains one. */
    @Test
    void asciiTextEncodesToItselfAndTheDelimiter() {
        roundTrips("abc", "abc-");
    }

    /** The {@code xn--} prefix is no part of Punycode: passed in, it is four basic code points like any other. */
    @Test
    void thePrefixIsTextLikeAnyOther() {
        assertEquals("xn--b\u00CAcher", Idna.decodePunycode("xn--bcher-kva").orElseThrow());
        assertEquals("xn--bcher-u9a", Idna.encodePunycode("xn--b\u00FCcher").orElseThrow());
    }

    /**
     * 256 code points are the library's own limit: what is counted is the Punycode, the delimiter in it, on both sides.
     * Punycode is ASCII, so a text that is Punycode counts as many octets.
     */
    @Test
    void punycodeOfMoreThan256CodePointsIsNeitherReadNorWritten() {
        String longest = "a".repeat(255);
        roundTrips(longest, longest + "-");
        assertTrue(Idna.encodePunycode(longest + "a").isEmpty());
        assertTrue(Idna.decodePunycode(longest + "a-").isEmpty());
        // one character beyond ASCII among basic ones, whose digits the Punycode holds too
        String basic = "a".repeat(252);
        assertEquals(256, Idna.encodePunycode(basic + "\u0080").orElseThrow().length());
        assertTrue(Idna.encodePunycode("a" + basic + "\u0080").isEmpty());
        assertTrue(Idna.encodePunycode("\uD83D\uDE00".repeat(1 << 20)).isEmpty());
        assertTrue(Idna.decodePunycode("-".repeat(1 << 20)).isEmpty());
    }

    /** No answer tells when the limit is judged. To encode these 400,000 code points first takes minutes. */
    @Test
    void aTextTooLongIsRefusedBeforeItIsEncoded() {
        StringBuilder distinct = new StringBuilder();
        for (int i = 0; i < 400_000; i++) {
            distinct.appendCodePoint(0x10000 + i);
        }
        String text = distinct.toString();
        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> assertTrue(Idna.encodePunycode(text).isEmpty()));
    }

    /**
     * RFC 3492 \u00A76.4's overflow is of no text within the limit: the greatest delta is of the greatest code point
     * after as many others as there is room for, and each text here is read back as itself.
     */
    @Test
    void noDeltaWithinTheLimitOverflows() {
        for (int basic = 0; basic < 248; basic++) {
            String text = "a".repeat(basic) + "\uDBFF\uDFFF";
            assertEquals(text, Idna.decodePunycode(Idna.encodePunycode(text).orElseThrow()).orElseThrow());
        }
        Random random = new Random(7);
        int written = 0;
        for (int i = 0; i < 20_000; i++) {
            StringBuilder text = new StringBuilder();
            for (int n = random.nextInt(257); n > 0; n--) {
                int c = random.nextInt(random.nextInt(4) == 0 ? 0x110000 : 0x100);
                text.appendCodePoint(c >= 0xD800 && c < 0xE000 ? 'b' : c);
            }
            String encoded = Idna.encodePunycode(text.toString()).orElse(null);
            if (encoded != null) {
                written++;
                assertTrue(encoded.length() <= 256);
                assertEquals(text.toString(), Idna.decodePunycode(encoded).orElseThrow());
            }
        }
        assertTrue(written > 5_000 && written < 15_000, written + " of 20,000 written");
    }

    /**
     * A lone surrogate is written as no Punycode: every read refuses the code point its Punycode would decode to, as
     * {@code ib9b} decodes to U+D800, and a write gives no text its own read refuses. It is judged after the text's
     * length and before any of it is encoded, so a text past the limit is refused for that whatever it holds, and one
     * within it for the surrogate, though its Punycode would be past the limit too.
     */
    @Test
    void aLoneSurrogateIsWrittenAsNoPunycodeAfterTheTextsLengthAndBeforeItsPunycodes() {
        for (String text : new String[] {"\uD800", "\uDFFF", "a\uD800", "\uD800-", "\uDC00\uD800", "\u00E9\uDBFF",
            "\uD83D\uDE00\uD83D"}) {
            assertTrue(Idna.encodePunycode(text).isEmpty(), text);
            assertEquals("CODE_POINT", refusal(text));
        }
        assertTrue(Idna.decodePunycode("ib9b").isEmpty());
        String surrogate = "\uD800";
        // 257 code points, one a surrogate: the length first
        assertEquals("TOO_LONG", refusal("\u00E9".repeat(256) + surrogate));
        assertEquals("TOO_LONG", refusal(surrogate + "a".repeat(256)));
        // 101 code points whose Punycode would be past 256: the surrogate, before it is encoded
        StringBuilder spread = new StringBuilder();
        for (int i = 0; i < 100; i++) {
            spread.appendCodePoint(0x4E00 + 37 * i);
        }
        String wide = spread.toString();
        assertEquals("TOO_LONG", refusal(wide + "\u4E00"));
        assertEquals("CODE_POINT", refusal(wide + surrogate));
        assertEquals("CODE_POINT", refusal(surrogate + wide));
        // 256 code points and no surrogate, whose Punycode is past 256
        assertEquals("TOO_LONG", refusal("a".repeat(255) + "\u00E9"));
        assertEquals(null, refusal("a".repeat(252) + "\u0080"));
        assertEquals(null, refusal("\uD83D\uDE00"));
    }

    /** Why {@link Idna#writePunycode} refuses {@code text}, by the name of its reason or limit, or null where it writes. */
    private static String refusal(String text) {
        try {
            Idna.writePunycode(text);
            return null;
        } catch (PunycodeLimitException e) {
            return e.limit().name();
        } catch (InternetTextException e) {
            return e.reason().name();
        }
    }

    @Test
    void notPunycodeDecodesToNull() {
        assertTrue(Idna.decodePunycode("bcher-kv!").isEmpty());
        assertTrue(Idna.decodePunycode("b\u00FCcher-kva").isEmpty());
        // U+0080, the first code point that is not basic, before the delimiter (RFC 3492 section 6.2)
        assertTrue(Idna.decodePunycode("\u0080-a").isEmpty());
        assertTrue(Idna.decodePunycode("99999999999").isEmpty());
    }
}
