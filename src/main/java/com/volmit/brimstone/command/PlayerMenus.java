package com.volmit.brimstone.command;

import art.arcane.volmlib.util.config.ConfigEditorDocument;
import art.arcane.volmlib.util.localization.MessageArgs;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.volmit.brimstone.Brimstone;
import com.volmit.brimstone.config.ConfigPreset;
import com.volmit.brimstone.config.RuntimeConfig;
import com.volmit.brimstone.config.TntDefinition;
import com.volmit.brimstone.gameplay.PlayerPreferences;
import com.volmit.brimstone.presentation.ChoiceMenu;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.logging.Level;

public final class PlayerMenus {
    private final Brimstone plugin;

    public PlayerMenus(Brimstone plugin) {
        this.plugin = plugin;
    }

    public void launchers(Player player) {
        RuntimeConfig config = plugin.configuration().runtime();
        List<ChoiceMenu.Option> options = new ArrayList<>();
        boolean give = player.hasPermission("brimstone.give");
        for (TntDefinition definition : config.definitions().values()) {
            List<String> lore = new ArrayList<>();
            for (String line : LauncherInfo.lines(plugin, player, definition)) {
                lore.add(line);
            }
            lore.add("");
            lore.add(text(player, give ? "menu.launcher.take" : "menu.launcher.details", MessageArgs.empty()));
            ItemStack icon = ChoiceMenu.icon(Material.TNT, ChatColor.translateAlternateColorCodes('&', definition.name()), lore, false);
            options.add(new ChoiceMenu.Option(icon, click -> {
                if (give) {
                    plugin.tnt().give(click.player(), definition.id(), click.shift() ? 16 : 1);
                    plugin.commandSound(click.player(), true);
                } else {
                    LauncherInfo.send(plugin, click.player(), definition);
                    click.player().closeInventory();
                }
            }));
        }
        List<ChoiceMenu.Option> footer = new ArrayList<>();
        if (player.hasPermission("brimstone.toggle")) {
            for (PlayerPreferences.Toggle toggle : PlayerPreferences.Toggle.values()) {
                footer.add(toggleOption(player, toggle));
            }
        }
        plugin.menus().open(player, new ChoiceMenu.Page(text(player, "menu.launchers.title", MessageArgs.empty()), options, footer, null));
    }

    Consumer<Player> choice(List<String> path, List<String> values) {
        return player -> {
            String current = current(path);
            List<ChoiceMenu.Option> options = new ArrayList<>();
            for (String value : values) {
                boolean selected = value.equalsIgnoreCase(current);
                ItemStack icon = ChoiceMenu.icon(selected ? Material.LIME_DYE : Material.GRAY_DYE, ChatColor.WHITE + value,
                        List.of(text(player, selected ? "menu.picker.selected" : "menu.picker.choose", MessageArgs.empty())), selected);
                options.add(new ChoiceMenu.Option(icon, click -> apply(click.player(), path, new JsonPrimitive(value), returnToEditor())));
            }
            open(player, path, options, List.of());
        };
    }

    Consumer<Player> material(List<String> path) {
        return player -> {
            String current = current(path);
            List<ChoiceMenu.Option> options = new ArrayList<>();
            Material held = player.getInventory().getItemInMainHand().getType();
            if (!held.isAir() && held.isItem()) {
                options.add(new ChoiceMenu.Option(ChoiceMenu.icon(held, text(player, "menu.picker.held", MessageArgs.builder()
                        .untrusted("item", held.name()).build()), List.of(), false),
                        click -> apply(click.player(), path, new JsonPrimitive(held.name()), returnToEditor())));
            }
            Material selected = current == null || current.isBlank() ? null : Material.matchMaterial(current);
            if (selected != null && selected.isItem()) {
                options.add(new ChoiceMenu.Option(ChoiceMenu.icon(selected, text(player, "menu.picker.current", MessageArgs.builder()
                        .untrusted("item", selected.name()).build()), List.of(), true), click -> { }));
            }
            options.add(new ChoiceMenu.Option(ChoiceMenu.icon(Material.NAME_TAG, text(player, "menu.picker.type", MessageArgs.empty()),
                    List.of(), false), click -> plugin.configEditor().edit(click.player(), path, returnToEditor())));
            open(player, path, options, List.of());
        };
    }

