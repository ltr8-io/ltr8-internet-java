package io.ltr8.internet;

/**
 * The options of a template's read, judged once: a {@link UriTemplateFormat}'s engine, which holds its bounds and
 * reads nothing itself, the format's read being its own. Immutable.
 *
 * <p>The text's length is judged before anything else of it, {@code minLength} and then {@code maxLength}, in code
 * points: a surrogate standing alone counts one, and so, of octets, does each character and each maximal subpart of an
 * ill-formed sequence. A read given no {@code maxLength} takes a text of up to 8,192. What a template expands to is
 * not bounded.
 *
 * <p>Every template is read by RFC 6570 §2's Level 4 grammar, as §2 recommends of a processor of any level, so that a
 * template above the level a caller expands is refused as that, by {@code maxLevel}, and not as text that is no
 * template.
 */
final class UriTemplateParser {

    private final int minLength;
    private final int maxLength;
    private final int maxLevel;

    private UriTemplateParser(Builder builder) {
        this.minLength = builder.minLength;
        this.maxLength = builder.maxLength;
        this.maxLevel = builder.maxLevel;
    }

    /** The least length of a text, in code points, 0 where the option is not set. */
    int minLength() {
        return minLength;
    }

    /** The greatest length of a text, in code points, 8,192 where the option is not set. */
    int maxLength() {
        return maxLength;
    }

    /** The highest level admitted, 4 where the option is not set. */
    int maxLevel() {
        return maxLevel;
    }

    /** The options of a {@link UriTemplateParser}, each at its default until given; one given twice is the second. */
    static final class Builder {

        private int minLength;
        private int maxLength = LengthBound.TEMPLATE;
        private int maxLevel = 4;

        Builder() {
        }

        /** The least length of a text, in code points; 0, which is none, by default. */
        Builder minLength(int minLength) {
            this.minLength = minLength;
            return this;
        }

        /** The greatest length of a text, in code points, 0 to 65,536; 8,192 by default. */
        Builder maxLength(int maxLength) {
            this.maxLength = maxLength;
            return this;
        }

        /** The highest of RFC 6570 §1.2's levels admitted, 1 to 4; 4, the default, admits every template. */
        Builder maxLevel(int level) {
            maxLevel = level;
            return this;
        }

        /**
         * The options judged.
         *
         * @throws IllegalArgumentException where {@code maxLevel} is outside 1 to 4, {@code minLength} is negative or
         *         above {@code maxLength}, or {@code maxLength} is outside 0 to 65,536
         */
        UriTemplateParser build() {
            LengthBound.check(minLength, maxLength, 0, LengthBound.TEMPLATE);
            if (maxLevel < 1 || maxLevel > 4) {
                throw new IllegalArgumentException("maxLevel " + maxLevel + " is outside 1-4, the levels RFC 6570 "
                        + "§1.2 defines");
            }
            return new UriTemplateParser(this);
        }
    }
}
