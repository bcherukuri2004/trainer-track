package com.airexon.trainertrack.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

import com.airexon.trainertrack.verification.Geo;

class GeoTest {

    @Test
    void samePointIsZero() {
        assertThat(Geo.distanceMeters(17.4036, 78.4620, 17.4036, 78.4620)).isEqualTo(0.0);
    }

    @Test
    void oneDegreeOfLatitudeIsAbout111Km() {
        assertThat(Geo.distanceMeters(0, 0, 1, 0)).isCloseTo(111_195, within(50.0));
    }

    @Test
    void knownCityDistanceHyderabadToBengaluru() {
        // ~500 km great-circle
        assertThat(Geo.distanceMeters(17.3850, 78.4867, 12.9716, 77.5946)).isCloseTo(500_000, within(5_000.0));
    }

    @Test
    void smallOffsetsAreMetreAccurate() {
        // 0.001 deg latitude ≈ 111 m
        assertThat(Geo.distanceMeters(17.4036, 78.4620, 17.4046, 78.4620)).isCloseTo(111.2, within(0.5));
    }

    @Test
    void crossesAntimeridianTheShortWay() {
        assertThat(Geo.distanceMeters(0, 179.9995, 0, -179.9995)).isCloseTo(111.2, within(1.0));
    }

    @Test
    void antipodalPointsDoNotProduceNaN() {
        double d = Geo.distanceMeters(0, 0, 0, 180);
        assertThat(d).isFinite().isCloseTo(Math.PI * 6_371_008.8, within(1.0));
    }

    @Test
    void validatesCoordinates() {
        assertThat(Geo.isValid(17.0, 78.0)).isTrue();
        assertThat(Geo.isValid(90.0, 180.0)).isTrue();
        assertThat(Geo.isValid(null, 78.0)).isFalse();
        assertThat(Geo.isValid(17.0, null)).isFalse();
        assertThat(Geo.isValid(90.0001, 0.0)).isFalse();
        assertThat(Geo.isValid(0.0, -180.0001)).isFalse();
        assertThat(Geo.isValid(Double.NaN, 0.0)).isFalse();
        assertThat(Geo.isValid(0.0, Double.POSITIVE_INFINITY)).isFalse();
    }
}
