package com.volmit.brimstone.gameplay;

import com.volmit.brimstone.config.BrimstoneConfig;
import com.volmit.brimstone.config.RuntimeConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.CraftingRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TntAccessTest {
    private BrimstoneConfig source;
    private AtomicReference<RuntimeConfig> configuration;
    private TntService service;
    private List<String> feedback;
    private PlacedLaunchers placed;

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
        JavaPlugin plugin = MockBukkit.createMockPlugin();
        source = new BrimstoneConfig();
        configuration = new AtomicReference<>(RuntimeConfig.from(source));
        RecordingFeedback recording = new RecordingFeedback();
        feedback = recording.denials;
        service = RecordingFeedback.service(plugin, configuration::get, recording);
        placed = new PlacedLaunchers(plugin, configuration::get, service);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void automaticCrafterCannotProduceLauncherItems() {
        CrafterCraftEvent tagged = mock(CrafterCraftEvent.class);
        CraftingRecipe launcherRecipe = recipe(service.createItem("notch", 1));
        when(tagged.getRecipe()).thenReturn(launcherRecipe);
        service.onAutomatedCraft(tagged);
        verify(tagged).setCancelled(true);

        CrafterCraftEvent vanilla = mock(CrafterCraftEvent.class);
        CraftingRecipe vanillaRecipe = recipe(new ItemStack(Material.TNT));
        when(vanilla.getRecipe()).thenReturn(vanillaRecipe);
        service.onAutomatedCraft(vanilla);
        verify(vanilla, never()).setCancelled(true);
    }

    @Test
    void launcherPlacementNeedsThePlacePermission() {
        ItemStack launcher = service.createItem("notch", 1);
        Player player = mock(Player.class);
        when(player.hasPermission("brimstone.launch")).thenReturn(true);
        when(player.hasPermission("brimstone.launch.notch")).thenReturn(true);
        BlockPlaceEvent place = mock(BlockPlaceEvent.class);
        when(place.getItemInHand()).thenReturn(launcher);
        when(place.getPlayer()).thenReturn(player);
        placed.onPlace(place);
        verify(place).setCancelled(true);
    }

    @Test
    void disabledPlaceableLaunchersCannotBePlaced() {
        source.gameplay.placeableLaunchers = false;
        configuration.set(RuntimeConfig.from(source));
        Player player = mock(Player.class);
        when(player.hasPermission(org.mockito.ArgumentMatchers.anyString())).thenReturn(true);
        BlockPlaceEvent place = mock(BlockPlaceEvent.class);
        when(place.getItemInHand()).thenReturn(service.createItem("notch", 1));
        when(place.getPlayer()).thenReturn(player);
        placed.onPlace(place);
        verify(place).setCancelled(true);
    }

    @Test
    void disabledDispenserLaunchersKeepTheItemInTheDispenser() {
        source.gameplay.dispenserLaunchers = false;
        configuration.set(RuntimeConfig.from(source));
        org.bukkit.block.Block block = mock(org.bukkit.block.Block.class);
        when(block.getType()).thenReturn(Material.DISPENSER);
        BlockDispenseEvent dispense = mock(BlockDispenseEvent.class);
        when(dispense.getItem()).thenReturn(service.createItem("notch", 1));
        when(dispense.getBlock()).thenReturn(block);
        placed.onDispense(dispense);
        verify(dispense).setCancelled(true);
        verify(block, never()).getState();
    }

    @Test
    void vanillaTntPlacementAndDispensingRemainAvailable() {
        ItemStack vanilla = new ItemStack(Material.TNT);
        BlockPlaceEvent place = mock(BlockPlaceEvent.class);
        when(place.getItemInHand()).thenReturn(vanilla);
        when(place.getBlockPlaced()).thenReturn(MockBukkit.getMock().addSimpleWorld("vanilla").getBlockAt(0, 64, 0));
        placed.onPlace(place);
        verify(place, never()).setCancelled(true);
        org.bukkit.block.Block block = mock(org.bukkit.block.Block.class);
        when(block.getType()).thenReturn(Material.DISPENSER);
        BlockDispenseEvent dispense = mock(BlockDispenseEvent.class);
        when(dispense.getItem()).thenReturn(vanilla);
        when(dispense.getBlock()).thenReturn(block);
        placed.onDispense(dispense);
        verify(dispense, never()).setCancelled(true);
    }

    @Test
    void vanillaTntPlacedWhereALauncherWasRemovedStaysVanilla() {
        org.bukkit.block.Block block = MockBukkit.getMock().addSimpleWorld("stale").getBlockAt(4, 64, 4);
        block.setType(Material.TNT);
        Player player = mock(Player.class);
        when(player.hasPermission(org.mockito.ArgumentMatchers.anyString())).thenReturn(true);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        BlockPlaceEvent launcher = mock(BlockPlaceEvent.class);
        when(launcher.getItemInHand()).thenReturn(service.createItem("notch", 1));
        when(launcher.getPlayer()).thenReturn(player);
        when(launcher.getBlockPlaced()).thenReturn(block);
        placed.onPlace(launcher);
        assertEquals(1, placed.count());

        block.setType(Material.AIR);
        block.setType(Material.TNT);
        BlockPlaceEvent vanilla = mock(BlockPlaceEvent.class);
        when(vanilla.getItemInHand()).thenReturn(new ItemStack(Material.TNT));
        when(vanilla.getBlockPlaced()).thenReturn(block);
        placed.onPlace(vanilla);
        assertEquals(0, placed.count());
        verify(vanilla, never()).setCancelled(true);
    }

    @Test
    void droppersDropLaunchersAsItems() {
        org.bukkit.block.Block block = mock(org.bukkit.block.Block.class);
        when(block.getType()).thenReturn(Material.DROPPER);
        BlockDispenseEvent dispense = mock(BlockDispenseEvent.class);
        when(dispense.getItem()).thenReturn(service.createItem("notch", 1));
        when(dispense.getBlock()).thenReturn(block);
        placed.onDispense(dispense);
        verify(dispense, never()).setCancelled(true);
    }

    @Test
    void removedDefinitionCannotBeCraftedFromCachedRecipe() {
        Recipe cached = recipe(service.createItem("notch", 1));
        source.definitions.remove("notch");
        configuration.set(RuntimeConfig.from(source));
        Player player = mock(Player.class);
        when(player.hasPermission("brimstone.craft")).thenReturn(true);
        when(player.hasPermission("brimstone.craft.notch")).thenReturn(true);
        CraftItemEvent event = craft(cached, player);
        service.onCraft(event);
        verify(event).setCancelled(true);
        assertEquals(List.of("craft.denied.no_permission"), feedback);
    }

    @Test
    void ordinaryAndShiftCraftDenialsLeaveIngredientsUntouched() {
        Recipe recipe = recipe(service.createItem("notch", 1));
        Player player = mock(Player.class);
        when(player.hasPermission("brimstone.craft")).thenReturn(true);
        when(player.hasPermission("brimstone.craft.notch")).thenReturn(false);
        for (boolean shift : List.of(false, true)) {
            CraftItemEvent event = craft(recipe, player);
            CraftingInventory ingredients = mock(CraftingInventory.class);
            when(event.getInventory()).thenReturn(ingredients);
            when(event.isShiftClick()).thenReturn(shift);
            service.onCraft(event);
            verify(event).setCancelled(true);
            verifyNoInteractions(ingredients);
        }
        assertEquals(List.of("craft.denied.no_permission", "craft.denied.no_permission"), feedback);
    }

    @Test
    void disabledCraftingRejectsPreviouslyPreparedLauncherRecipe() {
        Recipe cached = recipe(service.createItem("notch", 1));
        source.gameplay.craftingEnabled = false;
        configuration.set(RuntimeConfig.from(source));
        CraftItemEvent event = craft(cached, mock(Player.class));
        service.onCraft(event);
        verify(event).setCancelled(true);

        CraftItemEvent vanilla = craft(recipe(new ItemStack(Material.TNT)), mock(Player.class));
        service.onCraft(vanilla);
        verify(vanilla, never()).setCancelled(true);
    }

    private CraftingRecipe recipe(ItemStack result) {
        CraftingRecipe recipe = mock(CraftingRecipe.class);
        when(recipe.getResult()).thenReturn(result);
        return recipe;
    }

    private CraftItemEvent craft(Recipe recipe, Player player) {
        CraftItemEvent event = mock(CraftItemEvent.class);
        when(event.getRecipe()).thenReturn(recipe);
        when(event.getWhoClicked()).thenReturn(player);
        return event;
    }
}
