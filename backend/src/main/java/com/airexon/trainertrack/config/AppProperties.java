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
        boolean demoData) {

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
