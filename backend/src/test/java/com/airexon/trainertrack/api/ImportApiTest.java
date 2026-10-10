package com.airexon.trainertrack.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.jayway.jsonpath.JsonPath;

class ImportApiTest extends ApiTestBase {

    String admin;

    @BeforeEach
    void setUp() throws Exception {
        admin = adminToken();
    }

    static String json(String csv, boolean dryRun) {
        return "{\"csv\":" + quote(csv) + ",\"dryRun\":" + dryRun + "}";
    }

    static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r") + "\"";
    }

    String importTrainers(String csv, boolean dryRun, int expectStatus) throws Exception {
        return perform(post("/api/admin/import/trainers"), admin, json(csv, dryRun))
                .andExpect(status().is(expectStatus)).andReturn().getResponse().getContentAsString();
    }

    @Test
    void dryRunValidatesWithoutSaving() throws Exception {
        String e1 = "imp" + next() + "@t.io";
        String body = importTrainers("full_name,email,phone,password\nAsha Rao," + e1 + ",+91 98765 43210,Passw0rd1\n",
                true, 200);
        assertThat((Boolean) JsonPath.read(body, "$.imported")).isFalse();
        assertThat((Integer) JsonPath.read(body, "$.valid")).isEqualTo(1);
        getAs("/api/admin/trainers?q=" + e1, admin).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void importsAndGeneratesPasswordsThatWork() throws Exception {
        String e1 = "imp" + next() + "@t.io";
        String e2 = "imp" + next() + "@t.io";
        String body = importTrainers("Full Name,Email,Password\nA One," + e1.toUpperCase() + ",Given1234\nB Two," + e2
                + ",\n", false, 200);
        assertThat((Boolean) JsonPath.read(body, "$.imported")).isTrue();
        assertThat((Object) JsonPath.read(body, "$.rows[0].generatedPassword")).isNull();
        assertThat((String) JsonPath.read(body, "$.rows[0].values[2]")).isEqualTo("••••••"); // never echoed
        String generated = JsonPath.read(body, "$.rows[1].generatedPassword");
        assertThat(generated).hasSize(12).matches(".*[a-zA-Z].*").matches(".*[0-9].*");
        login(e1, "Given1234"); // email stored lower-cased
        login(e2, generated);
    }

    @Test
    void oneBadRowMeansNothingIsImported() throws Exception {
        String good = "imp" + next() + "@t.io";
        Object[] existing = createTrainer(admin);
        String body = importTrainers("full_name,email,password\nGood," + good + ",Passw0rd1\n"
                + "Dup in file," + good + ",Passw0rd1\n"
                + "Exists," + existing[1] + ",Passw0rd1\n"
                + ",not-an-email,weak\n", false, 200);
        assertThat((Boolean) JsonPath.read(body, "$.imported")).isFalse();
        assertThat((Integer) JsonPath.read(body, "$.invalid")).isEqualTo(3);
        assertThat(body).contains("appears more than once").contains("already exists").contains("fullName")
                .contains("Email is invalid").contains("Password must");
        assertThat((Integer) JsonPath.read(body, "$.rows[3].line")).isEqualTo(5);
        getAs("/api/admin/trainers?q=" + good, admin).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void headerProblems() throws Exception {
        importTrainers("name,email\nA,a@b.io", true, 400);
        perform(post("/api/admin/import/trainers"), admin, json("full_name,email,email\nA,a@b.io,a@b.io", true))
                .andExpect(jsonPath("$.message", containsString("twice")));
        perform(post("/api/admin/import/trainers"), admin, json("full_name,phone\nA,1", true))
                .andExpect(jsonPath("$.message", containsString("email")));
        perform(post("/api/admin/import/trainers"), admin, json("full_name,email\n", true))
                .andExpect(jsonPath("$.code").value("CSV_EMPTY"));
        perform(post("/api/admin/import/trainers"), admin, json("", true)).andExpect(jsonPath("$.code").value("CSV_EMPTY"));
        perform(post("/api/admin/import/trainers"), admin, json("full_name,email\n\"A,a@b.io", true))
                .andExpect(jsonPath("$.code").value("CSV_MALFORMED"));
        perform(post("/api/admin/import/trainers"), admin, json("full_name,email\nA,a@b.io,extra", true))
                .andExpect(jsonPath("$.code").value("CSV_MALFORMED"));
    }

    @Test
    void sizeLimits() throws Exception {
        StringBuilder rows = new StringBuilder("full_name,email\n");
        for (int i = 0; i < 2001; i++) {
            rows.append("N,n").append(i).append("@t.io\n");
        }
        perform(post("/api/admin/import/trainers"), admin, json(rows.toString(), true))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("CSV_TOO_MANY_ROWS"));
        perform(post("/api/admin/import/trainers"), admin, json("x".repeat(1_000_001), true))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        perform(post("/api/admin/import/trainers"), admin, "{\"dryRun\":true}").andExpect(status().isBadRequest());
    }

    @Test
    void formulaLikeValuesAreStoredAsPlainText() throws Exception {
        String e = "imp" + next() + "@t.io";
        importTrainers("full_name,email,password\n=HYPERLINK(\"x\"),"
                + e + ",Passw0rd1\n", false, 200);
        // Exports neutralise it later; here we just check it was stored verbatim, not evaluated or rejected.
        getAs("/api/admin/trainers?q=" + e, admin).andExpect(jsonPath("$.content[0].fullName").value("=HYPERLINK(\"x\")"));
    }

    @Test
    void branchesImportWithNumberChecks() throws Exception {
        String c1 = "IMP" + next();
        String c2 = "IMP" + next();
        String bad = perform(post("/api/admin/import/branches"), admin, json("code,name,latitude,longitude,radius_meters\n"
                + c1 + ",One,91,78,100\n" + c2 + ",Two,abc,78,10.5\n" + c1.toLowerCase() + ",Dup,17,78,100\nX Y,Bad code,17,78,5\n", false))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat((Integer) JsonPath.read(bad, "$.invalid")).isEqualTo(4);
        assertThat(bad).contains("Latitude must be between").contains("is not a number").contains("whole number")
                .contains("appears more than once").contains("Code must be").contains("Radius must be at least");

        perform(post("/api/admin/import/branches"), admin, json("code,name,address,latitude,longitude,radius_meters\n"
                + c1 + ",\"One, Ltd\",\"Road 1, City\",17.4,78.4,150\n" + c2 + ",Two,,-33.9,151.2,5000\n", false))
                .andExpect(status().isOk()).andExpect(jsonPath("$.imported").value(true));
        getAs("/api/admin/branches?q=" + c1, admin).andExpect(jsonPath("$.content[0].name").value("One, Ltd"))
                .andExpect(jsonPath("$.content[0].qrPayload", containsString(c1)));
        // Second import of the same codes is refused.
        perform(post("/api/admin/import/branches"), admin, json("code,name,latitude,longitude,radius_meters\n"
                + c1 + ",Again,1,1,100\n", false)).andExpect(jsonPath("$.rows[0].errors", hasItem(containsString("already exists"))));
    }

    @Test
    void nanAndInfinityAreNotNumbers() throws Exception {
        String c = "IMP" + next();
        String body = perform(post("/api/admin/import/branches"), admin, json("code,name,latitude,longitude,radius_meters\n"
                + c + ",N,NaN,Infinity,1e400\n", true)).andReturn().getResponse().getContentAsString();
        assertThat(body).contains("latitude: 'NaN' is not a number").contains("longitude: 'Infinity' is not a number")
                .contains("radius_meters: '1e400' is not a number");
    }

    @Test
    void trainersCannotImport() throws Exception {
        Object[] t = createTrainer(admin);
        perform(post("/api/admin/import/trainers"), login((String) t[1], TRAINER_PASSWORD), json("full_name,email\nA,a@b.io", true))
                .andExpect(status().isForbidden());
    }
}
