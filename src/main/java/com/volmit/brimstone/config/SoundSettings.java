package com.volmit.brimstone.config;

import java.util.Objects;

public record SoundSettings(boolean enabled, double volume, boolean launch, boolean flight, boolean detonation) {
    public SoundSettings {
        if (!Double.isFinite(volume) || volume < 0 || volume > 2) {
            throw new IllegalArgumentException("sounds.volume must be between 0 and 2");
        }
    }

    public static SoundSettings from(BrimstoneConfig.Sounds source) {
        Objects.requireNonNull(source, "sounds");
        return new SoundSettings(source.enabled, source.volume, source.launch, source.flight, source.detonation);
    }

    public float scaled(float base) {
        return (float) (base * volume);
    }

    public boolean plays(Stage stage) {
        if (!enabled || volume <= 0) {
            return false;
        }
        return switch (stage) {
            case LAUNCH -> launch;
            case FLIGHT -> flight;
            case DETONATION -> detonation;
        };
    }

    public enum Stage {
        LAUNCH, FLIGHT, DETONATION
    }
}
