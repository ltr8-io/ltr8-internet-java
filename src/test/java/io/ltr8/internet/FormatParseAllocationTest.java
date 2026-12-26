package io.ltr8.internet;

import static io.ltr8.internet.AllocationProbe.sink;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What a format's reads and writes allocate, held where the parser's are held: a read of the library's value
 * allocates what the parser's does, a read through a value function that builds nothing and a check allocate
 * nothing, a refusal whose function answers an exception it holds allocates nothing, and a write into a sink of room
 * enough allocates nothing.
 */
class FormatParseAllocationTest {

    private static final RuntimeException HELD = new RuntimeException(null, null, false, false) {
    };

    private static final String MAC = "00-00-5E-00-53-01";
    private static final String MAC_IN_BUFFER = "mac [00:00:5e:00:53:01] up";
    private static final int MAC_FROM = MAC_IN_BUFFER.indexOf('[') + 1;
    private static final int MAC_TO = MAC_IN_BUFFER.indexOf(']');
    private static final byte[] MAC_BYTES = MAC_IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final String MAC_REFUSED = "00-00-5E-00-53-0G";
    private static final MacAddressFormat MAC_HELD = MacAddressFormat.builder()
            .readRefusal((text, from, to, bits, reason, index) -> HELD)
            .writeRefusal((text, bits, reason, index) -> HELD).build();
    private static final MacAddressValue<Object> MAC_NOTHING = address -> Boolean.TRUE;

    private static final StringBuilder ROOM = new StringBuilder(256);
    private static final byte[] DESTINATION = new byte[64];

    @BeforeAll
    static void measurable() {
        assumeTrue(AllocationProbe.supported(), "needs HotSpot's per-thread allocation counter");
    }

    private static Runnable written(Runnable write) {
        return () -> {
            ROOM.setLength(0);
            write.run();
        };
    }

    @Test
    void macAddress() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("MacAddressFormat");
        MacAddressFormat format = MacAddressFormat.STANDARD;
        ledger.noneBeyond("readBytes \"" + MAC + "\"", () -> sink = format.readBytes(MAC), () -> sink = new byte[6]);
        ledger.none("readLong", () -> AllocationProbe.index = (int) format.readLong(MAC));
        ledger.none("readLong ranged", () -> AllocationProbe.index = (int) format.readLong(MAC_IN_BUFFER, MAC_FROM,
                MAC_TO));
        ledger.none("readLong of octets", () -> AllocationProbe.index = (int) format.readLong(MAC_BYTES, MAC_FROM,
                MAC_TO));
        ledger.none("readValue of a function that builds nothing", () -> sink = format.readValue(MAC, MAC_NOTHING));
        ledger.none("readString of a whole String", () -> sink = format.readString(MAC));
        ledger.none("isValid", () -> sink = format.isValid(MAC));
        ledger.none("isValid refused", () -> sink = format.isValid(MAC_REFUSED));
        ledger.none("tryReadBytes refused", () -> sink = format.tryReadBytes(MAC_REFUSED));
        ledger.none("tryReadLong refused", () -> sink = format.tryReadLong(MAC_REFUSED));
        ledger.none("readLong refused, its refusal held", () -> {
            try {
                MAC_HELD.readLong(MAC_REFUSED);
            } catch (RuntimeException e) {
                sink = e;
            }
        });
        ledger.none("write of a long", written(() -> format.write(ROOM, 0x00005E005301L)));
        ledger.none("write of a String", written(() -> format.write(ROOM, MAC)));
        ledger.none("write to octets", () -> AllocationProbe.index = format.write(DESTINATION, 0, 0x00005E005301L));
    }
}
