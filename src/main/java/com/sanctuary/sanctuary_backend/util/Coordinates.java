package com.sanctuary.sanctuary_backend.util;

/**
 * Data policy (roadmap 3.5): sightings keep a location only to about 100 m, because the exact
 * GPS point can be the reporter's home. Panic alerts don't use this: contacts need the exact spot.
 */
public final class Coordinates {

    private Coordinates() {
    }

    /** Rounds a latitude or longitude to 3 decimals (0.001 degrees is at most about 111 m). */
    public static Double round(Double degrees) {
        return degrees == null ? null : Math.round(degrees * 1000) / 1000.0;
    }
}
