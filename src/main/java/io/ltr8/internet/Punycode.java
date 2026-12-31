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

/**
 * RFC 3492's Punycode with IDNA's parameters (§5) ({@link Idna#encodePunycode}, {@link Idna#decodePunycode},
 * {@link Idna#writePunycode}, {@link Idna#readPunycode}): pure arithmetic over code points, with no table. {@code null}
 * is the quiet refusal here, which {@link Idna} turns into an empty {@link java.util.Optional}; the forms that throw
 * build their exception only where they refuse, so the quiet forms allocate nothing for a refusal.
 */
final class Punycode {

    private static final int BASE = 36;
    private static final int TMIN = 1;
    private static final int TMAX = 26;
    private static final int SKEW = 38;
    private static final int DAMP = 700;
    private static final int INITIAL_BIAS = 72;
    private static final int INITIAL_N = 128;

    /**
     * The most code points of Punycode read or written. Decoding and encoding take time that grows with the square of the
     * text, and RFC 3492 bounds neither.
     */
    static final int LONGEST = 256;

    private Punycode() {
    }

    /** Why a text has no Punycode written. */
    enum Refusal {

        /** The text, or its Punycode, is more than {@link #LONGEST} code points. */
        TOO_LONG,

        /** The text holds a lone surrogate, whose Punycode every read refuses. */
        CODE_POINT
    }

    /**
     * {@code text}'s Punycode, or {@code null} where it has none written ({@link #write} throws). Every code point takes one
     * or more, so a text of more than {@link #LONGEST} is refused before any is encoded, and within them the delta never
     * reaches RFC 3492 §6.4's overflow.
     */
    static String encode(String text) {
        return encoded(text) instanceof String punycode ? punycode : null;
    }

    /**
     * {@code text}'s Punycode, or the refusal of it thrown, in this order: more than {@link #LONGEST} code points, a
     * {@link PunycodeLimitException} of no index; then a lone surrogate, before any of it is encoded, an
     * {@link InternetTextException} of {@link InternetTextException.Reason#CODE_POINT}, since every read refuses the
     * surrogate its Punycode would decode to (§6.2 and this class's {@link #decode}), and a write gives no text its own
     * read refuses; then Punycode of more than {@link #LONGEST}, the limit again.
     */
    static String write(String text) {
        Object encoded = encoded(text);
        if (encoded instanceof String punycode) {
            return punycode;
        }
        throw encoded == Refusal.CODE_POINT ? new InternetTextException(InternetTextException.Reason.CODE_POINT)
                : new PunycodeLimitException(PunycodeLimitException.Limit.TOO_LONG, LONGEST, -1);
    }

    /** {@code text}'s Punycode, a {@code String}, or the {@link Refusal} of it. */
    private static Object encoded(String text) {
        if (text.length() > 2 * LONGEST || text.codePointCount(0, text.length()) > LONGEST) {
            return Refusal.TOO_LONG;
        }
        int[] input = new int[text.codePointCount(0, text.length())];
        for (int i = 0, j = 0; j < input.length; j++) {
            input[j] = text.codePointAt(i);
            if (input[j] >= Character.MIN_SURROGATE && input[j] <= Character.MAX_SURROGATE) {
                return Refusal.CODE_POINT;
            }
            i += Character.charCount(input[j]);
        }
        StringBuilder output = new StringBuilder(input.length + 8);
        for (int cp : input) {
            if (cp < 0x80) {
                output.append((char) cp);
            }
        }
        int basic = output.length();
        int handled = basic;
        if (basic > 0) {
            output.append('-');
        }
        int n = INITIAL_N;
        int delta = 0;
        int bias = INITIAL_BIAS;
        while (handled < input.length) {
            int m = Integer.MAX_VALUE;
            for (int cp : input) {
                if (cp >= n && cp < m) {
                    m = cp;
                }
            }
            delta += (m - n) * (handled + 1);
            n = m;
            for (int cp : input) {
                if (cp < n) {
                    delta++;
                }
                if (cp == n) {
                    int q = delta;
                    for (int k = BASE; ; k += BASE) {
                        int t = k <= bias ? TMIN : Math.min(k - bias, TMAX);
                        if (q < t) {
                            break;
                        }
                        output.append(digit(t + (q - t) % (BASE - t)));
                        q = (q - t) / (BASE - t);
                    }
                    output.append(digit(q));
                    bias = adapt(delta, handled + 1, handled == basic);
                    delta = 0;
                    handled++;
                }
            }
            delta++;
            n++;
        }
        return output.length() > LONGEST ? Refusal.TOO_LONG : output.toString();
    }