    Consumer<Player> worlds(List<String> path) {
        return player -> {
            Set<String> selected = new LinkedHashSet<>(plugin.configuration().runtime().access().worlds());
            List<ChoiceMenu.Option> options = new ArrayList<>();
            for (World world : plugin.getServer().getWorlds()) {
                String name = world.getName();
                boolean included = selected.stream().anyMatch(value -> value.equalsIgnoreCase(name));
                Material icon = switch (world.getEnvironment()) {
                    case NETHER -> Material.NETHERRACK;
                    case THE_END -> Material.END_STONE;
                    default -> Material.GRASS_BLOCK;
                };
                options.add(new ChoiceMenu.Option(ChoiceMenu.icon(icon, ChatColor.WHITE + name, List.of(text(player,
                        included ? "menu.picker.included" : "menu.picker.excluded", MessageArgs.empty())), included), click -> {
                    Set<String> next = new LinkedHashSet<>(plugin.configuration().runtime().access().worlds());
                    if (!next.removeIf(value -> value.equalsIgnoreCase(name))) {
                        next.add(name);
                    }
                    JsonArray array = new JsonArray();
                    next.forEach(array::add);
                    apply(click.player(), path, array, worlds(path));
                }));
            }
            options.add(new ChoiceMenu.Option(ChoiceMenu.icon(Material.NAME_TAG, text(player, "menu.picker.type", MessageArgs.empty()),
                    List.of(), false), click -> plugin.configEditor().edit(click.player(), path, returnToEditor())));
            open(player, path, options, List.of());
        };
    }

    void presets(Player player) {
        List<ChoiceMenu.Option> options = new ArrayList<>();
        for (ConfigPreset preset : ConfigPreset.values()) {
            List<String> lore = new ArrayList<>();
            lore.add(text(player, "preset." + preset.id() + ".description", MessageArgs.empty()));
            preset.changes().forEach((path, value) -> lore.add(ChatColor.GRAY + String.join(".", path) + " = " + ChatColor.WHITE + value));
            Material icon = switch (preset) {
                case SURVIVAL -> Material.IRON_SWORD;
                case LOW_PARTICLES -> Material.GLASS_PANE;
                case CELEBRATION -> Material.FIREWORK_ROCKET;
            };
            options.add(new ChoiceMenu.Option(ChoiceMenu.icon(icon, text(player, "preset." + preset.id() + ".name", MessageArgs.empty()), lore, false),
                    click -> {
                        click.player().closeInventory();
                        plugin.applyPreset(click.player(), preset);
                    }));
        }
        plugin.menus().open(player, new ChoiceMenu.Page(text(player, "menu.presets.title", MessageArgs.empty()), options, List.of(),
                returnToEditor()));
    }

    private ChoiceMenu.Option toggleOption(Player player, PlayerPreferences.Toggle toggle) {
        boolean enabled = plugin.tnt().preferences().enabled(player.getUniqueId(), toggle);
        Material icon = switch (toggle) {
            case LAUNCHING -> Material.TNT;
            case NOTICES -> Material.OAK_SIGN;
            case SOUNDS -> Material.NOTE_BLOCK;
        };
        String state = text(player, enabled ? "status.state.enabled" : "status.state.disabled", MessageArgs.empty());
        return new ChoiceMenu.Option(ChoiceMenu.icon(icon, text(player, "toggle." + toggle.id(), MessageArgs.empty()),
                List.of(text(player, "menu.toggle.state", MessageArgs.builder().trusted("state", state).build())), enabled), click -> {
            plugin.tnt().preferences().set(click.player(), toggle, !enabled);
            plugin.commandSound(click.player(), true);
            launchers(click.player());
        });
    }

    private void open(Player player, List<String> path, List<ChoiceMenu.Option> options, List<ChoiceMenu.Option> footer) {
        String title = text(player, "menu.picker.title", MessageArgs.builder().untrusted("setting", String.join(".", path)).build());
        plugin.menus().open(player, new ChoiceMenu.Page(title, options, footer, returnToEditor()));
    }

    private void apply(Player player, List<String> path, JsonElement value, Consumer<Player> after) {
        ConfigEditorDocument document;
        try {
            document = plugin.configuration().loadEditorDocument();
        } catch (IOException exception) {
            plugin.getLogger().log(Level.SEVERE, "Could not read brimstone.toml for " + String.join(".", path), exception);
            plugin.feedback(player, "command.feedback.failed", MessageArgs.empty(), false);
            return;
        }
        plugin.configEditor().apply(player, document.edit(path, value), after);
    }

    private String current(List<String> path) {
        try {
            JsonElement value = plugin.configuration().loadEditorDocument().value(path);
            return value == null || !value.isJsonPrimitive() ? null : value.getAsString();
        } catch (IOException | RuntimeException exception) {
            return null;
        }
    }

    private Consumer<Player> returnToEditor() {
        return returned -> plugin.configEditor().open(returned);
    }

    private String text(CommandSender sender, String key, MessageArgs arguments) {
        return plugin.language().render(sender, key, arguments).legacy();
    }
}
