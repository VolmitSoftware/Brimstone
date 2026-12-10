package com.volmit.brimstone.gameplay;

import art.arcane.volmlib.util.io.AtomicFileIO;
import art.arcane.volmlib.util.scheduling.FoliaScheduler;
import com.volmit.brimstone.config.RuntimeConfig;
import com.volmit.brimstone.integration.BlockLogger;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.logging.Level;

public final class RegenerationService implements Listener {
    private static final long BLOCKED_RETRY_MILLIS = 2000;
    private static final Comparator<Entry> ORDER = Comparator.comparingLong(Entry::due).thenComparingInt(Entry::y);
    private final JavaPlugin plugin;
    private final Supplier<RuntimeConfig> configuration;
    private final Supplier<BlockLogger> logger;
    private final File file;
    private final Map<ChunkKey, ChunkQueue> pending = new ConcurrentHashMap<>();
    private final AtomicInteger total = new AtomicInteger();
    private volatile boolean running;

    public RegenerationService(JavaPlugin plugin, Supplier<RuntimeConfig> configuration, Supplier<BlockLogger> logger) {
        this.plugin = plugin;
        this.configuration = configuration;
        this.logger = logger;
        file = new File(plugin.getDataFolder(), "regeneration.tsv");
    }

    public void register() {
        running = true;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        loadSaved();
    }

    public int pendingCount() {
        return total.get();
    }

    public void record(World world, List<Block> blocks, String user) {
        if (!running || blocks.isEmpty()) {
            return;
        }
        int delayTicks = configuration.get().regeneration().delayTicks();
        long due = System.currentTimeMillis() + delayTicks * 50L;
        Map<ChunkKey, List<Entry>> grouped = new HashMap<>();
        for (Block block : blocks) {
            if (block.getType().isAir()) {
                continue;
            }
            ChunkKey key = new ChunkKey(world.getUID(), block.getX() >> 4, block.getZ() >> 4);
            grouped.computeIfAbsent(key, ignored -> new ArrayList<>())
                    .add(new Entry(block.getX(), block.getY(), block.getZ(), block.getBlockData().getAsString(), due, user));
        }
        grouped.forEach((key, entries) -> enqueue(key, entries, delayTicks));
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        ChunkKey key = new ChunkKey(event.getWorld().getUID(), event.getChunk().getX(), event.getChunk().getZ());
        ChunkQueue queue = pending.get(key);
        if (queue != null) {
            schedule(key, queue, 1);
        }
    }

    public void shutdown() {
        running = false;
        HandlerList.unregisterAll(this);
        if (pending.isEmpty()) {
            return;
        }
        if (!FoliaScheduler.isFolia(plugin)) {
            for (Map.Entry<ChunkKey, ChunkQueue> entry : List.copyOf(pending.entrySet())) {
                World world = plugin.getServer().getWorld(entry.getKey().world());
                if (world == null) {
                    continue;
                }
                ChunkQueue queue = entry.getValue();
                synchronized (queue) {
                    for (Entry block : queue.entries) {
                        restore(world, block);
                        total.decrementAndGet();
                    }
                    queue.entries.clear();
                }
            }
            pending.values().removeIf(queue -> queue.entries.isEmpty());
        }
        save();
        pending.clear();
        total.set(0);
    }

    private void enqueue(ChunkKey key, List<Entry> entries, long delay) {
        ChunkQueue queue = pending.computeIfAbsent(key, ignored -> new ChunkQueue());
        synchronized (queue) {
            queue.entries.addAll(entries);
            queue.entries.sort(ORDER);
        }
        total.addAndGet(entries.size());
        schedule(key, queue, delay);
    }

    private void schedule(ChunkKey key, ChunkQueue queue, long delay) {
        World world = plugin.getServer().getWorld(key.world());
        if (world == null || !running) {
            return;
        }
        synchronized (queue) {
            if (queue.scheduled) {
                return;
            }
            queue.scheduled = true;
        }
        if (!FoliaScheduler.runRegion(plugin, world, key.x(), key.z(), () -> run(world, key, queue), Math.max(1, delay))) {
            synchronized (queue) {
                queue.scheduled = false;
            }
        }
    }

