package com.volmit.brimstone.gameplay;

import com.volmit.brimstone.integration.BlockLogger;
import com.volmit.brimstone.protection.LaunchContext;
import com.volmit.brimstone.protection.ProtectionService;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.hanging.HangingBreakEvent;

import java.util.List;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Supplier;

final class ExplosionRules implements Listener {
    private static final long GUARD_NANOS = 250_000_000L;
    private final ExplosiveTags tags;
    private final ProtectionService protection;
    private final RegenerationService regeneration;
    private final Supplier<BlockLogger> blockLogger;
    private final Queue<Guard> guards = new ConcurrentLinkedQueue<>();

    ExplosionRules(ExplosiveTags tags, ProtectionService protection, RegenerationService regeneration, Supplier<BlockLogger> blockLogger) {
        this.tags = tags;
        this.protection = protection;
        this.regeneration = regeneration;
        this.blockLogger = blockLogger;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPrime(ExplosionPrimeEvent event) {
        ExplosiveTags.Flags flags = tags.flagged(event.getEntity());
        if (flags == null || flags.breakBlocks() && !flags.regenerate()) {
            return;
        }
        long now = System.nanoTime();
        guards.removeIf(guard -> now - guard.created() > GUARD_NANOS);
        Location location = event.getEntity().getLocation();
        double reach = event.getRadius() * 2 + 1;
        guards.add(new Guard(location.getWorld().getUID(), location.getX(), location.getY(), location.getZ(), reach * reach, now));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        Entity entity = event.getEntity();
        ExplosiveTags.Flags flags = tags.flagged(entity);
        if (flags == null) {
            return;
        }
        if (!flags.breakBlocks()) {
            event.blockList().clear();
            return;
        }
        if (flags.regenerate()) {
            event.blockList().removeIf(block -> block.getType() == Material.TNT || block.getState() instanceof TileState);
            event.setYield(0);
            return;
        }
        if (entity instanceof TNTPrimed) {
            ExplosiveTags.Profile profile = tags.read(entity);
            if (profile != null && profile.effect().equals("mining")) {
                event.setYield(1);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void afterExplode(EntityExplodeEvent event) {
        List<Block> blocks = event.blockList();
        if (blocks.isEmpty()) {
            return;
        }
        Entity entity = event.getEntity();
        ExplosiveTags.Flags flags = tags.flagged(entity);
        BlockLogger logger = blockLogger.get();
        if (flags == null || !flags.regenerate() && !logger.active()) {
            return;
        }
        LaunchContext context = protection.context(entity);
        if (context == null) {
            return;
        }
        World world = event.getLocation().getWorld();
        if (flags.regenerate()) {
            regeneration.record(world, blocks, context.name());
        }
        if (logger.active()) {
            for (Block block : blocks) {
                if (!block.getType().isAir()) {
                    logger.removed(context.name(), block.getLocation(), block.getBlockData());
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        ExplosiveTags.Flags flags = tags.flagged(event.getDamager());
        if (flags == null) {
            return;
        }
        if (!flags.damageEntities() || event.getEntity() instanceof Hanging && (!flags.breakBlocks() || flags.regenerate())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakEvent event) {
        if (event.getCause() != HangingBreakEvent.RemoveCause.EXPLOSION || guards.isEmpty()) {
            return;
        }
        Location location = event.getEntity().getLocation();
        UUID world = location.getWorld().getUID();
        long now = System.nanoTime();
        for (Guard guard : guards) {
            if (now - guard.created() <= GUARD_NANOS && guard.world().equals(world) && guard.covers(location)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    private record Guard(UUID world, double x, double y, double z, double reachSquared, long created) {
        boolean covers(Location location) {
            double dx = location.getX() - x;
            double dy = location.getY() - y;
            double dz = location.getZ() - z;
            return dx * dx + dy * dy + dz * dz <= reachSquared;
        }
    }
}
