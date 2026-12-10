package com.volmit.brimstone.command;

import art.arcane.volmlib.util.director.annotations.Director;
import art.arcane.volmlib.util.director.annotations.Param;
import art.arcane.volmlib.util.director.help.DirectorMiniMenu;
import art.arcane.volmlib.util.localization.MessageArgs;
import art.arcane.volmlib.util.scheduling.FoliaScheduler;
import com.volmit.brimstone.Brimstone;
import com.volmit.brimstone.SupportedRuntime;
import com.volmit.brimstone.config.AccessPolicy;
import com.volmit.brimstone.config.ConfigPreset;
import com.volmit.brimstone.config.RuntimeConfig;
import com.volmit.brimstone.config.TntDefinition;
import com.volmit.brimstone.gameplay.ManagedEffects;
import com.volmit.brimstone.gameplay.PlayerPreferences;
import com.volmit.brimstone.gameplay.TntService;
import com.volmit.brimstone.presentation.BrimstoneTheme;
import com.volmit.brimstone.protection.ProtectionService;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Director(name = "brimstone", description = "TNT launchers and administration")
public final class BrimstoneCommands {
    private static final long CONFIRM_NANOS = 10_000_000_000L;
    private final Brimstone plugin;
    private DebugCommands debug;
    private final Map<String, Long> confirmations = new ConcurrentHashMap<>();

    public BrimstoneCommands(Brimstone plugin) {
        this.plugin = plugin;
        debug = new DebugCommands(plugin);
    }

    @Director(name = "status", aliases = {"st"}, description = "Show settings, TNT counts, and integration state",
            descriptionKey = "command.description.status")
    public void status(@Param(name = "sender", contextual = true) CommandSender sender) {
        RuntimeConfig config = plugin.configuration().runtime();
        TntService tnt = plugin.tnt();
        ProtectionService protection = tnt.protection();
        List<String> entries = new ArrayList<>();
        entries.add(entry(sender, "status.configuration", MessageArgs.builder()
                .trusted("enabled", state(sender, config.enabled()))
                .untrusted("language", config.language())
                .trusted("hot_reload", state(sender, config.hotReloadEnabled()))
                .build()));
        entries.add(entry(sender, "status.effects", MessageArgs.builder()
                .trusted("types", config.definitions().size())
                .trusted("active", tnt.activeCount())
                .trusted("secondary", tnt.secondaryCount())
                .build()));
        entries.add(entry(sender, "status.world", MessageArgs.builder()
                .trusted("placed", tnt.placedCount())
                .trusted("regenerating", plugin.regeneration().pendingCount())
                .build()));
        entries.add(entry(sender, "status.services", MessageArgs.builder()
                .trusted("crafting", state(sender, config.craftingEnabled()))
                .trusted("metrics", state(sender, config.metricsEnabled()))
                .trusted("updates", state(sender, config.updateNotifications()))
                .build()));
        entries.add(entry(sender, "status.compatibility", MessageArgs.builder()
                .untrusted("range", SupportedRuntime.minecraftRange())
                .untrusted("scheduler", plugin.schedulerName())
                .build()));
        entries.add(entry(sender, "status.integrations", MessageArgs.builder()
                .trusted("worldguard", worldGuard(sender, config, protection))
                .trusted("protection", state(sender, config.access().protectionPlugins()))
                .trusted("coreprotect", presence(sender, plugin.blockLog().available()))
                .trusted("placeholders", presence(sender, plugin.placeholders().registered()))
                .build()));
        if (sender instanceof Player player) {
            long cooldown = tnt.cooldownRemainingMillis(player);
            entries.add(entry(sender, "status.personal", MessageArgs.builder()
                    .untrusted("cooldown", cooldown <= 0 ? "0" : String.format(Locale.ROOT, "%.1fs", cooldown / 1000.0))
                    .trusted("active", tnt.activeCount(player.getUniqueId()))
                    .trusted("limit", config.limits().tntPerPlayer())
                    .trusted("launches", tnt.sessionLaunches(player.getUniqueId()))
                    .build()));
        }
        String title = plugin.language().render(sender, "status.header", MessageArgs.empty()).plain();
        DirectorMiniMenu.ContentMenu menu = new DirectorMiniMenu.ContentMenu(title, "/brimstone status", "/brimstone",
                entries, "", 1, entries.size());
        DirectorMiniMenu.deliverContent(sender, menu, BrimstoneTheme.theme(), plugin.language().directorResolver());
        plugin.commandSound(sender, true);
    }

