package com.volmit.brimstone.integration;

import com.volmit.brimstone.integration.coreprotect.CoreProtectLogger;
import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

public final class BlockLogService implements Listener, BlockLogger {
    public static final String CORE_PROTECT = "CoreProtect";
    private static final String CORE_PROTECT_CLASS = "net.coreprotect.CoreProtect";
    private final JavaPlugin plugin;
    private final AtomicBoolean failureLogged = new AtomicBoolean();
    private volatile BlockLogger delegate = BlockLogger.UNAVAILABLE;
    private volatile String version = "none";

    public BlockLogService(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void register() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        attach();
    }

    public void shutdown() {
        HandlerList.unregisterAll(this);
        delegate = BlockLogger.UNAVAILABLE;
    }

    public boolean available() {
        return delegate != BlockLogger.UNAVAILABLE;
    }

    @Override
    public boolean active() {
        return available();
    }

    public String version() {
        return version;
    }

    @EventHandler
    public void onPluginEnable(PluginEnableEvent event) {
        if (event.getPlugin().getName().equals(CORE_PROTECT)) {
            attach();
        }
    }

    @EventHandler
    public void onPluginDisable(PluginDisableEvent event) {
        if (event.getPlugin().getName().equals(CORE_PROTECT)) {
            delegate = BlockLogger.UNAVAILABLE;
            version = "none";
        }
    }

    @Override
    public void removed(String user, Location location, BlockData data) {
        BlockLogger current = delegate;
        try {
            current.removed(user, location, data);
        } catch (RuntimeException | LinkageError exception) {
            failed(exception);
        }
    }

    @Override
    public void placed(String user, Location location, BlockData data) {
        BlockLogger current = delegate;
        try {
            current.placed(user, location, data);
        } catch (RuntimeException | LinkageError exception) {
            failed(exception);
        }
    }

    private void attach() {
        Plugin host = plugin.getServer().getPluginManager().getPlugin(CORE_PROTECT);
        if (host == null || !host.isEnabled() || !classPresent()) {
            return;
        }
        try {
            CoreProtectLogger logger = CoreProtectLogger.attach(host);
            if (logger == null) {
                plugin.getLogger().warning("CoreProtect is installed but its API is disabled or older than version 9; Brimstone explosions are not logged with player names.");
                return;
            }
            delegate = logger;
            failureLogged.set(false);
            version = host.getDescription().getVersion();
            plugin.getLogger().info("CoreProtect " + version + " logging enabled.");
        } catch (RuntimeException | LinkageError exception) {
            plugin.getLogger().log(Level.SEVERE, "CoreProtect logging could not initialize", exception);
        }
    }

    private boolean classPresent() {
        try {
            Class.forName(CORE_PROTECT_CLASS, false, plugin.getClass().getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError exception) {
            return false;
        }
    }

    private void failed(Throwable exception) {
        delegate = BlockLogger.UNAVAILABLE;
        if (failureLogged.compareAndSet(false, true)) {
            plugin.getLogger().log(Level.SEVERE, "CoreProtect logging failed and is now off until CoreProtect reloads", exception);
        }
    }
}
