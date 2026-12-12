package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/** The bytecode of each hot read is under the size HotSpot's {@code FreqInlineSize} lets a hot callee be inlined at. */
class HotReadSizeTest {

    private static final int FREQ_INLINE_SIZE = 325;

    @Test
    void eachHotReadIsSmallEnoughToInline() throws IOException {
        assertSmall(MailboxParser.class, "scan", 1);
        assertSmall(Octets.class, "string", 1);
        assertSmall(HostName.class, "indexOf", 1);
        assertSmall(HostName.class, "plainLdh", 2);
    }

    private static void assertSmall(Class<?> type, String method, int overloads) throws IOException {
        Map<String, Integer> sizes = codeSizes(type);
        sizes.keySet().removeIf(name -> !name.startsWith(method + "("));
        assertEquals(overloads, sizes.size(), () -> type.getSimpleName() + "." + method + ": " + sizes);
        assertTrue(sizes.values().stream().allMatch(size -> size < FREQ_INLINE_SIZE), sizes::toString);
    }

    /** The length of each method's code, read from its class file (JVMS §4), which no API of Java 21 reads. */
    private static Map<String, Integer> codeSizes(Class<?> type) throws IOException {
        Map<String, Integer> sizes = new TreeMap<>();
        try (DataInputStream in = new DataInputStream(type.getResourceAsStream(type.getSimpleName() + ".class"))) {
            in.skipNBytes(8);
            String[] utf8 = new String[in.readUnsignedShort()];
            for (int i = 1; i < utf8.length; i++) {
                int tag = in.readUnsignedByte();
                if (tag == 1) {
                    utf8[i] = in.readUTF();
                    continue;
                }
                in.skipNBytes(tag == 5 || tag == 6 ? 8 : tag == 15 ? 3 : List.of(7, 8, 16, 19, 20).contains(tag) ? 2 : 4);
                i += tag == 5 || tag == 6 ? 1 : 0;
            }
            in.skipNBytes(6);
            in.skipNBytes(2L * in.readUnsignedShort());
            for (int fieldsThenMethods = 0; fieldsThenMethods < 2; fieldsThenMethods++) {
                for (int members = in.readUnsignedShort(); members > 0; members--) {
                    in.skipNBytes(2);
                    String name = utf8[in.readUnsignedShort()] + utf8[in.readUnsignedShort()];
                    for (int attributes = in.readUnsignedShort(); attributes > 0; attributes--) {
                        boolean code = utf8[in.readUnsignedShort()].equals("Code");
                        int length = in.readInt();
                        if (code) {
                            in.skipNBytes(4);
                            sizes.put(name, in.readInt());
                            length -= 8;
                        }
                        in.skipNBytes(length);
                    }
                }
            }
        }
        return sizes;
    }
}