    @Director(name = "list", aliases = {"ls"}, description = "List configured TNT IDs", descriptionKey = "command.description.list")
    public void list(@Param(name = "sender", contextual = true) CommandSender sender,
                     @Param(name = "page", defaultValue = "1", descriptionKey = "command.parameter.page") int page) {
        List<String> entries = new ArrayList<>();
        entries.add(BrimstoneTheme.entry(plugin.language().render(sender, "list.hint", MessageArgs.empty())).miniMessage());
        for (TntDefinition definition : plugin.configuration().runtime().definitions().values()) {
            entries.add(BrimstoneTheme.entry(LauncherInfo.card(plugin, sender, definition)).miniMessage());
        }
        String title = plugin.language().render(sender, "list.header", MessageArgs.empty()).plain();
        DirectorMiniMenu.ContentMenu menu = new DirectorMiniMenu.ContentMenu(title, "/brimstone list", "/brimstone",
                entries, "", page, entries.size());
        DirectorMiniMenu.deliverContent(sender, menu, BrimstoneTheme.theme(), plugin.language().directorResolver());
        plugin.commandSound(sender, true);
    }

    @Director(name = "info", aliases = {"i"}, description = "Show one launcher's settings", descriptionKey = "command.description.info")
    public void info(@Param(name = "sender", contextual = true) CommandSender sender,
                     @Param(name = "id", descriptionKey = "command.parameter.id") String id) {
        TntDefinition definition = plugin.configuration().runtime().definitions().get(id.toLowerCase(Locale.ROOT));
        if (definition == null) {
            plugin.feedback(sender, "check.unknown", MessageArgs.builder().untrusted("id", id).build(), false);
            return;
        }
        LauncherInfo.send(plugin, sender, definition);
        plugin.commandSound(sender, true);
    }

    @Director(name = "check", description = "Test whether a launch would work right now", descriptionKey = "command.description.check")
    public void check(@Param(name = "sender", contextual = true) CommandSender sender,
                      @Param(name = "id", defaultValue = "", descriptionKey = "command.parameter.id") String id,
                      @Param(name = "player", defaultValue = "", descriptionKey = "command.parameter.player") String playerName) {
        Player target;
        if (playerName.isBlank()) {
            if (!(sender instanceof Player player)) {
                plugin.feedback(sender, "command.feedback.players_only", MessageArgs.empty(), false);
                return;
            }
            target = player;
        } else {
            if (!sender.hasPermission("brimstone.check.others")) {
                plugin.feedback(sender, "command.feedback.no_permission", MessageArgs.empty(), false);
                return;
            }
            target = plugin.getServer().getPlayerExact(playerName);
            if (target == null) {
                plugin.feedback(sender, "command.feedback.player_missing", MessageArgs.empty(), false);
                return;
            }
        }
        boolean scheduled = FoliaScheduler.runEntity(plugin, target, () -> {
            String launcher = id.isBlank() ? plugin.tnt().launcherIdInHand(target) : id;
            if (launcher == null) {
                plugin.feedback(sender, "check.no_launcher", MessageArgs.empty(), false);
                return;
            }
            TntService.Verdict verdict = plugin.tnt().check(target, launcher);
            if (target != sender) {
                plugin.send(sender, "check.target", MessageArgs.builder().untrusted("player", target.getName()).build());
            }
            plugin.feedback(sender, verdict.key(), verdict.arguments(), verdict.allowed());
        }, 0L, () -> plugin.feedback(sender, "command.feedback.player_missing", MessageArgs.empty(), false));
        if (!scheduled) {
            plugin.feedback(sender, "command.feedback.player_missing", MessageArgs.empty(), false);
        }
    }

