package com.airexon.trainertrack.verification;

public enum VerificationFailure {
    OUT_OF_RANGE("You are outside the allowed area for this branch"),
    LOW_ACCURACY("Your location is not precise enough. Move to an open area and try again"),
    LOCATION_UNAVAILABLE("No location was provided by the device"),
    QR_MALFORMED("This is not a TrainerTrack branch QR code"),
    QR_WRONG_BRANCH("This QR code belongs to a different branch"),
    QR_INVALID("This QR code is no longer valid. Ask an administrator for the current code"),
    BRANCH_INACTIVE("This branch is not active"),
    FACE_MISMATCH("Face not recognised. Face the camera in good light and try again"),
    FACE_NOT_ENROLLED("Set up face clock-in on the Account page first");

    private final String message;

    VerificationFailure(String message) {
        this.message = message;
    }

    public String message() {
        return message;
    }
}
