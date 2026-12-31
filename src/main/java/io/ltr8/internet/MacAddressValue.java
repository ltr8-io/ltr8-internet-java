package io.ltr8.internet;

/**
 * Makes the value of an EUI-48 or EUI-64 address a read admits, from its octets as a number: given to
 * {@link EuiFormat#readValue(CharSequence, MacAddressValue)} at the read, in place of the array
 * {@link EuiFormat#readBytes(CharSequence)} returns, so that the caller decides what is built. A read calls it
 * once for a text it admits and never for one it refuses.
 *
 * @param <T> the value the read returns
 */
@FunctionalInterface
public interface MacAddressValue<T> {

    /**
     * The value of the address whose six or eight octets are {@code address}, the first the most significant, as
     * {@code 00-00-5E-00-53-01} is {@code 0x00005E005301}. What it returns is the read's result. A value function may
     * not answer null: every read through it, {@code readValue} and {@code tryReadValue} alike, throws a
     * {@link NullPointerException} whose message is {@code the value function answered null}.
     */
    T of(long address);
}
