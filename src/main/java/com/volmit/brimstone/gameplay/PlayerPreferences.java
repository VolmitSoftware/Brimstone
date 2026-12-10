package com.volmit.brimstone.gameplay;

import art.arcane.volmlib.util.scheduling.FoliaScheduler;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PlayerPreferences implements Listener {
    private final JavaPlugin plugin;
    private final Map<Toggle, NamespacedKey> keys = new EnumMap<>(Toggle.class);
    private final Map<UUID, Set<Toggle>> disabled = new ConcurrentHashMap<>();
    private final Set<UUID> muted = ConcurrentHashMap.newKeySet();

    public PlayerPreferences(JavaPlugin plugin) {
        this.plugin = plugin;
        for (Toggle toggle : Toggle.values()) {
            keys.put(toggle, new NamespacedKey(plugin, "toggle-" + toggle.id()));
        }
    }

    public void register() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            FoliaScheduler.runEntity(plugin, player, () -> load(player));
        }
    }

    public void shutdown() {
        HandlerList.unregisterAll(this);
        disabled.clear();
        muted.clear();
    }

    public boolean enabled(UUID player, Toggle toggle) {
        Set<Toggle> off = disabled.get(player);
        return off == null || !off.contains(toggle);
    }

    public boolean anyMuted() {
        return !muted.isEmpty();
    }

    public boolean muted(UUID player) {
        return muted.contains(player);
    }

    public void set(Player player, Toggle toggle, boolean enabled) {
        PersistentDataContainer data = player.getPersistentDataContainer();
        if (enabled) {
            data.remove(keys.get(toggle));
        } else {
            data.set(keys.get(toggle), PersistentDataType.BYTE, (byte) 0);
        }
        load(player);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        load(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        disabled.remove(id);
        muted.remove(id);
    }

    private void load(Player player) {
        PersistentDataContainer data = player.getPersistentDataContainer();
        Set<Toggle> off = EnumSet.noneOf(Toggle.class);
        for (Toggle toggle : Toggle.values()) {
            if (data.has(keys.get(toggle), PersistentDataType.BYTE)) {
                off.add(toggle);
            }
        }
        UUID id = player.getUniqueId();
        if (off.isEmpty()) {
            disabled.remove(id);
        } else {
            disabled.put(id, off);
        }
        if (off.contains(Toggle.SOUNDS)) {
            muted.add(id);
        } else {
            muted.remove(id);
        }
    }

    public enum Toggle {
        LAUNCHING, NOTICES, SOUNDS;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Toggle parse(String value) {
            for (Toggle toggle : values()) {
                if (toggle.id().equalsIgnoreCase(value)) {
                    return toggle;
                }
            }
            return null;
        }
    }
}
