package com.volmit.brimstone.gameplay;

import art.arcane.volmlib.util.localization.MessageArgs;
import art.arcane.volmlib.util.scheduling.FoliaScheduler;
import com.volmit.brimstone.api.BrimstoneDetonateEvent;
import com.volmit.brimstone.api.BrimstoneLaunchEvent;
import com.volmit.brimstone.api.LaunchSource;
import com.volmit.brimstone.config.NukeSettings;
import com.volmit.brimstone.config.RuntimeConfig;
import com.volmit.brimstone.config.TntDefinition;
import com.volmit.brimstone.diagnostics.EffectDiagnostics;
import com.volmit.brimstone.diagnostics.EffectDiagnostics.LaunchRejection;
import com.volmit.brimstone.effect.EffectSounds;
import com.volmit.brimstone.effect.TntEffects;
import com.volmit.brimstone.integration.BlockLogger;
import com.volmit.brimstone.protection.LaunchContext;
import com.volmit.brimstone.protection.ProtectionKind;
import com.volmit.brimstone.protection.ProtectionService;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.logging.Level;

public final class TntService implements Listener {
    public static final String DETONATOR = TntDefinition.DETONATOR;
    private static final double LAUNCH_REACH = 0.6;
    private static final double TNT_HALF_HEIGHT = 0.49;
    private static final long NANOS_PER_TICK = 50_000_000L;
    private final JavaPlugin plugin;
    private final Supplier<RuntimeConfig> configuration;
    private final LaunchFeedback feedback;
    private final PlayerPreferences preferences;
    private final NamespacedKey itemKey;
    private final NamespacedKey detonatorKey;
    private final ExplosiveTags tags;
    private final TntEffects effects;
    private final ProtectionService protection;
    private final ManagedEffects managed;
    private final EffectDiagnostics diagnostics;
    private final ExplosionRules explosionRules;
    private final PlacedLaunchers placed;
    private final Map<UUID, Long> cooldowns = new ConcurrentHashMap<>();
    private final Map<UUID, Long> detonatorCooldowns = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> launches = new ConcurrentHashMap<>();
    private final List<NamespacedKey> recipes = new ArrayList<>();
    private final List<Permission> permissions = new ArrayList<>();
    private Map<String, RecipeSignature> installedRecipes = Map.of();
    private boolean recipeInstallationComplete = true;
    private volatile boolean running;
    private volatile boolean ready;
    private volatile int registeredRecipeCount;

    public TntService(JavaPlugin plugin, Supplier<RuntimeConfig> configuration, LaunchFeedback feedback,
                      PlayerPreferences preferences, RegenerationService regeneration, Supplier<BlockLogger> blockLogger) {
        this.plugin = plugin;
        this.configuration = configuration;
        this.feedback = feedback;
        this.preferences = preferences;
        itemKey = new NamespacedKey(plugin, "tnt-id");
        detonatorKey = new NamespacedKey(plugin, DETONATOR);
        tags = new ExplosiveTags(plugin);
        protection = new ProtectionService(plugin, configuration);
        managed = new ManagedEffects(plugin, configuration);
        diagnostics = managed.budget().diagnostics();
        EffectSounds sounds = new EffectSounds(configuration, preferences);
        effects = new TntEffects(plugin, configuration, protection, managed, tags, sounds, regeneration, blockLogger);
        explosionRules = new ExplosionRules(tags, protection, regeneration, blockLogger);
        placed = new PlacedLaunchers(plugin, configuration, this);
    }

    public void register() {
        running = true;
        plugin.getServer().getPluginManager().registerEvents(protection, plugin);
        managed.register();
        plugin.getServer().getPluginManager().registerEvents(explosionRules, plugin);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        placed.register();
        updateRecipes();
    }

    public void updateRecipes() {
        ready = false;
        FoliaScheduler.runGlobal(plugin, this::installRecipes);
    }

    public boolean ready() {
        return ready;
    }

    public int registeredRecipeCount() {
        return registeredRecipeCount;
    }

    public ItemStack createItem(String id, int amount) {
        if (amount < 1 || amount > 64) {
            throw new IllegalArgumentException("Amount outside 1..64");
        }
        if (id.equalsIgnoreCase(DETONATOR)) {
            return createDetonator(amount);
        }
        TntDefinition definition = definition(id);
        if (definition == null) {
            throw new IllegalArgumentException("Unknown TNT " + id);
        }
        return createItem(definition, amount);
    }

