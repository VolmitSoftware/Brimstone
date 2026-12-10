package com.volmit.brimstone.command;

import art.arcane.volmlib.util.config.BukkitConfigEditor;
import art.arcane.volmlib.util.config.BukkitConfigMessages;
import art.arcane.volmlib.util.localization.MessageArgs;
import art.arcane.volmlib.util.localization.TextKey;
import art.arcane.volmlib.util.plugin.ComponentText;
import com.volmit.brimstone.Brimstone;
import com.volmit.brimstone.config.TntDefinition;
import com.volmit.brimstone.localization.BrimstoneMessages;
import com.volmit.brimstone.presentation.BrimstoneTheme;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

public final class ConfigEditorLayout {
    private static final TextKey TITLE = TextKey.of("gui.title", "Brimstone › Configuration");
    private static final TextKey LANGUAGES_NAME = TextKey.of("gui.languages.name", "Languages");
    private static final TextKey LANGUAGES_DESCRIPTION = TextKey.of("gui.languages.description",
            "Edit the messages of every installed language.");
    private static final TextKey PRESETS_NAME = TextKey.of("gui.presets.name", "Presets");
    private static final TextKey PRESETS_DESCRIPTION = TextKey.of("gui.presets.description",
            "Apply a group of settings for survival, low particles, or celebrations.");
    private static final List<String> DEFINITIONS = List.of("definitions");

    private ConfigEditorLayout() {
    }

    public static BukkitConfigEditor register(Brimstone plugin) {
        BukkitConfigEditor editor = BukkitConfigEditor.register(plugin, new BukkitConfigEditor.Options(
                () -> plugin.configuration().loadEditorDocument(),
                plugin::applyEditorEdit,
                new BukkitConfigEditor.Presentation("brimstone.config", BrimstoneTheme.theme(),
                        plugin.language().directorResolver())));
        editor.configureFeedback(new BukkitConfigEditor.Feedback(
                false,
                (player, change) -> saved(plugin, player, change),
                (player, key, arguments) -> {
                    if (key.equals(BukkitConfigMessages.FAILED)) {
                        plugin.commandSound(player, false);
                    }
                    return plugin.language().render(player, key, arguments);
                }));
        Map<String, BukkitConfigEditor.EntryPresentation> entries = entries(plugin);
        Map<String, Function<List<String>, Consumer<Player>>> pickers = pickers(plugin.playerMenus());
        BukkitConfigEditor.RootShortcut languages = new BukkitConfigEditor.RootShortcut(LANGUAGES_NAME,
                LANGUAGES_DESCRIPTION, Material.BOOKSHELF,
                player -> plugin.languageSwitcher().openEditor(player, returned -> plugin.configEditor().open(returned)));
        BukkitConfigEditor.RootShortcut presets = new BukkitConfigEditor.RootShortcut(PRESETS_NAME, PRESETS_DESCRIPTION,
                Material.KNOWLEDGE_BOOK, player -> plugin.playerMenus().presets(player));
        editor.configureDynamicSections(Set.of(DEFINITIONS));
        editor.configureLayout(new BukkitConfigEditor.EditorLayout(TITLE, path -> presentation(entries, pickers, path),
                List.of(languages, presets)));
        return editor;
    }

    static BukkitConfigEditor.EntryPresentation presentation(Map<String, BukkitConfigEditor.EntryPresentation> entries,
                                                             List<String> path) {
        return presentation(entries, Map.of(), path);
    }

