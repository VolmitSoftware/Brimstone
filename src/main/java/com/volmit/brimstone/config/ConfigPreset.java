package com.volmit.brimstone.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public enum ConfigPreset {
    SURVIVAL("survival", settings(
            setting("gameplay", "cooldownTicks", new JsonPrimitive(60)),
            setting("gameplay", "fuelCount", new JsonPrimitive(2)),
            setting("gameplay", "spectatorLaunching", new JsonPrimitive(false)),
            setting("limits", "tntPerPlayer", new JsonPrimitive(4)),
            setting("limits", "secondaryPerPlayer", new JsonPrimitive(8)))),
    LOW_PARTICLES("low-particles", settings(
            setting("effects", "trailIntervalTicks", new JsonPrimitive(4)),
            setting("effects", "trailParticles", new JsonPrimitive(1)),
            setting("effects", "burstParticles", new JsonPrimitive(20)),
            setting("effects", "particlesPerTick", new JsonPrimitive(512)))),
    CELEBRATION("celebration", settings(
            setting("gameplay", "cooldownTicks", new JsonPrimitive(10)),
            setting("effects", "trailParticles", new JsonPrimitive(8)),
            setting("effects", "burstParticles", new JsonPrimitive(160)),
            setting("effects", "particlesPerTick", new JsonPrimitive(8192)),
            setting("sounds", "volume", new JsonPrimitive(1.5))));

    private final String id;
    private final Map<List<String>, JsonElement> changes;

    ConfigPreset(String id, Map<List<String>, JsonElement> changes) {
        this.id = id;
        this.changes = changes;
    }

    public String id() {
        return id;
    }

    public Map<List<String>, JsonElement> changes() {
        return changes;
    }

    public static ConfigPreset parse(String value) {
        String requested = value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
        for (ConfigPreset preset : values()) {
            if (preset.id.equals(requested)) {
                return preset;
            }
        }
        return null;
    }

    private static Setting setting(String section, String key, JsonElement value) {
        return new Setting(List.of(section, key), value);
    }

    private static Map<List<String>, JsonElement> settings(Setting... settings) {
        Map<List<String>, JsonElement> result = new LinkedHashMap<>();
        for (Setting setting : settings) {
            result.put(setting.path(), setting.value());
        }
        return Collections.unmodifiableMap(result);
    }

    private record Setting(List<String> path, JsonElement value) {
    }
}
