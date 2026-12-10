package com.volmit.brimstone.integration;

import art.arcane.volmlib.util.bukkit.papi.PlaceholderRegistration;
import com.volmit.brimstone.integration.placeholder.BrimstonePlaceholderInstaller;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class PlaceholderService implements Listener {
    public static final String PLACEHOLDER_API = "PlaceholderAPI";
    private final JavaPlugin plugin;
    private final PlaceholderSource source;
    private final PlaceholderRegistration registration;

    public PlaceholderService(JavaPlugin plugin, PlaceholderSource source) {
        this.plugin = plugin;
        this.source = source;
        registration = new PlaceholderRegistration(plugin.getLogger());
    }

    public void register() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        attach();
    }

    public void shutdown() {
        HandlerList.unregisterAll(this);
        registration.unregister();
    }

    public boolean registered() {
        return registration.isRegistered();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPluginEnable(PluginEnableEvent event) {
        if (event.getPlugin().getName().equals(PLACEHOLDER_API)) {
            attach();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPluginDisable(PluginDisableEvent event) {
        if (event.getPlugin().getName().equals(PLACEHOLDER_API)) {
            registration.unregister();
        }
    }

    private void attach() {
        if (PlaceholderRegistration.isPlaceholderApiEnabled() && !registration.isRegistered()) {
            BrimstonePlaceholderInstaller.install(registration, source, plugin.getDescription().getVersion(), plugin.getLogger());
        }
    }
}
