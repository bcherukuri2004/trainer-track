package com.airexon.trainertrack.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Random;
import java.util.StringJoiner;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.airexon.trainertrack.session.TrainingSession;
import com.airexon.trainertrack.session.TrainingSessionRepository;
import com.jayway.jsonpath.JsonPath;

class FaceApiTest extends ApiTestBase {

    @Autowired
    TrainingSessionRepository sessions;

    String admin;
    String trainer;
    long trainerId;
    double lat;
    double lng;
    double[] face;

    /** A plausible face descriptor: 128 values in about [-0.2, 0.2] (like face-api's output). */
    static double[] randomFace(long seed) {
        Random r = new Random(seed);
        double[] d = new double[128];
        for (int i = 0; i < d.length; i++) {
            d[i] = (r.nextDouble() - 0.5) * 0.4;
        }
        return d;
    }

    /** Same person, new photo: small changes to every value (distance ~0.2). */
    static double[] sameFace(double[] f, long seed) {
        Random r = new Random(seed);
        double[] d = f.clone();
        for (int i = 0; i < d.length; i++) {
            d[i] += (r.nextDouble() - 0.5) * 0.06;
        }
        return d;
    }

    static String json(double[] d) {
        StringJoiner j = new StringJoiner(",", "[", "]");
        for (double v : d) {
            j.add(Double.toString(v));
        }
        return j.toString();
    }

    String clockBody(double[] d, boolean withLocation) {
        return "{\"descriptor\":" + json(d) + (withLocation ? ",\"latitude\":" + lat + ",\"longitude\":" + lng + ",\"accuracy\":10" : "") + "}";
    }

    @BeforeEach
    void setUp() throws Exception {
        admin = adminToken();
        Object[] t = createTrainer(admin);
        trainerId = (Long) t[0];
        trainer = login((String) t[1], TRAINER_PASSWORD);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        lat = -60 + r.nextDouble() * 120;
        lng = -170 + r.nextDouble() * 340;
        createBranch(admin, lat, lng);
        face = randomFace(trainerId);
    }