    static BukkitConfigEditor.EntryPresentation presentation(Map<String, BukkitConfigEditor.EntryPresentation> entries,
                                                             Map<String, Function<List<String>, Consumer<Player>>> pickers,
                                                             List<String> path) {
        String key;
        if (path.size() >= 2 && path.getFirst().equals("definitions")) {
            if (path.size() == 2) {
                BukkitConfigEditor.EntryPresentation section = entries.get("definitions");
                return new BukkitConfigEditor.EntryPresentation(TextKey.of("gui.launcher." + path.get(1), path.get(1)),
                        section.description(), Material.TNT, 0, null, null, null);
            }
            if (path.size() != 3) {
                return null;
            }
            key = "definitions.entry." + path.get(2);
        } else {
            key = String.join(".", path);
        }
        BukkitConfigEditor.EntryPresentation entry = entries.get(key);
        Function<List<String>, Consumer<Player>> picker = pickers.get(key);
        if (entry == null || picker == null) {
            return entry;
        }
        return new BukkitConfigEditor.EntryPresentation(entry.name(), entry.description(), entry.icon(), entry.order(),
                entry.numeric(), entry.inputGuidance(), picker.apply(List.copyOf(path)));
    }

    static Map<String, Function<List<String>, Consumer<Player>>> pickers(PlayerMenus menus) {
        Map<String, Function<List<String>, Consumer<Player>>> pickers = new LinkedHashMap<>();
        pickers.put("presentation.denialChannel", path -> menus.choice(path, List.of("ACTION_BAR", "CHAT", "OFF")));
        pickers.put("access.worldMode", path -> menus.choice(path, List.of("ALL", "ALLOWLIST", "DENYLIST")));
        pickers.put("access.worldGuard", path -> menus.choice(path, List.of("AUTO", "REQUIRED", "DISABLED")));
        pickers.put("access.worlds", menus::worlds);
        pickers.put("gameplay.fuelMaterial", menus::material);
        pickers.put("nuke.defuseItem", menus::material);
        pickers.put("definitions.entry.effect", path -> menus.choice(path, TntDefinition.EFFECTS));
        pickers.put("definitions.entry.craftingMaterial", menus::material);
        pickers.put("definitions.entry.fuelMaterial", menus::material);
        return Collections.unmodifiableMap(pickers);
    }

