package com.volmit.brimstone.gameplay;

import art.arcane.volmlib.util.scheduling.FoliaScheduler;
import com.volmit.brimstone.api.LaunchSource;
import com.volmit.brimstone.config.RuntimeConfig;
import com.volmit.brimstone.config.TntDefinition;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.block.TileState;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.TNTPrimeEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.logging.Level;

final class PlacedLaunchers implements Listener {
    private static final Vector PLACED_POP = new Vector(0, 0.2, 0);
    private final JavaPlugin plugin;
    private final Supplier<RuntimeConfig> configuration;
    private final TntService service;
    private final NamespacedKey chunkKey;
    private final NamespacedKey ownerKey;
    private final Map<UUID, Map<Long, Placed>> index = new ConcurrentHashMap<>();

    PlacedLaunchers(JavaPlugin plugin, Supplier<RuntimeConfig> configuration, TntService service) {
        this.plugin = plugin;
        this.configuration = configuration;
        this.service = service;
        chunkKey = new NamespacedKey(plugin, "placed-launchers");
        ownerKey = new NamespacedKey(plugin, "dispenser-owner");
    }

    void register() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        for (World world : plugin.getServer().getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                int x = chunk.getX();
                int z = chunk.getZ();
                FoliaScheduler.runRegion(plugin, world, x, z, () -> {
                    if (world.isChunkLoaded(x, z)) {
                        load(world.getChunkAt(x, z));
                    }
                });
            }
        }
    }

    void shutdown() {
        HandlerList.unregisterAll(this);
        index.clear();
    }

    int count() {
        int total = 0;
        for (Map<Long, Placed> world : index.values()) {
            total += world.size();
        }
        return total;
    }

    int detonate(UUID owner, Location center, double range) {
        Map<Long, Placed> world = index.get(center.getWorld().getUID());
        if (world == null) {
            return 0;
        }
        double limit = range * range;
        int count = 0;
        World target = center.getWorld();
        for (Placed placed : List.copyOf(world.values())) {
            if (!placed.owner().equals(owner)) {
                continue;
            }
            double dx = placed.x() + 0.5 - center.getX();
            double dy = placed.y() + 0.5 - center.getY();
            double dz = placed.z() + 0.5 - center.getZ();
            if (dx * dx + dy * dy + dz * dz > limit) {
                continue;
            }
            count++;
            FoliaScheduler.runRegion(plugin, target, placed.x() >> 4, placed.z() >> 4, () -> {
                Block block = target.getBlockAt(placed.x(), placed.y(), placed.z());
                if (block.getType() != Material.TNT || !remove(block)) {
                    return;
                }
                block.setType(Material.AIR, false);
                launch(block, placed);
            });
        }
        return count;
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        load(event.getChunk());
    }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent event) {
        Map<Long, Placed> world = index.get(event.getWorld().getUID());
        if (world == null) {
            return;
        }
        int chunkX = event.getChunk().getX();
        int chunkZ = event.getChunk().getZ();
        world.values().removeIf(placed -> placed.x() >> 4 == chunkX && placed.z() >> 4 == chunkZ);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        String id = service.launcherId(event.getItemInHand());
        if (id == null) {
            if (find(event.getBlockPlaced()) != null) {
                remove(event.getBlockPlaced());
            }
            return;
        }
        Player player = event.getPlayer();
        RuntimeConfig snapshot = configuration.get();
        if (!snapshot.rules().placeableLaunchers() || !snapshot.definitions().containsKey(id)
                || !player.hasPermission("brimstone.place") || !service.permitted(player, "launch", id)) {
            event.setCancelled(true);
            return;
        }
        Block block = event.getBlockPlaced();
        store(block, new Placed(block.getX(), block.getY(), block.getZ(), id, player.getUniqueId()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDispenserPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        if (block.getType() != Material.DISPENSER || !(block.getState() instanceof TileState state)) {
            return;
        }
        state.getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, event.getPlayer().getUniqueId().toString());
        state.update(false, false);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPrime(TNTPrimeEvent event) {
        Block block = event.getBlock();
        Placed placed = find(block);
        if (placed == null) {
            return;
        }
        remove(block);
        if (plugin.getServer().getPlayer(placed.owner()) == null) {
            return;
        }
        event.setCancelled(true);
        block.setType(Material.AIR, false);
        launch(block, placed);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (block.getType() != Material.TNT) {
            return;
        }
        Placed placed = find(block);
        if (placed == null) {
            return;
        }
        remove(block);
        event.setDropItems(false);
        TntDefinition definition = configuration.get().definitions().get(placed.id());
        if (definition != null && event.getPlayer().getGameMode() != GameMode.CREATIVE) {
            block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5), service.createItem(definition, 1));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        if (anyPlaced(event.getBlocks())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        if (anyPlaced(event.getBlocks())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityChange(EntityChangeBlockEvent event) {
        if (event.getBlock().getType() == Material.TNT && find(event.getBlock()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) {
        String id = service.launcherId(event.getItem());
        Block block = event.getBlock();
        if (id == null || block.getType() != Material.DISPENSER) {
            return;
        }
        event.setCancelled(true);
        RuntimeConfig snapshot = configuration.get();
        TntDefinition definition = snapshot.definitions().get(id);
        if (!snapshot.rules().dispenserLaunchers() || definition == null || !(block.getState() instanceof Container container)) {
            return;
        }
        UUID owner = owner(container);
        if (owner == null) {
            return;
        }
        Inventory inventory = container.getInventory();
        ItemStack one = event.getItem().clone();
        one.setAmount(1);
        if (!inventory.removeItem(one).isEmpty()) {
            return;
        }
        BlockFace facing = block.getBlockData() instanceof Directional directional ? directional.getFacing() : BlockFace.UP;
        Location origin = block.getLocation().add(0.5, 0.5, 0.5).add(facing.getDirection().multiply(0.7)).subtract(0, 0.49, 0);
        Vector velocity = facing.getDirection().multiply(definition.velocity()).add(new Vector(0, definition.lift(), 0));
        service.remoteLaunch(owner, id, origin, velocity, LaunchSource.DISPENSER, () -> refund(block, one));
    }

    private void launch(Block block, Placed placed) {
        Location origin = block.getLocation().add(0.5, 0, 0.5);
        TntDefinition definition = configuration.get().definitions().get(placed.id());
        service.remoteLaunch(placed.owner(), placed.id(), origin, PLACED_POP.clone(), LaunchSource.PLACED, () -> {
            if (definition != null) {
                origin.getWorld().dropItemNaturally(origin.clone().add(0, 0.5, 0), service.createItem(definition, 1));
            }
        });
    }

    private void refund(Block block, ItemStack item) {
        if (block.getState() instanceof Container container && container.getInventory().addItem(item).isEmpty()) {
            return;
        }
        block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 1, 0.5), item);
    }

    private UUID owner(BlockState state) {
        String value = state instanceof TileState tile ? tile.getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING) : null;
        if (value == null) {
            return null;
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private boolean anyPlaced(List<Block> blocks) {
        for (Block block : blocks) {
            if (block.getType() == Material.TNT && find(block) != null) {
                return true;
            }
        }
        return false;
    }

    private Placed find(Block block) {
        Map<Long, Placed> world = index.get(block.getWorld().getUID());
        return world == null ? null : world.get(pack(block.getX(), block.getY(), block.getZ()));
    }

    private void store(Block block, Placed placed) {
        index.computeIfAbsent(block.getWorld().getUID(), ignored -> new ConcurrentHashMap<>())
                .put(pack(placed.x(), placed.y(), placed.z()), placed);
        PersistentDataContainer data = block.getChunk().getPersistentDataContainer();
        List<String> entries = new ArrayList<>(data.getOrDefault(chunkKey, PersistentDataType.LIST.strings(), List.of()));
        String prefix = placed.x() + "," + placed.y() + "," + placed.z() + "|";
        entries.removeIf(entry -> entry.startsWith(prefix));
        entries.add(placed.encode());
        data.set(chunkKey, PersistentDataType.LIST.strings(), entries);
    }

    private boolean remove(Block block) {
        Map<Long, Placed> world = index.get(block.getWorld().getUID());
        Placed removed = world == null ? null : world.remove(pack(block.getX(), block.getY(), block.getZ()));
        PersistentDataContainer data = block.getChunk().getPersistentDataContainer();
        List<String> stored = data.get(chunkKey, PersistentDataType.LIST.strings());
        if (stored != null) {
            String prefix = block.getX() + "," + block.getY() + "," + block.getZ() + "|";
            List<String> entries = new ArrayList<>(stored);
            if (entries.removeIf(entry -> entry.startsWith(prefix))) {
                if (entries.isEmpty()) {
                    data.remove(chunkKey);
                } else {
                    data.set(chunkKey, PersistentDataType.LIST.strings(), entries);
                }
            }
        }
        return removed != null;
    }

    private void load(Chunk chunk) {
        List<String> stored = chunk.getPersistentDataContainer().get(chunkKey, PersistentDataType.LIST.strings());
        if (stored == null || stored.isEmpty()) {
            return;
        }
        Map<Long, Placed> world = index.computeIfAbsent(chunk.getWorld().getUID(), ignored -> new ConcurrentHashMap<>());
        List<String> kept = new ArrayList<>(stored.size());
        for (String entry : stored) {
            try {
                Placed placed = Placed.decode(entry);
                if (chunk.getWorld().getBlockAt(placed.x(), placed.y(), placed.z()).getType() != Material.TNT) {
                    continue;
                }
                world.put(pack(placed.x(), placed.y(), placed.z()), placed);
                kept.add(entry);
            } catch (RuntimeException exception) {
                plugin.getLogger().log(Level.WARNING, "Skipped an unreadable placed launcher in chunk " + chunk.getX() + ", "
                        + chunk.getZ() + " of " + chunk.getWorld().getName(), exception);
            }
        }
        if (kept.size() != stored.size()) {
            if (kept.isEmpty()) {
                chunk.getPersistentDataContainer().remove(chunkKey);
            } else {
                chunk.getPersistentDataContainer().set(chunkKey, PersistentDataType.LIST.strings(), kept);
            }
        }
    }

    static long pack(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | (long) y & 0xFFFL;
    }

    record Placed(int x, int y, int z, String id, UUID owner) {
        String encode() {
            return x + "," + y + "," + z + "|" + id + "|" + owner;
        }

        static Placed decode(String value) {
            String[] parts = value.split("\\|", 3);
            String[] position = parts[0].split(",", 3);
            return new Placed(Integer.parseInt(position[0]), Integer.parseInt(position[1]), Integer.parseInt(position[2]),
                    parts[1], UUID.fromString(parts[2]));
        }
    }
}
