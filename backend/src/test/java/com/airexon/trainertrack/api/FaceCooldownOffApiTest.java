package com.airexon.trainertrack.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** All face tests again with the cooldown switched off (as in the dev profile). */
@TestPropertySource(properties = "app.face.cooldown=0s")
class FaceCooldownOffApiTest extends FaceApiTest {

    @Override
    @Test
    void cooldownBlocksImmediateFlipFlop() throws Exception {
        enroll();
        perform(post("/api/trainer/face/clock"), trainer, clockBody(face, true)).andExpect(jsonPath("$.action").value("IN"));
        perform(post("/api/trainer/face/clock"), trainer, clockBody(face, true)).andExpect(jsonPath("$.action").value("OUT"));
        getAs("/api/trainer/sessions/active", trainer).andExpect(status().isNoContent());
    }
}
