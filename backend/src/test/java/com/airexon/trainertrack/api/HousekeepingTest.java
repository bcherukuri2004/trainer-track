package com.airexon.trainertrack.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.airexon.trainertrack.config.AppProperties;
import com.airexon.trainertrack.session.Housekeeping;
import com.airexon.trainertrack.session.SessionService;
import com.airexon.trainertrack.session.TrainingSessionRepository;
import com.airexon.trainertrack.verification.VerificationAttemptRepository;

class HousekeepingTest extends ApiTestBase {

    @Autowired
    TrainingSessionRepository sessions;
    @Autowired
    VerificationAttemptRepository verifications;
    @Autowired
    SessionService sessionService;
    @Autowired
    AppProperties props;
    @Autowired
    com.airexon.trainertrack.audit.AuditService audit;

    String admin;
    String trainer;
    long trainerId;
    long branchId;
    String qr;

    @BeforeEach
    void setUp() throws Exception {
        admin = adminToken();
        Object[] t = createTrainer(admin);
        trainerId = (Long) t[0];
        trainer = login((String) t[1], TRAINER_PASSWORD);
        String b = createBranch(admin, 30.0, 30.0);
        branchId = id(b);
        qr = str(b, "$.qrPayload");
    }

    /** Housekeeping as if the clock were {@code ahead} in the future. */
    Housekeeping at(Duration ahead, int retentionDays) {
        AppProperties p = new AppProperties(props.timezone(), props.jwt(), props.cors(), props.security(), props.gps(),
                props.bootstrapAdmin(), false, new AppProperties.Sessions(Duration.ofHours(12)),
                new AppProperties.Retention(retentionDays));
        return new Housekeeping(sessions, verifications, sessionService,
                Clock.offset(Clock.system(ZoneOffset.UTC), ahead), p, audit);
    }

    long startSession() throws Exception {
        return id(perform(post("/api/trainer/sessions/start"), trainer, startJson(branchId, 30.0, 30.0, 5, qr))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    @Test
    void leavesRecentSessionsAlone() throws Exception {
        long sid = startSession();
        at(Duration.ofHours(11), 0).closeStaleSessions();
        getAs("/api/admin/sessions/" + sid, admin).andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void closesForgottenSessionsAtTheLimitAndFlagsThem() throws Exception {
        long sid = startSession();
        assertThat(at(Duration.ofHours(13), 0).closeStaleSessions()).isGreaterThanOrEqualTo(1);
        getAs("/api/admin/sessions/" + sid, admin).andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.endReason").value("AUTO_CLOSED"))
                .andExpect(jsonPath("$.flagged").value(true))
                // Duration is capped at the 12 h limit, not 13 h.
                .andExpect(jsonPath("$.durationSeconds").value(12 * 3600));
        // Trainer can start again, and ending the old one is refused cleanly.
        perform(post("/api/trainer/sessions/" + sid + "/end"), trainer, "{}").andExpect(status().isConflict());
        startSession();
    }

    @Test
    void runningTwiceIsHarmless() throws Exception {
        long sid = startSession();
        Housekeeping h = at(Duration.ofHours(13), 0);
        h.closeStaleSessions();
        h.closeStaleSessions();
        getAs("/api/admin/sessions/" + sid, admin).andExpect(jsonPath("$.endReason").value("AUTO_CLOSED"));
    }

    @Test
    void retentionOffKeepsEverything() throws Exception {
        long sid = startSession();
        perform(post("/api/trainer/sessions/" + sid + "/end"), trainer, "{\"latitude\":30,\"longitude\":30,\"accuracy\":5}");
        assertThat(at(Duration.ofDays(400), 0).eraseOldLocations()).isZero();
        getAs("/api/admin/sessions/" + sid, admin).andExpect(jsonPath("$.locationErased").value(false))
                .andExpect(jsonPath("$.endLatitude").value(30.0));
    }

    @Test
    void retentionErasesOldCoordinatesButKeepsResults() throws Exception {
        long sid = startSession();
        perform(post("/api/trainer/sessions/" + sid + "/end"), trainer, "{\"latitude\":30,\"longitude\":30,\"accuracy\":5}");
        assertThat(at(Duration.ofDays(31), 30).eraseOldLocations()).isGreaterThan(0);
        getAs("/api/admin/sessions/" + sid, admin).andExpect(jsonPath("$.locationErased").value(true))
                .andExpect(jsonPath("$.endLatitude").doesNotExist())
                .andExpect(jsonPath("$.startDistanceM").value(0.0))
                .andExpect(jsonPath("$.endWithinRadius").value(true));
        getAs("/api/admin/verifications?trainerId=" + trainerId, admin)
                .andExpect(jsonPath("$.content[0].latitude").doesNotExist())
                .andExpect(jsonPath("$.content[0].success").value(true));
    }

    @Test
    void retentionNeverTouchesActiveSessions() throws Exception {
        long sid = startSession();
        at(Duration.ofDays(31), 30).eraseOldLocations();
        getAs("/api/admin/sessions/" + sid, admin).andExpect(jsonPath("$.locationErased").value(false));
    }

    @Test
    void rejectsNonsenseConfig() {
        AppProperties bad = new AppProperties(props.timezone(), props.jwt(), props.cors(), props.security(), props.gps(),
                props.bootstrapAdmin(), false, new AppProperties.Sessions(Duration.ZERO), new AppProperties.Retention(0));
        assertThatThrownBy(() -> new Housekeeping(sessions, verifications, sessionService, Clock.systemUTC(), bad, audit))
                .isInstanceOf(IllegalStateException.class);
        AppProperties bad2 = new AppProperties(props.timezone(), props.jwt(), props.cors(), props.security(), props.gps(),
                props.bootstrapAdmin(), false, new AppProperties.Sessions(Duration.ofHours(1)), new AppProperties.Retention(-1));
        assertThatThrownBy(() -> new Housekeeping(sessions, verifications, sessionService, Clock.systemUTC(), bad2, audit))
                .isInstanceOf(IllegalStateException.class);
    }
}