    @Director(name = "give", description = "Give a player custom TNT", descriptionKey = "command.description.give")
    public void give(@Param(name = "sender", contextual = true) CommandSender sender,
                     @Param(name = "id", descriptionKey = "command.parameter.id") String id,
                     @Param(name = "player", descriptionKey = "command.parameter.player") String playerName,
                     @Param(name = "amount", defaultValue = "1", descriptionKey = "command.parameter.amount") int amount) {
        if (!sender.hasPermission("brimstone.give")) {
            plugin.feedback(sender, "command.feedback.no_permission", MessageArgs.empty(), false);
            return;
        }
        String canonicalId = id.toLowerCase(Locale.ROOT);
        boolean known = canonicalId.equals(TntService.DETONATOR) || plugin.configuration().runtime().definitions().containsKey(canonicalId);
        if (amount < 1 || amount > 2304 || !known) {
            plugin.feedback(sender, "command.feedback.give_invalid", MessageArgs.empty(), false);
            return;
        }
        Player target = plugin.getServer().getPlayerExact(playerName);
        if (target == null) {
            plugin.feedback(sender, "command.feedback.player_missing", MessageArgs.empty(), false);
            return;
        }
        boolean scheduled = FoliaScheduler.runEntity(plugin, target, () -> {
            if (!target.isOnline()) {
                plugin.feedback(sender, "command.feedback.player_missing", MessageArgs.empty(), false);
                return;
            }
            if (plugin.tnt().give(target, canonicalId, amount)) {
                boolean detonator = canonicalId.equalsIgnoreCase(TntService.DETONATOR);
                MessageArgs.Builder arguments = MessageArgs.builder().untrusted("amount", amount).untrusted("player", target.getName());
                if (!detonator) {
                    arguments.untrusted("id", canonicalId);
                }
                plugin.feedback(sender, detonator ? "command.feedback.give_detonator" : "command.feedback.give_done", arguments.build(), true);
            } else {
                plugin.feedback(sender, "command.feedback.give_invalid", MessageArgs.empty(), false);
            }
        }, 0L, () -> plugin.feedback(sender, "command.feedback.player_missing", MessageArgs.empty(), false));
        if (!scheduled) {
            plugin.feedback(sender, "command.feedback.player_missing", MessageArgs.empty(), false);
        }
    }

    @Director(name = "clear", description = "Remove owned TNT and secondary effects", descriptionKey = "command.description.clear")
    public void clear(@Param(name = "sender", contextual = true) CommandSender sender,
                      @Param(name = "scope", defaultValue = "", descriptionKey = "command.parameter.scope") String scope,
                      @Param(name = "target", defaultValue = "", descriptionKey = "command.parameter.target") String target) {
        if (!sender.hasPermission("brimstone.clear")) {
            plugin.feedback(sender, "command.feedback.no_permission", MessageArgs.empty(), false);
            return;
        }
        ManagedEffects.Scope selected;
        switch (scope.toLowerCase(Locale.ROOT)) {
            case "" -> {
                if (!confirmed(sender, "clear")) {
                    plugin.feedback(sender, "command.feedback.clear_confirm", MessageArgs.builder()
                            .trusted("count", plugin.tnt().count(ManagedEffects.Scope.ALL)).build(), false);
                    return;
                }
                selected = ManagedEffects.Scope.ALL;
            }
            case "player" -> {
                UUID owner = owner(target);
                if (owner == null) {
                    plugin.feedback(sender, "command.feedback.player_missing", MessageArgs.empty(), false);
                    return;
                }
                selected = new ManagedEffects.Scope(owner, null);
            }
            case "world" -> {
                World world = target.isBlank() ? null : plugin.getServer().getWorld(target);
                if (world == null) {
                    plugin.feedback(sender, "command.feedback.world_missing", MessageArgs.builder().untrusted("world", target).build(), false);
                    return;
                }
                selected = new ManagedEffects.Scope(null, world.getUID());
            }
            default -> {
                plugin.feedback(sender, "command.feedback.clear_invalid", MessageArgs.empty(), false);
                return;
            }
        }
        plugin.feedback(sender, "command.feedback.clear_done", MessageArgs.builder()
                .untrusted("count", plugin.tnt().clear(selected)).build(), true);
    }

    @Director(name = "toggle", aliases = {"t"}, description = "Turn your own launching, notices, or sounds on or off",
            descriptionKey = "command.description.toggle")
    public void toggle(@Param(name = "sender", contextual = true) CommandSender sender,
                       @Param(name = "setting", descriptionKey = "command.parameter.toggle") String setting,
                       @Param(name = "state", defaultValue = "", descriptionKey = "command.parameter.state") String state) {
        if (!(sender instanceof Player player)) {
            plugin.feedback(sender, "command.feedback.players_only", MessageArgs.empty(), false);
            return;
        }
        PlayerPreferences.Toggle toggle = PlayerPreferences.Toggle.parse(setting);
        Boolean requested = switchState(state);
        if (toggle == null || !state.isBlank() && requested == null) {
            plugin.feedback(sender, "command.feedback.toggle_invalid", MessageArgs.empty(), false);
            return;
        }
        FoliaScheduler.runEntity(plugin, player, () -> {
            PlayerPreferences preferences = plugin.tnt().preferences();
            boolean enabled = requested == null ? !preferences.enabled(player.getUniqueId(), toggle) : requested;
            preferences.set(player, toggle, enabled);
            plugin.feedback(player, "command.feedback.toggle_done", MessageArgs.builder()
                    .trusted("toggle", plugin.language().render(player, "toggle." + toggle.id(), MessageArgs.empty()).miniMessage())
                    .trusted("state", state(player, enabled)).build(), true);
        });
    }

