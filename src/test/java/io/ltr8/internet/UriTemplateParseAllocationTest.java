package io.ltr8.internet;

import static io.ltr8.internet.AllocationProbe.sink;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.ltr8.internet.UriTemplate.Value;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What reading a URI Template and expanding it allocate. A template is read once and expanded many times, so the
 * expansion into a builder with room is the figure held to nothing; the README's table states these figures, and
 * this test holds each.
 */
class UriTemplateParseAllocationTest {

    private static final String TEXT = "https://example.com/users{/id}{?fields,page}";
    private static final String REFUSED = "https://example.com/users{/id}{?fields,page:0}";
    private static final UriTemplate TEMPLATE = UriTemplate.parse(TEXT);
    private static final UriTemplate COMPOSITE = UriTemplate.parse("/search{?tags}{&filter*}");
    private static final Map<String, Value> VALUES = Map.of("id", Value.of("ada"), "fields", Value.of("name,email"),
            "page", Value.of("2"));
    private static final Function<String, Value> LOOKUP = VALUES::get;
    private static final Function<String, Value> COMPOSITE_LOOKUP = composite()::get;
    private static final StringBuilder ROOM = new StringBuilder(256);
    private static final UriTemplateParser<Boolean> VALID = UriTemplate.parser().reading(
            (text, from, to, level) -> Boolean.TRUE, UriTemplateRefusal.of(
                    (text, from, to, reason, index) -> AllocationProbe.refused(reason, index),
                    (text, from, to, constraint, limit) -> AllocationProbe.refused(constraint, limit),
                    (text, from, to, constraint, level) -> AllocationProbe.refused(constraint, level))).build();

    private static Map<String, Value> composite() {
        LinkedHashMap<String, String> filter = new LinkedHashMap<>();
        filter.put("lang", "en");
        filter.put("since", "2026");
        return Map.of("tags", Value.of(List.of("rfc", "uri")), "filter", Value.of(filter));
    }

    @BeforeAll
    static void measurable() {
        assumeTrue(AllocationProbe.supported(), "needs HotSpot's per-thread allocation counter");
    }

    @BeforeAll
    static void theExpansionsAreTheOnesMeasured() {
        assertEquals("https://example.com/users/ada?fields=name%2Cemail&page=2", TEMPLATE.expand(VALUES));
        assertEquals("/search?tags=rfc,uri&lang=en&since=2026", COMPOSITE.expand(COMPOSITE_LOOKUP));
    }

    @Test
    void uriTemplate() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("UriTemplate");
        ledger.exactly("UriTemplate.parse \"" + TEXT + "\"", () -> sink = UriTemplate.parse(TEXT), 1672);
        ledger.none("UriTemplate.isValid", () -> sink = UriTemplate.isValid(TEXT));
        ledger.none("UriTemplate.isValid refused", () -> sink = UriTemplate.isValid(REFUSED));
        ledger.none("UriTemplate.tryParse refused", () -> sink = UriTemplate.tryParse(REFUSED));
        ledger.throwsExactly("UriTemplate.parse refused \"" + REFUSED + "\"", UriTemplateSyntaxException.class,
                () -> sink = UriTemplate.parse(REFUSED), 2936);
        ledger.none("a validating Boolean parser, .parse", () -> sink = VALID.parse(TEXT));
        ledger.none("the same, refused", () -> sink = VALID.parse(REFUSED));
        ledger.none("expand(variables, builder) of strings, into a builder with room", () -> {
            ROOM.setLength(0);
            TEMPLATE.expand(LOOKUP, ROOM);
        });
        ledger.exactly("expand(variables, builder) of a list and a map, into a builder with room", () -> {
            ROOM.setLength(0);
            COMPOSITE.expand(COMPOSITE_LOOKUP, ROOM);
        }, 88);
        ledger.exactly("expand(variables) of strings, to a String", () -> sink = TEMPLATE.expand(LOOKUP), 200);
        ledger.exactly("expand(map) of strings, to a String", () -> sink = TEMPLATE.expand(VALUES), 216);
    }
}
