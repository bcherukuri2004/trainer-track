package com.airexon.trainertrack.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
    static final double NEAR_LAT = LAT + 0.0005;
    static final double FAR_LAT = LAT + 0.002;

    @Autowired
    SessionService sessionService;

    String admin;
    String trainer;
    long trainerId;
    long branchId;

    @BeforeEach
    void setUp() throws Exception {
        admin = adminToken();
        Object[] t = createTrainer(admin);
        trainerId = (Long) t[0];
        trainer = login((String) t[1], TRAINER_PASSWORD);
        branchId = id(createBranch(admin, LAT, LNG));
    }

    private String start(double lat, double lng, double accuracy) throws Exception {
        return perform(post("/api/trainer/sessions/start"), trainer, startJson(lat, lng, accuracy))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    private String start(double lat) throws Exception {
        return start(lat, LNG, 10);
    }

    @Test
    void clocksInAndOutWithGpsAndServerTimestamps() throws Exception {
        String record = start(NEAR_LAT);
        long id = id(record);
        assertThat(str(record, "$.status")).isEqualTo("ACTIVE");
        org.assertj.core.api.Assertions.assertThat(com.jayway.jsonpath.JsonPath.<Number>read(record, "$.branchId").longValue())
                .isEqualTo(branchId);
        assertThat(str(record, "$.reviewStatus")).isEqualTo("PENDING");
        assertThat(str(record, "$.startedAt")).isNotBlank();

        getAs("/api/trainer/sessions/active", trainer).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        getAs("/api/trainer/dashboard", trainer).andExpect(jsonPath("$.activeSession.id").value(id))
                .andExpect(jsonPath("$.sessionsToday").value(1));
        getAs("/api/admin/sessions/active", admin).andExpect(jsonPath("$[?(@.id == " + id + ")]").exists());

        perform(post("/api/trainer/sessions/" + id + "/end"), trainer,
                "{\"latitude\":" + LAT + ",\"longitude\":" + LNG + ",\"accuracy\":8}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.session.status").value("COMPLETED"))
                .andExpect(jsonPath("$.session.flagged").value(false))
                .andExpect(jsonPath("$.session.endWithinRadius").value(true))
                .andExpect(jsonPath("$.session.endReason").value("TRAINER_ENDED"))
                .andExpect(jsonPath("$.session.endedAt").isNotEmpty())
                .andExpect(jsonPath("$.finalCheck.success").value(true));
        getAs("/api/trainer/sessions/active", trainer).andExpect(status().isNoContent());
        getAs("/api/trainer/sessions", trainer).andExpect(jsonPath("$.content[0].id").value(id));
        getAs("/api/admin/verifications?trainerId=" + trainerId, admin)
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].type").value("END_GPS"))
                .andExpect(jsonPath("$.content[0].sessionId").value(id));
    }

    @Test
    void nearestLocationIsAutomaticallyAssigned() throws Exception {
        long nearerBranch = id(createBranch(admin, LAT + 0.0001, LNG));
        perform(post("/api/trainer/sessions/start"), trainer, startJson(LAT + 0.0001, LNG, 10))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.branchId").value(nearerBranch));
    }

    @Test
    void trainerCanMakeMultipleClockRecordsAtDifferentLocationsInOneDay() throws Exception {
        long first = id(start(LAT));
        perform(post("/api/trainer/sessions/" + first + "/end"), trainer,
                "{\"latitude\":" + LAT + ",\"longitude\":" + LNG + ",\"accuracy\":10}")
                .andExpect(status().isOk());

        double otherLat = 20.0;
        double otherLng = 70.0;
        long otherBranch = id(createBranch(admin, otherLat, otherLng));
        String second = start(otherLat, otherLng, 10);
        assertThat(com.jayway.jsonpath.JsonPath.<Number>read(second, "$.branchId").longValue()).isEqualTo(otherBranch);
        getAs("/api/admin/sessions?trainerId=" + trainerId, admin).andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void outOfRangeClockInIsAcceptedAndFlaggedForReview() throws Exception {
        perform(post("/api/trainer/sessions/start"), trainer, startJson(FAR_LAT, LNG, 10))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.flagged").value(true))
                .andExpect(jsonPath("$.branchId").value(branchId))
                .andExpect(jsonPath("$.flagReason").value(containsString("OUT_OF_RANGE")));
        getAs("/api/admin/verifications?trainerId=" + trainerId + "&success=false", admin)
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].failureReason").value("OUT_OF_RANGE"));
    }

    @Test
    void impreciseClockInIsAcceptedAndFlaggedForReview() throws Exception {
        perform(post("/api/trainer/sessions/start"), trainer, startJson(LAT, LNG, 5000))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.flagged").value(true))
                .andExpect(jsonPath("$.flagReason").value(containsString("LOW_ACCURACY")));
    }

    @Test
    void requiresAnActiveConfiguredLocation() throws Exception {
        perform(patch("/api/admin/branches/" + branchId + "/status"), admin, "{\"active\":false}");
        perform(post("/api/trainer/sessions/start"), trainer, startJson(LAT, LNG, 10))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NO_ACTIVE_LOCATIONS"));
    }

    @Test
    void validatesGpsClockInBody() throws Exception {
        perform(post("/api/trainer/sessions/start"), trainer, "{}").andExpect(status().isBadRequest());
        perform(post("/api/trainer/sessions/start"), trainer, startJson(95, LNG, 10)).andExpect(status().isBadRequest());
        perform(post("/api/trainer/sessions/start"), trainer, startJson(LAT, LNG, -1)).andExpect(status().isBadRequest());
        perform(post("/api/trainer/sessions/start"), trainer, "{\"latitude\":\"NaN\",\"longitude\":1,\"accuracy\":1}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void onlyOneActiveClockRecordAtATime() throws Exception {
        start(LAT);
        perform(post("/api/trainer/sessions/start"), trainer, startJson(LAT, LNG, 10))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SESSION_ALREADY_ACTIVE"));
    }

    @Test
    void concurrentClockInsCreateExactlyOneRecord() throws Exception {
        StartSessionRequest req = new StartSessionRequest(LAT, LNG, 10.0);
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
    void clockOutCompletesEvenWhenGpsFails() throws Exception {
        long id = id(start(LAT));
        perform(post("/api/trainer/sessions/" + id + "/end"), trainer, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.session.flagged").value(true))
                .andExpect(jsonPath("$.finalCheck.failureReason").value("LOCATION_UNAVAILABLE"));
    }

    @Test
    void clockOutOutsideRadiusIsSavedAndFlagged() throws Exception {
        long id = id(start(LAT));
        perform(post("/api/trainer/sessions/" + id + "/end"), trainer,
                "{\"latitude\":" + FAR_LAT + ",\"longitude\":" + LNG + ",\"accuracy\":5}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.session.flagged").value(true))
                .andExpect(jsonPath("$.session.endWithinRadius").value(false))
                .andExpect(jsonPath("$.session.flagReason").value(containsString("OUT_OF_RANGE")));
    }

    @Test
    void administratorsCanReviewOrFlagWithoutChangingClockData() throws Exception {
        long id = id(start(FAR_LAT));
        perform(post("/api/trainer/sessions/" + id + "/end"), trainer,
                "{\"latitude\":" + LAT + ",\"longitude\":" + LNG + ",\"accuracy\":5}").andExpect(status().isOk());
        String before = getAs("/api/admin/sessions/" + id, admin).andReturn().getResponse().getContentAsString();

        perform(post("/api/admin/sessions/" + id + "/review"), admin,
                "{\"status\":\"FLAGGED\",\"reason\":\"Please confirm location\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.reviewStatus").value("FLAGGED"))
                .andExpect(jsonPath("$.reviewNote").value("Please confirm location"))
                .andExpect(jsonPath("$.flagged").value(true));

        String after = getAs("/api/admin/sessions/" + id, admin).andReturn().getResponse().getContentAsString();
        assertThat(str(after, "$.startedAt")).isEqualTo(str(before, "$.startedAt"));
        assertThat(str(after, "$.endedAt")).isEqualTo(str(before, "$.endedAt"));
        assertThat((Object) com.jayway.jsonpath.JsonPath.read(after, "$.startLatitude"))
                .isEqualTo(com.jayway.jsonpath.JsonPath.read(before, "$.startLatitude"));
        assertThat((Object) com.jayway.jsonpath.JsonPath.read(after, "$.endLatitude"))
                .isEqualTo(com.jayway.jsonpath.JsonPath.read(before, "$.endLatitude"));
        getAs("/api/admin/sessions?flagged=true&trainerId=" + trainerId, admin)
                .andExpect(jsonPath("$.totalElements").value(1));

        perform(post("/api/admin/sessions/" + id + "/review"), admin, "{\"status\":\"REVIEWED\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.reviewStatus").value("REVIEWED"))
                .andExpect(jsonPath("$.flagged").value(false));
    }

    @Test
    void flaggingRequiresReasonAndActiveRecordsCannotBeReviewed() throws Exception {
        long id = id(start(LAT));
        perform(post("/api/admin/sessions/" + id + "/review"), admin,
                "{\"status\":\"REVIEWED\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SESSION_STILL_ACTIVE"));
        perform(post("/api/trainer/sessions/" + id + "/end"), trainer, "{}").andExpect(status().isOk());
        perform(post("/api/admin/sessions/" + id + "/review"), admin, "{\"status\":\"FLAGGED\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("REVIEW_REASON_REQUIRED"));
    }

    @Test
    void deactivatedTrainerCannotStartEvenWithoutTokenCheck() {
        assertThatThrownBy(() -> {
            perform(patch("/api/admin/trainers/" + trainerId + "/status"), admin, "{\"active\":false}");
            sessionService.start(trainerId, new StartSessionRequest(LAT, LNG, 10.0));
        }).isInstanceOf(ApiException.class).hasMessageContaining("deactivated");
    }

    @Test
    void cannotClockOutSomeoneElsesRecordOrClockOutTwice() throws Exception {
        long id = id(start(LAT));
        Object[] other = createTrainer(admin);
        String otherToken = login((String) other[1], TRAINER_PASSWORD);
        perform(post("/api/trainer/sessions/" + id + "/end"), otherToken, "{}").andExpect(status().isNotFound());
        perform(post("/api/trainer/sessions/" + id + "/end"), trainer, "{}").andExpect(status().isOk());
        perform(post("/api/trainer/sessions/" + id + "/end"), trainer, "{}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SESSION_NOT_ACTIVE"));
    }

}