    static Map<String, BukkitConfigEditor.EntryPresentation> entries(Brimstone plugin) {
        Map<String, BukkitConfigEditor.EntryPresentation> entries = new LinkedHashMap<>();
        int order = 0;
        setting(entries, "general", Material.COMMAND_BLOCK, order++, null);
        setting(entries, "metrics", Material.CHEST, order++, null);
        setting(entries, "presentation", Material.PAINTING, order++, null);
        setting(entries, "hotReload", Material.COMPARATOR, order++, null);
        setting(entries, "debug", Material.SPYGLASS, order++, null);
        setting(entries, "gameplay", Material.CRAFTING_TABLE, order++, null);
        setting(entries, "access", Material.IRON_DOOR, order++, null);
        setting(entries, "limits", Material.HOPPER, order++, null);
        setting(entries, "effects", Material.FIREWORK_ROCKET, order++, null);
        setting(entries, "sounds", Material.NOTE_BLOCK, order++, null);
        setting(entries, "regeneration", Material.MOSSY_COBBLESTONE, order++, null);
        setting(entries, "nuke", Material.NETHER_STAR, order++, null);
        setting(entries, "detonator", Material.TRIPWIRE_HOOK, order++, null);
        setting(entries, "definitions", Material.TNT, order, null);

        setting(entries, "general.enabled", Material.LIME_DYE, 0, null);
        entries.put("general.language", new BukkitConfigEditor.EntryPresentation(
                BrimstoneMessages.settingName("general.language"), BrimstoneMessages.settingDescription("general.language"),
                Material.WRITABLE_BOOK, 1, null, null, plugin == null ? null : localePicker(plugin)));
        setting(entries, "general.updateNotifications", Material.LIME_DYE, 2, null);
        setting(entries, "metrics.enabled", Material.LIME_DYE, 0, null);
        setting(entries, "presentation.splashScreen", Material.LIME_DYE, 0, null);
        setting(entries, "presentation.alternateSplashes", Material.LIME_DYE, 1, null);
        setting(entries, "presentation.commandSounds", Material.LIME_DYE, 2, null);
        setting(entries, "presentation.denialChannel", Material.OAK_SIGN, 3, null);
        setting(entries, "hotReload.enabled", Material.LIME_DYE, 0, null);
        setting(entries, "hotReload.pollIntervalMillis", Material.COMPARATOR, 1, numeric(250, 250, 60_000));
        setting(entries, "hotReload.cooldownMillis", Material.COMPARATOR, 2, numeric(250, 250, 60_000));
        setting(entries, "hotReload.notifyOperators", Material.LIME_DYE, 3, null);
        setting(entries, "debug.uploadEnabled", Material.LIME_DYE, 0, null);
        setting(entries, "gameplay.craftingEnabled", Material.LIME_DYE, 0, null);
        setting(entries, "gameplay.cooldownTicks", Material.COMPARATOR, 1, numeric(10, 0, 72_000));
        setting(entries, "gameplay.fuelMaterial", Material.NAME_TAG, 2, null);
        setting(entries, "gameplay.fuelCount", Material.COMPARATOR, 3, numeric(1, 0, 64));
        setting(entries, "gameplay.spectatorLaunching", Material.LIME_DYE, 4, null);
        setting(entries, "gameplay.placeableLaunchers", Material.LIME_DYE, 5, null);
        setting(entries, "gameplay.dispenserLaunchers", Material.LIME_DYE, 6, null);
        setting(entries, "access.worldMode", Material.NAME_TAG, 0, null);
        setting(entries, "access.worlds", Material.WRITABLE_BOOK, 1, null);
        setting(entries, "access.worldGuard", Material.NAME_TAG, 2, null);
        setting(entries, "access.protectionPlugins", Material.LIME_DYE, 3, null);
        setting(entries, "limits.tntPerPlayer", Material.COMPARATOR, 0, numeric(1, 0, 10_000));
        setting(entries, "limits.tntPerWorld", Material.COMPARATOR, 1, numeric(1, 0, 10_000));
        setting(entries, "limits.tntPerServer", Material.COMPARATOR, 2, numeric(1, 0, 10_000));
        setting(entries, "limits.secondaryPerPlayer", Material.COMPARATOR, 3, numeric(1, 0, 50_000));
        setting(entries, "limits.secondaryPerWorld", Material.COMPARATOR, 4, numeric(1, 0, 50_000));
        setting(entries, "limits.secondaryPerServer", Material.COMPARATOR, 5, numeric(1, 0, 50_000));
        setting(entries, "effects.trailIntervalTicks", Material.COMPARATOR, 0, numeric(1, 1, 200));
        setting(entries, "effects.trailParticles", Material.COMPARATOR, 1, numeric(1, 0, 256));
        setting(entries, "effects.burstParticles", Material.COMPARATOR, 2, numeric(10, 0, 4096));
        setting(entries, "effects.particlesPerTick", Material.COMPARATOR, 3, numeric(64, 0, 65_536));
        setting(entries, "effects.secondaryLifetimeTicks", Material.COMPARATOR, 4, numeric(20, 1, 72_000));
        setting(entries, "effects.creeperAI", Material.LIME_DYE, 5, null);
        setting(entries, "effects.countdown", Material.LIME_DYE, 6, null);
        setting(entries, "sounds.enabled", Material.LIME_DYE, 0, null);
        setting(entries, "sounds.volume", Material.COMPARATOR, 1, numeric(0.1, 0, 2));
        setting(entries, "sounds.launch", Material.LIME_DYE, 2, null);
        setting(entries, "sounds.flight", Material.LIME_DYE, 3, null);
        setting(entries, "sounds.detonation", Material.LIME_DYE, 4, null);
        setting(entries, "regeneration.delayTicks", Material.COMPARATOR, 0, numeric(20, 20, 72_000));
        setting(entries, "regeneration.blocksPerTick", Material.COMPARATOR, 1, numeric(1, 1, 512));
        setting(entries, "nuke.craterRadius", Material.COMPARATOR, 0, numeric(1, 0, 32));
        setting(entries, "nuke.layerTicks", Material.COMPARATOR, 1, numeric(1, 1, 20));
        setting(entries, "nuke.siren", Material.LIME_DYE, 2, null);
        setting(entries, "nuke.defusable", Material.LIME_DYE, 3, null);
        setting(entries, "nuke.defuseItem", Material.SHEARS, 4, null);
        setting(entries, "detonator.enabled", Material.LIME_DYE, 0, null);
        setting(entries, "detonator.range", Material.COMPARATOR, 1, numeric(8, 8, 256));
        setting(entries, "detonator.crafting", Material.LIME_DYE, 2, null);
        setting(entries, "detonator.cooldownTicks", Material.COMPARATOR, 3, numeric(10, 0, 1200));
        setting(entries, "definitions.entry.effect", Material.NAME_TAG, 0, null);
        setting(entries, "definitions.entry.name", Material.NAME_TAG, 1, null);
        setting(entries, "definitions.entry.lore", Material.WRITABLE_BOOK, 2, null);
        setting(entries, "definitions.entry.velocity", Material.COMPARATOR, 3, numeric(0.1, 0, 4));
        setting(entries, "definitions.entry.lift", Material.COMPARATOR, 4, numeric(0.1, 0, 2));
        setting(entries, "definitions.entry.radius", Material.COMPARATOR, 5, numeric(0.5, 0, 16));
        setting(entries, "definitions.entry.fire", Material.LIME_DYE, 6, null);
        setting(entries, "definitions.entry.fuseTicks", Material.COMPARATOR, 7, numeric(10, 1, 1200));
        setting(entries, "definitions.entry.craftingMaterial", Material.NAME_TAG, 8, null);
        setting(entries, "definitions.entry.craftingCount", Material.COMPARATOR, 9, numeric(1, 0, 8));
        setting(entries, "definitions.entry.fuelMaterial", Material.NAME_TAG, 10, null);
        setting(entries, "definitions.entry.fuelCount", Material.COMPARATOR, 11, numeric(1, -1, 64));
        setting(entries, "definitions.entry.breakBlocks", Material.LIME_DYE, 12, null);
        setting(entries, "definitions.entry.damageEntities", Material.LIME_DYE, 13, null);
        setting(entries, "definitions.entry.regenerate", Material.LIME_DYE, 14, null);
        return Collections.unmodifiableMap(entries);
    }

