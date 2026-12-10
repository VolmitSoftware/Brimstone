package com.volmit.brimstone.command;

import art.arcane.volmlib.util.config.BukkitConfigEditor;
import com.volmit.brimstone.config.BrimstoneConfig;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

final class ConfigEditorLayoutTest {
    private static final Map<String, BukkitConfigEditor.EntryPresentation> ENTRIES = ConfigEditorLayout.entries(null);

    @Test
    void everyConfigurationKeyHasAnEditorEntry() {
        List<String> missing = new ArrayList<>();
        for (Field section : BrimstoneConfig.class.getFields()) {
            if (Modifier.isStatic(section.getModifiers())) {
                continue;
            }
            check(missing, List.of(section.getName()));
            if (section.getName().equals("definitions")) {
                check(missing, List.of("definitions", "notch"));
                for (Field field : BrimstoneConfig.Definition.class.getFields()) {
                    check(missing, List.of("definitions", "notch", field.getName()));
                }
                continue;
            }
            for (Field field : section.getType().getFields()) {
                if (!Modifier.isStatic(field.getModifiers())) {
                    check(missing, List.of(section.getName(), field.getName()));
                }
            }
        }
        assertEquals(List.of(), missing);
    }

    @Test
    void categoriesUseTheSharedMaterialsAndLaunchersShowAsTnt() {
        assertEquals(Material.COMMAND_BLOCK, ENTRIES.get("general").icon());
        assertEquals(Material.PAINTING, ENTRIES.get("presentation").icon());
        assertEquals(Material.COMPARATOR, ENTRIES.get("hotReload").icon());
        assertEquals(Material.SPYGLASS, ENTRIES.get("debug").icon());
        assertEquals(Material.TNT, ConfigEditorLayout.presentation(ENTRIES, List.of("definitions", "rainbow")).icon());
        assertNull(ConfigEditorLayout.presentation(ENTRIES, List.of("definitions", "rainbow", "velocity", "extra")));
    }

    @Test
    void savedValuesAreShortenedForChat() {
        assertEquals("(empty)", ConfigEditorLayout.compact(""));
        assertEquals(118, ConfigEditorLayout.compact("x".repeat(200)).length());
    }

    @Test
    void pickersBindToTheEditedPathAndLeaveOtherEntriesAlone() {
        PlayerMenus menus = mock(PlayerMenus.class);
        List<List<String>> requested = new ArrayList<>();
        when(menus.choice(any(), any())).thenAnswer(invocation -> {
            requested.add(invocation.getArgument(0));
            return (Consumer<Player>) player -> { };
        });
        when(menus.material(any())).thenAnswer(invocation -> (Consumer<Player>) player -> { });
        Map<String, Function<List<String>, Consumer<Player>>> pickers = ConfigEditorLayout.pickers(menus);
        assertNotNull(ConfigEditorLayout.presentation(ENTRIES, pickers, List.of("definitions", "rainbow", "effect")).action());
        assertNotNull(ConfigEditorLayout.presentation(ENTRIES, pickers, List.of("access", "worldMode")).action());
        assertNotNull(ConfigEditorLayout.presentation(ENTRIES, pickers, List.of("nuke", "defuseItem")).action());
        assertNull(ConfigEditorLayout.presentation(ENTRIES, pickers, List.of("general", "enabled")).action());
        assertEquals(List.of(List.of("definitions", "rainbow", "effect"), List.of("access", "worldMode")), requested);
        assertEquals(Material.NOTE_BLOCK, ENTRIES.get("sounds").icon());
        assertEquals(Material.MOSSY_COBBLESTONE, ENTRIES.get("regeneration").icon());
        assertEquals(Material.NETHER_STAR, ENTRIES.get("nuke").icon());
        assertEquals(Material.TRIPWIRE_HOOK, ENTRIES.get("detonator").icon());
    }

    private static void check(List<String> missing, List<String> path) {
        if (ConfigEditorLayout.presentation(ENTRIES, path) == null) {
            missing.add(String.join(".", path));
        }
    }
}
