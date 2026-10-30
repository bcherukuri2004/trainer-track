package com.airexon.trainertrack.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** All face tests again with the face check required for clock-in (the default outside tests). */
@TestPropertySource(properties = "app.face.required=true")
class FaceRequiredApiTest extends FaceApiTest {

    @Override
    @Test
    void enrolledTrainerSkippingTheFaceCheckIsFlagged() throws Exception {
        enroll();
        plainClockInIsRefused();
    }

    @Override
    @Test
    void notEnrolledTrainerUsingPlainClockInIsNotFlaggedForFace() throws Exception {
        getAs("/api/trainer/face", trainer).andExpect(jsonPath("$.required").value(true))
                .andExpect(jsonPath("$.enrolled").value(false));
        plainClockInIsRefused();
    }

    void plainClockInIsRefused() throws Exception {
        perform(post("/api/trainer/sessions/start"), trainer, startJson(lat, lng, 10))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FACE_REQUIRED"));
        getAs("/api/trainer/sessions/active", trainer).andExpect(status().isNoContent());
    }
}
