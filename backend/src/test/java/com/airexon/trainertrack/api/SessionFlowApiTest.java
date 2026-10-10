package com.airexon.trainertrack.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.airexon.trainertrack.common.ApiException;
import com.airexon.trainertrack.session.SessionService;
import com.airexon.trainertrack.session.dto.SessionDtos.StartSessionRequest;

class SessionFlowApiTest extends ApiTestBase {

    static final double LAT = 17.4036;
    static final double LNG = 78.4620;
    /** ~0.0005 deg latitude ≈ 55 m: inside a 100 m radius. */
    static final double NEAR_LAT = LAT + 0.0005;
    /** ~0.002 deg ≈ 222 m: outside. */
    static final double FAR_LAT = LAT + 0.002;

    @Autowired
    SessionService sessionService;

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
        String b = createBranch(admin, LAT, LNG);
        branchId = id(b);
        qr = str(b, "$.qrPayload");
    }

    private String start(double lat) throws Exception {
        return perform(post("/api/trainer/sessions/start"), trainer, startJson(branchId, lat, LNG, 10, qr))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void happyPath() throws Exception {
        perform(post("/api/trainer/verify/gps"), trainer, "{\"branchId\":" + branchId + ",\"latitude\":" + NEAR_LAT
                + ",\"longitude\":" + LNG + ",\"accuracy\":10}").andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        perform(post("/api/trainer/verify/qr"), trainer, "{\"branchId\":" + branchId + ",\"qrPayload\":\"" + qr + "\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true));

        String s = start(NEAR_LAT);
        long sid = id(s);
        assertThat(str(s, "$.status")).isEqualTo("ACTIVE");
        getAs("/api/trainer/sessions/active", trainer).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(sid));
        getAs("/api/trainer/dashboard", trainer).andExpect(jsonPath("$.activeSession.id").value(sid))
                .andExpect(jsonPath("$.sessionsToday").value(1));
        getAs("/api/admin/sessions/active", admin).andExpect(jsonPath("$[?(@.id == " + sid + ")]").exists());

        perform(post("/api/trainer/sessions/" + sid + "/end"), trainer,
                "{\"latitude\":" + LAT + ",\"longitude\":" + LNG + ",\"accuracy\":8}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.session.status").value("COMPLETED"))
                .andExpect(jsonPath("$.session.flagged").value(false))
                .andExpect(jsonPath("$.session.endWithinRadius").value(true))
                .andExpect(jsonPath("$.session.endReason").value("TRAINER_ENDED"))
                .andExpect(jsonPath("$.finalCheck.success").value(true));
        getAs("/api/trainer/sessions/active", trainer).andExpect(status().isNoContent());
        getAs("/api/trainer/sessions", trainer).andExpect(jsonPath("$.content[0].id").value(sid));
        // Exactly one GPS + one QR success recorded for the start, plus the END_GPS
        getAs("/api/admin/verifications?trainerId=" + trainerId, admin)
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].type").value("END_GPS"))
                .andExpect(jsonPath("$.content[0].sessionId").value(sid));
    }

    @Test
    void outOfRangeIsRejectedAndLogged() throws Exception {
        perform(post("/api/trainer/sessions/start"), trainer, startJson(branchId, FAR_LAT, LNG, 10, qr))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("OUT_OF_RANGE"));
        getAs("/api/trainer/sessions/active", trainer).andExpect(status().isNoContent());
        getAs("/api/admin/verifications?trainerId=" + trainerId + "&success=false", admin)
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].failureReason").value("OUT_OF_RANGE"));
    }

    @Test
    void imprecisePositionIsRejected() throws Exception {
        perform(post("/api/trainer/sessions/start"), trainer, startJson(branchId, LAT, LNG, 5000, qr))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("LOW_ACCURACY"));
    }

    @Test
    void edgeOfRadius() throws Exception {
        // 0.0008 deg ≈ 89 m: inside 100 m
        start(LAT + 0.0008);
    }

    @Test
    void qrFailures() throws Exception {
        String other = createBranch(admin, LAT, LNG);
        perform(post("/api/trainer/sessions/start"), trainer, startJson(branchId, LAT, LNG, 10, str(other, "$.qrPayload")))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("QR_WRONG_BRANCH"));
        perform(post("/api/trainer/sessions/start"), trainer, startJson(branchId, LAT, LNG, 10, "random text"))
                .andExpect(jsonPath("$.code").value("QR_MALFORMED"));
        perform(post("/api/trainer/sessions/start"), trainer,
                startJson(branchId, LAT, LNG, 10, "TRAINERTRACK|v1|X|AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"))
                .andExpect(jsonPath("$.code").value("QR_INVALID"));
        perform(post("/api/trainer/sessions/start"), trainer, startJson(branchId, LAT, LNG, 10, ""))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rotatedQrStopsWorking() throws Exception {
        perform(post("/api/admin/branches/" + branchId + "/qr/regenerate"), admin, null).andExpect(status().isOk());
        perform(post("/api/trainer/sessions/start"), trainer, startJson(branchId, LAT, LNG, 10, qr))
                .andExpect(jsonPath("$.code").value("QR_INVALID"));
    }

    @Test
    void inactiveOrUnknownBranch() throws Exception {
        perform(patch("/api/admin/branches/" + branchId + "/status"), admin, "{\"active\":false}");
        perform(post("/api/trainer/sessions/start"), trainer, startJson(branchId, LAT, LNG, 10, qr))
                .andExpect(jsonPath("$.code").value("BRANCH_INACTIVE"));
        perform(post("/api/trainer/sessions/start"), trainer, startJson(999999, LAT, LNG, 10, qr))
                .andExpect(status().isNotFound());
    }

    @Test
    void badStartBodies() throws Exception {
        perform(post("/api/trainer/sessions/start"), trainer, "{}").andExpect(status().isBadRequest());
        perform(post("/api/trainer/sessions/start"), trainer, startJson(branchId, 95, LNG, 10, qr))
                .andExpect(status().isBadRequest());
        perform(post("/api/trainer/sessions/start"), trainer, startJson(branchId, LAT, LNG, -1, qr))
                .andExpect(status().isBadRequest());
        perform(post("/api/trainer/sessions/start"), trainer, "{\"branchId\":" + branchId
                + ",\"latitude\":\"NaN\",\"longitude\":1,\"accuracy\":1,\"qrPayload\":\"x\"}")
                .andExpect(status().isBadRequest());
        perform(post("/api/trainer/sessions/start"), trainer, "{\"branchId\":" + branchId + ",\"latitude\":" + LAT
                + ",\"longitude\":" + LNG + ",\"accuracy\":1,\"qrPayload\":\"" + qr + "\",\"topic\":\"" + "t".repeat(201) + "\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void onlyOneActiveSessionAtATime() throws Exception {
        start(LAT);
        perform(post("/api/trainer/sessions/start"), trainer, startJson(branchId, LAT, LNG, 10, qr))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SESSION_ALREADY_ACTIVE"));
    }

    @Test
    void concurrentStartsCreateExactlyOneSession() throws Exception {
        StartSessionRequest req = new StartSessionRequest(branchId, LAT, LNG, 10.0, qr, null);
        ExecutorService pool = Executors.newFixedThreadPool(6);
        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            tasks.add(() -> {
                try {
                    sessionService.start(trainerId, req);
                    return true;
                } catch (ApiException e) {
                    return false;
                }
            });
        }
        int ok = 0;
        for (Future<Boolean> f : pool.invokeAll(tasks)) {
            ok += f.get() ? 1 : 0;
        }
        pool.shutdown();
        assertThat(ok).isEqualTo(1);
        getAs("/api/admin/sessions?trainerId=" + trainerId, admin).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void endingFarAwayOrWithoutLocationFlagsTheSession() throws Exception {
        long sid = id(start(LAT));
        perform(post("/api/trainer/sessions/" + sid + "/end"), trainer,
                "{\"latitude\":" + FAR_LAT + ",\"longitude\":" + LNG + ",\"accuracy\":5}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.session.flagged").value(true))
                .andExpect(jsonPath("$.session.endWithinRadius").value(false))
                .andExpect(jsonPath("$.session.flagReason").value(containsString("OUT_OF_RANGE")));

        long sid2 = id(start(LAT));
        perform(post("/api/trainer/sessions/" + sid2 + "/end"), trainer, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.session.flagged").value(true))
                .andExpect(jsonPath("$.finalCheck.failureReason").value("LOCATION_UNAVAILABLE"));
        getAs("/api/admin/sessions?flagged=true&trainerId=" + trainerId, admin)
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void endingWithoutAccuracyIsFlagged() throws Exception {
        long sid = id(start(LAT));
        perform(post("/api/trainer/sessions/" + sid + "/end"), trainer, "{\"latitude\":" + LAT + ",\"longitude\":" + LNG + "}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.session.flagged").value(true))
                .andExpect(jsonPath("$.finalCheck.failureReason").value("LOW_ACCURACY"));
    }

    @Test
    void floodingFailedChecksIsThrottled() throws Exception {
        String far = "{\"branchId\":" + branchId + ",\"latitude\":" + FAR_LAT + ",\"longitude\":" + LNG + ",\"accuracy\":5}";
        for (int i = 0; i < 30; i++) {
            perform(post("/api/trainer/verify/gps"), trainer, far).andExpect(status().isOk());
        }
        perform(post("/api/trainer/verify/gps"), trainer, far).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("TOO_MANY_ATTEMPTS"));
        perform(post("/api/trainer/sessions/start"), trainer, startJson(branchId, LAT, LNG, 10, qr))
                .andExpect(status().isTooManyRequests());
        getAs("/api/admin/verifications?trainerId=" + trainerId, admin).andExpect(jsonPath("$.totalElements").value(30));
    }

    @Test
    void deactivatedTrainerCannotStartEvenWithoutTokenCheck() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> {
            perform(patch("/api/admin/trainers/" + trainerId + "/status"), admin, "{\"active\":false}");
            sessionService.start(trainerId, new StartSessionRequest(branchId, LAT, LNG, 10.0, qr, null));
        }).isInstanceOf(ApiException.class).hasMessageContaining("deactivated");
    }

    @Test
    void endAndAdminCloseRacingLeaveOneConsistentOutcome() throws Exception {
        for (int round = 0; round < 5; round++) {
            long sid = id(start(LAT));
            ExecutorService pool = Executors.newFixedThreadPool(2);
            Future<Integer> end = pool.submit(() -> perform(post("/api/trainer/sessions/" + sid + "/end"), trainer,
                    "{\"latitude\":" + LAT + ",\"longitude\":" + LNG + ",\"accuracy\":5}").andReturn().getResponse().getStatus());
            Future<Integer> close = pool.submit(() -> perform(post("/api/admin/sessions/" + sid + "/close"), admin, null)
                    .andReturn().getResponse().getStatus());
            int a = end.get();
            int b = close.get();
            pool.shutdown();
            assertThat(List.of(a, b)).containsExactlyInAnyOrder(200, 409);
            String s = getAs("/api/admin/sessions/" + sid, admin).andReturn().getResponse().getContentAsString();
            assertThat(str(s, "$.endReason")).isEqualTo(a == 200 ? "TRAINER_ENDED" : "ADMIN_CLOSED");
        }
    }

    @Test
    void canEndEvenIfBranchWasDeactivatedMeanwhile() throws Exception {
        long sid = id(start(LAT));
        perform(patch("/api/admin/branches/" + branchId + "/status"), admin, "{\"active\":false}");
        perform(post("/api/trainer/sessions/" + sid + "/end"), trainer,
                "{\"latitude\":" + LAT + ",\"longitude\":" + LNG + ",\"accuracy\":5}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.session.flagged").value(false));
    }

    @Test
    void cannotEndSomeoneElsesSessionOrEndTwice() throws Exception {
        long sid = id(start(LAT));
        Object[] other = createTrainer(admin);
        String otherToken = login((String) other[1], TRAINER_PASSWORD);
        perform(post("/api/trainer/sessions/" + sid + "/end"), otherToken, "{}").andExpect(status().isNotFound());
        perform(post("/api/trainer/sessions/" + sid + "/end"), trainer, "{}").andExpect(status().isOk());
        perform(post("/api/trainer/sessions/" + sid + "/end"), trainer, "{}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SESSION_NOT_ACTIVE"));
        perform(post("/api/trainer/sessions/999999/end"), trainer, "{}").andExpect(status().isNotFound());
    }

    @Test
    void trainerHistoryOnlyShowsOwnSessions() throws Exception {
        start(LAT);
        Object[] other = createTrainer(admin);
        String otherToken = login((String) other[1], TRAINER_PASSWORD);
        getAs("/api/trainer/sessions", otherToken).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void adminCanCloseAStuckSession() throws Exception {
        long sid = id(start(LAT));
        perform(post("/api/admin/sessions/" + sid + "/close"), admin, "{\"reason\":\"Forgot to end\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.endReason").value("ADMIN_CLOSED"))
                .andExpect(jsonPath("$.flagged").value(true))
                .andExpect(jsonPath("$.flagReason").value(containsString("Forgot to end")));
        perform(post("/api/admin/sessions/" + sid + "/close"), admin, null).andExpect(status().isConflict());
        start(LAT); // trainer can start a new one
    }

    @Test
    void deactivatingTrainerClosesTheirSession() throws Exception {
        long sid = id(start(LAT));
        perform(patch("/api/admin/trainers/" + trainerId + "/status"), admin, "{\"active\":false}");
        getAs("/api/admin/sessions/" + sid, admin).andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.endReason").value("ADMIN_CLOSED"));
    }

    @Test
    void sessionFilters() throws Exception {
        start(LAT);
        getAs("/api/admin/sessions?branchId=" + branchId + "&status=ACTIVE", admin)
                .andExpect(jsonPath("$.totalElements").value(1));
        getAs("/api/admin/sessions?branchId=" + branchId + "&status=COMPLETED", admin)
                .andExpect(jsonPath("$.totalElements").value(0));
        getAs("/api/admin/sessions?branchId=" + branchId + "&from=2000-01-01&to=2000-01-02", admin)
                .andExpect(jsonPath("$.totalElements").value(0));
        getAs("/api/admin/sessions?status=BOGUS", admin).andExpect(status().isBadRequest());
        getAs("/api/admin/sessions?from=2026-13-45", admin).andExpect(status().isBadRequest());
        getAs("/api/admin/sessions?from=2026-02-01&to=2026-01-01", admin).andExpect(status().isBadRequest());
    }
}
