package com.volmit.brimstone.config;

import java.util.Objects;

public record RegenerationSettings(int delayTicks, int blocksPerTick) {
    public RegenerationSettings {
        if (delayTicks < 20 || delayTicks > 72000) {
            throw new IllegalArgumentException("regeneration.delayTicks must be between 20 and 72000");
        }
        if (blocksPerTick < 1 || blocksPerTick > 512) {
            throw new IllegalArgumentException("regeneration.blocksPerTick must be between 1 and 512");
        }
    }

    public static RegenerationSettings from(BrimstoneConfig.Regeneration source) {
        Objects.requireNonNull(source, "regeneration");
        return new RegenerationSettings(source.delayTicks, source.blocksPerTick);
    }
}
