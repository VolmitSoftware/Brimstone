package com.volmit.brimstone.effect;

import com.volmit.brimstone.config.RuntimeConfig;
import com.volmit.brimstone.config.SoundSettings;
import com.volmit.brimstone.gameplay.PlayerPreferences;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.function.Supplier;

public final class EffectSounds {
    private static final double AUDIBLE_PER_VOLUME = 16;
    private final Supplier<RuntimeConfig> configuration;
    private final PlayerPreferences preferences;

    public EffectSounds(Supplier<RuntimeConfig> configuration, PlayerPreferences preferences) {
        this.configuration = configuration;
        this.preferences = preferences;
    }

    public void play(Location location, Sound sound, SoundSettings.Stage stage, float volume, float pitch) {
        SoundSettings settings = configuration.get().sounds();
        if (!settings.plays(stage)) {
            return;
        }
        float scaled = settings.scaled(volume);
        World world = location.getWorld();
        if (world == null || scaled <= 0) {
            return;
        }
        if (!preferences.anyMuted()) {
            world.playSound(location, sound, SoundCategory.MASTER, scaled, pitch);
            return;
        }
        double range = AUDIBLE_PER_VOLUME * Math.max(1, scaled);
        double limit = range * range;
        for (Player player : world.getPlayers()) {
            if (!preferences.muted(player.getUniqueId()) && player.getLocation().distanceSquared(location) <= limit) {
                player.playSound(location, sound, SoundCategory.MASTER, scaled, pitch);
            }
        }
    }
}
