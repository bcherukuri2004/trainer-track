package com.airexon.trainertrack.face;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.airexon.trainertrack.auth.AuthUser;
import com.airexon.trainertrack.face.FaceDtos.EnrollRequest;
import com.airexon.trainertrack.face.FaceDtos.FaceClockRequest;
import com.airexon.trainertrack.face.FaceDtos.FaceClockResponse;
import com.airexon.trainertrack.face.FaceDtos.FaceStatus;

import jakarta.validation.Valid;

@RestController
public class FaceController {

    private final FaceService faces;
    private final FaceClockService faceClock;

    public FaceController(FaceService faces, FaceClockService faceClock) {
        this.faces = faces;
        this.faceClock = faceClock;
    }

    @GetMapping("/api/trainer/face")
    public FaceStatus status(@AuthenticationPrincipal AuthUser me) {
        return faces.status(me.id());
    }

    @PostMapping("/api/trainer/face")
    public FaceStatus enroll(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody EnrollRequest body) {
        return faces.enroll(me.id(), body.descriptor());
    }

    @DeleteMapping("/api/trainer/face")
    public ResponseEntity<Void> remove(@AuthenticationPrincipal AuthUser me) {
        faces.remove(me.id(), false);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/trainer/face/clock")
    public FaceClockResponse clock(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody FaceClockRequest body) {
        return faceClock.clock(me.id(), body);
    }

    @GetMapping("/api/admin/trainers/{id}/face")
    public FaceStatus adminStatus(@PathVariable Long id) {
        return faces.status(id);
    }

    @DeleteMapping("/api/admin/trainers/{id}/face")
    public ResponseEntity<Void> adminReset(@PathVariable Long id) {
        faces.remove(id, true);
        return ResponseEntity.noContent().build();
    }
}
