package com.volmit.brimstone.gameplay;

import art.arcane.volmlib.util.localization.MessageArgs;
import com.volmit.brimstone.config.RuntimeConfig;
import com.volmit.brimstone.integration.BlockLogger;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

final class RecordingFeedback implements LaunchFeedback {
    final List<String> denials = new ArrayList<>();
    final List<String> notices = new ArrayList<>();

    static TntService service(JavaPlugin plugin, Supplier<RuntimeConfig> configuration, LaunchFeedback feedback) {
        return new TntService(plugin, configuration, feedback, new PlayerPreferences(plugin),
                new RegenerationService(plugin, configuration, () -> BlockLogger.UNAVAILABLE), () -> BlockLogger.UNAVAILABLE);
    }

    @Override
    public void deny(Player player, String key, MessageArgs arguments) {
        denials.add(key);
    }

    @Override
    public void notice(Player player, String key, MessageArgs arguments) {
        notices.add(key);
    }

    @Override
    public String text(String key) {
        return key;
    }
}
