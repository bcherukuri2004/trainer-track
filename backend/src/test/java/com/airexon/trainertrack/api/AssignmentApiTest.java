package com.airexon.trainertrack.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.jayway.jsonpath.JsonPath;

class AssignmentApiTest extends ApiTestBase {

    static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    String admin;
    String trainer;
    long trainerId;
    double lat;
    double lng;
    long branchId;
    String branchName;
    long otherBranchId;
    String otherBranchName;

    /** A spot of its own (clock-in matches the NEAREST branch across the whole shared test database). */
    static double[] uniqueSpot() {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        return new double[] {-60 + r.nextDouble() * 120, -170 + r.nextDouble() * 340};
    }

    @BeforeEach
    void setUp() throws Exception {
        admin = adminToken();
        Object[] t = createTrainer(admin);
        trainerId = (Long) t[0];
        trainer = login((String) t[1], TRAINER_PASSWORD);
        double[] p = uniqueSpot();
        lat = p[0];
        lng = p[1];
        String b = createBranch(admin, lat, lng);
        branchId = id(b);
        branchName = str(b, "$.name");
        String o = createBranch(admin, lat + 0.05, lng); // ~5.5 km away
        otherBranchId = id(o);
        otherBranchName = str(o, "$.name");
    }

    static String today() {
        return LocalDate.now(IST).toString();
    }

    String body(long trainer, long branch, String date, String extra) {
        return "{\"trainerId\":" + trainer + ",\"branchId\":" + branch + ",\"date\":\"" + date + "\"" + extra + "}";
    }

