package com.volmit.brimstone.effect;

import art.arcane.volmlib.util.scheduling.FoliaScheduler;
import com.volmit.brimstone.config.NukeSettings;
import com.volmit.brimstone.config.SoundSettings;
import com.volmit.brimstone.gameplay.ExplosiveTags;
import com.volmit.brimstone.gameplay.ManagedEffects;
import com.volmit.brimstone.protection.LaunchContext;
import com.volmit.brimstone.protection.ProtectionKind;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class NukeCrater {
    private static final int BLOCKS_PER_STEP = 2048;
    private static final float UNBREAKABLE = 1200;
    private static final int CLOUD_PULSES = 12;
    private final TntEffects effects;

    NukeCrater(TntEffects effects) {
        this.effects = effects;
    }

    void detonate(Location center, float radius, ExplosiveTags.Flags flags, LaunchContext context, long generation) {
        World world = center.getWorld();
        effects.sounds().play(center, Sound.ENTITY_GENERIC_EXPLODE, SoundSettings.Stage.DETONATION, 8, 0.5f);
        effects.sounds().play(center, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, SoundSettings.Stage.DETONATION, 8, 0.6f);
        effects.emit(center, Particle.EXPLOSION_EMITTER, effects.particles(3), radius * 0.4, 1);
        ManagedEffects.Job cloud = effects.managed().job(context.owner(), world.getUID(), generation);
        mushroom(center.clone(), radius, cloud, 0);
        NukeSettings settings = effects.configuration().get().nuke();
        int inner = (int) Math.floor(radius * 0.8);
        if (!flags.breakBlocks() || settings.craterRadius() <= inner) {
            return;
        }
        List<int[]> offsets = shell(inner, settings.craterRadius());
        ManagedEffects.Job job = effects.managed().job(context.owner(), world.getUID(), generation);
        step(center.getBlock().getLocation(), offsets, 0, flags, context, job, settings.layerTicks());
    }

    static List<int[]> shell(int inner, int outer) {
        List<int[]> offsets = new ArrayList<>();
        int innerSquared = inner * inner;
        int outerSquared = outer * outer;
        for (int x = -outer; x <= outer; x++) {
            for (int y = -outer; y <= outer; y++) {
                for (int z = -outer; z <= outer; z++) {
                    int distance = x * x + y * y + z * z;
                    if (distance > innerSquared && distance <= outerSquared) {
                        offsets.add(new int[]{x, y, z, distance});
                    }
                }
            }
        }
        offsets.sort(Comparator.comparingInt(offset -> offset[3]));
        return offsets;
    }

    private void step(Location origin, List<int[]> offsets, int start, ExplosiveTags.Flags flags, LaunchContext context,
                      ManagedEffects.Job job, int layerTicks) {
        if (!job.live()) {
            job.finish();
            return;
        }
        World world = origin.getWorld();
        int end = Math.min(offsets.size(), start + BLOCKS_PER_STEP);
        Map<Long, List<int[]>> chunks = new LinkedHashMap<>();
        for (int index = start; index < end; index++) {
            int[] offset = offsets.get(index);
            int x = origin.getBlockX() + offset[0];
            int y = origin.getBlockY() + offset[1];
            int z = origin.getBlockZ() + offset[2];
            if (y < world.getMinHeight() || y >= world.getMaxHeight()) {
                continue;
            }
            long key = ((long) (x >> 4) << 32) | ((z >> 4) & 0xffffffffL);
            chunks.computeIfAbsent(key, ignored -> new ArrayList<>()).add(new int[]{x, y, z});
        }
        for (List<int[]> positions : chunks.values()) {
            int[] first = positions.getFirst();
            FoliaScheduler.runRegion(effects.plugin(), world, first[0] >> 4, first[2] >> 4,
                    () -> dig(world, positions, flags, context, job));
        }
        if (end >= offsets.size()) {
            job.finish();
            return;
        }
        if (!FoliaScheduler.runRegion(effects.plugin(), origin, () -> step(origin, offsets, end, flags, context, job, layerTicks), layerTicks)) {
            job.finish();
        }
    }

    private void dig(World world, List<int[]> positions, ExplosiveTags.Flags flags, LaunchContext context, ManagedEffects.Job job) {
        int[] first = positions.getFirst();
        if (!effects.managed().live(job.generation()) || !world.isChunkLoaded(first[0] >> 4, first[2] >> 4)) {
            return;
        }
        List<Block> candidates = new ArrayList<>();
        for (int[] position : positions) {
            Block block = world.getBlockAt(position[0], position[1], position[2]);
            Material type = block.getType();
            if (block.isEmpty() || block.isLiquid() || type.getBlastResistance() >= UNBREAKABLE) {
                continue;
            }
            if (flags.regenerate() && (type == Material.TNT || block.getState() instanceof TileState)) {
                continue;
            }
            candidates.add(block);
        }
        if (candidates.isEmpty()) {
            return;
        }
        List<Block> allowed = effects.protection().permitted(world, candidates, context, ProtectionKind.TNT);
        if (flags.regenerate()) {
            effects.regeneration().record(world, allowed, context.name());
        }
        for (Block block : allowed) {
            BlockData data = block.getBlockData();
            effects.blockLogger().removed(context.name(), block.getLocation(), data);
            if (block.getState() instanceof TileState) {
                block.breakNaturally();
            } else {
                block.setType(Material.AIR, false);
            }
        }
        if (!allowed.isEmpty()) {
            Block sample = allowed.get(allowed.size() / 2);
            effects.emit(sample.getLocation().add(0.5, 0.5, 0.5), Particle.EXPLOSION, effects.particles(1), 0.5, 0.5);
        }
    }

    private void mushroom(Location center, float radius, ManagedEffects.Job job, int pulse) {
        if (!job.live() || pulse >= CLOUD_PULSES) {
            job.finish();
            return;
        }
        double height = 2 + pulse * 1.5;
        effects.emit(center.clone().add(0, height, 0), Particle.CAMPFIRE_SIGNAL_SMOKE, effects.particles(6), 0.8, 0.6);
        if (pulse >= CLOUD_PULSES / 2) {
            double spread = Math.max(2, radius * 0.6) + pulse * 0.3;
            effects.emit(center.clone().add(0, height, 0), Particle.CAMPFIRE_SIGNAL_SMOKE, effects.particles(10), spread, 0.8);
        }
        effects.emit(center, Particle.LARGE_SMOKE, effects.particles(6), radius * 0.5, 0.4);
        if (!FoliaScheduler.runRegion(effects.plugin(), center, () -> mushroom(center, radius, job, pulse + 1), 4)) {
            job.finish();
        }
    }
}
