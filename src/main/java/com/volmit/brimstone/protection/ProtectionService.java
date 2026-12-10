package com.volmit.brimstone.protection;

import art.arcane.volmlib.util.event.ProtectionProbe;
import art.arcane.volmlib.util.scheduling.FoliaScheduler;
import com.volmit.brimstone.integration.ProtectionHook;
import com.volmit.brimstone.integration.worldguard.WorldGuardProtection;
import com.volmit.brimstone.config.AccessPolicy;
import com.volmit.brimstone.config.RuntimeConfig;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Ambient;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.EventException;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.entity.FireworkExplodeEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.logging.Level;

public final class ProtectionService implements Listener {
    public static final String WORLD_GUARD = "WorldGuard";
    private static final String WORLD_GUARD_CLASS = "com.sk89q.worldguard.WorldGuard";

    private final JavaPlugin plugin;
    private final Supplier<RuntimeConfig> configuration;
    private final NamespacedKey ownerKey;
    private final NamespacedKey nameKey;
    private final NamespacedKey groupsKey;
    private final NamespacedKey worldKey;
    private final NamespacedKey bypassKey;
    private final NamespacedKey regionBypassKey;
    private final NamespacedKey kindKey;
    private final Set<String> loggedFailures = ConcurrentHashMap.newKeySet();
    private volatile ProtectionHook worldGuard = ProtectionHook.UNAVAILABLE;
    private volatile HookState worldGuardState = HookState.ABSENT;

    public ProtectionService(JavaPlugin plugin, Supplier<RuntimeConfig> configuration) {
        this.plugin = plugin;
        this.configuration = configuration;
        ownerKey = new NamespacedKey(plugin, "owner");
        nameKey = new NamespacedKey(plugin, "owner-name");
        groupsKey = new NamespacedKey(plugin, "owner-groups");
        worldKey = new NamespacedKey(plugin, "launch-world");
        bypassKey = new NamespacedKey(plugin, "world-bypass");
        regionBypassKey = new NamespacedKey(plugin, "region-bypass");
        kindKey = new NamespacedKey(plugin, "protection-kind");
        attachWorldGuard();
    }

    public HookState worldGuardState() {
        return worldGuardState;
    }

    public String worldGuardVersion() {
        Plugin host = plugin.getServer().getPluginManager().getPlugin(WORLD_GUARD);
        return host == null ? "none" : host.getDescription().getVersion();
    }

    @EventHandler
    public void onPluginEnable(PluginEnableEvent event) {
        if (event.getPlugin().getName().equals(WORLD_GUARD)) {
            attachWorldGuard();
        }
    }

    @EventHandler
    public void onPluginDisable(PluginDisableEvent event) {
        if (event.getPlugin().getName().equals(WORLD_GUARD)) {
            worldGuard = ProtectionHook.UNAVAILABLE;
            worldGuardState = HookState.ABSENT;
        }
    }

    private void attachWorldGuard() {
        if (!plugin.getServer().getPluginManager().isPluginEnabled(WORLD_GUARD) || !classPresent(WORLD_GUARD_CLASS)) {
            worldGuard = ProtectionHook.UNAVAILABLE;
            worldGuardState = HookState.ABSENT;
            return;
        }
        try {
            worldGuard = new WorldGuardProtection();
            worldGuardState = HookState.READY;
            plugin.getLogger().info("WorldGuard " + worldGuardVersion() + " protection enabled.");
        } catch (RuntimeException | LinkageError exception) {
            worldGuard = ProtectionHook.UNAVAILABLE;
            worldGuardState = HookState.DEGRADED;
            failure("WorldGuard integration could not initialize; protected actions will be denied", exception);
        }
    }

