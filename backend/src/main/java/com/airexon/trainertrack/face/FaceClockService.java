package com.airexon.trainertrack.face;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.airexon.trainertrack.common.ApiException;
import com.airexon.trainertrack.face.FaceDtos.Action;
import com.airexon.trainertrack.face.FaceDtos.FaceClockRequest;
import com.airexon.trainertrack.face.FaceDtos.FaceClockResponse;
import com.airexon.trainertrack.session.SessionService;
import com.airexon.trainertrack.session.SessionStatus;
import com.airexon.trainertrack.session.TrainingSession;
import com.airexon.trainertrack.session.TrainingSessionRepository;
import com.airexon.trainertrack.session.dto.SessionDtos.EndSessionRequest;
import com.airexon.trainertrack.session.dto.SessionDtos.StartSessionRequest;
import com.airexon.trainertrack.user.User;
import com.airexon.trainertrack.user.UserRepository;

/** "Show your face": clocks in when out, clocks out when in. Repeats within the cooldown are refused. */
@Service
public class FaceClockService {

    private final Duration cooldown;
    private final FaceService faces;
    private final SessionService sessionService;
    private final TrainingSessionRepository sessions;
    private final UserRepository users;
    private final Clock clock;

    public FaceClockService(FaceService faces, SessionService sessionService, TrainingSessionRepository sessions,
            UserRepository users, Clock clock, @Value("${app.face.cooldown:PT2M}") Duration cooldown) {
        this.faces = faces;
        this.sessionService = sessionService;
        this.sessions = sessions;
        this.users = users;
        this.clock = clock;
        this.cooldown = cooldown;
    }

    @Transactional(noRollbackFor = ApiException.class)
    public FaceClockResponse clock(Long trainerId, FaceClockRequest req) {
        // Same row lock as clock-in/out, so two quick taps can't both act.
        User trainer = users.findByIdForUpdate(trainerId).orElseThrow(() -> ApiException.notFound("Trainer"));
        TrainingSession active = sessions.findFirstByTrainerIdAndStatus(trainerId, SessionStatus.ACTIVE).orElse(null);
        Instant last = active != null ? active.getStartedAt() : lastEnd(trainerId);
        if (!cooldown.isZero() && last != null && last.isAfter(clock.instant().minus(cooldown))) {
            throw new ApiException(HttpStatus.CONFLICT, "FACE_COOLDOWN", active != null
                    ? "You just clocked in. Wait a couple of minutes before clocking out"
                    : "You just clocked out. Wait a couple of minutes before clocking in again");
        }
        if (active == null) {
            if (req.latitude() == null || req.longitude() == null || req.accuracy() == null) {
                throw ApiException.badRequest("LOCATION_REQUIRED", "Allow location so we can record where you clocked in");
            }
            double distance = faces.verify(trainer, req.descriptor(), true);
            return new FaceClockResponse(Action.IN, sessionService.start(trainerId,
                    new StartSessionRequest(req.latitude(), req.longitude(), req.accuracy()), distance));
        }
        double distance = faces.verify(trainer, req.descriptor(), false);
        return new FaceClockResponse(Action.OUT, sessionService.end(trainerId, active.getId(),
                new EndSessionRequest(req.latitude(), req.longitude(), req.accuracy()), distance).session());
    }

    private Instant lastEnd(Long trainerId) {
        return sessions.findByTrainerIdOrderByStartedAtDesc(trainerId, org.springframework.data.domain.PageRequest.of(0, 1))
                .stream().findFirst().map(TrainingSession::getEndedAt).orElse(null);
    }
}