    void enroll() throws Exception {
        perform(post("/api/trainer/face"), trainer, "{\"descriptor\":" + json(face) + ",\"consent\":true}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.enrolled").value(true));
    }

    /** Pretend the last clock event happened more than 2 minutes ago, to get past the cooldown. */
    void ageLastSession() {
        for (TrainingSession s : sessions.findAll()) {
            if (s.getTrainer().getId().equals(trainerId)) {
                org.springframework.test.util.ReflectionTestUtils.setField(s, "startedAt", s.getStartedAt().minusSeconds(600));
                if (s.getEndedAt() != null) {
                    org.springframework.test.util.ReflectionTestUtils.setField(s, "endedAt", s.getEndedAt().minusSeconds(300));
                }
                sessions.save(s);
            }
        }
    }

    @Test
    void enrolThenFaceClocksInThenOut() throws Exception {
        getAs("/api/trainer/face", trainer).andExpect(jsonPath("$.enrolled").value(false));
        enroll();
        String in = perform(post("/api/trainer/face/clock"), trainer, clockBody(sameFace(face, 1), true))
                .andExpect(status().isOk()).andExpect(jsonPath("$.action").value("IN"))
                .andReturn().getResponse().getContentAsString();
        assertThat((Double) JsonPath.read(in, "$.session.startFaceDistance")).isLessThan(0.5);
        assertThat((Boolean) JsonPath.read(in, "$.session.flagged")).isFalse();
        ageLastSession();
        perform(post("/api/trainer/face/clock"), trainer, clockBody(sameFace(face, 2), true))
                .andExpect(status().isOk()).andExpect(jsonPath("$.action").value("OUT"))
                .andExpect(jsonPath("$.session.status").value("COMPLETED"))
                .andExpect(jsonPath("$.session.endFaceDistance").isNumber());
    }

    @Test
    void someoneElsesFaceIsRefusedAndLogged() throws Exception {
        enroll();
        perform(post("/api/trainer/face/clock"), trainer, clockBody(randomFace(trainerId + 999), true))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("FACE_MISMATCH"));
        getAs("/api/trainer/sessions/active", trainer).andExpect(status().isNoContent());
        getAs("/api/admin/verifications?trainerId=" + trainerId + "&type=FACE", admin)
                .andExpect(jsonPath("$.content[0].success").value(false))
                .andExpect(jsonPath("$.content[0].failureReason").value("FACE_MISMATCH"));
    }

    @Test
    void notEnrolledCannotFaceClock() throws Exception {
        perform(post("/api/trainer/face/clock"), trainer, clockBody(face, true))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FACE_NOT_ENROLLED"));
    }

    @Test
    void cooldownBlocksImmediateFlipFlop() throws Exception {
        enroll();
        perform(post("/api/trainer/face/clock"), trainer, clockBody(face, true)).andExpect(jsonPath("$.action").value("IN"));
        perform(post("/api/trainer/face/clock"), trainer, clockBody(face, true))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FACE_COOLDOWN"));
        getAs("/api/trainer/sessions/active", trainer).andExpect(status().isOk());
    }

    @Test
    void clockInNeedsLocationButClockOutDoesNot() throws Exception {
        enroll();
        perform(post("/api/trainer/face/clock"), trainer, clockBody(face, false))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("LOCATION_REQUIRED"));
        perform(post("/api/trainer/face/clock"), trainer, clockBody(face, true)).andExpect(jsonPath("$.action").value("IN"));
        ageLastSession();
        perform(post("/api/trainer/face/clock"), trainer, clockBody(face, false))
                .andExpect(status().isOk()).andExpect(jsonPath("$.action").value("OUT"))
                .andExpect(jsonPath("$.session.flagged").value(true));
    }

    @Test
    void enrolledTrainerSkippingTheFaceCheckIsFlagged() throws Exception {
        enroll();
        perform(post("/api/trainer/sessions/start"), trainer, startJson(lat, lng, 10))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.flagged").value(true))
                .andExpect(jsonPath("$.flagReason", org.hamcrest.Matchers.containsString("without the face check")));
    }

    @Test
    void notEnrolledTrainerUsingPlainClockInIsNotFlaggedForFace() throws Exception {
        perform(post("/api/trainer/sessions/start"), trainer, startJson(lat, lng, 10))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.flagged").value(false));
    }

    @Test
    void garbageFaceDataIsRejected() throws Exception {
        perform(post("/api/trainer/face"), trainer, "{\"descriptor\":[0.1,0.2],\"consent\":true}").andExpect(status().isBadRequest());
        perform(post("/api/trainer/face"), trainer, "{\"descriptor\":" + json(face) + ",\"consent\":false}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.consent").exists());
        double[] big = face.clone();
        big[5] = 7.0;
        perform(post("/api/trainer/face"), trainer, "{\"descriptor\":" + json(big) + ",\"consent\":true}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("FACE_DATA_INVALID"));
        perform(post("/api/trainer/face"), trainer, "{\"descriptor\":" + json(new double[128]) + ",\"consent\":true}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("FACE_DATA_INVALID"));
        String withNull = json(face).replaceFirst("^\\[[^,]+", "[null");
        perform(post("/api/trainer/face"), trainer, "{\"descriptor\":" + withNull + ",\"consent\":true}").andExpect(status().isBadRequest());
        perform(post("/api/trainer/face"), trainer, "{\"descriptor\":\"nope\",\"consent\":true}").andExpect(status().isBadRequest());
    }

    @Test
    void removingTheFaceDeletesItAndAdminsCanResetIt() throws Exception {
        enroll();
        perform(delete("/api/trainer/face"), trainer, null).andExpect(status().isNoContent());
        getAs("/api/trainer/face", trainer).andExpect(jsonPath("$.enrolled").value(false));
        enroll();
        getAs("/api/admin/trainers/" + trainerId + "/face", admin).andExpect(jsonPath("$.enrolled").value(true));
        perform(delete("/api/admin/trainers/" + trainerId + "/face"), admin, null).andExpect(status().isNoContent());
        getAs("/api/trainer/face", trainer).andExpect(jsonPath("$.enrolled").value(false));
        perform(delete("/api/admin/trainers/999999/face"), admin, null).andExpect(status().isNotFound());
        getAs("/api/admin/audit?targetType=TRAINER&targetId=" + trainerId + "&action=FACE_REMOVED", admin)
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void theStoredFaceIsNeverReturnedAndOthersCannotTouchIt() throws Exception {
        enroll();
        String status = getAs("/api/trainer/face", trainer).andReturn().getResponse().getContentAsString();
        assertThat(status).doesNotContain("descriptor");
        getAs("/api/admin/trainers/" + trainerId + "/face", trainer).andExpect(status().isForbidden());
        perform(delete("/api/admin/trainers/" + trainerId + "/face"), trainer, null).andExpect(status().isForbidden());
        getAs("/api/trainer/face", admin).andExpect(status().isForbidden());
    }
}
