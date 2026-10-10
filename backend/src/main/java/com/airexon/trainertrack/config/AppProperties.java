package com.airexon.trainertrack.config;

import java.time.Duration;
import java.time.ZoneId;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
        ZoneId timezone,
        Jwt jwt,
        Cors cors,
        Security security,
        Gps gps,
        BootstrapAdmin bootstrapAdmin,
        boolean demoData,
        Sessions sessions,
        Retention retention) {

    /** Defaults applied when the properties are absent (e.g. hand-built in unit tests). */
    public AppProperties {
        if (sessions == null) {
            sessions = new Sessions(Duration.ofHours(12));
        }
        if (retention == null) {
            retention = new Retention(0);
        }
    }

    /** maxDuration: active sessions older than this are closed automatically and flagged. */
    public record Sessions(Duration maxDuration) {
    }

    /** locationDays: raw GPS coordinates older than this are erased (0 = keep forever). */
    public record Retention(int locationDays) {
    }

    public record Jwt(String secret, Duration ttl) {
    }

    public record Cors(List<String> allowedOrigins) {
    }

    public record Security(int maxFailedLogins, Duration lockoutDuration) {
    }

    public record Gps(double maxAccuracyMeters) {
    }

    public record BootstrapAdmin(String email, String password, String name) {
    }
}
