package com.airexon.trainertrack.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.airexon.trainertrack.user.Role;
import com.airexon.trainertrack.user.UserRepository;
import com.jayway.jsonpath.JsonPath;

class AdminAccountApiTest extends ApiTestBase {

    @Autowired
    UserRepository users;

    /** Creates an admin and returns [id, email]. */
    Object[] createAdmin(String token) throws Exception {
        String email = "admin" + next() + "@test.local";
        String body = perform(post("/api/admin/admins"), token, "{\"fullName\":\"Second Admin\",\"email\":\"" + email
                + "\",\"password\":\"Admin2pass\"}").andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString();
        return new Object[] {((Number) JsonPath.read(body, "$.id")).longValue(), email};
    }

    long myId(String token) throws Exception {
        return ((Number) JsonPath.read(getAs("/api/auth/me", token).andReturn().getResponse().getContentAsString(),
                "$.id")).longValue();
    }

    @Test
    void newAdminCanSignInAndManage() throws Exception {
        Object[] a = createAdmin(adminToken());
        String t = login((String) a[1], "Admin2pass");
        getAs("/api/admin/dashboard", t).andExpect(status().isOk());
        getAs("/api/trainer/dashboard", t).andExpect(status().isForbidden());
        getAs("/api/admin/admins", t).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.email == '" + a[1] + "')]").exists());
    }

    @Test
    void trainersCannotTouchAdminAccounts() throws Exception {
        String admin = adminToken();
        Object[] tr = createTrainer(admin);
        String t = login((String) tr[1], TRAINER_PASSWORD);
        getAs("/api/admin/admins", t).andExpect(status().isForbidden());
        perform(post("/api/admin/admins"), t, "{\"fullName\":\"X\",\"email\":\"x" + next()
                + "@t.io\",\"password\":\"Passw0rd1\"}").andExpect(status().isForbidden());
    }

    @Test
    void adminEndpointsIgnoreTrainerIdsAndViceVersa() throws Exception {
        String admin = adminToken();
        Object[] tr = createTrainer(admin);
        perform(patch("/api/admin/admins/" + tr[0] + "/status"), admin, "{\"active\":false}")
                .andExpect(status().isNotFound());
        perform(put("/api/admin/admins/" + tr[0]), admin, "{\"fullName\":\"X\",\"email\":\"" + tr[1] + "\"}")
                .andExpect(status().isNotFound());
        Object[] ad = createAdmin(admin);
        perform(patch("/api/admin/trainers/" + ad[0] + "/status"), admin, "{\"active\":false}")
                .andExpect(status().isNotFound());
    }

    @Test
    void cannotDeactivateSelfOrResetOwnPassword() throws Exception {
        String admin = adminToken();
        long me = myId(admin);
        perform(patch("/api/admin/admins/" + me + "/status"), admin, "{\"active\":false}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("CANNOT_DEACTIVATE_SELF"));
        perform(post("/api/admin/admins/" + me + "/reset-password"), admin, "{\"newPassword\":\"Whatever12\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("USE_CHANGE_PASSWORD"));
    }

    @Test
    void deactivatedAdminIsSignedOutAndBlocked() throws Exception {
        String admin = adminToken();
        Object[] a = createAdmin(admin);
        String t = login((String) a[1], "Admin2pass");
        perform(patch("/api/admin/admins/" + a[0] + "/status"), admin, "{\"active\":false}").andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        getAs("/api/admin/dashboard", t).andExpect(status().isUnauthorized());
        perform(patch("/api/admin/admins/" + a[0] + "/status"), admin, "{\"active\":true}").andExpect(status().isOk());
        login((String) a[1], "Admin2pass");
    }

    @Test
    void resetAnotherAdminsPassword() throws Exception {
        String admin = adminToken();
        Object[] a = createAdmin(admin);
        String t = login((String) a[1], "Admin2pass");
        perform(post("/api/admin/admins/" + a[0] + "/reset-password"), admin, "{\"newPassword\":\"Fresh1234\"}")
                .andExpect(status().isNoContent());
        getAs("/api/auth/me", t).andExpect(status().isUnauthorized());
        login((String) a[1], "Fresh1234");
    }

    @Test
    void emailsAreUniqueAcrossRoles() throws Exception {
        String admin = adminToken();
        Object[] tr = createTrainer(admin);
        perform(post("/api/admin/admins"), admin, "{\"fullName\":\"X\",\"email\":\"" + tr[1]
                + "\",\"password\":\"Passw0rd1\"}").andExpect(status().isConflict());
        perform(post("/api/admin/admins"), admin, "{\"fullName\":\"X\",\"email\":\"bad\",\"password\":\"Passw0rd1\"}")
                .andExpect(status().isBadRequest());
        perform(post("/api/admin/admins"), admin, "{\"fullName\":\"X\",\"email\":\"w" + next()
                + "@t.io\",\"password\":\"short\"}").andExpect(status().isBadRequest());
    }

    /**
     * Two admins deactivating each other at the same moment must not leave zero active admins.
     * Runs only when exactly these two admins are active, so it controls the "last admin" condition.
     */
    @Test
    void neverLeavesZeroActiveAdmins() throws Exception {
        String[] rootToken = {adminToken()};
        long rootId = myId(rootToken[0]);
        for (int round = 0; round < 5; round++) {
            String root = rootToken[0];
            Object[] b = createAdmin(root);
            // Deactivate every other admin so only root and b are active.
            for (var u : users.findByRoleOrderByFullNameAsc(Role.ADMIN)) {
                if (u.isActive() && !u.getId().equals(rootId) && !u.getId().equals(b[0])) {
                    perform(patch("/api/admin/admins/" + u.getId() + "/status"), root, "{\"active\":false}");
                }
            }
            String bt = login((String) b[1], "Admin2pass");
            ExecutorService pool = Executors.newFixedThreadPool(2);
            List<Future<Integer>> rs = new ArrayList<>();
            rs.add(pool.submit(() -> perform(patch("/api/admin/admins/" + b[0] + "/status"), root, "{\"active\":false}")
                    .andReturn().getResponse().getStatus()));
            rs.add(pool.submit(() -> perform(patch("/api/admin/admins/" + rootId + "/status"), bt, "{\"active\":false}")
                    .andReturn().getResponse().getStatus()));
            for (Future<Integer> f : rs) {
                f.get();
            }
            pool.shutdown();
            long active = users.findByRoleOrderByFullNameAsc(Role.ADMIN).stream().filter(u -> u.isActive()).count();
            assertThat(active).isGreaterThanOrEqualTo(1);
            // Make sure root is active for the next round.
            if (users.findById(rootId).map(u -> !u.isActive()).orElse(false)) {
                String b2 = login((String) b[1], "Admin2pass");
                perform(patch("/api/admin/admins/" + rootId + "/status"), b2, "{\"active\":true}");
                rootToken[0] = adminToken();
            }
        }
    }
}