    /** {@code null} where {@code encoded} is not Punycode, or is more than {@link #LONGEST} code points. */
    static String decode(String encoded) {
        return decoded(encoded, false) instanceof String text ? text : null;
    }

    /**
     * The text {@code encoded} decodes to, or the refusal of it thrown: a {@link PunycodeLimitException} at 0 of more
     * than {@link #LONGEST} code points, before any of it is read, and otherwise a {@link PunycodeSyntaxException} at
     * the place the hub's reasons name.
     */
    static String read(String encoded) {
        Object decoded = decoded(encoded, true);
        if (decoded instanceof String text) {
            return text;
        }
        throw (PunycodeParserException) decoded;
    }

    /** The refusal of a read: {@code null}, or where {@code why}, the exception that says why and where. */
    private static PunycodeParserException refused(boolean why, PunycodeSyntaxException.Reason reason, int index) {
        return why ? new PunycodeSyntaxException(reason, index) : null;
    }

    /**
     * The text {@code encoded} decodes to, a {@code String}, or its refusal: {@code null}, or where {@code why} the
     * exception. Every character before a refusal's place is ASCII, so its index in UTF-16 units is its index in code
     * points.
     */
    private static Object decoded(String encoded, boolean why) {
        if (encoded.length() > 2 * LONGEST || encoded.codePointCount(0, encoded.length()) > LONGEST) {
            return why ? new PunycodeLimitException(PunycodeLimitException.Limit.TOO_LONG, LONGEST, 0) : null;
        }
        int delimiter = encoded.lastIndexOf('-');
        int length = Math.max(delimiter, 0);
        int[] result = new int[Math.max(16, encoded.length())];
        for (int i = 0; i < length; i++) {
            char c = encoded.charAt(i);
            if (c >= 0x80) {
                return refused(why, PunycodeSyntaxException.Reason.NOT_BASIC, i);
            }
            result[i] = c;
        }
        int n = INITIAL_N;
        int i = 0;
        int bias = INITIAL_BIAS;
        for (int in = delimiter > 0 ? delimiter + 1 : 0; in < encoded.length(); ) {
            int start = in;
            int oldi = i;
            int w = 1;
            for (int k = BASE; ; k += BASE) {
                if (in >= encoded.length()) {
                    return refused(why, PunycodeSyntaxException.Reason.TRUNCATED, in);
                }
                int digit = digitValue(encoded.charAt(in));
                if (digit < 0) {
                    return refused(why, PunycodeSyntaxException.Reason.DIGIT, in);
                }
                in++;
                if (digit > (Integer.MAX_VALUE - i) / w) {
                    return refused(why, PunycodeSyntaxException.Reason.OVERFLOW, start);
                }
                i += digit * w;
                int t = k <= bias ? TMIN : Math.min(k - bias, TMAX);
                if (digit < t) {
                    break;
                }
                if (w > Integer.MAX_VALUE / (BASE - t)) {
                    return refused(why, PunycodeSyntaxException.Reason.OVERFLOW, start);
                }
                w *= BASE - t;
            }
            bias = adapt(i - oldi, length + 1, oldi == 0);
            if (i / (length + 1) > Integer.MAX_VALUE - n) {
                return refused(why, PunycodeSyntaxException.Reason.OVERFLOW, start);
            }
            n += i / (length + 1);
            i %= length + 1;
            if (n > Character.MAX_CODE_POINT || (n >= Character.MIN_SURROGATE && n <= Character.MAX_SURROGATE)) {
                return refused(why, PunycodeSyntaxException.Reason.CODE_POINT, start);
            }
            if (length == result.length) {
                result = java.util.Arrays.copyOf(result, length * 2);
            }
            System.arraycopy(result, i, result, i + 1, length - i);
            result[i++] = n;
            length++;
        }
        return new String(result, 0, length);
    }

    /** RFC 3492 §6.1's bias adaptation. */
    private static int adapt(int delta, int numPoints, boolean first) {
        delta = first ? delta / DAMP : delta / 2;
        delta += delta / numPoints;
        int k = 0;
        while (delta > ((BASE - TMIN) * TMAX) / 2) {
            delta /= BASE - TMIN;
            k += BASE;
        }
        return k + (BASE - TMIN + 1) * delta / (delta + SKEW);
    }

    private static char digit(int d) {
        return (char) (d < 26 ? 'a' + d : '0' + d - 26);
    }

    private static int digitValue(char c) {
        if (c >= 'a' && c <= 'z') {
            return c - 'a';
        }
        if (c >= 'A' && c <= 'Z') {
            return c - 'A';
        }
        if (c >= '0' && c <= '9') {
            return c - '0' + 26;
        }
        return -1;
    }
}
