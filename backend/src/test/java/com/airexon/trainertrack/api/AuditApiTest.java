package com.airexon.trainertrack.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.airexon.trainertrack.session.SessionService;

class AuditApiTest extends ApiTestBase {

    @Autowired
    SessionService sessionService;

    String admin;

    @BeforeEach
    void setUp() throws Exception {
        admin = adminToken();
    }

    private String latestFor(String type, Object id) throws Exception {
        return getAs("/api/admin/audit?targetType=" + type + "&targetId=" + id, admin).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void trainerLifecycleIsRecordedWithActorAndChanges() throws Exception {
        Object[] t = createTrainer(admin);
        perform(put("/api/admin/trainers/" + t[0]), admin, "{\"fullName\":\"Renamed Person\",\"email\":\"" + t[1]
                + "\",\"phone\":\"+91 90000 11111\"}").andExpect(status().isOk());
        perform(post("/api/admin/trainers/" + t[0] + "/reset-password"), admin, "{\"newPassword\":\"Reset1234\"}");
        perform(patch("/api/admin/trainers/" + t[0] + "/status"), admin, "{\"active\":false}");
        getAs("/api/admin/audit?targetType=trainer&targetId=" + t[0], admin)
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.content[0].action").value("TRAINER_DEACTIVATED"))
                .andExpect(jsonPath("$.content[1].action").value("TRAINER_PASSWORD_RESET"))
                .andExpect(jsonPath("$.content[2].action").value("TRAINER_UPDATED"))
                .andExpect(jsonPath("$.content[2].details", containsString("name: Trainer ")))
                .andExpect(jsonPath("$.content[2].details", containsString("→ Renamed Person")))
                .andExpect(jsonPath("$.content[2].details", containsString("phone: (empty) → +91 90000 11111")))
                .andExpect(jsonPath("$.content[3].action").value("TRAINER_CREATED"))
                .andExpect(jsonPath("$.content[0].actorName").value("Administrator"));
    }

    @Test
    void passwordsNeverAppearInTheHistory() throws Exception {
        Object[] t = createTrainer(admin);
        perform(post("/api/admin/trainers/" + t[0] + "/reset-password"), admin, "{\"newPassword\":\"SecretValue99\"}");
        assertThat(latestFor("TRAINER", t[0])).doesNotContain("SecretValue99").doesNotContain(TRAINER_PASSWORD);
    }

    @Test
    void failedAndNoOpChangesLeaveNoEntry() throws Exception {
        Object[] t = createTrainer(admin);
        Object[] other = createTrainer(admin);
        // Same values: nothing changed.
        String current = getAs("/api/admin/trainers/" + t[0], admin).andReturn().getResponse().getContentAsString();
        perform(put("/api/admin/trainers/" + t[0]), admin, "{\"fullName\":\"" + str(current, "$.trainer.fullName")
                + "\",\"email\":\"" + t[1] + "\"}").andExpect(status().isOk());
        // Rejected: email taken.
        perform(put("/api/admin/trainers/" + t[0]), admin, "{\"fullName\":\"X\",\"email\":\"" + other[1] + "\"}")
                .andExpect(status().isConflict());
        // Rejected: weak password.
        perform(post("/api/admin/trainers/" + t[0] + "/reset-password"), admin, "{\"newPassword\":\"weak\"}")
                .andExpect(status().isBadRequest());
        // Already active: no-op.
        perform(patch("/api/admin/trainers/" + t[0] + "/status"), admin, "{\"active\":true}");
        getAs("/api/admin/audit?targetType=TRAINER&targetId=" + t[0], admin)
                .andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.content[0].action").value("TRAINER_CREATED"));
    }

    @Test
    void branchChangesAndQrReissue() throws Exception {
        String b = createBranch(admin, 12, 34);
        long id = id(b);
        perform(put("/api/admin/branches/" + id), admin, "{\"code\":\"" + str(b, "$.code")
                + "\",\"name\":\"Moved\",\"latitude\":12.5,\"longitude\":34,\"radiusMeters\":300}").andExpect(status().isOk());
        perform(post("/api/admin/branches/" + id + "/qr/regenerate"), admin, null);
        perform(patch("/api/admin/branches/" + id + "/status"), admin, "{\"active\":false}");
        perform(patch("/api/admin/branches/" + id + "/status"), admin, "{\"active\":false}"); // no-op
        getAs("/api/admin/audit?targetType=BRANCH&targetId=" + id, admin)
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.content[0].action").value("BRANCH_CLOSED"))
                .andExpect(jsonPath("$.content[1].action").value("BRANCH_QR_REISSUED"))
                .andExpect(jsonPath("$.content[2].details", containsString("latitude: 12.0 → 12.5")))
                .andExpect(jsonPath("$.content[2].details", containsString("radius (m): 100 → 300")));
    }

    @Test
    void sessionReviewAndAutomaticClosureAreAudited() throws Exception {
        Object[] t = createTrainer(admin);
        String trainer = login((String) t[1], TRAINER_PASSWORD);
        String b = createBranch(admin, 40, 40);
        String s1 = perform(post("/api/trainer/sessions/start"), trainer, startJson(40, 40, 5))
                .andReturn().getResponse().getContentAsString();
        perform(post("/api/trainer/sessions/" + id(s1) + "/end"), trainer,
                "{\"latitude\":40,\"longitude\":40,\"accuracy\":5}");
        perform(post("/api/admin/sessions/" + id(s1) + "/review"), admin, "{\"status\":\"REVIEWED\"}");
        String s2 = perform(post("/api/trainer/sessions/start"), trainer, startJson(40, 40, 5))
                .andReturn().getResponse().getContentAsString();
        sessionService.autoClose(id(s2), Duration.ofHours(12), Instant.now().plus(Duration.ofHours(13)));
        getAs("/api/admin/audit?targetType=SESSION&targetId=" + id(s1), admin)
                .andExpect(jsonPath("$.content[0].action").value("SESSION_REVIEW_UPDATED"))
                .andExpect(jsonPath("$.content[0].details").value("PENDING → REVIEWED"))
                .andExpect(jsonPath("$.content[0].actorId").isNumber());
        getAs("/api/admin/audit?targetType=SESSION&targetId=" + id(s2), admin)
                .andExpect(jsonPath("$.content[0].action").value("SESSION_AUTO_CLOSED"))
                .andExpect(jsonPath("$.content[0].actorName").value("System"))
                .andExpect(jsonPath("$.content[0].actorId").doesNotExist());
    }

    @Test
    void importsAreRecorded() throws Exception {
        String email = "aud" + next() + "@t.io";
        perform(post("/api/admin/import/trainers"), admin, "{\"csv\":\"full_name,email,password\\nA," + email
                + ",Passw0rd1\",\"dryRun\":false}").andExpect(jsonPath("$.imported").value(true));
        getAs("/api/admin/audit?action=TRAINERS_IMPORTED", admin)
                .andExpect(jsonPath("$.content[0].details", containsString(email)));
        // Dry runs aren't changes.
        long before = count("TRAINERS_IMPORTED");
        perform(post("/api/admin/import/trainers"), admin, "{\"csv\":\"full_name,email\\nA,dry" + next()
                + "@t.io\",\"dryRun\":true}");
        assertThat(count("TRAINERS_IMPORTED")).isEqualTo(before);
    }

    private long count(String action) throws Exception {
        return ((Number) com.jayway.jsonpath.JsonPath.read(getAs("/api/admin/audit?action=" + action, admin)
                .andReturn().getResponse().getContentAsString(), "$.totalElements")).longValue();
    }

    @Test
    void historyIsReadOnlyAndAdminOnly() throws Exception {
        Object[] t = createTrainer(admin);
        getAs("/api/admin/audit", login((String) t[1], TRAINER_PASSWORD)).andExpect(status().isForbidden());
        perform(delete("/api/admin/audit/1"), admin, null).andExpect(status().is4xxClientError());
        perform(put("/api/admin/audit/1"), admin, "{}").andExpect(status().is4xxClientError());
        perform(post("/api/admin/audit"), admin, "{}").andExpect(status().is4xxClientError());
        getAs("/api/admin/audit?action=NOT_A_THING", admin).andExpect(status().isBadRequest());
        getAs("/api/admin/audit?size=5000", admin).andExpect(jsonPath("$.size").value(100));
    }

    @Test
    void adminAccountChangesAreRecorded() throws Exception {
        String body = perform(post("/api/admin/admins"), admin, "{\"fullName\":\"Audit Admin\",\"email\":\"aa" + next()
                + "@t.io\",\"password\":\"Admin2pass\"}").andReturn().getResponse().getContentAsString();
        perform(patch("/api/admin/admins/" + id(body) + "/status"), admin, "{\"active\":false}");
        getAs("/api/admin/audit?targetType=ADMIN&targetId=" + id(body), admin)
                .andExpect(jsonPath("$.content[0].action").value("ADMIN_DEACTIVATED"))
                .andExpect(jsonPath("$.content[1].action").value("ADMIN_CREATED"));
    }
}