    @Director(name = "menu", aliases = {"m", "gui"}, description = "Browse launchers and your own settings",
            descriptionKey = "command.description.menu")
    public void menu(@Param(name = "sender", contextual = true) CommandSender sender) {
        if (!(sender instanceof Player player)) {
            plugin.feedback(sender, "command.feedback.players_only", MessageArgs.empty(), false);
            return;
        }
        plugin.playerMenus().launchers(player);
        plugin.commandSound(sender, true);
    }

    @Director(name = "preset", description = "Apply a ready-made group of settings", descriptionKey = "command.description.preset")
    public void preset(@Param(name = "sender", contextual = true) CommandSender sender,
                       @Param(name = "name", descriptionKey = "command.parameter.preset") String name) {
        if (!sender.hasPermission("brimstone.config")) {
            plugin.feedback(sender, "command.feedback.no_permission", MessageArgs.empty(), false);
            return;
        }
        ConfigPreset preset = ConfigPreset.parse(name);
        if (preset == null) {
            plugin.feedback(sender, "command.feedback.preset_invalid", MessageArgs.empty(), false);
            return;
        }
        if (!confirmed(sender, "preset " + preset.id())) {
            plugin.feedback(sender, "command.feedback.preset_confirm", MessageArgs.builder()
                    .trusted("preset", plugin.language().render(sender, "preset." + preset.id() + ".name", MessageArgs.empty()).miniMessage())
                    .untrusted("id", preset.id()).build(), false);
            return;
        }
        plugin.applyPreset(sender, preset);
    }

    @Director(name = "config", aliases = {"cfg"}, description = "Edit TNT settings in game", descriptionKey = "command.description.config")
    public void config(@Param(name = "sender", contextual = true) CommandSender sender) {
        plugin.configEditor().open(sender);
        plugin.commandSound(sender, true);
    }

    @Director(name = "language", aliases = {"lang"}, description = "Choose or edit a language", descriptionKey = "command.description.language")
    public void language(@Param(name = "sender", contextual = true) CommandSender sender) {
        plugin.languageSwitcher().open(sender);
    }

    @Director(name = "version", hidden = true, description = "Show the installed Brimstone version", descriptionKey = "command.description.version")
    public void version(@Param(name = "sender", contextual = true) CommandSender sender) {
        debug.version(sender);
    }

    static Boolean switchState(String value) {
        return switch (value.strip().toLowerCase(Locale.ROOT)) {
            case "on", "true", "enable", "enabled" -> Boolean.TRUE;
            case "off", "false", "disable", "disabled" -> Boolean.FALSE;
            default -> null;
        };
    }

    private boolean confirmed(CommandSender sender, String action) {
        String key = (sender instanceof Player player ? player.getUniqueId().toString() : sender.getName()) + ":" + action;
        long now = System.nanoTime();
        confirmations.values().removeIf(created -> now - created > CONFIRM_NANOS);
        Long previous = confirmations.remove(key);
        if (previous != null && now - previous <= CONFIRM_NANOS) {
            return true;
        }
        confirmations.put(key, now);
        return false;
    }

    private UUID owner(String name) {
        if (name.isBlank()) {
            return null;
        }
        Player online = plugin.getServer().getPlayerExact(name);
        if (online != null) {
            return online.getUniqueId();
        }
        for (OfflinePlayer offline : plugin.getServer().getOfflinePlayers()) {
            if (name.equalsIgnoreCase(offline.getName())) {
                return offline.getUniqueId();
            }
        }
        return null;
    }

    private String entry(CommandSender sender, String key, MessageArgs arguments) {
        return BrimstoneTheme.entry(plugin.language().render(sender, key, arguments)).miniMessage();
    }

    private String state(CommandSender sender, boolean enabled) {
        return stateKey(sender, enabled ? "status.state.enabled" : "status.state.disabled");
    }

    private String presence(CommandSender sender, boolean ready) {
        return stateKey(sender, ready ? "status.state.ready" : "status.state.absent");
    }

    private String worldGuard(CommandSender sender, RuntimeConfig config, ProtectionService protection) {
        if (config.access().worldGuard() == AccessPolicy.WorldGuardMode.DISABLED) {
            return stateKey(sender, "status.state.disabled");
        }
        return switch (protection.worldGuardState()) {
            case READY -> stateKey(sender, "status.state.ready");
            case ABSENT -> stateKey(sender, "status.state.absent");
            case DEGRADED -> stateKey(sender, "status.state.degraded");
        };
    }

    private String stateKey(CommandSender sender, String key) {
        return plugin.language().render(sender, key, MessageArgs.empty()).miniMessage();
    }
}
