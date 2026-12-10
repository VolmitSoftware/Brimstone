package com.volmit.brimstone.integration.placeholder;

import art.arcane.volmlib.util.bukkit.papi.PlaceholderRegistration;
import com.volmit.brimstone.integration.PlaceholderSource;

import java.util.logging.Logger;

public final class BrimstonePlaceholderInstaller {
    private BrimstonePlaceholderInstaller() {
    }

    public static boolean install(PlaceholderRegistration registration, PlaceholderSource source, String version, Logger logger) {
        return registration.register(() -> new BrimstonePlaceholderExpansion(source, version, logger));
    }
}
