package com.volmit.brimstone.integration;

import org.bukkit.Location;
import org.bukkit.block.data.BlockData;

public interface BlockLogger {
    BlockLogger UNAVAILABLE = new BlockLogger() {
        @Override
        public void removed(String user, Location location, BlockData data) {
        }

        @Override
        public void placed(String user, Location location, BlockData data) {
        }

        @Override
        public boolean active() {
            return false;
        }
    };

    default boolean active() {
        return true;
    }

    void removed(String user, Location location, BlockData data);

    void placed(String user, Location location, BlockData data);
}
