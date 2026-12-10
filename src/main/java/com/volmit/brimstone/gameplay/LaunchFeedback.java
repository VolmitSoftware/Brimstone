package com.volmit.brimstone.gameplay;

import art.arcane.volmlib.util.localization.MessageArgs;
import org.bukkit.entity.Player;

public interface LaunchFeedback {
    void deny(Player player, String key, MessageArgs arguments);

    void notice(Player player, String key, MessageArgs arguments);

    String text(String key);

    default void deny(Player player, String key) {
        deny(player, key, MessageArgs.empty());
    }
}