    public boolean give(Player player, String id, int amount) {
        boolean detonator = id.equalsIgnoreCase(DETONATOR);
        TntDefinition definition = detonator ? null : definition(id);
        if (!detonator && definition == null || amount < 1 || amount > 2304) {
            return false;
        }
        int remaining = amount;
        while (remaining > 0) {
            int count = Math.min(remaining, 64);
            ItemStack stack = detonator ? createDetonator(count) : createItem(definition, count);
            Map<Integer, ItemStack> excess = player.getInventory().addItem(stack);
            for (ItemStack item : excess.values()) {
                player.getWorld().dropItem(player.getLocation(), item);
            }
            remaining -= count;
        }
        return true;
    }

    public int clear(ManagedEffects.Scope scope) {
        return scope.everything() ? managed.clear() : managed.clear(scope);
    }

    public int count(ManagedEffects.Scope scope) {
        return managed.count(scope);
    }

    public ProtectionService protection() {
        return protection;
    }

    public PlayerPreferences preferences() {
        return preferences;
    }

    public int activeCount() {
        return managed.budget().count(EntityBudget.Kind.TNT);
    }

    public int activeCount(UUID owner) {
        return managed.budget().count(EntityBudget.Kind.TNT, owner);
    }

    public int secondaryCount() {
        return managed.budget().count(EntityBudget.Kind.SECONDARY);
    }

    public int placedCount() {
        return placed.count();
    }

    public int sessionLaunches(UUID player) {
        return launches.getOrDefault(player, 0);
    }

    public long cooldownRemainingMillis(UUID player) {
        Long previous = cooldowns.get(player);
        if (previous == null) {
            return 0;
        }
        return Math.max(0, configuration.get().cooldownTicks() * NANOS_PER_TICK - (System.nanoTime() - previous)) / 1_000_000L;
    }

    public long cooldownRemainingMillis(Player player) {
        return cooldownRemainingNanos(player, configuration.get(), System.nanoTime()) / 1_000_000L;
    }

    public String launcherIdInHand(Player player) {
        return launcherId(player.getInventory().getItemInMainHand());
    }

    public EffectDiagnostics.Snapshot diagnostics() {
        return diagnostics.snapshot();
    }

    public Verdict check(Player player, String id) {
        RuntimeConfig snapshot = configuration.get();
        TntDefinition definition = snapshot.definitions().get(id.toLowerCase(Locale.ROOT));
        if (definition == null) {
            return Verdict.denied(LaunchRejection.UNKNOWN_TYPE, "check.unknown", MessageArgs.builder().untrusted("id", id).build());
        }
        Verdict verdict = gate(player, definition, snapshot, System.nanoTime());
        if (verdict != null) {
            return verdict;
        }
        LaunchContext context = protection.capture(player);
        if (!protection.allows(player.getLocation().add(0, 1, 0), context, ProtectionKind.TNT)) {
            return Verdict.denied(LaunchRejection.PROTECTION, "access.denied.protection", MessageArgs.empty());
        }
        int fuel = fuelRequired(player, definition);
        if (fuel > 0 && !hasFuel(player, definition.fuelMaterial(), fuel)) {
            return fuelDenied(definition, fuel);
        }
        EntityBudget.Denial denial = managed.budget().preview(player.getUniqueId(), player.getWorld().getUID(),
                EntityBudget.Kind.TNT, snapshot.limits(), player.hasPermission("brimstone.bypass.limits"));
        if (denial != null) {
            return limitDenied(denial);
        }
        return Verdict.allowed(MessageArgs.builder().untrusted("id", definition.id()).build());
    }

