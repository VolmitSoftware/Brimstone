package com.volmit.brimstone.integration.coreprotect;

import com.volmit.brimstone.integration.BlockLogger;
import net.coreprotect.CoreProtect;
import net.coreprotect.CoreProtectAPI;
import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.plugin.Plugin;

public final class CoreProtectLogger implements BlockLogger {
    private static final int MINIMUM_API = 9;
    private final CoreProtectAPI api;

    private CoreProtectLogger(CoreProtectAPI api) {
        this.api = api;
    }

    public static CoreProtectLogger attach(Plugin host) {
        if (!(host instanceof CoreProtect coreProtect)) {
            return null;
        }
        CoreProtectAPI api = coreProtect.getAPI();
        if (api == null || !api.isEnabled() || api.APIVersion() < MINIMUM_API) {
            return null;
        }
        return new CoreProtectLogger(api);
    }

    @Override
    public void removed(String user, Location location, BlockData data) {
        api.logRemoval(user, location, data.getMaterial(), data);
    }

    @Override
    public void placed(String user, Location location, BlockData data) {
        api.logPlacement(user, location, data.getMaterial(), data);
    }
}
