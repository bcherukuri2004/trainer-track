package com.airexon.trainertrack.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ReportApiTest extends ApiTestBase {

    private static String today() {
        return LocalDate.now(ZoneId.of("Asia/Kolkata")).toString();
    }

    private void seedOneSession(String admin) throws Exception {
        Object[] t = createTrainer(admin);
        String trainer = login((String) t[1], TRAINER_PASSWORD);
        String b = createBranch(admin, 20, 70);
        String s = perform(post("/api/trainer/sessions/start"), trainer, startJson(id(b), 20, 70, 5, str(b, "$.qrPayload")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        perform(post("/api/trainer/sessions/" + id(s) + "/end"), trainer, "{\"latitude\":20,\"longitude\":70,\"accuracy\":5}")
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"daily-summary", "sessions", "trainer-activity", "branch-activity", "verifications"})
    void everyReportRendersInEveryFormat(String type) throws Exception {
        String admin = adminToken();
        seedOneSession(admin);
        String url = "/api/admin/reports/" + type + "?from=" + today() + "&to=" + today();
        getAs(url, admin).andExpect(status().isOk()).andExpect(jsonPath("$.headers").isArray())
                .andExpect(jsonPath("$.rows").isNotEmpty());

        byte[] csv = getAs(url + "&format=csv", admin).andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition", containsString(".csv")))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(csv, StandardCharsets.UTF_8)).startsWith("﻿");

        byte[] xlsx = getAs(url + "&format=xlsx", admin).andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString(".xlsx")))
                .andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            assertThat(wb.getSheetAt(0).getLastRowNum()).isGreaterThanOrEqualTo(3);
        }
    }

    @Test
    void dailySummaryHasOneRowPerDayIncludingEmptyDays() throws Exception {
        getAs("/api/admin/reports/daily-summary?from=2026-01-01&to=2026-01-31", adminToken())
                .andExpect(jsonPath("$.rows.length()").value(31))
                .andExpect(jsonPath("$.rows[0][0]").value("2026-01-01"));
    }

    @Test
    void reportErrors() throws Exception {
        String admin = adminToken();
        getAs("/api/admin/reports/nope?from=2026-01-01&to=2026-01-02", admin).andExpect(status().isNotFound());
        getAs("/api/admin/reports/sessions?from=2026-01-01&to=2026-01-02&format=pdf", admin)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_FORMAT"));
        getAs("/api/admin/reports/sessions?from=2026-01-02&to=2026-01-01", admin).andExpect(status().isBadRequest());
        getAs("/api/admin/reports/sessions?from=2020-01-01&to=2026-01-01", admin).andExpect(status().isBadRequest());
        getAs("/api/admin/reports/sessions", admin).andExpect(status().isBadRequest());
        getAs("/api/admin/reports/sessions?from=yesterday&to=today", admin).andExpect(status().isBadRequest());
    }

    @Test
    void trainersCannotPullReports() throws Exception {
        Object[] t = createTrainer(adminToken());
        getAs("/api/admin/reports/sessions?from=2026-01-01&to=2026-01-02", login((String) t[1], TRAINER_PASSWORD))
                .andExpect(status().isForbidden());
    }

    @Test
    void dashboardCountsTodaysTrainingTimeFromSessionsThatEndedToday() throws Exception {
        String admin = adminToken();
        String before = getAs("/api/admin/dashboard", admin).andReturn().getResponse().getContentAsString();
        int startedBefore = com.jayway.jsonpath.JsonPath.read(before, "$.today.sessionsStarted");
        int completedBefore = com.jayway.jsonpath.JsonPath.read(before, "$.today.sessionsCompleted");
        seedOneSession(admin);
        String after = getAs("/api/admin/dashboard", admin).andReturn().getResponse().getContentAsString();
        assertThat((Integer) com.jayway.jsonpath.JsonPath.read(after, "$.today.sessionsStarted")).isEqualTo(startedBefore + 1);
        assertThat((Integer) com.jayway.jsonpath.JsonPath.read(after, "$.today.sessionsCompleted")).isEqualTo(completedBefore + 1);
    }

    @Test
    void adminDashboardLoads() throws Exception {
        String admin = adminToken();
        seedOneSession(admin);
        getAs("/api/admin/dashboard", admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.trainers.total").isNumber())
                .andExpect(jsonPath("$.today.sessionsStarted").isNumber())
                .andExpect(jsonPath("$.recentSessions").isNotEmpty())
                .andExpect(jsonPath("$.recentVerifications").isNotEmpty());
    }
}
