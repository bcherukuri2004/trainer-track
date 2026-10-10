package com.airexon.trainertrack.api;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.lessThanOrEqualTo;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

class AdminManagementApiTest extends ApiTestBase {

    @Test
    void trainerCrud() throws Exception {
        String admin = adminToken();
        Object[] t = createTrainer(admin);
        getAs("/api/admin/trainers/" + t[0], admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.trainer.email").value(t[1]))
                .andExpect(jsonPath("$.totalSessions").value(0));
        perform(put("/api/admin/trainers/" + t[0]), admin,
                "{\"fullName\":\"  Renamed  \",\"email\":\"" + t[1] + "\",\"phone\":\"+91 98765 43210\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.fullName").value("Renamed"))
                .andExpect(jsonPath("$.phone").value("+91 98765 43210"));
        getAs("/api/admin/trainers?q=renamed", admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(t[0]));
    }

    @Test
    void trainerValidation() throws Exception {
        String admin = adminToken();
        Object[] t = createTrainer(admin);
        perform(post("/api/admin/trainers"), admin,
                "{\"fullName\":\"X\",\"email\":\"" + ((String) t[1]).toUpperCase() + "\",\"password\":\"Passw0rd1\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
        perform(post("/api/admin/trainers"), admin, "{\"fullName\":\"X\",\"email\":\"not-an-email\",\"password\":\"Passw0rd1\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.email").exists());
        perform(post("/api/admin/trainers"), admin, "{\"fullName\":\"X\",\"email\":\"w" + next() + "@t.io\",\"password\":\"weak\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("WEAK_PASSWORD"));
        perform(post("/api/admin/trainers"), admin, "{\"fullName\":\"\",\"email\":\"\",\"password\":\"\"}")
                .andExpect(status().isBadRequest());
        perform(post("/api/admin/trainers"), admin, "{\"fullName\":\"" + "x".repeat(500)
                + "\",\"email\":\"long" + next() + "@t.io\",\"password\":\"Passw0rd1\"}").andExpect(status().isBadRequest());
        perform(post("/api/admin/trainers"), admin, "{\"fullName\":\"X\",\"email\":\"p" + next()
                + "@t.io\",\"phone\":\"<script>\",\"password\":\"Passw0rd1\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.phone").exists());
    }

    @Test
    void unknownIdsReturn404() throws Exception {
        String admin = adminToken();
        getAs("/api/admin/trainers/999999", admin).andExpect(status().isNotFound());
        getAs("/api/admin/branches/999999", admin).andExpect(status().isNotFound());
        getAs("/api/admin/sessions/999999", admin).andExpect(status().isNotFound());
        getAs("/api/admin/trainers/abc", admin).andExpect(status().isBadRequest());
        perform(patch("/api/admin/trainers/999999/status"), admin, "{\"active\":false}").andExpect(status().isNotFound());
        perform(post("/api/admin/branches/999999/qr/regenerate"), admin, null).andExpect(status().isNotFound());
    }

    @Test
    void adminCannotBeManagedThroughTrainerEndpoints() throws Exception {
        String admin = adminToken();
        long adminId = ((Number) com.jayway.jsonpath.JsonPath.read(
                getAs("/api/auth/me", admin).andReturn().getResponse().getContentAsString(), "$.id")).longValue();
        getAs("/api/admin/trainers/" + adminId, admin).andExpect(status().isNotFound());
        perform(patch("/api/admin/trainers/" + adminId + "/status"), admin, "{\"active\":false}")
                .andExpect(status().isNotFound());
        perform(post("/api/admin/trainers/" + adminId + "/reset-password"), admin, "{\"newPassword\":\"Hacked123\"}")
                .andExpect(status().isNotFound());
    }

    @Test
    void resetPasswordWorksAndRevokesSessions() throws Exception {
        String admin = adminToken();
        Object[] t = createTrainer(admin);
        String token = login((String) t[1], TRAINER_PASSWORD);
        perform(post("/api/admin/trainers/" + t[0] + "/reset-password"), admin, "{\"newPassword\":\"short\"}")
                .andExpect(status().isBadRequest());
        perform(post("/api/admin/trainers/" + t[0] + "/reset-password"), admin, "{\"newPassword\":\"Reset1234\"}")
                .andExpect(status().isNoContent());
        getAs("/api/auth/me", token).andExpect(status().isUnauthorized());
        login((String) t[1], "Reset1234");
    }

