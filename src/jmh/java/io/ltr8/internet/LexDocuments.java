package io.ltr8.internet;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;

/**
 * The documents the lexer fixtures read, for the benchmarks only: about 16 KiB of records each, the same records in
 * JSON and in TSON, made from a fixed seed. A record is modelled on the order and diagnostic records of TSON's own
 * tests and schemas: an identifier, a code, a name, a status, integers, decimals and exponents, a boolean, a missing
 * or present note, a list of tags, three fields in the text's own language and a sentence of description.
 *
 * <p>Three texts: {@code ascii}; {@code latin1}, where most words are of Latin-1 letters (all below U+0100); and
 * {@code beyond}, where most words are Greek, Cyrillic, Devanagari, Vietnamese and CJK (above U+0300), all in NFC. In
 * the non-ASCII texts three words in ten are still ASCII, and the structural keys are. One string in about sixteen
 * holds an escape.
 */
final class LexDocuments {

    static final int SIZE = 16 * 1024;

    private static final List<String> ASCII_WORDS = List.of("order", "shipped", "pending", "warehouse", "north",
            "south", "alpha", "beta", "gamma", "delta", "release", "archive", "review", "customer", "invoice", "network",
            "service", "gateway", "accepted", "rejected", "schema", "field", "value", "record", "station", "harbour",
            "copper", "lantern", "meadow", "river", "summit", "window", "garden", "signal", "ledger", "quartz");
    private static final List<String> ASCII_KEYS = List.of("city", "region", "owner", "category", "label", "carrier");

    private static final List<String> LATIN1_WORDS = List.of("café", "naïve", "crème", "brûlée", "fjörður", "señor",
            "müller", "garçon", "déjà", "øresund", "ångström", "jalapeño", "façade", "smørbrød", "größe", "straße",
            "città", "año", "élan", "über", "pâtisserie", "københavn", "zürich", "málaga", "açaí", "fiancée", "æble",
            "tórshavn", "señora", "réservé");
    private static final List<String> LATIN1_KEYS = List.of("größe", "città", "año", "prénom", "émission", "número");

    private static final List<String> BEYOND_WORDS = List.of("αλφα", "δέλτα", "θάλασσα", "λιμάνι", "привет", "склад",
            "заказ", "доставка", "москва", "東京", "倉庫", "注文", "配送", "北京", "नमस्ते", "भारत", "गोदाम",
            "Việt", "Hà", "Nội", "ελληνικά", "кириллица", "数据", "記録", "сеть", "πόλη", "日本語", "город", "κόσμος",
            "दिल्ली");
    private static final List<String> BEYOND_KEYS = List.of("имя", "город", "名前", "数量", "όνομα", "शहर");

    private LexDocuments() {
    }

    static byte[] json(String text) {
        return document(text, true);
    }

    static byte[] tson(String text) {
        return document(text, false);
    }

    private static byte[] document(String text, boolean json) {
        List<String> words;
        List<String> keys;
        switch (text) {
            case "ascii" -> {
                words = ASCII_WORDS;
                keys = ASCII_KEYS;
            }
            case "latin1" -> {
                words = LATIN1_WORDS;
                keys = LATIN1_KEYS;
            }
            case "beyond" -> {
                words = BEYOND_WORDS;
                keys = BEYOND_KEYS;
            }
            default -> throw new IllegalArgumentException(text);
        }
        Random random = new Random(20261221L);
        StringBuilder out = new StringBuilder("[\n");
        boolean first = true;
        while (out.toString().getBytes(StandardCharsets.UTF_8).length < SIZE - 400) {
            if (!first && json) {
                out.setLength(out.length() - 1);
                out.append(",\n");
            }
            first = false;
            new Record(out, random, words, keys, json).write();
        }
        if (json) {
            out.setLength(out.length() - 1);
            out.append('\n');
        }
        out.append("]\n");
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** One record, written in JSON or in TSON. */
    private record Record(StringBuilder out, Random random, List<String> words, List<String> keys, boolean json) {

        void write() {
            out.append("  {\n");
            List<String[]> fields = new java.util.ArrayList<>();
            fields.add(new String[] {"id", Integer.toString(10_000 + random.nextInt(90_000))});
            fields.add(new String[] {"sku", code()});
            fields.add(new String[] {"name", string(phrase(1 + random.nextInt(3)))});
            fields.add(new String[] {"status", json ? "\"" + word(ASCII_WORDS) + "\"" : word(ASCII_WORDS)});
            fields.add(new String[] {"quantity", Integer.toString(1 + random.nextInt(500))});
            fields.add(new String[] {"price", random.nextInt(1000) + "." + (10 + random.nextInt(90))});
            fields.add(new String[] {"ratio", (1 + random.nextInt(9)) + "." + random.nextInt(100)
                    + (random.nextBoolean() ? "e-" : "E+") + (1 + random.nextInt(20))});
            fields.add(new String[] {"delta", "-" + (1 + random.nextInt(400))
                    + (random.nextBoolean() ? "." + random.nextInt(10) : "")});
            fields.add(new String[] {"enabled", random.nextBoolean() ? "true" : "false"});
            fields.add(new String[] {"note", random.nextInt(3) == 0 ? string(phrase(3 + random.nextInt(6)))
                    : json ? "null" : "_"});
            StringBuilder tags = new StringBuilder(json ? "[" : "[ ");
            int count = random.nextInt(5);
            for (int t = 0; t < count; t++) {
                if (json) {
                    tags.append(t == 0 ? "" : ", ").append(string(word()));
                } else {
                    tags.append(word()).append(' ');
                }
            }
            fields.add(new String[] {"tags", tags.append(']').toString()});
            for (int k = 0; k < 3; k++) {
                fields.add(new String[] {keys.get(random.nextInt(keys.size())) + k, json ? string(word()) : word()});
            }
            fields.add(new String[] {"description", string(phrase(5 + random.nextInt(16)))});
            for (int f = 0; f < fields.size(); f++) {
                String[] field = fields.get(f);
                out.append("    ");
                if (json) {
                    out.append('"').append(field[0]).append("\": ").append(field[1]);
                    out.append(f + 1 < fields.size() ? ",\n" : "\n");
                } else {
                    out.append(field[0]).append(": ").append(field[1]).append('\n');
                }
            }
            out.append("  }\n");
        }

        private String code() {
            String code = (char) ('A' + random.nextInt(26)) + "" + (char) ('A' + random.nextInt(26)) + "-"
                    + (1000 + random.nextInt(9000));
            return json ? "\"" + code + "\"" : code;
        }

        /** A word of the text's own, or in three cases of ten an ASCII one. */
        private String word() {
            return random.nextInt(10) < 3 ? word(ASCII_WORDS) : word(words);
        }

        private String word(List<String> from) {
            return from.get(random.nextInt(from.size()));
        }

        private String phrase(int count) {
            StringBuilder phrase = new StringBuilder();
            for (int w = 0; w < count; w++) {
                phrase.append(w == 0 ? "" : " ").append(word());
            }
            return phrase.toString();
        }

        /** A quoted string, with an escape in about one of sixteen. */
        private String string(String content) {
            if (random.nextInt(16) == 0) {
                int at = content.indexOf(' ');
                String escape = switch (random.nextInt(3)) {
                    case 0 -> "\\\"";
                    case 1 -> "\\n";
                    default -> json ? "\\u00e9" : "\\u{E9}";
                };
                content = at < 0 ? content + escape : content.substring(0, at) + escape + content.substring(at);
            }
            return "\"" + content + "\"";
        }
    }
}
