package com.volmit.brimstone.config;

import org.bukkit.Material;
import java.util.List;

public record TntDefinition(String id, String effect, String name, List<String> lore, double velocity,
                            double lift, float radius, boolean fire, int fuseTicks, Material craftingMaterial,
                            int craftingCount, Material fuelMaterial, int fuelCount, boolean breakBlocks,
                            boolean damageEntities, boolean regenerate) {
    public static final List<String> EFFECTS = List.of("notch", "creeper", "firework", "love", "dj", "rainbow", "water",
            "impact", "cluster", "bouncy", "frost", "smoke", "mining", "airstrike", "napalm", "lightning", "blackhole",
            "shockwave", "ender", "nuke");
    public static final String DETONATOR = "detonator";

    public TntDefinition {
        lore = List.copyOf(lore);
    }

    public boolean burns() {
        return fire && breakBlocks && !regenerate;
    }
}
