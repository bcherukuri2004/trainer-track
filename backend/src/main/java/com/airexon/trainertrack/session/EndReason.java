package com.airexon.trainertrack.session;

public enum EndReason {
    /** The trainer ended the session from their device. */
    TRAINER_ENDED,
    /** An administrator closed a session the trainer left open. */
    ADMIN_CLOSED,
    /** Closed by the system after running longer than the allowed maximum. */
    AUTO_CLOSED
}
