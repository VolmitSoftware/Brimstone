package com.volmit.brimstone.integration;

import com.volmit.brimstone.protection.LaunchContext;
import com.volmit.brimstone.protection.ProtectionKind;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;

import java.util.List;

public interface ProtectionHook {
    ProtectionHook UNAVAILABLE = new ProtectionHook() {
        @Override
        public LaunchContext capture(Player player, boolean worldBypass) {
            return new LaunchContext(player.getUniqueId(), player.getName(), List.of(), player.getWorld().getUID(),
                    worldBypass, false);
        }

        @Override
        public boolean allows(Location location, LaunchContext context, ProtectionKind kind) {
            return false;
        }

        @Override
        public boolean uniform(World world, BoundingBox bounds, LaunchContext context) {
            return true;
        }
    };

    LaunchContext capture(Player player, boolean worldBypass);

    boolean allows(Location location, LaunchContext context, ProtectionKind kind);

    boolean uniform(World world, BoundingBox bounds, LaunchContext context);
}
