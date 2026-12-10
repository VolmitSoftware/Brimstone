package com.volmit.brimstone.api;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.Objects;
import java.util.UUID;

public final class BrimstoneDetonateEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Entity entity;
    private final UUID owner;
    private final String launcherId;
    private final String effect;
    private final float radius;
    private boolean cancelled;

    public BrimstoneDetonateEvent(Entity entity, UUID owner, String launcherId, String effect, float radius) {
        this.entity = Objects.requireNonNull(entity, "entity");
        this.owner = owner;
        this.launcherId = Objects.requireNonNull(launcherId, "launcherId");
        this.effect = Objects.requireNonNull(effect, "effect");
        this.radius = radius;
    }

    public Entity getEntity() {
        return entity;
    }

    public Location getLocation() {
        return entity.getLocation();
    }

    public UUID getOwner() {
        return owner;
    }

    public String getLauncherId() {
        return launcherId;
    }

    public String getEffect() {
        return effect;
    }

    public float getRadius() {
        return radius;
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
