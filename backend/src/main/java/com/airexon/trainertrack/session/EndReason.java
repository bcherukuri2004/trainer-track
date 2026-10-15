package com.airexon.trainertrack.session;

public enum EndReason {
    /** The trainer ended the session from their device. */
    TRAINER_ENDED,
    /** Legacy value retained for clock records created before manual administrator closure was removed. */
    ADMIN_CLOSED,
    /** Closed by the system after running longer than the allowed maximum. */
    AUTO_CLOSED
}
