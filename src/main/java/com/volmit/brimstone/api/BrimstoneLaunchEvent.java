package com.volmit.brimstone.api;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.bukkit.util.Vector;

import java.util.Objects;

public final class BrimstoneLaunchEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player player;
    private final String launcherId;
    private final String effect;
    private final LaunchSource source;
    private final Location location;
    private Vector velocity;
    private boolean cancelled;

    public BrimstoneLaunchEvent(Player player, String launcherId, String effect, LaunchSource source, Location location,
                                Vector velocity) {
        this.player = Objects.requireNonNull(player, "player");
        this.launcherId = Objects.requireNonNull(launcherId, "launcherId");
        this.effect = Objects.requireNonNull(effect, "effect");
        this.source = Objects.requireNonNull(source, "source");
        this.location = Objects.requireNonNull(location, "location").clone();
        this.velocity = Objects.requireNonNull(velocity, "velocity").clone();
    }

    public Player getPlayer() {
        return player;
    }

    public String getLauncherId() {
        return launcherId;
    }

    public String getEffect() {
        return effect;
    }

    public LaunchSource getSource() {
        return source;
    }

    public Location getLocation() {
        return location.clone();
    }

    public Vector getVelocity() {
        return velocity.clone();
    }

    public void setVelocity(Vector velocity) {
        Vector replacement = Objects.requireNonNull(velocity, "velocity");
        if (!Double.isFinite(replacement.getX()) || !Double.isFinite(replacement.getY()) || !Double.isFinite(replacement.getZ())
                || replacement.lengthSquared() > 100) {
            throw new IllegalArgumentException("Launch velocity must be finite and at most 10 blocks per tick");
        }
        this.velocity = replacement.clone();
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
