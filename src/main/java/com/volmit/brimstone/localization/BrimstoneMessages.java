package com.volmit.brimstone.localization;

import art.arcane.volmlib.util.config.BukkitConfigMessages;
import art.arcane.volmlib.util.diagnostics.BukkitDebugMessages;
import art.arcane.volmlib.util.director.DirectorMessages;
import art.arcane.volmlib.util.localization.BukkitLanguageMessages;
import art.arcane.volmlib.util.localization.MessageCatalog;
import art.arcane.volmlib.util.localization.TextKey;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class BrimstoneMessages {
    public static final String PREFIX = "runtime.prefix";
    public static final String CHAT_PREFIX = "{prefix}&r &7› &7";
    public static final String VERSION = "command.feedback.version";
    public static final String CONFIG_SAVED = "command.feedback.config_saved";
    public static final List<SettingText> SETTINGS = List.of(
            new SettingText("general", "General",
                    "Launch switch, server language, and update notices."),
            new SettingText("metrics", "Metrics",
                    "Anonymous bStats usage statistics."),
            new SettingText("presentation", "Presentation",
                    "Startup banner, command sounds, and where denial messages appear."),
            new SettingText("hotReload", "Hot reload",
                    "Apply edited files without a restart."),
            new SettingText("debug", "Diagnostics",
                    "Debug report uploads."),
            new SettingText("gameplay", "Gameplay",
                    "Crafting, cooldown, fuel, spectators, and placed or dispensed launchers."),
            new SettingText("access", "Access",
                    "Worlds and protection checks that decide where TNT may act."),
            new SettingText("limits", "Limits",
                    "Caps on live TNT and the creepers and fireworks it spawns."),
            new SettingText("effects", "Effects",
                    "Particle budgets, secondary lifetime, creeper behavior, and fuse countdowns."),
            new SettingText("sounds", "Sounds",
                    "Volume and stages for TNT launch, flight, and detonation sounds."),
            new SettingText("regeneration", "Regeneration",
                    "Timing for restoring blocks broken by regenerating launchers."),
            new SettingText("nuke", "Nuke",
                    "Crater size, layer speed, siren, and defusing for the nuke effect."),
            new SettingText("detonator", "Detonator",
                    "Remote detonator range, recipe, and cooldown."),
            new SettingText("definitions", "Launchers",
                    "Launcher definitions keyed by ID."),
            new SettingText("general.enabled", "Launches",
                    "Allow new TNT launches."),
            new SettingText("general.language", "Server language",
                    "Default language for the console and players without a personal choice."),
            new SettingText("general.updateNotifications", "Update notices",
                    "Tell players with brimstone.update about newer releases."),
            new SettingText("metrics.enabled", "bStats",
                    "Send anonymous usage statistics to bStats."),
            new SettingText("presentation.splashScreen", "Splash screen",
                    "Print the Brimstone banner when the server starts."),
            new SettingText("presentation.alternateSplashes", "Alternate splashes",
                    "Allow an occasional alternate banner art."),
            new SettingText("presentation.commandSounds", "Command sounds",
                    "Play a sound when a command, menu action, or saved change succeeds or fails."),
            new SettingText("presentation.denialChannel", "Denial messages",
                    "ACTION_BAR, CHAT, or OFF for launch and crafting denials."),
            new SettingText("hotReload.enabled", "Automatic reload",
                    "Apply edited configuration and language files automatically."),
            new SettingText("hotReload.pollIntervalMillis", "Check interval",
                    "Milliseconds between file checks, 250 to 60000."),
            new SettingText("hotReload.cooldownMillis", "Quiet period",
                    "Milliseconds a file must stay unchanged before it applies, 250 to 60000."),
            new SettingText("hotReload.notifyOperators", "Operator notices",
                    "Show applied or rejected file changes in the action bar."),
            new SettingText("debug.uploadEnabled", "Diagnostic uploads",
                    "Allow debug reports to upload to mclo.gs when requested."),
            new SettingText("gameplay.craftingEnabled", "Crafting",
                    "Register crafting recipes for launchers."),
            new SettingText("gameplay.cooldownTicks", "Cooldown",
                    "Ticks between launches by one player, 0 to 72000."),
            new SettingText("gameplay.fuelMaterial", "Fuel item",
                    "Default item spent on each launch."),
            new SettingText("gameplay.fuelCount", "Fuel count",
                    "Default number of fuel items per launch, 0 to 64."),
            new SettingText("gameplay.spectatorLaunching", "Spectator launches",
                    "Allow players in spectator mode to launch TNT."),
            new SettingText("gameplay.placeableLaunchers", "Placeable launchers",
                    "Let players place launchers as blocks that launch when primed."),
            new SettingText("gameplay.dispenserLaunchers", "Dispenser launchers",
                    "Let dispensers fire launchers they hold."),
            new SettingText("access.worldMode", "World mode",
                    "ALL, ALLOWLIST, or DENYLIST."),
            new SettingText("access.worlds", "Worlds",
                    "World names used by the world mode."),
            new SettingText("access.worldGuard", "WorldGuard",
                    "AUTO, REQUIRED, or DISABLED."),
            new SettingText("access.protectionPlugins", "Protection plugins",
                    "Deny TNT effects where the launching player could not break blocks."),
            new SettingText("limits.tntPerPlayer", "TNT per player",
                    "Live launched TNT per player, 0 to 10000."),
            new SettingText("limits.tntPerWorld", "TNT per world",
                    "Live launched TNT per world, 0 to 10000."),
            new SettingText("limits.tntPerServer", "TNT per server",
                    "Live launched TNT on the server, 0 to 10000."),
            new SettingText("limits.secondaryPerPlayer", "Secondary per player",
                    "Live creepers and fireworks from one player's TNT, 0 to 50000."),
            new SettingText("limits.secondaryPerWorld", "Secondary per world",
                    "Live creepers and fireworks in one world, 0 to 50000."),
            new SettingText("limits.secondaryPerServer", "Secondary per server",
                    "Live creepers and fireworks on the server, 0 to 50000."),
            new SettingText("effects.trailIntervalTicks", "Trail interval",
                    "Ticks between particle trail pulses, 1 to 200."),
            new SettingText("effects.trailParticles", "Trail particles",
                    "Particles in each trail pulse, 0 to 256."),
            new SettingText("effects.burstParticles", "Burst particles",
                    "Particles in each explosion burst, 0 to 4096."),
            new SettingText("effects.particlesPerTick", "Particle budget",
                    "Particles Brimstone may emit per tick, 0 to 65536."),
            new SettingText("effects.secondaryLifetimeTicks", "Secondary lifetime",
                    "Ticks before a secondary creeper or firework is removed, 1 to 72000."),
            new SettingText("effects.creeperAI", "Creeper AI",
                    "Let creeper-effect creepers chase and explode near players."),
            new SettingText("effects.countdown", "Fuse countdown",
                    "Show the remaining fuse time above launched TNT."),
            new SettingText("sounds.enabled", "TNT sounds",
                    "Play launch, flight, and detonation sounds."),
            new SettingText("sounds.volume", "Volume",
                    "Volume multiplier for TNT sounds, 0 to 2."),
            new SettingText("sounds.launch", "Launch sounds",
                    "Play a sound when TNT is launched."),
            new SettingText("sounds.flight", "Flight sounds",
                    "Play sounds while TNT is in the air."),
            new SettingText("sounds.detonation", "Detonation sounds",
                    "Play effect sounds when TNT explodes."),
            new SettingText("regeneration.delayTicks", "Regeneration delay",
                    "Ticks before broken blocks start to return, 20 to 72000."),
            new SettingText("regeneration.blocksPerTick", "Blocks per tick",
                    "Blocks restored each tick in every region, 1 to 512."),
            new SettingText("nuke.craterRadius", "Crater radius",
                    "Radius of the nuke crater in blocks, 0 to 32."),
            new SettingText("nuke.layerTicks", "Layer interval",
                    "Ticks between crater layers, 1 to 20."),
            new SettingText("nuke.siren", "Siren",
                    "Play a siren while a nuke fuse burns."),
            new SettingText("nuke.defusable", "Defusing",
                    "Let players defuse a live nuke by using the defuse item on it."),
            new SettingText("nuke.defuseItem", "Defuse item",
                    "Item that defuses a live nuke."),
            new SettingText("detonator.enabled", "Detonator",
                    "Let players with brimstone.detonate fire their TNT remotely."),
            new SettingText("detonator.range", "Range",
                    "Blocks from the player that the detonator reaches, 8 to 256."),
            new SettingText("detonator.crafting", "Detonator recipe",
                    "Register the detonator crafting recipe."),
            new SettingText("detonator.cooldownTicks", "Detonator cooldown",
                    "Ticks between detonator uses, 0 to 1200."),
            new SettingText("definitions.entry.effect", "Effect",
                    "notch, creeper, firework, love, dj, rainbow, water, impact, cluster, bouncy, frost, smoke, mining, "
                            + "airstrike, napalm, lightning, blackhole, shockwave, ender, or nuke."),
            new SettingText("definitions.entry.name", "Item name",
                    "Display name with & color codes."),
            new SettingText("definitions.entry.lore", "Item lore",
                    "Lore lines with & color codes."),
            new SettingText("definitions.entry.velocity", "Velocity",
                    "Launch speed in blocks per tick, 0 to 4."),
            new SettingText("definitions.entry.lift", "Lift",
                    "Extra upward launch speed in blocks per tick, 0 to 2."),
            new SettingText("definitions.entry.radius", "Radius",
                    "Explosion radius, 0 to 16."),
            new SettingText("definitions.entry.fire", "Fire",
                    "Set fire around the explosion."),
            new SettingText("definitions.entry.fuseTicks", "Fuse",
                    "Fuse length in ticks, 1 to 1200."),
            new SettingText("definitions.entry.craftingMaterial", "Recipe ingredient",
                    "Item combined with one TNT in the recipe."),
            new SettingText("definitions.entry.craftingCount", "Recipe count",
                    "Ingredient count, 0 to 8; zero omits the recipe."),
            new SettingText("definitions.entry.fuelMaterial", "Fuel item",
                    "Fuel for this launcher; empty uses the gameplay default."),
            new SettingText("definitions.entry.fuelCount", "Fuel count",
                    "Fuel per launch, -1 to 64; -1 uses the gameplay default."),
            new SettingText("definitions.entry.breakBlocks", "Break blocks",
                    "Let the explosion break blocks."),
            new SettingText("definitions.entry.damageEntities", "Damage entities",
                    "Let the explosion and its effects hurt players and mobs."),
            new SettingText("definitions.entry.regenerate", "Regenerate",
                    "Restore broken blocks after the regeneration delay and drop no items.")
    );

    private static final Map<String, SettingText> SETTINGS_BY_PATH = settingsByPath();

    private BrimstoneMessages() {
    }

    public static Map<String, String> english() {
        Map<String, String> text = new LinkedHashMap<>();
        text.put(PREFIX, "<bold><gradient:#ff6b6b:#9e2a2a>Brimstone</gradient></bold>");
        text.put(VERSION, "<gradient:#ff6b6b:#9e2a2a>{prefix} v{version}</gradient>");
        chat().forEach((id, body) -> text.put(id, CHAT_PREFIX + body));
        text.put("command.description.give", "Give a TNT launcher or the detonator to a player.");
        text.put("command.description.list", "List configured TNT types.");
        text.put("command.description.clear", "Remove owned TNT and secondary effects for everyone, a player, or a world.");
        text.put("command.description.info", "Show details for one TNT type.");
        text.put("command.description.check", "Test whether a launch would succeed right now.");
        text.put("command.description.menu", "Open the launcher browser.");
        text.put("command.description.toggle", "Turn your launching, notices, or sounds on or off.");
        text.put("command.description.preset", "Apply a preset group of settings.");
        text.put("command.description.config", "Edit the configuration.");
        text.put("command.description.language", "Select or edit a language.");
        text.put("command.description.status", "Show settings, TNT counts, and integration state.");
        text.put("command.description.debug", "Diagnostic tools");
        text.put("command.description.debug_dump", "Save a diagnostic report");
        text.put("command.description.version", "Show the installed Brimstone version");
        text.put("command.parameter.id", "Configured TNT identifier");
        text.put("command.parameter.player", "Online player name");
        text.put("command.parameter.amount", "Number of launchers");
        text.put("command.parameter.page", "List page number");
        text.put("command.parameter.upload", "Upload the diagnostic report");
        text.put("command.parameter.scope", "player or world; blank clears everything");
        text.put("command.parameter.target", "Player or world name");
        text.put("command.parameter.toggle", "launching, notices, or sounds");
        text.put("command.parameter.state", "on, off, or blank to switch");
        text.put("command.parameter.preset", "survival, low-particles, or celebration");
        text.put("status.header", "Brimstone status");
        text.put("status.configuration", "&7Launches {enabled} &8|&r &7language &f{language}&r &8|&r &7hot reload {hot_reload}");
        text.put("status.effects", "&7TNT types &f{types}&r &8|&r &7active TNT &f{active}&r &8|&r &7secondary effects &f{secondary}&r");
        text.put("status.services", "&7Crafting {crafting} &8|&r &7metrics {metrics} &8|&r &7update notices {updates}");
        text.put("status.compatibility", "&7Compatibility &fJava 25 / Bukkit {range}&r &8|&r &f{scheduler}&r");
        text.put("status.world", "&7Placed launchers &f{placed}&r &8|&r &7blocks waiting to regenerate &f{regenerating}&r");
        text.put("status.integrations", "&7Integrations &8|&r &7WorldGuard {worldguard} &8|&r &7protection plugins {protection} "
                + "&8|&r &7CoreProtect {coreprotect} &8|&r &7PlaceholderAPI {placeholders}");
        text.put("status.personal", "&7You &8|&r &7cooldown &f{cooldown}&r &8|&r &7active TNT &f{active}&7/&f{limit}&r "
                + "&8|&r &7launches this session &f{launches}&r");
        text.put("status.state.enabled", "&aenabled&r");
        text.put("status.state.disabled", "&cdisabled&r");
        text.put("status.state.ready", "&aready&r");
        text.put("status.state.absent", "&7absent&r");
        text.put("status.state.degraded", "&cdegraded&r");
        text.put("gui.title", "Brimstone › Configuration");
        text.put("gui.languages.name", "Languages");
        text.put("gui.languages.description", "Edit the messages of every installed language.");
        text.put("gui.presets.name", "Presets");
        text.put("gui.presets.description", "Apply a group of settings for survival, low particles, or celebrations.");
        text.put("list.header", "TNT types");
        text.put("list.hint", "Hover a type for details or click it for the full card.");
        text.put("list.entry", "&f{name}&r &8(&7{id}&8)&r &7{effect}");
        text.put("info.effect", "&7Effect &f{effect}&r &8|&r &7ID &f{id}&r");
        text.put("info.blast", "&7Radius &f{radius}&r &8|&r &7fuse &f{fuse}s&r &8|&r &7fire {fire}");
        text.put("info.motion", "&7Velocity &f{velocity}&r &8|&r &7lift &f{lift}&r");
        text.put("info.fuel", "&7Fuel &f{count} {item}&r");
        text.put("info.recipe", "&7Recipe &fone TNT and {count} {item}&r");
        text.put("info.recipe_none", "&7Recipe &fnone&r");
        text.put("info.flags", "&7Breaks blocks {blocks} &8|&r &7damages entities {entities} &8|&r &7regenerates {regenerate}");
        text.put("item.detonator.name", "&cRemote Detonator");
        text.put("item.detonator.lore", "&7Right-click to detonate your launched and placed TNT.");
        text.put("menu.launchers.title", "Brimstone › Launchers");
        text.put("menu.launcher.take", "&eClick for one, shift-click for 16.");
        text.put("menu.launcher.details", "&eClick for the full card in chat.");
        text.put("menu.presets.title", "Brimstone › Presets");
        text.put("menu.picker.title", "Brimstone › {setting}");
        text.put("menu.picker.selected", "&aSelected");
        text.put("menu.picker.choose", "&eClick to choose.");
        text.put("menu.picker.held", "&fUse held item: {item}");
        text.put("menu.picker.current", "&fCurrent: {item}");
        text.put("menu.picker.type", "&fType a value in chat");
        text.put("menu.picker.included", "&aIncluded&7, click to remove.");
        text.put("menu.picker.excluded", "&7Not included, click to add.");
        text.put("menu.toggle.state", "&7Currently {state}&7, click to switch.");
        text.put("menu.back", "&fBack");
        text.put("menu.previous", "&fPrevious page");
        text.put("menu.next", "&fNext page");
        text.put("menu.close", "&fClose");
        text.put("toggle.launching", "Launching");
        text.put("toggle.notices", "Denial notices");
        text.put("toggle.sounds", "Command sounds");
        text.put("preset.survival.name", "Survival");
        text.put("preset.survival.description", "&7Longer cooldown, two fuel per launch, lower limits, no spectators.");
        text.put("preset.low-particles.name", "Low particles");
        text.put("preset.low-particles.description", "&7Sparse trails, small bursts, and a tight particle budget.");
        text.put("preset.celebration.name", "Celebration");
        text.put("preset.celebration.description", "&7Short cooldown, dense particles, and louder sounds.");
        for (SettingText setting : SETTINGS) {
            text.put(settingNameKey(setting.path()), setting.name());
            text.put(settingDescriptionKey(setting.path()), setting.description());
        }
        return text;
    }

    private static Map<String, String> chat() {
        Map<String, String> chat = new LinkedHashMap<>();
        chat.put("runtime.hot_reload.success", "&aApplied&7 configuration and language file changes.&r");
        chat.put("runtime.hot_reload.failed", "&cRejected file changes; the last known good settings remain active.&r");
        chat.put("command.feedback.no_permission", "&cYou do not have permission.&r");
        chat.put("command.feedback.failed", "&cThe command failed. Check the server log.&r");
        chat.put("command.feedback.give_done", "Gave {amount} {id} TNT to {player}.");
        chat.put("command.feedback.give_detonator", "Gave {amount} × Remote Detonator to {player}.");
        chat.put("command.feedback.give_invalid", "&cChoose a configured TNT ID and an amount from 1 to 2304.&r");
        chat.put("command.feedback.player_missing", "&cThat player is not online.&r");
        chat.put("command.feedback.clear_done", "Scheduled cleanup of {count} owned effects.");
        chat.put("command.feedback.clear_confirm", "&eThis removes {count} owned effects for everyone. Run the command again within 10 seconds to confirm.&r");
        chat.put("command.feedback.clear_invalid", "&cUse clear, clear player <name>, or clear world <name>.&r");
        chat.put("command.feedback.world_missing", "&cNo world named {world} is loaded.&r");
        chat.put("command.feedback.players_only", "&cOnly players can use this.&r");
        chat.put("command.feedback.toggle_invalid", "&cUse launching, notices, or sounds, then on or off.&r");
        chat.put("command.feedback.toggle_done", "{toggle} is now {state}&7.");
        chat.put("command.feedback.preset_invalid", "&cUse survival, low-particles, or celebration.&r");
        chat.put("command.feedback.preset_confirm", "&eApplying {preset}&e changes several settings. Run /brimstone preset {id} again within 10 seconds to confirm.&r");
        chat.put("command.feedback.preset_done", "&aApplied&7 the {preset}&7 preset.");
        chat.put("check.unknown", "&cNo TNT type named {id}.&r");
        chat.put("check.no_launcher", "&cHold a launcher or name a TNT type.&r");
        chat.put("check.target", "Checking {player}:");
        chat.put("check.ready", "&a{id} can launch now.&r");
        chat.put("detonator.none", "&7No TNT of yours is in range.&r");
        chat.put("detonator.fired", "Detonated {count} TNT.");
        chat.put("detonator.denied.disabled", "&cThe detonator is turned off.&r");
        chat.put("launch.defused", "&aDefused the nuke.&r");
        chat.put(CONFIG_SAVED, "&f{setting}&r &achanged&7 from &f{old}&r &7to &f{new}&r&7.");
        chat.put("launch.denied.no_fuel", "&cThis launcher needs {count} {item}.&r");
        chat.put("launch.denied.cooldown", "&cWait {seconds}s before launching again.&r");
        chat.put("launch.denied.spectator", "&cSpectators cannot launch TNT.&r");
        chat.put("launch.denied.toggled", "&cYour launching is turned off. Use /brimstone toggle launching on.&r");
        chat.put("launch.denied.disabled", "&cTNT launches are turned off.&r");
        chat.put("launch.denied.no_permission", "&cYou do not have permission to use this launcher.&r");
        chat.put("launch.limit.player", "&cYou have reached your active TNT limit.&r");
        chat.put("launch.limit.world", "&cThis world has reached its active TNT limit.&r");
        chat.put("launch.limit.server", "&cThe server has reached its active TNT limit.&r");
        chat.put("access.denied.world", "&cYou cannot launch TNT in this world.&r");
        chat.put("access.denied.protection", "&cYou cannot launch TNT in this protected area.&r");
        chat.put("craft.denied.no_permission", "&cYou do not have permission to craft this TNT.&r");
        chat.put("craft.denied.world", "&cYou cannot craft TNT in this world.&r");
        return chat;
    }

    public static MessageCatalog catalog() {
        MessageCatalog.Builder builder = MessageCatalog.builder("en_US");
        english().forEach((id, value) -> builder.add(value.contains("{prefix}")
                ? TextKey.ofOptional(id, value, "prefix") : TextKey.of(id, value)));
        builder.addAll(DirectorMessages.keys());
        builder.addAll(BukkitLanguageMessages.keys());
        builder.addAll(BukkitDebugMessages.keys());
        builder.addAll(BukkitConfigMessages.keys());
        builder.add(BukkitConfigMessages.ADJUST);
        return builder.build();
    }

    public static TextKey settingName(String path) {
        SettingText setting = requireSetting(path);
        return TextKey.of(settingNameKey(path), setting.name());
    }

    public static TextKey settingDescription(String path) {
        SettingText setting = requireSetting(path);
        return TextKey.of(settingDescriptionKey(path), setting.description());
    }

    private static String settingNameKey(String path) {
        return "gui.setting." + path + ".name";
    }

    private static String settingDescriptionKey(String path) {
        return "gui.setting." + path + ".description";
    }

    private static SettingText requireSetting(String path) {
        SettingText setting = SETTINGS_BY_PATH.get(path);
        if (setting == null) {
            throw new IllegalArgumentException("No editor text for setting " + path);
        }
        return setting;
    }

    private static Map<String, SettingText> settingsByPath() {
        Map<String, SettingText> settings = new LinkedHashMap<>();
        for (SettingText setting : SETTINGS) {
            settings.put(setting.path(), setting);
        }
        return Collections.unmodifiableMap(settings);
    }

    public record SettingText(String path, String name, String description) {
    }
}