    private boolean classPresent(String name) {
        try {
            Class.forName(name, false, plugin.getClass().getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError exception) {
            return false;
        }
    }

    private void degrade(String message, Throwable exception) {
        worldGuardState = HookState.DEGRADED;
        failure(message, exception);
    }

    public LaunchContext capture(Player player) {
        boolean bypass = player.hasPermission("brimstone.bypass.access");
        if (configuration.get().access().worldGuard() != AccessPolicy.WorldGuardMode.DISABLED
                && worldGuardState == HookState.READY) {
            try {
                return worldGuard.capture(player, bypass);
            } catch (RuntimeException | LinkageError exception) {
                degrade("WorldGuard could not capture launcher permissions", exception);
                return null;
            }
        }
        return ProtectionHook.UNAVAILABLE.capture(player, bypass);
    }

    public boolean allows(Location location, LaunchContext context, ProtectionKind kind) {
        if (context == null || kind == null || location == null || location.getWorld() == null) {
            return false;
        }
        AccessPolicy policy = configuration.get().access();
        if (!context.worldBypass() && !policy.allowedWorld(location.getWorld().getName())) {
            return false;
        }
        return worldGuardAllows(location, context, kind, policy) && pluginsAllow(location, context, policy);
    }

    boolean worldGuardAllows(Location location, LaunchContext context, ProtectionKind kind, AccessPolicy policy) {
        if (policy.worldGuard() == AccessPolicy.WorldGuardMode.DISABLED) {
            return true;
        }
        HookState state = worldGuardState;
        if (state == HookState.ABSENT) {
            return policy.worldGuard() == AccessPolicy.WorldGuardMode.AUTO;
        }
        if (state != HookState.READY) {
            return false;
        }
        try {
            return worldGuard.allows(location, context, kind);
        } catch (RuntimeException | LinkageError exception) {
            degrade("WorldGuard protection query failed; denying TNT effects", exception);
            return false;
        }
    }

    private boolean pluginsAllow(Location location, LaunchContext context, AccessPolicy policy) {
        if (!policy.protectionPlugins()) {
            return true;
        }
        Probe probe = probe(context);
        return probe != null && probe.allows(location.getBlock());
    }

    private Probe probe(LaunchContext context) {
        Player player = plugin.getServer().getPlayer(context.owner());
        if (player == null) {
            return null;
        }
        Set<Plugin> skipped = new HashSet<>();
        skipped.add(plugin);
        Plugin host = plugin.getServer().getPluginManager().getPlugin(WORLD_GUARD);
        if (host != null) {
            skipped.add(host);
        }
        return new Probe(player, Set.copyOf(skipped));
    }

    public List<Block> permitted(World world, List<Block> blocks, LaunchContext context, ProtectionKind kind) {
        if (context == null || blocks.isEmpty()) {
            return List.of();
        }
        AccessPolicy policy = configuration.get().access();
        List<Block> allowed = new ArrayList<>(blocks.size());
        boolean uniform = uniform(world, blocks, context);
        if (uniform && !context.worldBypass() && !policy.allowedWorld(world.getName())) {
            return List.of();
        }
        if (uniform && !worldGuardAllows(blocks.getFirst().getLocation(), context, kind, policy)) {
            return List.of();
        }
        Probe probe = policy.protectionPlugins() ? probe(context) : null;
        if (policy.protectionPlugins() && probe == null) {
            return List.of();
        }
        for (Block block : blocks) {
            Location location = block.getLocation();
            if (!uniform && (!context.worldBypass() && !policy.allowedWorld(world.getName())
                    || !worldGuardAllows(location, context, kind, policy))) {
                continue;
            }
            if (probe == null || probe.allows(block)) {
                allowed.add(block);
            }
        }
        return allowed;
    }

    private final class Probe {
        private final Player player;
        private final Set<Plugin> skipped;

        private Probe(Player player, Set<Plugin> skipped) {
            this.player = player;
            this.skipped = skipped;
        }

        private boolean allows(Block block) {
            try {
                return ProtectionProbe.breakAllowed(player, block, skipped);
            } catch (EventException | RuntimeException | LinkageError exception) {
                failure("A protection plugin failed during a block break check; denying TNT effects", exception);
                return false;
            }
        }
    }

    public void tag(Entity entity, LaunchContext context, ProtectionKind kind) {
        PersistentDataContainer data = entity.getPersistentDataContainer();
        data.set(ownerKey, PersistentDataType.STRING, context.owner().toString());
        data.set(nameKey, PersistentDataType.STRING, context.name());
        data.set(groupsKey, PersistentDataType.LIST.strings(), context.groups());
        data.set(worldKey, PersistentDataType.STRING, context.worldId().toString());
        data.set(bypassKey, PersistentDataType.BYTE, (byte) (context.worldBypass() ? 1 : 0));
        data.set(regionBypassKey, PersistentDataType.BYTE, (byte) (context.regionBypass() ? 1 : 0));
        data.set(kindKey, PersistentDataType.STRING, kind.name());
    }

    public LaunchContext context(Entity entity) {
        PersistentDataContainer data = entity.getPersistentDataContainer();
        String owner = data.get(ownerKey, PersistentDataType.STRING);
        String name = data.get(nameKey, PersistentDataType.STRING);
        String world = data.get(worldKey, PersistentDataType.STRING);
        List<String> groups = data.get(groupsKey, PersistentDataType.LIST.strings());
        if (owner == null || name == null || world == null || groups == null) {
            return null;
        }
        try {
            return new LaunchContext(UUID.fromString(owner), name, groups, UUID.fromString(world),
                    data.getOrDefault(bypassKey, PersistentDataType.BYTE, (byte) 0) == 1,
                    data.getOrDefault(regionBypassKey, PersistentDataType.BYTE, (byte) 0) == 1);
        } catch (IllegalArgumentException exception) {
            failure("Invalid TNT ownership data", exception);
            return null;
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPrime(ExplosionPrimeEvent event) {
        Entity entity = event.getEntity();
        if (owned(entity) && !allows(entity.getLocation(), context(entity), kind(entity))) {
            event.setCancelled(true);
            FoliaScheduler.runEntity(plugin, entity, entity::remove);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        Entity entity = event.getEntity();
        if (!owned(entity)) {
            return;
        }
        LaunchContext context = context(entity);
        ProtectionKind kind = kind(entity);
        if (!allows(event.getLocation(), context, kind)) {
            event.setCancelled(true);
            return;
        }
        List<Block> blocks = event.blockList();
        if (blocks.isEmpty()) {
            return;
        }
        List<Block> allowed = permitted(event.getLocation().getWorld(), blocks, context, kind);
        if (allowed.size() != blocks.size()) {
            Set<Block> kept = new HashSet<>(allowed);
            blocks.removeIf(block -> !kept.contains(block));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFirework(FireworkExplodeEvent event) {
        Entity entity = event.getEntity();
        if (owned(entity) && !allows(entity.getLocation(), context(entity), ProtectionKind.FIREWORK)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        Entity source = event.getDamager();
        if (!owned(source)) {
            return;
        }
        LaunchContext context = context(source);
        Entity victim = event.getEntity();
        Location target = victim.getLocation();
        ProtectionKind damage = context == null ? null : damage(victim, context);
        if (!allows(source.getLocation(), context, kind(source)) || !allows(target, context, kind(source))
                || damage != null && !allows(target, context, damage)) {
            event.setCancelled(true);
        }
    }

    public boolean affects(Entity victim, LaunchContext context) {
        if (context == null) {
            return false;
        }
        Location target = victim.getLocation();
        ProtectionKind damage = damage(victim, context);
        return allows(target, context, ProtectionKind.TNT) && (damage == null || allows(target, context, damage));
    }

    private static ProtectionKind damage(Entity victim, LaunchContext context) {
        if (victim instanceof Player) {
            return context.owner().equals(victim.getUniqueId()) ? null : ProtectionKind.PLAYER_DAMAGE;
        }
        if (victim instanceof Vehicle && !(victim instanceof LivingEntity)) {
            return ProtectionKind.VEHICLE_DAMAGE;
        }
        if (victim instanceof LivingEntity && !(victim instanceof Enemy) && !(victim instanceof Ambient)) {
            return ProtectionKind.ANIMAL_DAMAGE;
        }
        return null;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        Entity source = event.getIgnitingEntity();
        if (source != null && owned(source)
                && (!allows(event.getBlock().getLocation(), context(source), kind(source))
                || !allows(event.getBlock().getLocation(), context(source), ProtectionKind.FIRE))) {
            event.setCancelled(true);
        }
    }

    boolean uniform(World world, List<Block> blocks, LaunchContext context) {
        if (configuration.get().access().worldGuard() == AccessPolicy.WorldGuardMode.DISABLED
                || worldGuardState != HookState.READY) {
            return true;
        }
        try {
            return worldGuard.uniform(world, bounds(blocks), context);
        } catch (RuntimeException | LinkageError exception) {
            failure("WorldGuard region lookup failed; checking exploded blocks individually", exception);
            return false;
        }
    }

    private boolean owned(Entity entity) {
        return entity.getPersistentDataContainer().has(kindKey, PersistentDataType.STRING);
    }

    private ProtectionKind kind(Entity entity) {
        String kind = entity.getPersistentDataContainer().get(kindKey, PersistentDataType.STRING);
        try {
            return kind == null ? null : ProtectionKind.valueOf(kind);
        } catch (IllegalArgumentException exception) {
            failure("Invalid TNT effect kind", exception);
            return null;
        }
    }

    private static BoundingBox bounds(List<Block> blocks) {
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (Block block : blocks) {
            minX = Math.min(minX, block.getX());
            minY = Math.min(minY, block.getY());
            minZ = Math.min(minZ, block.getZ());
            maxX = Math.max(maxX, block.getX());
            maxY = Math.max(maxY, block.getY());
            maxZ = Math.max(maxZ, block.getZ());
        }
        return new BoundingBox(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private void failure(String message, Throwable exception) {
        if (loggedFailures.add(message)) {
            plugin.getLogger().log(Level.SEVERE, message, exception);
        }
    }

    public enum HookState {
        READY, ABSENT, DEGRADED
    }
}
