package com.airexon.trainertrack.session;

import com.airexon.trainertrack.session.dto.SessionDtos.SessionResponse;

public final class SessionMapper {

    private SessionMapper() {
    }

    public static SessionResponse toResponse(TrainingSession s) {
        return new SessionResponse(s.getId(), s.getTrainer().getId(), s.getTrainer().getFullName(),
                s.getBranch().getId(), s.getBranch().getCode(), s.getBranch().getName(), s.getStatus(), s.getTopic(),
                s.getStartedAt(), s.getEndedAt(), s.getDurationSeconds(), s.getStartLatitude(), s.getStartLongitude(),
                s.getStartAccuracyM(), s.getStartDistanceM(), s.getEndLatitude(), s.getEndLongitude(),
                s.getEndAccuracyM(), s.getEndDistanceM(), s.getEndWithinRadius(), s.getEndReason(), s.isFlagged(),
                s.getFlagReason(), s.isLocationErased(), s.getReviewStatus(), s.getReviewNote(), s.getStartFaceDistance(), s.getEndFaceDistance());
    }
}
