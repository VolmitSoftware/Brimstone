package com.volmit.brimstone.config;

import org.bukkit.Material;

import java.util.Objects;

public record NukeSettings(int craterRadius, int layerTicks, boolean siren, boolean defusable, Material defuseItem) {
    public NukeSettings {
        Objects.requireNonNull(defuseItem, "nuke.defuseItem");
        if (craterRadius < 0 || craterRadius > 32) {
            throw new IllegalArgumentException("nuke.craterRadius must be between 0 and 32");
        }
        if (layerTicks < 1 || layerTicks > 20) {
            throw new IllegalArgumentException("nuke.layerTicks must be between 1 and 20");
        }
    }

    public static NukeSettings from(BrimstoneConfig.Nuke source) {
        Objects.requireNonNull(source, "nuke");
        Material item = source.defuseItem == null ? null : Material.matchMaterial(source.defuseItem);
        if (item == null || item.isAir() || !item.isItem()) {
            throw new IllegalArgumentException("nuke.defuseItem must be an item material");
        }
        return new NukeSettings(source.craterRadius, source.layerTicks, source.siren, source.defusable, item);
    }
}