    public static String compact(String value) {
        if (value == null || value.isBlank()) {
            return "(empty)";
        }
        return value.length() <= 120 ? value : value.substring(0, 117) + "…";
    }

    private static Consumer<Player> localePicker(Brimstone plugin) {
        return player -> plugin.languageSwitcher().command(player, new String[]{"server"});
    }

    private static ComponentText saved(Brimstone plugin, Player player, BukkitConfigEditor.Change change) {
        plugin.commandSound(player, true);
        return plugin.language().render(player, BrimstoneMessages.CONFIG_SAVED, MessageArgs.builder()
                .untrusted("setting", change.setting())
                .untrusted("old", compact(change.before()))
                .untrusted("new", compact(change.after()))
                .build());
    }

    private static BukkitConfigEditor.NumericControl numeric(double step, double minimum, double maximum) {
        return new BukkitConfigEditor.NumericControl(step, minimum, maximum);
    }

    private static void setting(Map<String, BukkitConfigEditor.EntryPresentation> entries, String path, Material icon,
                                int order, BukkitConfigEditor.NumericControl numeric) {
        entries.put(path, new BukkitConfigEditor.EntryPresentation(BrimstoneMessages.settingName(path),
                BrimstoneMessages.settingDescription(path), icon, order, numeric, null, null));
    }
}