    long assign(long branch, String date) throws Exception {
        return id(perform(post("/api/admin/assignments"), admin, body(trainerId, branch, date, ",\"startTime\":\"10:00\",\"topic\":\"Hooks\""))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    String clockIn(double atLat, double atLng) throws Exception {
        return perform(post("/api/trainer/sessions/start"), trainer, startJson(atLat, atLng, 10))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void trainerSeesTodaysAndUpcomingPlanWithBranchDetails() throws Exception {
        assign(branchId, today());
        assign(otherBranchId, LocalDate.now(IST).plusDays(3).toString());
        assign(otherBranchId, LocalDate.now(IST).plusDays(30).toString()); // beyond the 14-day view
        getAs("/api/trainer/assignments", trainer).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].status").value("TODAY"))
                .andExpect(jsonPath("$[0].branchName").value(branchName))
                .andExpect(jsonPath("$[0].branchLatitude").value(lat))
                .andExpect(jsonPath("$[0].startTime").value("10:00:00"))
                .andExpect(jsonPath("$[0].topic").value("Hooks"))
                .andExpect(jsonPath("$[1].status").value("UPCOMING"));
    }

    @Test
    void trainersOnlySeeTheirOwnPlanAndCannotSchedule() throws Exception {
        assign(branchId, today());
        Object[] other = createTrainer(admin);
        String otherToken = login((String) other[1], TRAINER_PASSWORD);
        getAs("/api/trainer/assignments", otherToken).andExpect(jsonPath("$.length()").value(0));
        perform(post("/api/admin/assignments"), otherToken, body(trainerId, branchId, today(), ""))
                .andExpect(status().isForbidden());
        getAs("/api/admin/assignments", otherToken).andExpect(status().isForbidden());
    }

    @Test
    void clockingInAtTheScheduledBranchFulfilsItUnflagged() throws Exception {
        long a = assign(branchId, today());
        String s = clockIn(lat, lng);
        assertThat((Boolean) JsonPath.read(s, "$.flagged")).isFalse();
        getAs("/api/admin/assignments?trainerId=" + trainerId, admin)
                .andExpect(jsonPath("$.content[0].id").value(a))
                .andExpect(jsonPath("$.content[0].status").value("DONE"))
                .andExpect(jsonPath("$.content[0].sessionId").value(id(s)));
    }

    @Test
    void clockingInElsewhereIsAllowedButFlaggedWithTheScheduledBranch() throws Exception {
        assign(branchId, today());
        String s = clockIn(lat + 0.05, lng); // at the other branch
        assertThat((Boolean) JsonPath.read(s, "$.flagged")).isTrue();
        assertThat((String) JsonPath.read(s, "$.flagReason")).contains("Not the scheduled branch").contains(branchName);
        getAs("/api/admin/assignments?trainerId=" + trainerId, admin)
                .andExpect(jsonPath("$.content[0].status").value("TODAY"));
    }

    @Test
    void nothingScheduledMeansNoFlag() throws Exception {
        String s = clockIn(lat, lng);
        assertThat((Boolean) JsonPath.read(s, "$.flagged")).isFalse();
    }

    @Test
    void futureAssignmentDoesNotCountToday() throws Exception {
        assign(branchId, LocalDate.now(IST).plusDays(1).toString());
        String s = clockIn(lat + 0.05, lng);
        assertThat((Boolean) JsonPath.read(s, "$.flagged")).isFalse();
    }

    @Test
    void scheduledBranchWinsWhenTwoBranchesAreBothInRange() throws Exception {
        // A third branch 40 m away: nearer to where the trainer stands, but they are scheduled at the first one.
        String close = createBranch(admin, lat + 0.00036, lng);
        assign(branchId, today());
        String s = clockIn(lat + 0.0003, lng); // ~33 m from first, ~7 m from the close one
        assertThat(((Number) JsonPath.read(s, "$.branchId")).longValue()).isEqualTo(branchId);
        assertThat((Boolean) JsonPath.read(s, "$.flagged")).isFalse();
        assertThat(id(close)).isNotEqualTo(branchId);
    }

    @Test
    void secondVisitSameDayStaysOnPlan() throws Exception {
        assign(branchId, today());
        long s1 = id(clockIn(lat, lng));
        perform(post("/api/trainer/sessions/" + s1 + "/end"), trainer, startJson(lat, lng, 10)).andExpect(status().isOk());
        String s2 = clockIn(lat, lng);
        assertThat((Boolean) JsonPath.read(s2, "$.flagged")).isFalse();
    }

    @Test
    void validation() throws Exception {
        perform(post("/api/admin/assignments"), admin, body(trainerId, branchId, LocalDate.now(IST).minusDays(1).toString(), ""))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("DATE_IN_PAST"));
        perform(post("/api/admin/assignments"), admin, body(trainerId, branchId, LocalDate.now(IST).plusDays(400).toString(), ""))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("DATE_TOO_FAR"));
        perform(post("/api/admin/assignments"), admin, body(999999, branchId, today(), "")).andExpect(status().isNotFound());
        perform(post("/api/admin/assignments"), admin, body(trainerId, 999999, today(), "")).andExpect(status().isNotFound());
        perform(post("/api/admin/assignments"), admin, "{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.trainerId").exists());
        perform(post("/api/admin/assignments"), admin, body(trainerId, branchId, "not-a-date", "")).andExpect(status().isBadRequest());
        perform(post("/api/admin/assignments"), admin, body(trainerId, branchId, today(), ",\"startTime\":\"25:99\""))
                .andExpect(status().isBadRequest());
        perform(post("/api/admin/assignments"), admin, body(trainerId, branchId, today(), ",\"topic\":\"" + "x".repeat(201) + "\""))
                .andExpect(status().isBadRequest());
        // An admin is not a trainer.
        long adminId = ((Number) JsonPath.read(getAs("/api/auth/me", admin).andReturn().getResponse().getContentAsString(), "$.id")).longValue();
        perform(post("/api/admin/assignments"), admin, body(adminId, branchId, today(), "")).andExpect(status().isNotFound());
    }

    @Test
    void inactiveTrainerOrBranchCannotBeScheduled() throws Exception {
        perform(patch("/api/admin/branches/" + otherBranchId + "/status"), admin, "{\"active\":false}");
        perform(post("/api/admin/assignments"), admin, body(trainerId, otherBranchId, today(), ""))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BRANCH_INACTIVE"));
        perform(patch("/api/admin/trainers/" + trainerId + "/status"), admin, "{\"active\":false}");
        perform(post("/api/admin/assignments"), admin, body(trainerId, branchId, today(), ""))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("TRAINER_INACTIVE"));
    }

    @Test
    void editAndCancelAreRecordedAndDoneOnesAreLocked() throws Exception {
        long a = assign(branchId, today());
        perform(put("/api/admin/assignments/" + a), admin, body(trainerId, otherBranchId, today(), ",\"startTime\":\"14:30\""))
                .andExpect(status().isOk()).andExpect(jsonPath("$.branchName").value(otherBranchName));
        getAs("/api/admin/audit?targetType=ASSIGNMENT&targetId=" + a, admin)
                .andExpect(jsonPath("$.content[0].action").value("ASSIGNMENT_UPDATED"))
                .andExpect(jsonPath("$.content[0].details", containsString("time: 10:00 → 14:30")));
        perform(delete("/api/admin/assignments/" + a), admin, null).andExpect(status().isNoContent());
        perform(delete("/api/admin/assignments/" + a), admin, null).andExpect(status().isNotFound());
        getAs("/api/admin/audit?targetType=ASSIGNMENT&targetId=" + a, admin)
                .andExpect(jsonPath("$.content[0].action").value("ASSIGNMENT_CANCELLED"));

        long b = assign(branchId, today());
        clockIn(lat, lng);
        perform(put("/api/admin/assignments/" + b), admin, body(trainerId, otherBranchId, today(), ""))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ASSIGNMENT_DONE"));
        perform(delete("/api/admin/assignments/" + b), admin, null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ASSIGNMENT_DONE"));
    }

    @Test
    void adminFiltersAndBadRanges() throws Exception {
        assign(branchId, today());
        assign(otherBranchId, LocalDate.now(IST).plusDays(2).toString());
        getAs("/api/admin/assignments?trainerId=" + trainerId + "&branchId=" + otherBranchId, admin)
                .andExpect(jsonPath("$.totalElements").value(1));
        getAs("/api/admin/assignments?trainerId=" + trainerId + "&from=" + today() + "&to=" + today(), admin)
                .andExpect(jsonPath("$.totalElements").value(1));
        getAs("/api/admin/assignments?from=2026-02-01&to=2026-01-01", admin).andExpect(status().isBadRequest());
        getAs("/api/admin/assignments?size=9999", admin).andExpect(jsonPath("$.size").value(100));
    }
}
