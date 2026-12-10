package com.volmit.brimstone.command;

import art.arcane.volmlib.util.director.help.DirectorMiniMenu;
import art.arcane.volmlib.util.localization.MessageArgs;
import art.arcane.volmlib.util.plugin.ComponentText;
import com.volmit.brimstone.Brimstone;
import com.volmit.brimstone.config.TntDefinition;
import com.volmit.brimstone.presentation.BrimstoneTheme;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class LauncherInfo {
    private LauncherInfo() {
    }

    static List<String> lines(Brimstone plugin, CommandSender sender, TntDefinition definition) {
        List<String> lines = new ArrayList<>();
        for (ComponentText line : components(plugin, sender, definition)) {
            lines.add(line.legacy());
        }
        return lines;
    }

    static List<ComponentText> components(Brimstone plugin, CommandSender sender, TntDefinition definition) {
        List<ComponentText> lines = new ArrayList<>();
        lines.add(render(plugin, sender, "info.effect", MessageArgs.builder()
                .untrusted("effect", definition.effect()).untrusted("id", definition.id()).build()));
        lines.add(render(plugin, sender, "info.blast", MessageArgs.builder()
                .untrusted("radius", number(definition.radius()))
                .untrusted("fuse", number(definition.fuseTicks() / 20.0))
                .trusted("fire", state(plugin, sender, definition.fire())).build()));
        lines.add(render(plugin, sender, "info.motion", MessageArgs.builder()
                .untrusted("velocity", number(definition.velocity())).untrusted("lift", number(definition.lift())).build()));
        lines.add(render(plugin, sender, "info.fuel", MessageArgs.builder()
                .untrusted("count", definition.fuelCount()).untrusted("item", itemName(definition.fuelMaterial())).build()));
        if (definition.craftingCount() > 0 && plugin.configuration().runtime().craftingEnabled()) {
            lines.add(render(plugin, sender, "info.recipe", MessageArgs.builder()
                    .untrusted("count", definition.craftingCount()).untrusted("item", itemName(definition.craftingMaterial())).build()));
        } else {
            lines.add(render(plugin, sender, "info.recipe_none", MessageArgs.empty()));
        }
        lines.add(render(plugin, sender, "info.flags", MessageArgs.builder()
                .trusted("blocks", state(plugin, sender, definition.breakBlocks()))
                .trusted("entities", state(plugin, sender, definition.damageEntities()))
                .trusted("regenerate", state(plugin, sender, definition.regenerate())).build()));
        return lines;
    }

    static void send(Brimstone plugin, CommandSender sender, TntDefinition definition) {
        List<String> entries = new ArrayList<>();
        for (ComponentText line : components(plugin, sender, definition)) {
            entries.add(BrimstoneTheme.entry(line).miniMessage());
        }
        String title = ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&', definition.name()));
        DirectorMiniMenu.ContentMenu menu = new DirectorMiniMenu.ContentMenu(title, "/brimstone info " + definition.id(),
                "/brimstone list", entries, "", 1, entries.size());
        DirectorMiniMenu.deliverContent(sender, menu, BrimstoneTheme.theme(), plugin.language().directorResolver());
    }

    static ComponentText card(Brimstone plugin, CommandSender sender, TntDefinition definition) {
        ComponentText hover = ComponentText.empty();
        List<ComponentText> lines = components(plugin, sender, definition);
        for (int index = 0; index < lines.size(); index++) {
            hover = hover.append(index == 0 ? lines.get(index) : ComponentText.literal("\n").append(lines.get(index)));
        }
        ComponentText line = render(plugin, sender, "list.entry", MessageArgs.builder()
                .untrusted("name", ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&', definition.name())))
                .untrusted("id", definition.id()).untrusted("effect", definition.effect()).build());
        return line.hover(hover).clickRunCommand("/brimstone info " + definition.id());
    }

    static String itemName(Material material) {
        return material.name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    private static ComponentText render(Brimstone plugin, CommandSender sender, String key, MessageArgs arguments) {
        return plugin.language().render(sender, key, arguments);
    }

    private static String state(Brimstone plugin, CommandSender sender, boolean enabled) {
        return plugin.language().render(sender, enabled ? "status.state.enabled" : "status.state.disabled", MessageArgs.empty())
                .miniMessage();
    }

    private static String number(double value) {
        return value == Math.rint(value) ? Long.toString((long) value) : String.format(Locale.ROOT, "%.2f", value)
                .replaceAll("0+$", "").replaceAll("\\.$", "");
    }
}
