package io.ltr8.internet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * A value no form has text for has one reason, the library's own, in every format that can meet it, and not the
 * syntax reason of the text each format reads.
 */
class InternetTextExceptionTest {

    /**
     * An IPv6 address with a scope is {@link InternetTextException.Reason#SCOPED_ADDRESS} in each of the three
     * formats that write one, by default, with no cause and the sink as it was.
     */
    @Test
    void aScopedAddressHasOneReasonInEveryFormatThatWritesIt() throws Exception {
        Inet6Address scoped = Inet6Address.getByAddress(null, InetAddress.getByName("fe80::1").getAddress(), 3);
        Host.Address host = new Host.Address(scoped);
        StringBuilder sink = new StringBuilder("kept");
        for (Executable write : List.<Executable>of(() -> Inet6AddressFormat.STANDARD.write(sink, scoped),
                () -> HostFormat.STANDARD.write(sink, host), () -> HostFormat.STANDARD.write(sink, (Host) host),
                () -> HostPortFormat.STANDARD.write(sink, HostPort.of(host, 80)),
                () -> HostPortFormat.STANDARD.write(sink, HostPort.of(host)))) {
            InternetTextException refused = assertThrows(InternetTextException.class, write);
            assertEquals(InternetTextException.Reason.SCOPED_ADDRESS, refused.reason());
            assertNull(refused.getCause(), refused::toString);
        }
        assertEquals("kept", sink.toString());
        assertFalse(Inet6AddressFormat.STANDARD.isWritable(scoped));
        assertFalse(HostFormat.STANDARD.isWritable(host));
        assertFalse(HostPortFormat.STANDARD.isWritable(HostPort.of(host, 80)));
    }

    /** Each reason is met by a write of its own, through the default refusal. */
    @Test
    void eachReasonIsAWritesOwn() {
        StringBuilder sink = new StringBuilder();
        assertEquals(InternetTextException.Reason.EUI_WIDTH, assertThrows(InternetTextException.class,
                () -> MacAddressFormat.STANDARD.write(sink, new byte[8])).reason());
        assertEquals(InternetTextException.Reason.PREFIX_LENGTH, assertThrows(InternetTextException.class,
                () -> CidrInet4NetworkFormat.STANDARD.write(sink, 0, 33)).reason());
        assertEquals(InternetTextException.Reason.PREFIX_LENGTH, assertThrows(InternetTextException.class,
                () -> CidrInet6NetworkFormat.STANDARD.write(sink, 0L, 0L, -1)).reason());
        assertEquals(InternetTextException.Reason.PORT, assertThrows(InternetTextException.class,
                () -> HostPortFormat.STANDARD.write(sink, 0, 65536)).reason());
        assertEquals(0, sink.length());
    }
}
