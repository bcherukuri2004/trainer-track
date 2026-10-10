package com.airexon.trainertrack.verification;

public enum VerificationType {
    /** GPS check before starting a session. */
    GPS,
    /** QR scan before starting a session. */
    QR,
    /** Final GPS check when the session ends. */
    END_GPS
}