    public void shutdown() {
        running = false;
        ready = false;
        HandlerList.unregisterAll(this);
        HandlerList.unregisterAll(protection);
        HandlerList.unregisterAll(explosionRules);
        placed.shutdown();
        managed.shutdown();
        HandlerList.unregisterAll(managed);
        cooldowns.clear();
        detonatorCooldowns.clear();
        launches.clear();
        for (NamespacedKey recipe : recipes) {
            plugin.getServer().removeRecipe(recipe);
        }
        recipes.clear();
        registeredRecipeCount = 0;
        installedRecipes = Map.of();
        for (Permission permission : permissions) {
            plugin.getServer().getPluginManager().removePermission(permission);
        }
        permissions.clear();
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        if (!running || event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Action action = event.getAction();
        if (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK) {
            if (isDetonator(event.getPlayer().getInventory().getItemInMainHand())) {
                event.setCancelled(true);
                detonate(event.getPlayer());
            }
            return;
        }
        if (action != Action.LEFT_CLICK_AIR) {
            return;
        }
        Player player = event.getPlayer();
        ItemStack held = player.getInventory().getItemInMainHand();
        String id = launcherId(held);
        if (id == null) {
            return;
        }
        diagnostics.launchAttempt();
        if (event.useItemInHand() == Event.Result.DENY) {
            diagnostics.launchRejected(LaunchRejection.INTERACTION_DENIED);
            return;
        }
        RuntimeConfig snapshot = configuration.get();
        TntDefinition definition = snapshot.definitions().get(id);
        if (definition == null) {
            diagnostics.launchRejected(LaunchRejection.UNKNOWN_TYPE);
            return;
        }
        event.setCancelled(true);
        long now = System.nanoTime();
        Verdict gate = gate(player, definition, snapshot, now);
        if (gate != null) {
            reject(player, gate);
            return;
        }
        LaunchContext context = protection.capture(player);
        if (!protection.allows(player.getLocation().add(0, 1, 0), context, ProtectionKind.TNT)) {
            reject(player, Verdict.denied(LaunchRejection.PROTECTION, "access.denied.protection", MessageArgs.empty()));
            return;
        }
        ItemStack[] original = snapshot(player.getInventory().getStorageContents());
        int fuelCount = fuelRequired(player, definition);
        ItemStack[] charged = FuelTransaction.consume(original, player.getInventory().getHeldItemSlot(), definition.fuelMaterial(), fuelCount);
        if (charged == null) {
            reject(player, fuelDenied(definition, fuelCount));
            return;
        }
        EntityBudget.Admission admission = managed.budget().reserve(player.getUniqueId(), player.getWorld().getUID(),
                EntityBudget.Kind.TNT, snapshot.limits(), managed.budget().generation(), player.hasPermission("brimstone.bypass.limits"));
        if (admission.ticket() == null) {
            reject(player, limitDenied(admission.denial()));
            return;
        }
        EntityBudget.Ticket ticket = admission.ticket();
        Location origin = launchPoint(player);
        Vector velocity = player.getLocation().getDirection().multiply(definition.velocity()).add(new Vector(0, definition.lift(), 0));
        BrimstoneLaunchEvent launch = new BrimstoneLaunchEvent(player, definition.id(), definition.effect(), LaunchSource.HAND, origin, velocity);
        plugin.getServer().getPluginManager().callEvent(launch);
        if (launch.isCancelled()) {
            diagnostics.launchRejected(LaunchRejection.CANCELLED);
            managed.budget().release(ticket);
            return;
        }
        TNTPrimed entity = spawn(origin, launch.getVelocity(), player, definition, context, ticket, player.getLocation().getYaw());
        if (entity == null) {
            return;
        }
        boolean current = managed.current(ticket);
        if (!current || !Arrays.equals(original, player.getInventory().getStorageContents())) {
            diagnostics.launchRejected(current ? LaunchRejection.INVENTORY_CHANGED : LaunchRejection.STOPPED);
            entity.remove();
            managed.budget().release(ticket);
            return;
        }
        Runnable trail = effects.trail(entity, definition.effect());
        if (!track(entity, ticket, definition, player.getUniqueId(), trail)) {
            return;
        }
        player.getInventory().setStorageContents(charged);
        cooldowns.put(player.getUniqueId(), now);
        succeeded(player.getUniqueId());
        effects.launch(entity, definition.effect(), trail);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDefuse(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof TNTPrimed entity) || event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        NukeSettings nuke = configuration.get().nuke();
        ExplosiveTags.Profile profile = tags.read(entity);
        Player player = event.getPlayer();
        if (profile == null || !profile.effect().equals("nuke") || !nuke.defusable()
                || player.getInventory().getItemInMainHand().getType() != nuke.defuseItem() || !managed.tracked(entity)) {
            return;
        }
        event.setCancelled(true);
        managed.discard(entity);
        player.playSound(entity.getLocation(), Sound.BLOCK_TRIPWIRE_DETACH, SoundCategory.MASTER, 1, 0.6f);
        feedback.notice(player, "launch.defused", MessageArgs.empty());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        if (event.getRecipe() == null || !(event.getView().getPlayer() instanceof Player player)) {
            return;
        }
        ItemStack result = event.getRecipe().getResult();
        RuntimeConfig snapshot = configuration.get();
        if (isDetonator(result)) {
            if (!detonatorCraftable(player, snapshot)) {
                event.getInventory().setResult(null);
            }
            return;
        }
        String id = launcherId(result);
        if (id == null) {
            return;
        }
        TntDefinition definition = snapshot.definitions().get(id);
        if (definition == null || definition.craftingCount() <= 0 || !snapshot.craftingEnabled()
                || !permitted(player, "craft", definition.id()) || !worldAllowed(player, snapshot)) {
            event.getInventory().setResult(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        ItemStack result = event.getRecipe().getResult();
        boolean detonator = isDetonator(result);
        String id = detonator ? null : launcherId(result);
        if (!detonator && id == null) {
            return;
        }
        if (!(event.getWhoClicked() instanceof Player player)) {
            event.setCancelled(true);
            return;
        }
        RuntimeConfig snapshot = configuration.get();
        if (detonator) {
            if (!detonatorCraftable(player, snapshot)) {
                event.setCancelled(true);
                feedback.deny(player, "craft.denied.no_permission");
            }
            return;
        }
        TntDefinition definition = snapshot.definitions().get(id);
        if (definition == null || definition.craftingCount() <= 0 || !snapshot.craftingEnabled() || !permitted(player, "craft", definition.id())) {
            event.setCancelled(true);
            feedback.deny(player, "craft.denied.no_permission");
        } else if (!worldAllowed(player, snapshot)) {
            event.setCancelled(true);
            feedback.deny(player, "craft.denied.world");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onAutomatedCraft(CrafterCraftEvent event) {
        ItemStack result = event.getRecipe().getResult();
        if (launcherId(result) != null || isDetonator(result)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPrime(ExplosionPrimeEvent event) {
        if (!(event.getEntity() instanceof TNTPrimed entity)) {
            return;
        }
        ExplosiveTags.Profile profile = tags.read(entity);
        if (profile == null) {
            return;
        }
        event.setRadius(profile.blastRadius());
        event.setFire(profile.blastFire());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDetonate(ExplosionPrimeEvent event) {
        if (!(event.getEntity() instanceof TNTPrimed entity)) {
            return;
        }
        ExplosiveTags.Profile profile = tags.read(entity);
        LaunchContext context = profile == null ? null : protection.context(entity);
        if (context == null) {
            return;
        }
        BrimstoneDetonateEvent detonate = new BrimstoneDetonateEvent(entity, context.owner(), profile.id(), profile.effect(),
                profile.radius());
        plugin.getServer().getPluginManager().callEvent(detonate);
        if (detonate.isCancelled()) {
            event.setCancelled(true);
            managed.discard(entity);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onExplosion(EntityExplodeEvent event) {
        if (!(event.getEntity() instanceof TNTPrimed entity)) {
            return;
        }
        ExplosiveTags.Profile profile = tags.read(entity);
        if (profile == null) {
            return;
        }
        long generation = managed.generation(entity);
        LaunchContext context = protection.context(entity);
        if (generation >= 0 && context != null) {
            effects.explode(event.getLocation(), profile, context, generation, entity.getLocation().getDirection());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID player = event.getPlayer().getUniqueId();
        launches.remove(player);
        long now = System.nanoTime();
        long cooldown = configuration.get().cooldownTicks() * NANOS_PER_TICK;
        cooldowns.values().removeIf(previous -> now - previous >= cooldown);
        long detonatorCooldown = configuration.get().detonator().cooldownTicks() * NANOS_PER_TICK;
        detonatorCooldowns.values().removeIf(previous -> now - previous >= detonatorCooldown);
    }

    void remoteLaunch(UUID ownerId, String id, Location origin, Vector velocity, LaunchSource source, Runnable refund) {
        diagnostics.launchAttempt();
        Player owner = plugin.getServer().getPlayer(ownerId);
        TntDefinition definition = configuration.get().definitions().get(id);
        if (owner == null || definition == null) {
            diagnostics.launchRejected(owner == null ? LaunchRejection.OWNER_OFFLINE : LaunchRejection.UNKNOWN_TYPE);
            refund.run();
            return;
        }
        Runnable regionRefund = () -> FoliaScheduler.runRegion(plugin, origin, refund);
        boolean scheduled = FoliaScheduler.runEntity(plugin, owner, () -> remoteAdmit(owner, definition, origin, velocity, source,
                regionRefund), 0L, () -> {
            diagnostics.launchRejected(LaunchRejection.OWNER_OFFLINE);
            regionRefund.run();
        });
        if (!scheduled) {
            diagnostics.launchRejected(LaunchRejection.OWNER_OFFLINE);
            refund.run();
        }
    }

    private void remoteAdmit(Player owner, TntDefinition definition, Location origin, Vector velocity, LaunchSource source,
                             Runnable refund) {
        RuntimeConfig snapshot = configuration.get();
        LaunchRejection rejection = null;
        if (!running || !owner.isOnline()) {
            rejection = LaunchRejection.OWNER_OFFLINE;
        } else if (!snapshot.enabled()) {
            rejection = LaunchRejection.DISABLED;
        } else if (!preferences.enabled(owner.getUniqueId(), PlayerPreferences.Toggle.LAUNCHING)) {
            rejection = LaunchRejection.TOGGLED;
        } else if (!permitted(owner, "launch", definition.id())) {
            rejection = LaunchRejection.PERMISSION;
        } else if (!owner.hasPermission("brimstone.bypass.access") && !snapshot.access().allowedWorld(origin.getWorld().getName())) {
            rejection = LaunchRejection.WORLD;
        }
        if (rejection != null) {
            diagnostics.launchRejected(rejection);
            refund.run();
            return;
        }
        LaunchContext context = protection.capture(owner);
        if (!protection.allows(origin, context, ProtectionKind.TNT)) {
            diagnostics.launchRejected(LaunchRejection.PROTECTION);
            refund.run();
            return;
        }
        EntityBudget.Admission admission = managed.budget().reserve(owner.getUniqueId(), origin.getWorld().getUID(),
                EntityBudget.Kind.TNT, snapshot.limits(), managed.budget().generation(), owner.hasPermission("brimstone.bypass.limits"));
        if (admission.ticket() == null) {
            diagnostics.launchRejected(limitRejection(admission.denial()));
            refund.run();
            return;
        }
        EntityBudget.Ticket ticket = admission.ticket();
        if (!FoliaScheduler.runRegion(plugin, origin, () -> remoteSpawn(owner, definition, context, ticket, origin, velocity, source, refund))) {
            diagnostics.launchRejected(LaunchRejection.STOPPED);
            managed.budget().release(ticket);
        }
    }

    private void remoteSpawn(Player owner, TntDefinition definition, LaunchContext context, EntityBudget.Ticket ticket,
                             Location origin, Vector velocity, LaunchSource source, Runnable refund) {
        if (!managed.current(ticket)) {
            diagnostics.launchRejected(LaunchRejection.STOPPED);
            managed.budget().release(ticket);
            refund.run();
            return;
        }
        BrimstoneLaunchEvent launch = new BrimstoneLaunchEvent(owner, definition.id(), definition.effect(), source, origin, velocity);
        plugin.getServer().getPluginManager().callEvent(launch);
        if (launch.isCancelled()) {
            diagnostics.launchRejected(LaunchRejection.CANCELLED);
            managed.budget().release(ticket);
            refund.run();
            return;
        }
        Player igniter = FoliaScheduler.isOwnedByCurrentRegion(owner) ? owner : null;
        float yaw = (float) Math.toDegrees(Math.atan2(-velocity.getX(), velocity.getZ()));
        TNTPrimed entity = spawn(origin, launch.getVelocity(), igniter, definition, context, ticket, yaw);
        if (entity == null) {
            refund.run();
            return;
        }
        Runnable trail = effects.trail(entity, definition.effect());
        if (track(entity, ticket, definition, owner.getUniqueId(), trail)) {
            succeeded(owner.getUniqueId());
            effects.launch(entity, definition.effect(), trail);
        }
    }

    String launcherId(ItemStack item) {
        if (item == null || item.getType() != Material.TNT || !item.hasItemMeta()) {
            return null;
        }
        String id = item.getItemMeta().getPersistentDataContainer().get(itemKey, PersistentDataType.STRING);
        return id == null ? null : id.toLowerCase(Locale.ROOT);
    }

    boolean isDetonator(ItemStack item) {
        return item != null && item.getType() == Material.TRIPWIRE_HOOK && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(detonatorKey, PersistentDataType.BYTE);
    }

    ItemStack createItem(TntDefinition definition, int amount) {
        ItemStack item = new ItemStack(Material.TNT, amount);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', definition.name()));
        meta.setLore(definition.lore().stream().map(line -> ChatColor.translateAlternateColorCodes('&', line)).toList());
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, definition.id());
        item.setItemMeta(meta);
        return item;
    }

    boolean permitted(Player player, String action, String id) {
        return player.hasPermission("brimstone." + action)
                && (player.hasPermission("brimstone.bypass.access") || player.hasPermission("brimstone." + action + "." + id));
    }

    private ItemStack createDetonator(int amount) {
        ItemStack item = new ItemStack(Material.TRIPWIRE_HOOK, amount);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(feedback.text("item.detonator.name"));
        meta.setLore(List.of(feedback.text("item.detonator.lore")));
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(detonatorKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    private void detonate(Player player) {
        RuntimeConfig snapshot = configuration.get();
        if (!snapshot.detonator().enabled()) {
            feedback.deny(player, "detonator.denied.disabled");
            return;
        }
        if (!player.hasPermission("brimstone.detonate")) {
            feedback.deny(player, "launch.denied.no_permission");
            return;
        }
        long now = System.nanoTime();
        Long previous = detonatorCooldowns.get(player.getUniqueId());
        long cooldown = snapshot.detonator().cooldownTicks() * NANOS_PER_TICK;
        if (previous != null && now - previous < cooldown) {
            return;
        }
        detonatorCooldowns.put(player.getUniqueId(), now);
        Location center = player.getLocation();
        double range = snapshot.detonator().range();
        double limit = range * range;
        int count = 0;
        for (Entity entity : managed.owned(player.getUniqueId(), EntityBudget.Kind.TNT)) {
            Location location = entity.getLocation();
            if (location.getWorld() != center.getWorld() || location.distanceSquared(center) > limit) {
                continue;
            }
            count++;
            FoliaScheduler.runEntity(plugin, entity, () -> {
                if (entity.isValid() && entity instanceof TNTPrimed tnt && tnt.getFuseTicks() > 1) {
                    tnt.setFuseTicks(1);
                }
            });
        }
        count += placed.detonate(player.getUniqueId(), center, range);
        player.playSound(center, Sound.BLOCK_LEVER_CLICK, SoundCategory.MASTER, 1, count > 0 ? 1.4f : 0.6f);
        if (count == 0) {
            feedback.deny(player, "detonator.none");
        } else {
            feedback.notice(player, "detonator.fired", MessageArgs.builder().trusted("count", count).build());
        }
    }

    private boolean detonatorCraftable(Player player, RuntimeConfig snapshot) {
        return snapshot.craftingEnabled() && snapshot.detonator().enabled() && snapshot.detonator().crafting()
                && player.hasPermission("brimstone.craft") && player.hasPermission("brimstone.detonate") && worldAllowed(player, snapshot);
    }

    private TNTPrimed spawn(Location origin, Vector velocity, Player source, TntDefinition definition, LaunchContext context,
                            EntityBudget.Ticket ticket, float yaw) {
        TNTPrimed entity;
        try {
            entity = origin.getWorld().spawn(origin, TNTPrimed.class, tnt -> {
                if (source != null) {
                    tnt.setSource(source);
                }
                tnt.setRotation(yaw, 0);
                tnt.setFuseTicks(definition.fuseTicks());
                tnt.setVelocity(velocity);
                tags.write(tnt, definition.id(), definition.effect(), definition.radius(), definition.fire(),
                        ExplosiveTags.Flags.of(definition));
                protection.tag(tnt, context, ProtectionKind.TNT);
                managed.prepare(tnt, ticket);
            });
        } catch (RuntimeException exception) {
            diagnostics.launchRejected(LaunchRejection.SPAWN_FAILED);
            managed.budget().release(ticket);
            plugin.getLogger().log(Level.SEVERE, "Could not launch TNT " + definition.id(), exception);
            return null;
        }
        if (!entity.isValid()) {
            diagnostics.launchRejected(LaunchRejection.INVALID_ENTITY);
            managed.budget().release(ticket);
            return null;
        }
        return entity;
    }

    private boolean track(TNTPrimed entity, EntityBudget.Ticket ticket, TntDefinition definition, UUID owner, Runnable trail) {
        String effect = definition.effect();
        ManagedEffects.Presentation presentation = new ManagedEffects.Presentation(trail,
                elapsed -> effects.sound(entity, effect, elapsed), effects.soundInterval(effect),
                effects.motion(entity, effect, owner), effects.label(entity));
        if (!managed.track(entity, ticket, presentation)) {
            diagnostics.launchRejected(LaunchRejection.TRACKING_FAILED);
            return false;
        }
        return true;
    }

    private void succeeded(UUID owner) {
        launches.merge(owner, 1, Integer::sum);
        diagnostics.launchSucceeded();
    }

    private Verdict gate(Player player, TntDefinition definition, RuntimeConfig snapshot, long now) {
        if (!snapshot.enabled()) {
            return Verdict.denied(LaunchRejection.DISABLED, "launch.denied.disabled", MessageArgs.empty());
        }
        if (player.getGameMode() == GameMode.SPECTATOR && !snapshot.rules().spectatorLaunching()) {
            return Verdict.denied(LaunchRejection.SPECTATOR, "launch.denied.spectator", MessageArgs.empty());
        }
        if (!preferences.enabled(player.getUniqueId(), PlayerPreferences.Toggle.LAUNCHING)) {
            return Verdict.denied(LaunchRejection.TOGGLED, "launch.denied.toggled", MessageArgs.empty());
        }
        if (!permitted(player, "launch", definition.id())) {
            return Verdict.denied(LaunchRejection.PERMISSION, "launch.denied.no_permission", MessageArgs.empty());
        }
        if (!worldAllowed(player, snapshot)) {
            return Verdict.denied(LaunchRejection.WORLD, "access.denied.world", MessageArgs.empty());
        }
        long remaining = cooldownRemainingNanos(player, snapshot, now);
        if (remaining > 0) {
            return Verdict.denied(LaunchRejection.COOLDOWN, "launch.denied.cooldown", MessageArgs.builder()
                    .trusted("seconds", seconds(remaining)).build());
        }
        return null;
    }

    private long cooldownRemainingNanos(Player player, RuntimeConfig snapshot, long now) {
        Long previous = cooldowns.get(player.getUniqueId());
        if (previous == null || player.hasPermission("brimstone.bypass.cooldown")) {
            return 0;
        }
        return Math.max(0, snapshot.cooldownTicks() * NANOS_PER_TICK - (now - previous));
    }

    static String seconds(long nanos) {
        return String.format(Locale.ROOT, "%.1f", Math.ceil(nanos / 100_000_000.0) / 10.0);
    }

    static String itemName(Material material) {
        return material.name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    private int fuelRequired(Player player, TntDefinition definition) {
        return player.hasPermission("brimstone.bypass.fuel") ? 0 : definition.fuelCount();
    }

    private static boolean hasFuel(Player player, Material fuel, int required) {
        ItemStack template = new ItemStack(fuel);
        int found = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item != null && item.isSimilar(template)) {
                found += item.getAmount();
                if (found >= required) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Verdict fuelDenied(TntDefinition definition, int count) {
        return Verdict.denied(LaunchRejection.FUEL, "launch.denied.no_fuel", MessageArgs.builder()
                .trusted("count", count).untrusted("item", itemName(definition.fuelMaterial())).build());
    }

    private static Verdict limitDenied(EntityBudget.Denial denial) {
        return Verdict.denied(limitRejection(denial), switch (denial) {
            case PLAYER -> "launch.limit.player";
            case WORLD -> "launch.limit.world";
            case SERVER, STOPPED -> "launch.limit.server";
        }, MessageArgs.empty());
    }

    private static LaunchRejection limitRejection(EntityBudget.Denial denial) {
        return switch (denial) {
            case PLAYER -> LaunchRejection.PLAYER_LIMIT;
            case WORLD -> LaunchRejection.WORLD_LIMIT;
            case SERVER -> LaunchRejection.SERVER_LIMIT;
            case STOPPED -> LaunchRejection.STOPPED;
        };
    }

    private void reject(Player player, Verdict verdict) {
        diagnostics.launchRejected(verdict.rejection());
        feedback.deny(player, verdict.key(), verdict.arguments());
    }

    private static Location launchPoint(Player player) {
        Location eye = player.getEyeLocation();
        Location point = eye.clone().add(eye.getDirection().multiply(LAUNCH_REACH)).subtract(0, TNT_HALF_HEIGHT, 0);
        if (point.getBlock().isPassable() && point.clone().add(0, TNT_HALF_HEIGHT * 2, 0).getBlock().isPassable()) {
            return point;
        }
        return player.getLocation().add(0, 1, 0);
    }

    private boolean worldAllowed(Player player, RuntimeConfig snapshot) {
        return player.hasPermission("brimstone.bypass.access") || snapshot.access().allowedWorld(player.getWorld().getName());
    }

    private TntDefinition definition(String id) {
        return configuration.get().definitions().get(id.toLowerCase(Locale.ROOT));
    }

    private void installRecipes() {
        if (!running) {
            return;
        }
        RuntimeConfig snapshot = configuration.get();
        for (String id : snapshot.definitions().keySet()) {
            for (String action : List.of("craft", "launch")) {
                String node = "brimstone." + action + "." + id;
                if (plugin.getServer().getPluginManager().getPermission(node) == null) {
                    Permission permission = new Permission(node, PermissionDefault.TRUE);
                    permission.addParent("brimstone." + action + ".*", true);
                    plugin.getServer().getPluginManager().addPermission(permission);
                    permissions.add(permission);
                }
            }
        }
        Map<String, RecipeSignature> requested = recipeSignatures(snapshot, feedback.text("item.detonator.name"));
        if (recipeInstallationComplete && requested.equals(installedRecipes)) {
            ready = true;
            return;
        }
        recipeInstallationComplete = false;
        for (NamespacedKey recipe : recipes) {
            plugin.getServer().removeRecipe(recipe);
        }
        recipes.clear();
        registeredRecipeCount = 0;
        for (TntDefinition definition : snapshot.definitions().values()) {
            if (!requested.containsKey(definition.id())) {
                continue;
            }
            NamespacedKey key = new NamespacedKey(plugin, "tnt/" + definition.id().toLowerCase(Locale.ROOT));
            ShapelessRecipe recipe = new ShapelessRecipe(key, createItem(definition, 1));
            recipe.addIngredient(new RecipeChoice.ExactChoice(new ItemStack(Material.TNT)));
            for (int index = 0; index < definition.craftingCount(); index++) {
                recipe.addIngredient(ingredient(definition.craftingMaterial()));
            }
            addRecipe(recipe);
        }
        if (requested.containsKey(DETONATOR)) {
            ShapelessRecipe recipe = new ShapelessRecipe(new NamespacedKey(plugin, DETONATOR), createDetonator(1));
            recipe.addIngredient(new RecipeChoice.MaterialChoice(Material.TRIPWIRE_HOOK));
            recipe.addIngredient(new RecipeChoice.MaterialChoice(Material.REDSTONE_TORCH));
            recipe.addIngredient(new RecipeChoice.MaterialChoice(Material.IRON_INGOT));
            addRecipe(recipe);
        }
        installedRecipes = requested;
        recipeInstallationComplete = true;
        ready = true;
    }

    private void addRecipe(ShapelessRecipe recipe) {
        if (!plugin.getServer().addRecipe(recipe)) {
            throw new IllegalStateException("Could not register recipe " + recipe.getKey());
        }
        recipes.add(recipe.getKey());
        registeredRecipeCount = recipes.size();
    }

    static RecipeChoice ingredient(Material material) {
        return material == Material.TNT ? new RecipeChoice.ExactChoice(new ItemStack(Material.TNT))
                : new RecipeChoice.MaterialChoice(material);
    }

    private static Map<String, RecipeSignature> recipeSignatures(RuntimeConfig snapshot, String detonatorName) {
        if (!snapshot.craftingEnabled()) {
            return Map.of();
        }
        Map<String, RecipeSignature> signatures = new LinkedHashMap<>();
        for (TntDefinition definition : snapshot.definitions().values()) {
            if (definition.craftingCount() > 0) {
                signatures.put(definition.id(), new RecipeSignature(definition.name(), definition.lore(),
                        definition.craftingMaterial(), definition.craftingCount()));
            }
        }
        if (snapshot.detonator().enabled() && snapshot.detonator().crafting()) {
            signatures.put(DETONATOR, new RecipeSignature(detonatorName, List.of(), Material.TRIPWIRE_HOOK, 1));
        }
        return Map.copyOf(signatures);
    }

    private static ItemStack[] snapshot(ItemStack[] contents) {
        ItemStack[] snapshot = new ItemStack[contents.length];
        for (int index = 0; index < contents.length; index++) {
            snapshot[index] = contents[index] == null ? null : contents[index].clone();
        }
        return snapshot;
    }

    public record Verdict(LaunchRejection rejection, String key, MessageArgs arguments) {
        static Verdict denied(LaunchRejection rejection, String key, MessageArgs arguments) {
            return new Verdict(rejection, key, arguments);
        }

        static Verdict allowed(MessageArgs arguments) {
            return new Verdict(null, "check.ready", arguments);
        }

        public boolean allowed() {
            return rejection == null;
        }
    }

    private record RecipeSignature(String name, List<String> lore, Material material, int count) {
    }
}
