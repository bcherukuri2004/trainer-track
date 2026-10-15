package com.airexon.trainertrack.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.airexon.trainertrack.branch.BranchRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
abstract class ApiTestBase {

    static final String ADMIN_EMAIL = "admin@test.local";
    static final String ADMIN_PASSWORD = "Admin@12345";
    static final String TRAINER_PASSWORD = "Trainer@123";
    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired
    MockMvc mvc;

    @Autowired
    com.airexon.trainertrack.auth.LoginAttemptService loginAttempts;

    @Autowired
    BranchRepository branches;

    @org.junit.jupiter.api.BeforeEach
    void resetLoginThrottle() {
        loginAttempts.clear();
        var existing = branches.findAll();
        existing.forEach(branch -> branch.setActive(false));
        branches.saveAll(existing);
    }

    static int next() {
        return SEQ.incrementAndGet();
    }

    String login(String email, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    String adminToken() throws Exception {
        return login(ADMIN_EMAIL, ADMIN_PASSWORD);
    }

    /** Creates a trainer and returns [id, email]. */
    Object[] createTrainer(String adminToken) throws Exception {
        String email = "trainer" + next() + "@test.local";
        String body = perform(post("/api/admin/trainers"), adminToken,
                "{\"fullName\":\"Trainer " + email + "\",\"email\":\"" + email + "\",\"password\":\"" + TRAINER_PASSWORD
                        + "\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new Object[] {((Number) JsonPath.read(body, "$.id")).longValue(), email};
    }

    /** Creates a branch at the given point with a 100 m radius and returns the response JSON. */
    String createBranch(String adminToken, double lat, double lng) throws Exception {
        String code = "BR" + next();
        return perform(post("/api/admin/branches"), adminToken, "{\"code\":\"" + code + "\",\"name\":\"Branch " + code
                + "\",\"latitude\":" + lat + ",\"longitude\":" + lng + ",\"radiusMeters\":100}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    ResultActions perform(MockHttpServletRequestBuilder req, String token, String json) throws Exception {
        if (token != null) {
            req.header("Authorization", "Bearer " + token);
        }
        if (json != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mvc.perform(req);
    }

    ResultActions getAs(String url, String token) throws Exception {
        return perform(get(url), token, null);
    }

    static long id(String json) {
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    static String str(String json, String path) {
        return JsonPath.read(json, path);
    }

    static String startJson(double lat, double lng, double accuracy) {
        return "{\"latitude\":" + lat + ",\"longitude\":" + lng + ",\"accuracy\":" + accuracy + "}";
    }
}
