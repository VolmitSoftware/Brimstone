package com.volmit.brimstone.config;

import java.util.Objects;

public record DetonatorSettings(boolean enabled, int range, boolean crafting, int cooldownTicks) {
    public DetonatorSettings {
        if (range < 8 || range > 256) {
            throw new IllegalArgumentException("detonator.range must be between 8 and 256");
        }
        if (cooldownTicks < 0 || cooldownTicks > 1200) {
            throw new IllegalArgumentException("detonator.cooldownTicks must be between 0 and 1200");
        }
    }

    public static DetonatorSettings from(BrimstoneConfig.Detonator source) {
        Objects.requireNonNull(source, "detonator");
        return new DetonatorSettings(source.enabled, source.range, source.crafting, source.cooldownTicks);
    }
}
