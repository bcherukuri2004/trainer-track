package com.airexon.trainertrack.verification;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.airexon.trainertrack.branch.Branch;
import com.airexon.trainertrack.branch.BranchRepository;
import com.airexon.trainertrack.branch.QrCodes;
import com.airexon.trainertrack.config.AppProperties;
import com.airexon.trainertrack.user.User;
import com.airexon.trainertrack.verification.dto.VerificationDtos.GpsResult;
import com.airexon.trainertrack.verification.dto.VerificationDtos.QrResult;

/** Pure checks plus audit logging. Callers decide which attempts to record. */
@Service
public class VerificationService {

    private final BranchRepository branches;
    private final VerificationAttemptRepository attempts;
    private final double maxAccuracy;

    public VerificationService(BranchRepository branches, VerificationAttemptRepository attempts,
            AppProperties props) {
        this.branches = branches;
        this.attempts = attempts;
        this.maxAccuracy = props.gps().maxAccuracyMeters();
    }

    /** Check before starting: the branch must be active and the trainer inside its radius. */
    public GpsResult checkGps(Branch branch, Double lat, Double lng, Double accuracy) {
        if (!branch.isActive()) {
            return gpsFail(branch, -1, accuracy, VerificationFailure.BRANCH_INACTIVE);
        }
        return checkLocation(branch, lat, lng, accuracy);
    }

    /** Location-only check, used at session end where the branch may have been deactivated meanwhile. */
    public GpsResult checkLocation(Branch branch, Double lat, Double lng, Double accuracy) {
        if (!Geo.isValid(lat, lng)) {
            return gpsFail(branch, -1, accuracy, VerificationFailure.LOCATION_UNAVAILABLE);
        }
        double distance = round1(Geo.distanceMeters(lat, lng, branch.getLatitude(), branch.getLongitude()));
        // A fix without a reported accuracy can't prove presence, so treat it as imprecise.
        if (accuracy == null || accuracy.isNaN() || accuracy > maxAccuracy) {
            return gpsFail(branch, distance, accuracy, VerificationFailure.LOW_ACCURACY);
        }
        if (distance > branch.getRadiusMeters()) {
            return gpsFail(branch, distance, accuracy, VerificationFailure.OUT_OF_RANGE);
        }
        return new GpsResult(true, distance, branch.getRadiusMeters(), accuracy, null, "Location verified");
    }

    public QrResult checkQr(Branch branch, String payload) {
        if (!branch.isActive()) {
            return qrFail(VerificationFailure.BRANCH_INACTIVE);
        }
        Optional<String> token = QrCodes.tokenFrom(payload);
        if (token.isEmpty()) {
            return qrFail(VerificationFailure.QR_MALFORMED);
        }
        if (constantTimeEquals(token.get(), branch.getQrToken())) {
            return new QrResult(true, null, "QR code verified");
        }
        boolean otherBranch = branches.findByQrToken(token.get()).isPresent();
        return qrFail(otherBranch ? VerificationFailure.QR_WRONG_BRANCH : VerificationFailure.QR_INVALID);
    }

    public VerificationAttempt recordGps(User trainer, Branch branch, VerificationType type, Double lat, Double lng,
            Double accuracy, GpsResult r) {
        Double distance = r.distanceMeters() < 0 ? null : r.distanceMeters();
        return attempts.save(new VerificationAttempt(trainer, branch, type, r.success(), Geo.isValid(lat, lng) ? lat : null,
                Geo.isValid(lat, lng) ? lng : null, accuracy, distance, r.failureReason()));
    }

    public VerificationAttempt recordQr(User trainer, Branch branch, QrResult r) {
        return attempts.save(new VerificationAttempt(trainer, branch, VerificationType.QR, r.success(), null, null,
                null, null, r.failureReason()));
    }

    private static GpsResult gpsFail(Branch b, double distance, Double accuracy, VerificationFailure f) {
        return new GpsResult(false, distance, b.getRadiusMeters(), accuracy, f, f.message());
    }

    private static QrResult qrFail(VerificationFailure f) {
        return new QrResult(false, f, f.message());
    }

    private static boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    private static double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
