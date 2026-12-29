package com.dentistry.shared;

/**
 * Something was asked to go to a state it can't reach from where it is, such as finishing a cancelled booking.
 * Usually another person was faster. Entities throw it; the screen gets 409 illegal_move.
 */
public class IllegalMoveException extends RuntimeException {

    public IllegalMoveException(Enum<?> from, String move) {
        super("Not possible from " + from + ": " + move);
    }
}
