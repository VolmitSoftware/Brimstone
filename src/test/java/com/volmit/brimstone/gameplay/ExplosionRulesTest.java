package com.volmit.brimstone.gameplay;

import com.volmit.brimstone.config.BrimstoneConfig;
import com.volmit.brimstone.config.RuntimeConfig;
import com.volmit.brimstone.integration.BlockLogger;
import com.volmit.brimstone.protection.ProtectionService;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ExplosionRulesTest {
    private ExplosiveTags tags;
    private ExplosionRules rules;
    private World world;

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
        JavaPlugin plugin = MockBukkit.createMockPlugin();
        RuntimeConfig configuration = RuntimeConfig.from(new BrimstoneConfig());
        tags = new ExplosiveTags(plugin);
        RegenerationService regeneration = new RegenerationService(plugin, () -> configuration, () -> BlockLogger.UNAVAILABLE);
        rules = new ExplosionRules(tags, mock(ProtectionService.class), regeneration, () -> BlockLogger.UNAVAILABLE);
        world = mock(World.class);
        when(world.getUID()).thenReturn(UUID.randomUUID());
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void harmlessLaunchersKeepEveryBlock() {
        TNTPrimed tnt = tnt(new ExplosiveTags.Flags(false, true, false));
        List<Block> blocks = new ArrayList<>(List.of(block(Material.STONE), block(Material.DIRT)));
        rules.onExplode(explosion(tnt, blocks));
        assertEquals(List.of(), blocks);
    }

    @Test
    void regeneratingLaunchersDropNothingAndSkipTntAndContainers() {
        TNTPrimed tnt = tnt(new ExplosiveTags.Flags(true, true, true));
        Block stone = block(Material.STONE);
        Block primed = block(Material.TNT);
        List<Block> blocks = new ArrayList<>(List.of(stone, primed));
        EntityExplodeEvent event = explosion(tnt, blocks);
        rules.onExplode(event);
        assertEquals(List.of(stone), blocks);
        verify(event).setYield(0);
    }

    @Test
    void vanillaExplosionsAreUntouched() {
        TNTPrimed tnt = tnt(null);
        List<Block> blocks = new ArrayList<>(List.of(block(Material.STONE)));
        EntityExplodeEvent event = explosion(tnt, blocks);
        rules.onExplode(event);
        assertEquals(1, blocks.size());
        verify(event, never()).setYield(0);
    }

    @Test
    void entityDamageFollowsTheLauncherFlag() {
        TNTPrimed harmless = tnt(new ExplosiveTags.Flags(true, false, false));
        TNTPrimed ordinary = tnt(ExplosiveTags.Flags.DEFAULT);
        Player victim = mock(Player.class);
        EntityDamageByEntityEvent safe = mock(EntityDamageByEntityEvent.class);
        when(safe.getDamager()).thenReturn(harmless);
        when(safe.getEntity()).thenReturn(victim);
        rules.onDamage(safe);
        verify(safe).setCancelled(true);

        EntityDamageByEntityEvent normal = mock(EntityDamageByEntityEvent.class);
        when(normal.getDamager()).thenReturn(ordinary);
        when(normal.getEntity()).thenReturn(victim);
        rules.onDamage(normal);
        verify(normal, never()).setCancelled(true);
    }

    @Test
    void hangingEntitiesSurviveHarmlessBlastsNearTheDetonation() {
        TNTPrimed tnt = tnt(new ExplosiveTags.Flags(false, true, false));
        rules.onPrime(new ExplosionPrimeEvent(tnt, 4, false));
        ItemFrame frame = mock(ItemFrame.class);
        when(frame.getLocation()).thenReturn(new Location(world, 2, 64, 0));
        HangingBreakEvent near = new HangingBreakEvent(frame, HangingBreakEvent.RemoveCause.EXPLOSION);
        rules.onHangingBreak(near);
        assertEquals(true, near.isCancelled());

        ItemFrame far = mock(ItemFrame.class);
        when(far.getLocation()).thenReturn(new Location(world, 200, 64, 0));
        HangingBreakEvent distant = new HangingBreakEvent(far, HangingBreakEvent.RemoveCause.EXPLOSION);
        rules.onHangingBreak(distant);
        assertEquals(false, distant.isCancelled());
    }

    private TNTPrimed tnt(ExplosiveTags.Flags flags) {
        TNTPrimed tnt = mock(TNTPrimed.class);
        PersistentDataContainer data = new ItemStack(Material.TNT).getItemMeta().getPersistentDataContainer();
        when(tnt.getPersistentDataContainer()).thenReturn(data);
        when(tnt.getLocation()).thenReturn(new Location(world, 0, 64, 0));
        if (flags != null) {
            tags.writeFlags(tnt, flags);
        }
        return tnt;
    }

    private static Block block(Material material) {
        Block block = mock(Block.class);
        when(block.getType()).thenReturn(material);
        return block;
    }

    private EntityExplodeEvent explosion(Entity entity, List<Block> blocks) {
        EntityExplodeEvent event = mock(EntityExplodeEvent.class);
        when(event.getEntity()).thenReturn(entity);
        when(event.blockList()).thenReturn(blocks);
        when(event.getLocation()).thenReturn(new Location(world, 0, 64, 0));
        return event;
    }
}
