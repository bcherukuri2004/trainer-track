package com.airexon.trainertrack.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.junit.jupiter.api.Test;

class AuthApiTest extends ApiTestBase {

    @Test
    void adminCanLogInAndSeeProfile() throws Exception {
        String token = adminToken();
        getAs("/api/auth/me", token).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(ADMIN_EMAIL))
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void loginIsCaseInsensitiveOnEmail() throws Exception {
        login("ADMIN@Test.Local", ADMIN_PASSWORD);
    }

    @Test
    void wrongPasswordAndUnknownEmailGetTheSameError() throws Exception {
        perform(post("/api/auth/login"), null, "{\"email\":\"" + ADMIN_EMAIL + "\",\"password\":\"nope12345\"}")
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        perform(post("/api/auth/login"), null, "{\"email\":\"ghost@test.local\",\"password\":\"nope12345\"}")
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void malformedLoginBodies() throws Exception {
        perform(post("/api/auth/login"), null, "{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.email").exists());
        perform(post("/api/auth/login"), null, "{not json").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        perform(post("/api/auth/login"), null, null).andExpect(status().is4xxClientError());
        perform(post("/api/auth/login"), null,
                "{\"email\":\"" + "a".repeat(5000) + "\",\"password\":\"x\"}").andExpect(status().isBadRequest());
    }

    @Test
    void locksOutAfterRepeatedFailures() throws Exception {
        Object[] t = createTrainer(adminToken());
        String email = (String) t[1];
        for (int i = 0; i < 5; i++) {
            perform(post("/api/auth/login"), null, "{\"email\":\"" + email + "\",\"password\":\"wrong1234\"}")
                    .andExpect(status().isUnauthorized());
        }
        // Even the right password is refused while locked.
        perform(post("/api/auth/login"), null, "{\"email\":\"" + email + "\",\"password\":\"" + TRAINER_PASSWORD + "\"}")
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));
    }

    @Test
    void parallelGuessesCannotExceedTheLimit() throws Exception {
        Object[] t = createTrainer(adminToken());
        String body = "{\"email\":\"" + t[1] + "\",\"password\":\"wrong1234\"}";
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(12);
        java.util.List<java.util.concurrent.Future<Integer>> results = new java.util.ArrayList<>();
        for (int i = 0; i < 24; i++) {
            results.add(pool.submit(() -> mvc.perform(post("/api/auth/login").header("X-Test", "1")
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(body))
                    .andReturn().getResponse().getStatus()));
        }
        int checked = 0;
        for (var f : results) {
            if (f.get() == 401) {
                checked++;
            }
        }
        pool.shutdown();
        org.assertj.core.api.Assertions.assertThat(checked).isLessThanOrEqualTo(5);
    }

    @Test
    void multibytePasswordIsA400NotA500() throws Exception {
        String admin = adminToken();
        perform(post("/api/admin/trainers"), admin, "{\"fullName\":\"X\",\"email\":\"mb" + next()
                + "@t.io\",\"password\":\"a1" + "శ".repeat(30) + "\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("WEAK_PASSWORD"));
    }

    @Test
    void protectedEndpointsNeedAValidToken() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        getAs("/api/auth/me", "garbage").andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", "Basic abc")).andExpect(status().isUnauthorized());
        getAs("/api/auth/me", "").andExpect(status().isUnauthorized());
    }

    @Test
    void tamperedTokenIsRejected() throws Exception {
        Object[] t = createTrainer(adminToken());
        String token = login((String) t[1], TRAINER_PASSWORD);
        String[] parts = token.split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8)
                .replace("\"TRAINER\"", "\"ADMIN\"");
        String forged = parts[0] + "." + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + "." + parts[2];
        getAs("/api/admin/dashboard", forged).andExpect(status().isUnauthorized());
        // "alg":"none" token
        String none = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"none\"}".getBytes()) + "."
                + parts[1] + ".";
        getAs("/api/auth/me", none).andExpect(status().isUnauthorized());
    }

    @Test
    void rolesAreEnforced() throws Exception {
        String admin = adminToken();
        Object[] t = createTrainer(admin);
        String trainer = login((String) t[1], TRAINER_PASSWORD);
        getAs("/api/admin/dashboard", trainer).andExpect(status().isForbidden());
        getAs("/api/admin/trainers", trainer).andExpect(status().isForbidden());
        getAs("/api/trainer/dashboard", admin).andExpect(status().isForbidden());
        getAs("/api/trainer/dashboard", trainer).andExpect(status().isOk());
    }

    @Test
    void logoutRevokesTheToken() throws Exception {
        Object[] t = createTrainer(adminToken());
        String token = login((String) t[1], TRAINER_PASSWORD);
        perform(post("/api/auth/logout"), token, null).andExpect(status().isNoContent());
        getAs("/api/auth/me", token).andExpect(status().isUnauthorized());
        login((String) t[1], TRAINER_PASSWORD); // can log in again
    }

    @Test
    void deactivatedTrainerIsSignedOutAndCannotLogIn() throws Exception {
        String admin = adminToken();
        Object[] t = createTrainer(admin);
        String token = login((String) t[1], TRAINER_PASSWORD);
        perform(patch("/api/admin/trainers/" + t[0] + "/status"), admin, "{\"active\":false}").andExpect(status().isOk());
        getAs("/api/auth/me", token).andExpect(status().isUnauthorized());
        perform(post("/api/auth/login"), null, "{\"email\":\"" + t[1] + "\",\"password\":\"" + TRAINER_PASSWORD + "\"}")
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));
    }

    @Test
    void changePasswordRevokesOldTokensAndIssuesNewOne() throws Exception {
        Object[] t = createTrainer(adminToken());
        String token = login((String) t[1], TRAINER_PASSWORD);
        perform(post("/api/auth/change-password"), token,
                "{\"currentPassword\":\"wrong999\",\"newPassword\":\"NewPass123\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_CURRENT_PASSWORD"));
        perform(post("/api/auth/change-password"), token,
                "{\"currentPassword\":\"" + TRAINER_PASSWORD + "\",\"newPassword\":\"weak\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("WEAK_PASSWORD"));
        perform(post("/api/auth/change-password"), token,
                "{\"currentPassword\":\"" + TRAINER_PASSWORD + "\",\"newPassword\":\"" + TRAINER_PASSWORD + "\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("PASSWORD_UNCHANGED"));
        String body = perform(post("/api/auth/change-password"), token,
                "{\"currentPassword\":\"" + TRAINER_PASSWORD + "\",\"newPassword\":\"NewPass123\"}")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        getAs("/api/auth/me", token).andExpect(status().isUnauthorized());
        getAs("/api/auth/me", str(body, "$.token")).andExpect(status().isOk());
        login((String) t[1], "NewPass123");
    }

    @Test
    void securityHeadersAndUnknownRoutes() throws Exception {
        String admin = adminToken();
        getAs("/api/auth/me", admin).andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().exists("Content-Security-Policy"));
        getAs("/api/does-not-exist", admin).andExpect(status().isNotFound());
        mvc.perform(get("/not-api")).andExpect(status().is4xxClientError());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mvc.perform(get("/actuator/env")).andExpect(status().is4xxClientError());
    }

    @Test
    void loginAndLogoutAreTracked() throws Exception {
        String admin = adminToken();
        Object[] t = createTrainer(admin);
        String token = login((String) t[1], TRAINER_PASSWORD);
        perform(post("/api/auth/logout"), token, null);
        getAs("/api/admin/auth-events?userId=" + t[0], admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].type").value("LOGOUT"))
                .andExpect(jsonPath("$.content[1].type").value("LOGIN_SUCCESS"));
    }
}
