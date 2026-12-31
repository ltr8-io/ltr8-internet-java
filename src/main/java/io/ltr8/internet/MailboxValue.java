package io.ltr8.internet;

/**
 * Makes the value of a mailbox a read admits, from the range of the text it spans and the index of its {@code @}:
 * given to {@link MailboxFormat#readValue(CharSequence, MailboxValue)} at the read, in place of {@link Mailbox#value()},
 * so that the caller decides what is built.
 *
 * <p>A read calls it once for a text it admits, and never for a text it refuses. A function that captures nothing
 * and builds nothing makes a read that allocates nothing. The sequence must not be retained past the call; read from
 * octets, it is the octets, each the character of its value, and the indexes count octets.
 *
 * @param <T> the value the read returns
 */
@FunctionalInterface
public interface MailboxValue<T> {

    /**
     * The value of the mailbox {@code text} holds over {@code [from, to)}: its local part is {@code [from, at)} and its
     * domain {@code (at, to)}. What it returns is the read's result. A value function may not answer null: every read
     * through it, {@code readValue} and {@code tryReadValue} alike, throws a {@link NullPointerException} whose message
     * is {@code the value function answered null}.
     */
    T of(CharSequence text, int from, int to, int at);
}
