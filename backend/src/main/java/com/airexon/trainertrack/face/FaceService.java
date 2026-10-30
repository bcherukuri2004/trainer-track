package com.airexon.trainertrack.face;

import java.time.Clock;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.airexon.trainertrack.audit.AuditAction;
import com.airexon.trainertrack.audit.AuditService;
import com.airexon.trainertrack.common.ApiException;
import com.airexon.trainertrack.face.FaceDtos.FaceStatus;
import com.airexon.trainertrack.user.Role;
import com.airexon.trainertrack.user.User;
import com.airexon.trainertrack.user.UserRepository;
import com.airexon.trainertrack.verification.VerificationAttempt;
import com.airexon.trainertrack.verification.VerificationAttemptRepository;
import com.airexon.trainertrack.verification.VerificationFailure;
import com.airexon.trainertrack.verification.VerificationType;

/**
 * Face enrolment and matching. The phone turns a selfie into 128 numbers; only those reach the server, and
 * the stored set is never returned. Two faces match when the distance between their numbers is small.
 */
@Service
public class FaceService {

    /** Euclidean distance below which two descriptors are the same person (face-api's usual cut-off is 0.6). */
    static final double MATCH_THRESHOLD = 0.5;

    private final FaceTemplateRepository templates;
    private final UserRepository users;
    private final VerificationAttemptRepository attempts;
    private final AuditService audit;
    private final Clock clock;
    private final boolean required;

    public FaceService(FaceTemplateRepository templates, UserRepository users, VerificationAttemptRepository attempts,
            AuditService audit, Clock clock, @Value("${app.face.required:true}") boolean required) {
        this.templates = templates;
        this.users = users;
        this.attempts = attempts;
        this.audit = audit;
        this.clock = clock;
        this.required = required;
    }

    @Transactional(readOnly = true)
    public FaceStatus status(Long userId) {
        return templates.findById(userId).map(t -> new FaceStatus(true, t.getEnrolledAt(), required))
                .orElse(new FaceStatus(false, null, required));
    }

    @Transactional(readOnly = true)
    public boolean isEnrolled(Long userId) {
        return templates.existsById(userId);
    }

    /** Enrol or re-enrol (replaces the previous face). */
    @Transactional
    public FaceStatus enroll(Long userId, List<Double> descriptor) {
        User u = users.findById(userId).filter(x -> x.getRole() == Role.TRAINER)
                .orElseThrow(() -> ApiException.notFound("Trainer"));
        String encoded = encode(descriptor);
        templates.findById(userId).ifPresent(templates::delete);
        templates.flush();
        FaceTemplate t = templates.save(new FaceTemplate(userId, encoded, clock.instant()));
        audit.record(AuditAction.FACE_ENROLLED, "TRAINER", userId, u.getFullName(), "Face clock-in set up (consent given)");
        return new FaceStatus(true, t.getEnrolledAt(), required);
    }

    /** The trainer withdraws consent, or an admin resets it: the face data is deleted. */
    @Transactional
    public void remove(Long userId, boolean byAdmin) {
        User u = users.findById(userId).filter(x -> x.getRole() == Role.TRAINER)
                .orElseThrow(() -> ApiException.notFound("Trainer"));
        if (!templates.existsById(userId)) {
            return;
        }
        templates.deleteById(userId);
        audit.record(AuditAction.FACE_REMOVED, "TRAINER", userId, u.getFullName(),
                byAdmin ? "Reset by administrator" : "Removed by the trainer (consent withdrawn)");
    }

    /**
     * Returns the distance to the enrolled face, or throws (and logs the failed attempt) when the trainer is not
     * enrolled or the face doesn't match.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public double verify(User trainer, List<Double> descriptor, boolean atStart) {
        VerificationType type = atStart ? VerificationType.FACE : VerificationType.END_FACE;
        FaceTemplate t = templates.findById(trainer.getId()).orElse(null);
        if (t == null) {
            attempts.save(new VerificationAttempt(trainer, null, type, false, null, null, null, null,
                    VerificationFailure.FACE_NOT_ENROLLED));
            throw new ApiException(HttpStatus.CONFLICT, VerificationFailure.FACE_NOT_ENROLLED.name(),
                    VerificationFailure.FACE_NOT_ENROLLED.message());
        }
        double distance = Math.round(distance(decode(t.getDescriptor()), toArray(descriptor)) * 1000) / 1000.0;
        boolean ok = distance < MATCH_THRESHOLD;
        attempts.save(new VerificationAttempt(trainer, null, type, ok, null, null, null, null,
                ok ? null : VerificationFailure.FACE_MISMATCH));
        if (!ok) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, VerificationFailure.FACE_MISMATCH.name(),
                    VerificationFailure.FACE_MISMATCH.message());
        }
        return distance;
    }

    static double distance(double[] a, double[] b) {
        double sum = 0;
        for (int i = 0; i < a.length; i++) {
            double d = a[i] - b[i];
            sum += d * d;
        }
        return Math.sqrt(sum);
    }

    static double[] toArray(List<Double> descriptor) {
        if (descriptor == null || descriptor.size() != FaceDtos.DESCRIPTOR_LENGTH) {
            throw ApiException.badRequest("FACE_DATA_INVALID", "Face data is incomplete");
        }
        double[] out = new double[descriptor.size()];
        for (int i = 0; i < out.length; i++) {
            Double v = descriptor.get(i);
            // Real descriptors sit well inside [-1, 1]; anything else is not from the face model.
            if (v == null || !Double.isFinite(v) || Math.abs(v) > 1.0) {
                throw ApiException.badRequest("FACE_DATA_INVALID", "Face data is not valid");
            }
            out[i] = v;
        }
        double norm = Math.sqrt(java.util.Arrays.stream(out).map(x -> x * x).sum());
        if (norm < 0.1) {
            throw ApiException.badRequest("FACE_DATA_INVALID", "Face data is not valid");
        }
        return out;
    }

    static String encode(List<Double> descriptor) {
        double[] a = toArray(descriptor);
        return java.util.Arrays.stream(a).mapToObj(x -> String.format(java.util.Locale.ROOT, "%.6f", x))
                .collect(Collectors.joining(","));
    }

    static double[] decode(String s) {
        String[] parts = s.split(",");
        double[] out = new double[parts.length];
        for (int i = 0; i < parts.length; i++) {
            out[i] = Double.parseDouble(parts[i]);
        }
        return out;
    }
}