    @Test
    void branchCrudAndValidation() throws Exception {
        String admin = adminToken();
        String b = createBranch(admin, 17.4, 78.4);
        long id = id(b);
        String code = str(b, "$.code");
        perform(post("/api/admin/branches"), admin, "{\"code\":\"" + code.toLowerCase()
                + "\",\"name\":\"Dup\",\"latitude\":1,\"longitude\":1,\"radiusMeters\":100}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BRANCH_CODE_TAKEN"));
        perform(post("/api/admin/branches"), admin,
                "{\"code\":\"OK1\",\"name\":\"X\",\"latitude\":91,\"longitude\":181,\"radiusMeters\":5}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.latitude").exists())
                .andExpect(jsonPath("$.fieldErrors.longitude").exists())
                .andExpect(jsonPath("$.fieldErrors.radiusMeters").exists());
        perform(post("/api/admin/branches"), admin,
                "{\"code\":\"bad code|x\",\"name\":\"X\",\"latitude\":1,\"longitude\":1,\"radiusMeters\":100}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.code").exists());
        perform(post("/api/admin/branches"), admin,
                "{\"code\":\"NUM" + next() + "\",\"name\":\"X\",\"latitude\":\"abc\",\"longitude\":1,\"radiusMeters\":100}")
                .andExpect(status().isBadRequest());
        perform(put("/api/admin/branches/" + id), admin, "{\"code\":\"" + code
                + "\",\"name\":\"Updated\",\"address\":\"Somewhere\",\"latitude\":17.5,\"longitude\":78.5,\"radiusMeters\":250}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Updated"))
                .andExpect(jsonPath("$.radiusMeters").value(250));
        perform(patch("/api/admin/branches/" + id + "/status"), admin, "{\"active\":false}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        perform(patch("/api/admin/branches/" + id + "/status"), admin, "{}").andExpect(status().isBadRequest());
    }

    @Test
    void qrRegenerationChangesPayload() throws Exception {
        String admin = adminToken();
        String b = createBranch(admin, 10, 10);
        String before = str(b, "$.qrPayload");
        perform(post("/api/admin/branches/" + id(b) + "/qr/regenerate"), admin, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.qrPayload").value(not(before)))
                .andExpect(jsonPath("$.qrPayload").value(startsWith("TRAINERTRACK|v1|")));
    }

    @Test
    void trainersDoNotSeeQrSecretsOrInactiveBranches() throws Exception {
        String admin = adminToken();
        String b = createBranch(admin, 11, 11);
        perform(patch("/api/admin/branches/" + id(b) + "/status"), admin, "{\"active\":false}");
        Object[] t = createTrainer(admin);
        String trainer = login((String) t[1], TRAINER_PASSWORD);
        String body = getAs("/api/trainer/branches", trainer).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
        org.assertj.core.api.Assertions.assertThat(body).doesNotContain("qr").doesNotContain(str(b, "$.code"));
    }

    @Test
    void racingDuplicateCreatesGiveA409NotA500() throws Exception {
        String admin = adminToken();
        String email = "race" + next() + "@t.io";
        String body = "{\"fullName\":\"Racer\",\"email\":\"" + email + "\",\"password\":\"Passw0rd1\"}";
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        java.util.List<java.util.concurrent.Future<Integer>> rs = new java.util.ArrayList<>();
        for (int i = 0; i < 8; i++) {
            rs.add(pool.submit(() -> perform(post("/api/admin/trainers"), admin, body).andReturn().getResponse().getStatus()));
        }
        int created = 0;
        for (var f : rs) {
            int st = f.get();
            org.assertj.core.api.Assertions.assertThat(st).isIn(201, 409);
            created += st == 201 ? 1 : 0;
        }
        pool.shutdown();
        org.assertj.core.api.Assertions.assertThat(created).isEqualTo(1);
    }

    @Test
    void pageSizeIsClamped() throws Exception {
        String admin = adminToken();
        getAs("/api/admin/trainers?size=100000&page=-5", admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100)).andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.content", hasSize(lessThanOrEqualTo(100))));
    }

    @Test
    void likeWildcardsInSearchAreEscaped() throws Exception {
        String admin = adminToken();
        createTrainer(admin);
        getAs("/api/admin/trainers?q=%25", admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        getAs("/api/admin/trainers?q=_", admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }
}