    private void run(World world, ChunkKey key, ChunkQueue queue) {
        synchronized (queue) {
            queue.scheduled = false;
        }
        if (!running || !world.isChunkLoaded(key.x(), key.z())) {
            return;
        }
        long now = System.currentTimeMillis();
        int budget = configuration.get().regeneration().blocksPerTick();
        long next = Long.MAX_VALUE;
        List<Entry> due = new ArrayList<>();
        synchronized (queue) {
            for (Entry entry : queue.entries) {
                if (entry.due() > now) {
                    next = Math.min(next, entry.due());
                } else if (due.size() < budget) {
                    due.add(entry);
                }
            }
            queue.entries.removeAll(due);
        }
        List<Entry> blocked = new ArrayList<>();
        for (Entry entry : due) {
            if (occupied(world, entry)) {
                blocked.add(new Entry(entry.x(), entry.y(), entry.z(), entry.data(), now + BLOCKED_RETRY_MILLIS, entry.user()));
            } else {
                restore(world, entry);
                total.decrementAndGet();
            }
        }
        boolean remaining;
        synchronized (queue) {
            queue.entries.addAll(blocked);
            queue.entries.sort(ORDER);
            remaining = !queue.entries.isEmpty();
            if (!remaining) {
                pending.remove(key, queue);
            }
        }
        if (!remaining) {
            return;
        }
        long wait;
        if (due.size() >= budget) {
            wait = 1;
        } else {
            long nextDue = blocked.isEmpty() ? next : Math.min(next, now + BLOCKED_RETRY_MILLIS);
            wait = Math.max(1, (nextDue - now + 49) / 50);
        }
        schedule(key, queue, wait);
    }

    private boolean occupied(World world, Entry entry) {
        BoundingBox box = new BoundingBox(entry.x(), entry.y(), entry.z(), entry.x() + 1, entry.y() + 1, entry.z() + 1);
        return !world.getNearbyEntities(box, entity -> entity instanceof LivingEntity && entity.isValid()).isEmpty();
    }

    private void restore(World world, Entry entry) {
        try {
            Block block = world.getBlockAt(entry.x(), entry.y(), entry.z());
            Material type = block.getType();
            if (!block.isEmpty() && !block.isLiquid() && type != Material.FIRE && type != Material.SOUL_FIRE) {
                return;
            }
            BlockData data = plugin.getServer().createBlockData(entry.data());
            block.setBlockData(data, false);
            logger.get().placed(entry.user(), new Location(world, entry.x(), entry.y(), entry.z()), data);
        } catch (RuntimeException exception) {
            plugin.getLogger().log(Level.SEVERE, "Could not restore a regenerating block at " + entry.x() + ", " + entry.y()
                    + ", " + entry.z() + " in " + world.getName(), exception);
        }
    }

    private void save() {
        StringBuilder content = new StringBuilder();
        int count = 0;
        for (Map.Entry<ChunkKey, ChunkQueue> entry : pending.entrySet()) {
            synchronized (entry.getValue()) {
                for (Entry block : entry.getValue().entries) {
                    content.append(entry.getKey().world()).append('\t').append(block.x()).append('\t').append(block.y())
                            .append('\t').append(block.z()).append('\t').append(block.due()).append('\t')
                            .append(block.user().replace('\t', ' ')).append('\t').append(block.data()).append('\n');
                    count++;
                }
            }
        }
        try {
            if (count == 0) {
                Files.deleteIfExists(file.toPath());
                return;
            }
            Files.createDirectories(file.toPath().getParent());
            AtomicFileIO.writeString(file.toPath(), content.toString());
            plugin.getLogger().info("Saved " + count + " regenerating blocks; they come back when Brimstone starts again.");
        } catch (IOException exception) {
            plugin.getLogger().log(Level.SEVERE, "Could not save " + count + " regenerating blocks", exception);
        }
    }

    private void loadSaved() {
        if (!file.isFile()) {
            return;
        }
        List<String> lines;
        try {
            lines = Files.readAllLines(file.toPath());
            Files.delete(file.toPath());
        } catch (IOException exception) {
            plugin.getLogger().log(Level.SEVERE, "Could not read saved regenerating blocks from " + file, exception);
            return;
        }
        Map<ChunkKey, List<Entry>> grouped = new HashMap<>();
        int rejected = 0;
        for (String line : lines) {
            if (line.isBlank()) {
                continue;
            }
            String[] parts = line.split("\t", 7);
            try {
                UUID world = UUID.fromString(parts[0]);
                int x = Integer.parseInt(parts[1]);
                int y = Integer.parseInt(parts[2]);
                int z = Integer.parseInt(parts[3]);
                grouped.computeIfAbsent(new ChunkKey(world, x >> 4, z >> 4), ignored -> new ArrayList<>())
                        .add(new Entry(x, y, z, parts[6], Long.parseLong(parts[4]), parts[5]));
            } catch (RuntimeException exception) {
                rejected++;
            }
        }
        if (rejected > 0) {
            plugin.getLogger().warning("Skipped " + rejected + " unreadable lines in " + file.getName());
        }
        grouped.forEach((key, entries) -> enqueue(key, entries, 1));
        plugin.getLogger().info("Restoring " + total.get() + " saved regenerating blocks as their chunks load.");
    }

    private record ChunkKey(UUID world, int x, int z) {
    }

    private record Entry(int x, int y, int z, String data, long due, String user) {
    }

    private static final class ChunkQueue {
        private final List<Entry> entries = new ArrayList<>();
        private boolean scheduled;
    }
}
