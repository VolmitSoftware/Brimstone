package com.volmit.brimstone.integration.placeholder;

import art.arcane.volmlib.util.bukkit.papi.PlaceholderKeyRegistry;
import art.arcane.volmlib.util.bukkit.papi.PlaceholderValues;
import art.arcane.volmlib.util.bukkit.papi.VolmitPlaceholderExpansion;
import com.volmit.brimstone.integration.PlaceholderSource;

import java.util.Locale;
import java.util.UUID;
import java.util.function.ToIntFunction;
import java.util.logging.Logger;

public final class BrimstonePlaceholderExpansion extends VolmitPlaceholderExpansion {
    private static final String IDENTIFIER = "brimstone";
    private static final String REQUIRED_PLUGIN = "Brimstone";
    private static final String AUTHOR = "Volmit Software";

    public BrimstonePlaceholderExpansion(PlaceholderSource source, String version, Logger logger) {
        super(IDENTIFIER, AUTHOR, version, REQUIRED_PLUGIN, registry(source), logger);
    }

    static PlaceholderKeyRegistry registry(PlaceholderSource source) {
        return PlaceholderKeyRegistry.builder()
                .key(PlaceholderKeyRegistry.AVAILABLE, player -> PlaceholderValues.bool(source.available()))
                .key("player.cooldown", player -> player == null || !source.available() ? PlaceholderValues.UNAVAILABLE
                        : String.format(Locale.ROOT, "%.1f", source.cooldownMillis(player) / 1000.0))
                .key("player.active-tnt", player -> perPlayer(source, player, source::activeTnt))
                .key("player.tnt-limit", player -> source.available() ? PlaceholderValues.count(source.tntLimit()) : PlaceholderValues.UNAVAILABLE)
                .key("player.launches", player -> perPlayer(source, player, source::launches))
                .key("player.launching", player -> player == null || !source.available() ? PlaceholderValues.UNAVAILABLE
                        : PlaceholderValues.bool(source.launching(player)))
                .key("server.active-tnt", player -> server(source, source.activeTnt()))
                .key("server.active-secondary", player -> server(source, source.activeSecondary()))
                .key("server.types", player -> server(source, source.types()))
                .key("server.launches-enabled", player -> source.available() ? PlaceholderValues.bool(source.launchesEnabled())
                        : PlaceholderValues.UNAVAILABLE)
                .key("server.regeneration-pending", player -> server(source, source.regenerationPending()))
                .key("server.placed-launchers", player -> server(source, source.placedLaunchers()))
                .build();
    }

    private static String perPlayer(PlaceholderSource source, UUID player, ToIntFunction<UUID> value) {
        return player == null || !source.available() ? PlaceholderValues.UNAVAILABLE : PlaceholderValues.count(value.applyAsInt(player));
    }

    private static String server(PlaceholderSource source, int value) {
        return source.available() ? PlaceholderValues.count(value) : PlaceholderValues.UNAVAILABLE;
    }
}
