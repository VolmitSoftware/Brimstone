package com.volmit.brimstone.effect;

import art.arcane.volmlib.util.scheduling.FoliaScheduler;
import com.volmit.brimstone.config.BrimstoneConfig;
import com.volmit.brimstone.config.RuntimeConfig;
import com.volmit.brimstone.diagnostics.EffectDiagnostics;
import com.volmit.brimstone.diagnostics.EffectDiagnostics.QuotaRejection;
import com.volmit.brimstone.diagnostics.EffectDiagnostics.SecondarySuppression;
import com.volmit.brimstone.gameplay.EntityBudget;
import com.volmit.brimstone.gameplay.ExplosiveTags;
import com.volmit.brimstone.gameplay.PlayerPreferences;
import com.volmit.brimstone.gameplay.RegenerationService;
import com.volmit.brimstone.gameplay.ManagedEffects;
import com.volmit.brimstone.integration.BlockLogger;
import com.volmit.brimstone.protection.LaunchContext;
import com.volmit.brimstone.protection.ProtectionService;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Firework;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.ArgumentMatchers;
import org.mockito.invocation.Invocation;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TntEffectsTest {
    private JavaPlugin plugin;
    private RuntimeConfig configuration;
    private ManagedEffects managed;
    private World world;
    private TNTPrimed entity;
    private TntEffects effects;
    private LaunchContext context;
    private ProtectionService protection;
    private ExplosiveTags tags;

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
        plugin = MockBukkit.createMockPlugin();
        configuration = RuntimeConfig.from(new BrimstoneConfig());
        managed = mock(ManagedEffects.class);
        when(managed.budget()).thenReturn(new EntityBudget(() -> 0L));
        when(managed.current(any())).thenReturn(true);
        world = mock(World.class);
        when(world.getUID()).thenReturn(UUID.randomUUID());
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        when(world.getMinHeight()).thenReturn(-64);
        when(world.getMaxHeight()).thenReturn(320);
        Block air = mock(Block.class);
        when(air.isPassable()).thenReturn(true);
        when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenReturn(air);
        entity = mock(TNTPrimed.class);
        when(entity.getLocation()).thenAnswer(invocation -> new Location(world, 15.5, 80, 15.5));
        when(entity.getVelocity()).thenAnswer(invocation -> new Vector(1, 0, 0));
        protection = mock(ProtectionService.class);
        when(protection.allows(any(), any(), any())).thenReturn(true);
        when(protection.affects(any(), any())).thenReturn(true);
        when(managed.live(anyLong())).thenReturn(true);
        ManagedEffects.Job job = mock(ManagedEffects.Job.class);
        when(job.live()).thenAnswer(invocation -> managed.live(0L));
        when(managed.job(any(), any(), anyLong())).thenReturn(job);
        tags = new ExplosiveTags(plugin);
        effects = new TntEffects(plugin, () -> configuration, protection, managed, tags,
                new EffectSounds(() -> configuration, new PlayerPreferences(plugin)),
                new RegenerationService(plugin, () -> configuration, () -> BlockLogger.UNAVAILABLE), () -> BlockLogger.UNAVAILABLE);
        context = new LaunchContext(UUID.randomUUID(), "Effects", List.of(), world.getUID(), false, false);
    }

    @Test
    void countdownShowsWholeSecondsThenTenthsAndTurnsRedNearTheEnd() {
        String calm = TntEffects.countdown(200);
        String tenths = TntEffects.countdown(130);
        String urgent = TntEffects.countdown(50);
        assertTrue(calm.endsWith("10s"));
        assertTrue(tenths.endsWith("6.5s"));
        assertTrue(urgent.endsWith("2.5s"));
        assertEquals(calm.substring(0, calm.length() - 3), tenths.substring(0, tenths.length() - 4));
        assertFalse(urgent.startsWith(tenths.substring(0, tenths.length() - 4)));
        assertTrue(TntEffects.countdown(-5).endsWith("0.0s"));
    }

    private static ExplosiveTags.Profile profile(String effect, float radius) {
        return new ExplosiveTags.Profile(effect, effect, radius, false, ExplosiveTags.Flags.DEFAULT);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void launchesRetainTheirDistinctSoundsAndPitches() {
        assertLaunch("notch", Sound.ENTITY_TNT_PRIMED, 0.8f);
        assertLaunch("creeper", Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 0.8f);
        assertLaunch("firework", Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 0.8f);
        assertLaunch("love", Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.2f);
        assertLaunch("dj", Sound.BLOCK_PISTON_EXTEND, 0.6f);
        assertLaunch("rainbow", Sound.ENTITY_HORSE_JUMP, 0.6f);
        assertLaunch("water", Sound.ENTITY_GENERIC_SWIM, 0.5f);
    }

    @Test
    void melodyRetainsOpeningRestsAndStopsAtTheEnd() {
        Integer[] opening = {-3, -2, 0, null, 4, -2, -3, -2, 0, 5, 9, 10, 9, 4, 5, null};
        for (int index = 0; index < opening.length; index++) {
            assertEquals(opening[index] == null ? 0 : DjMelody.semitone(opening[index]), DjMelody.pitch(index * 2));
        }
        assertEquals(DjMelody.semitone(-7), DjMelody.pitch(952));
        assertEquals(0, DjMelody.pitch(954));
        assertEquals(0, DjMelody.pitch(Integer.MAX_VALUE));
        assertEquals(0, DjMelody.pitch(-1));
    }

    @Test
    void soundPlaybackUsesElapsedTimeEvenWhenEntityAgeIsOdd() {
        when(entity.getTicksLived()).thenReturn(13);
        effects.sound(entity, "dj", 2);
        verify(world).playSound(any(Location.class), eq(Sound.BLOCK_NOTE_BLOCK_HARP), eq(SoundCategory.MASTER), eq(4f), eq(DjMelody.semitone(-3)));
        clearInvocations(world);
        effects.sound(entity, "dj", 10);
        verify(world).playSound(any(Location.class), eq(Sound.BLOCK_NOTE_BLOCK_HARP), eq(SoundCategory.MASTER), eq(4f), eq(DjMelody.semitone(4)));
        clearInvocations(world);
        effects.sound(entity, "dj", 954);
        verify(world).playSound(any(Location.class), eq(Sound.BLOCK_NOTE_BLOCK_HARP), eq(SoundCategory.MASTER), eq(4f), eq(DjMelody.semitone(-7)));
        clearInvocations(world);
        effects.sound(entity, "dj", 8);
        effects.sound(entity, "dj", 956);
        verifyNoInteractions(world);
        effects.sound(entity, "creeper", 5);
        verify(world).playSound(any(Location.class), eq(Sound.ENTITY_CREEPER_PRIMED), eq(SoundCategory.MASTER), eq(3f), eq(1f));
    }

    @Test
    void particlesRespectBudgetWhileRestoringMixedTrailsAndBursts() {
        BrimstoneConfig source = new BrimstoneConfig();
        source.effects.particlesPerTick = 5;
        source.effects.burstParticles = 60;
        configuration = RuntimeConfig.from(source);
        try (MockedStatic<FoliaScheduler> scheduler = mockStatic(FoliaScheduler.class)) {
            scheduler.when(() -> FoliaScheduler.runRegion(eq(plugin), any(Location.class), any(Runnable.class), anyLong())).thenAnswer(invocation -> {
                invocation.getArgument(2, Runnable.class).run();
                return true;
            });
            effects.explode(entity.getLocation(), profile("rainbow", 8), context, managed.budget().generation(), new Vector(1, 0, 0));
        }
        List<Particle.DustOptions> colors = new ArrayList<>();
        int emitted = 0;
        for (Invocation invocation : mockingDetails(world).getInvocations()) {
            if (invocation.getMethod().getName().equals("spawnParticle")) {
                emitted += invocation.getArgument(2, Integer.class);
                colors.add(invocation.getArgument(7, Particle.DustOptions.class));
            }
        }
        assertEquals(5, emitted);
        EffectDiagnostics.Snapshot diagnostics = managed.budget().diagnostics().snapshot();
        assertEquals(60, diagnostics.particlesRequested());
        assertEquals(5, diagnostics.particlesGranted());
        assertEquals(55, diagnostics.particlesSuppressed());
        assertEquals(5, colors.size());
        for (Particle.DustOptions color : colors) {
            assertTrue(color.getColor().getRed() >= 125);
            assertTrue(color.getColor().getGreen() >= 125);
            assertTrue(color.getColor().getBlue() >= 125);
        }
    }

    @Test
    void fireworksAreSpreadScheduledAndHaveShapesColorsFadesAndTwinkle() {
        List<Runnable> tasks = new ArrayList<>();
        List<Location> locations = new ArrayList<>();
        List<FireworkMeta> metas = new ArrayList<>();
        List<Long> delays = new ArrayList<>();
        when(world.spawn(any(Location.class), eq(Firework.class), ArgumentMatchers.<Consumer<Firework>>any())).thenAnswer(invocation -> {
            Firework firework = mock(Firework.class);
            FireworkMeta meta = (FireworkMeta) new ItemStack(Material.FIREWORK_ROCKET).getItemMeta();
            when(firework.getFireworkMeta()).thenReturn(meta);
            when(firework.getPersistentDataContainer()).thenReturn(new ItemStack(Material.TNT).getItemMeta().getPersistentDataContainer());
            Consumer<Firework> configure = invocation.getArgument(2);
            configure.accept(firework);
            metas.add(meta);
            return firework;
        });
        try (MockedStatic<FoliaScheduler> scheduler = mockStatic(FoliaScheduler.class)) {
            scheduler.when(() -> FoliaScheduler.runRegion(eq(plugin), any(Location.class), any(Runnable.class), anyLong())).thenAnswer(invocation -> {
                locations.add(invocation.getArgument(1));
                tasks.add(invocation.getArgument(2));
                delays.add(invocation.getArgument(3));
                return true;
            });
            effects.explode(entity.getLocation(), profile("firework", 8), context, managed.budget().generation(), new Vector(1, 0, 0));
            assertTrue(metas.isEmpty());
            assertEquals(5, tasks.size());
            tasks.forEach(Runnable::run);
        }
        assertEquals(5, metas.size());
        assertEquals(List.of(0L, 3L, 6L, 9L, 12L), delays);
        for (Location location : locations) {
            assertTrue(location.distanceSquared(entity.getLocation()) <= 144);
            assertEquals(80, location.getY());
        }
        assertTrue(locations.stream().distinct().count() > 1);
        Set<FireworkEffect.Type> shapes = Set.of(FireworkEffect.Type.BALL, FireworkEffect.Type.BALL_LARGE,
                FireworkEffect.Type.BURST, FireworkEffect.Type.STAR);
        for (FireworkMeta meta : metas) {
            assertEquals(0, meta.getPower());
            assertTrue(meta.getEffectsSize() >= 1 && meta.getEffectsSize() <= 3);
            for (FireworkEffect effect : meta.getEffects()) {
                assertTrue(shapes.contains(effect.getType()));
                assertTrue(effect.getColors().size() >= 1 && effect.getColors().size() <= 3);
                assertEquals(1, effect.getFadeColors().size());
                assertTrue(effect.hasFlicker() ^ effect.hasTrail());
            }
        }
    }

    @Test
    void waterBurstSoundDoesNotDependOnParticles() {
        BrimstoneConfig source = new BrimstoneConfig();
        source.effects.burstParticles = 0;
        configuration = RuntimeConfig.from(source);
        effects.explode(entity.getLocation(), profile("water", 0), context, managed.budget().generation(), new Vector(1, 0, 0));
        verify(world).playSound(any(Location.class), eq(Sound.ENTITY_GENERIC_SWIM), eq(SoundCategory.MASTER), eq(1f), eq(1f));
        assertFalse(mockingDetails(world).getInvocations().stream().anyMatch(invocation -> invocation.getMethod().getName().equals("spawnParticle")));
    }

    @Test
    void delayedSecondarySpawnCancelledByClearCountsEachSuppressedChildOnce() {
        List<Runnable> tasks = new ArrayList<>();
        try (MockedStatic<FoliaScheduler> scheduler = mockStatic(FoliaScheduler.class)) {
            scheduler.when(() -> FoliaScheduler.runRegion(eq(plugin), any(Location.class), any(Runnable.class), anyLong())).thenAnswer(invocation -> {
                tasks.add(invocation.getArgument(2));
                return true;
            });
            effects.explode(entity.getLocation(), profile("firework", 8), context, managed.budget().generation(), new Vector(1, 0, 0));
            managed.budget().clear();
            when(managed.current(any())).thenAnswer(invocation -> managed.budget().current(invocation.getArgument(0)));
            tasks.forEach(Runnable::run);
        }
        EffectDiagnostics.Snapshot diagnostics = managed.budget().diagnostics().snapshot();
        assertEquals(5, diagnostics.secondarySuppressions().get(SecondarySuppression.STOPPED));
        assertEquals(5, diagnostics.secondarySuppressions().values().stream().mapToLong(Long::longValue).sum());
        assertEquals(0, managed.budget().count(EntityBudget.Kind.SECONDARY));
    }

    @Test
    void creeperFireworkSpawnsOutsideTheExplosionHandler() {
        List<Runnable> tasks = new ArrayList<>();
        try (MockedStatic<FoliaScheduler> scheduler = mockStatic(FoliaScheduler.class)) {
            scheduler.when(() -> FoliaScheduler.runRegion(eq(plugin), any(Location.class), any(Runnable.class))).thenAnswer(invocation -> {
                tasks.add(invocation.getArgument(2));
                return true;
            });
            scheduler.when(() -> FoliaScheduler.runRegion(eq(plugin), any(Location.class), any(Runnable.class), anyLong())).thenReturn(true);
            effects.explode(entity.getLocation(), profile("creeper", 8), context, managed.budget().generation(), new Vector(1, 0, 0));
        }
        assertEquals(1, tasks.size());
        assertFalse(mockingDetails(world).getInvocations().stream().anyMatch(invocation -> invocation.getMethod().getName().equals("spawn")));
    }

    @Test
    void secondaryQuotaAndSchedulerDenialsHaveSeparateReasonsAndReleaseReservations() {
        BrimstoneConfig source = new BrimstoneConfig();
        source.limits.secondaryPerPlayer = 1;
        configuration = RuntimeConfig.from(source);
        try (MockedStatic<FoliaScheduler> scheduler = mockStatic(FoliaScheduler.class)) {
            scheduler.when(() -> FoliaScheduler.runRegion(eq(plugin), any(Location.class), any(Runnable.class), anyLong())).thenReturn(true);
            effects.explode(entity.getLocation(), profile("firework", 8), context, managed.budget().generation(), new Vector(1, 0, 0));
            EffectDiagnostics.Snapshot quota = managed.budget().diagnostics().snapshot();
            assertEquals(4, quota.secondarySuppressions().get(SecondarySuppression.QUOTA));
            assertEquals(4, quota.quotaRejections().get(QuotaRejection.SECONDARY_PLAYER));
            managed.budget().clear();
            scheduler.when(() -> FoliaScheduler.runRegion(eq(plugin), any(Location.class), any(Runnable.class), anyLong())).thenReturn(false);
            effects.explode(entity.getLocation(), profile("firework", 8), context, managed.budget().generation(), new Vector(1, 0, 0));
        }
        EffectDiagnostics.Snapshot diagnostics = managed.budget().diagnostics().snapshot();
        assertEquals(5, diagnostics.secondarySuppressions().get(SecondarySuppression.SCHEDULER));
        assertEquals(4, diagnostics.secondarySuppressions().get(SecondarySuppression.QUOTA));
        assertEquals(0, managed.budget().count(EntityBudget.Kind.SECONDARY));
    }

    @Test
    void unloadedSecondaryLocationsAreRejectedBeforeAnySpawn() {
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(false);
        try (MockedStatic<FoliaScheduler> scheduler = mockStatic(FoliaScheduler.class)) {
            scheduler.when(() -> FoliaScheduler.runRegion(eq(plugin), any(Location.class), any(Runnable.class), anyLong())).thenAnswer(invocation -> {
                invocation.getArgument(2, Runnable.class).run();
                return true;
            });
            effects.explode(entity.getLocation(), profile("firework", 8), context, managed.budget().generation(), new Vector(1, 0, 0));
        }
        assertEquals(5, managed.budget().diagnostics().snapshot().secondarySuppressions().get(SecondarySuppression.UNLOADED_CHUNK));
        assertEquals(0, managed.budget().count(EntityBudget.Kind.SECONDARY));
        assertFalse(mockingDetails(world).getInvocations().stream().anyMatch(invocation -> invocation.getMethod().getName().equals("spawn")));
    }

    @Test
    void trailFillsTheDistanceTravelledSinceThePreviousPulse() {
        Location[] position = {new Location(world, 0.5, 80, 0.5)};
        when(entity.getLocation()).thenAnswer(invocation -> position[0].clone());
        Runnable trail = effects.trail(entity, "creeper");
        position[0] = new Location(world, 3.5, 80, 0.5);
        trail.run();
        List<Double> xs = new ArrayList<>();
        int emitted = 0;
        for (Invocation invocation : mockingDetails(world).getInvocations()) {
            if (invocation.getMethod().getName().equals("spawnParticle")) {
                Location point = invocation.getArgument(1, Location.class);
                xs.add(point.getX());
                assertEquals(80.49, point.getY(), 1.0E-9);
                emitted += invocation.getArgument(2, Integer.class);
            }
        }
        assertEquals(4, emitted);
        assertEquals(List.of(1.25, 2.0, 2.75, 3.5), xs);
    }

    @Test
    void rainbowPitchFallsSteadilyAcrossTheFuse() {
        int fuse = 80;
        float previous = Float.MAX_VALUE;
        for (int elapsed = 0; elapsed <= fuse; elapsed += 2) {
            clearInvocations(world);
            when(entity.getFuseTicks()).thenReturn(fuse - elapsed);
            effects.sound(entity, "rainbow", elapsed);
            float pitch = mockingDetails(world).getInvocations().stream()
                    .filter(invocation -> invocation.getMethod().getName().equals("playSound"))
                    .map(invocation -> invocation.getArgument(4, Float.class)).findFirst().orElseThrow();
            assertTrue(pitch < previous || elapsed == 0);
            previous = pitch;
        }
        assertEquals(0.5f, previous, 1.0E-6);
    }

    @Test
    void djExplosionDropsTheBass() {
        effects.explode(entity.getLocation(), profile("dj", 0), context, managed.budget().generation(), new Vector(1, 0, 0));
        verify(world).playSound(any(Location.class), eq(Sound.BLOCK_NOTE_BLOCK_BASEDRUM), eq(SoundCategory.MASTER), eq(4f), eq(0.5f));
        verify(world).playSound(any(Location.class), eq(Sound.BLOCK_NOTE_BLOCK_BASS), eq(SoundCategory.MASTER), eq(4f), eq(0.5f));
    }

    @Test
    void newLaunchersHaveTheirOwnLaunchSounds() {
        assertLaunch("impact", Sound.ENTITY_ARROW_SHOOT, 0.8f);
        assertLaunch("cluster", Sound.ENTITY_TNT_PRIMED, 1.2f);
        assertLaunch("bouncy", Sound.ENTITY_SLIME_JUMP, 1.0f);
        assertLaunch("frost", Sound.ENTITY_SNOWBALL_THROW, 0.8f);
        assertLaunch("smoke", Sound.BLOCK_FIRE_EXTINGUISH, 0.8f);
    }

    @Test
    void impactPrimesTheFuseWhenItLands() {
        Vector[] velocity = {new Vector(0.8, -0.3, 0)};
        boolean[] ground = {false};
        when(entity.getVelocity()).thenAnswer(invocation -> velocity[0].clone());
        when(entity.isOnGround()).thenAnswer(invocation -> ground[0]);
        when(entity.getWorld()).thenReturn(world);
        when(entity.getBoundingBox()).thenReturn(new BoundingBox(15, 80, 15, 16, 81, 16));
        Runnable motion = effects.motion(entity, "impact", context.owner());
        motion.run();
        motion.run();
        verify(entity, never()).setFuseTicks(anyInt());
        ground[0] = true;
        motion.run();
        verify(entity).setFuseTicks(0);
        motion.run();
        verify(entity).setFuseTicks(0);
    }

    @Test
    void impactPrimesTheFuseWhenAWallStopsIt() {
        Vector[] velocity = {new Vector(1.2, 0, 0)};
        when(entity.getVelocity()).thenAnswer(invocation -> velocity[0].clone());
        when(entity.getWorld()).thenReturn(world);
        when(entity.getBoundingBox()).thenReturn(new BoundingBox(15, 80, 15, 16, 81, 16));
        Runnable motion = effects.motion(entity, "impact", context.owner());
        motion.run();
        velocity[0] = new Vector(0, -0.04, 0);
        motion.run();
        verify(entity).setFuseTicks(0);
    }

    @Test
    void bouncyReboundsThreeTimesThenExplodesOnTheNextLanding() {
        Vector[] velocity = {new Vector(0.3, -0.5, 0)};
        boolean[] ground = {false};
        when(entity.getVelocity()).thenAnswer(invocation -> velocity[0].clone());
        when(entity.isOnGround()).thenAnswer(invocation -> ground[0]);
        List<Vector> rebounds = new ArrayList<>();
        org.mockito.Mockito.doAnswer(invocation -> {
            rebounds.add(invocation.getArgument(0, Vector.class));
            return null;
        }).when(entity).setVelocity(any(Vector.class));
        Runnable motion = effects.motion(entity, "bouncy", context.owner());
        motion.run();
        for (int landing = 0; landing < 3; landing++) {
            velocity[0] = new Vector(0.21, 0, 0);
            ground[0] = true;
            motion.run();
            ground[0] = false;
            velocity[0] = new Vector(0.3, -0.5, 0);
            motion.run();
        }
        assertEquals(3, rebounds.size());
        assertEquals(0.375, rebounds.getFirst().getY(), 1.0E-9);
        verify(entity, never()).setFuseTicks(anyInt());
        velocity[0] = new Vector(0.21, 0, 0);
        ground[0] = true;
        motion.run();
        verify(entity).setFuseTicks(0);
        assertEquals(3, mockingDetails(world).getInvocations().stream()
                .filter(invocation -> invocation.getMethod().getName().equals("playSound")
                        && invocation.getArgument(1) == Sound.ENTITY_SLIME_JUMP).count());
    }

    @Test
    void clusterScattersFourTaggedFragments() {
        List<Runnable> tasks = new ArrayList<>();
        List<TNTPrimed> fragments = new ArrayList<>();
        when(world.spawn(any(Location.class), eq(TNTPrimed.class), ArgumentMatchers.<Consumer<TNTPrimed>>any())).thenAnswer(invocation -> {
            TNTPrimed fragment = mock(TNTPrimed.class);
            when(fragment.getPersistentDataContainer()).thenReturn(new ItemStack(Material.TNT).getItemMeta().getPersistentDataContainer());
            when(fragment.getLocation()).thenAnswer(call -> new Location(world, 15.5, 80.5, 15.5));
            Consumer<TNTPrimed> configure = invocation.getArgument(2);
            configure.accept(fragment);
            fragments.add(fragment);
            return fragment;
        });
        try (MockedStatic<FoliaScheduler> scheduler = mockStatic(FoliaScheduler.class)) {
            scheduler.when(() -> FoliaScheduler.runRegion(eq(plugin), any(Location.class), any(Runnable.class), eq(1L))).thenAnswer(invocation -> {
                tasks.add(invocation.getArgument(2));
                return true;
            });
            effects.explode(entity.getLocation(), profile("cluster", 4), context, managed.budget().generation(), new Vector(1, 0, 0));
            assertEquals(4, tasks.size());
            tasks.forEach(Runnable::run);
        }
        assertEquals(4, fragments.size());
        for (TNTPrimed fragment : fragments) {
            ExplosiveTags.Profile profile = tags.read(fragment);
            assertEquals(ExplosiveTags.FRAGMENT, profile.effect());
            assertEquals(1.6f, profile.radius(), 1.0E-6);
            assertFalse(profile.fire());
            verify(fragment).setFuseTicks(ArgumentMatchers.intThat(fuse -> fuse >= 18 && fuse <= 30));
            verify(fragment).setVelocity(ArgumentMatchers.argThat(vector -> vector.getY() >= 0.5 && Math.hypot(vector.getX(), vector.getZ()) > 0.4));
        }
    }

    @Test
    void frostFreezesAndSlowsOnlyPermittedEntities() {
        LivingEntity allowed = living(new Location(world, 16, 80, 16), UUID.randomUUID());
        LivingEntity protectedTarget = living(new Location(world, 14, 80, 15), UUID.randomUUID());
        when(protection.affects(eq(protectedTarget), any())).thenReturn(false);
        when(world.getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble(), any())).thenReturn(List.of(allowed, protectedTarget));
        try (MockedStatic<FoliaScheduler> scheduler = mockStatic(FoliaScheduler.class)) {
            scheduler.when(() -> FoliaScheduler.isOwnedByCurrentRegion(any(org.bukkit.entity.Entity.class))).thenReturn(true);
            effects.explode(entity.getLocation(), profile("frost", 5), context, managed.budget().generation(), new Vector(1, 0, 0));
        }
        verify(allowed).setFreezeTicks(300);
        verify(allowed).addPotionEffect(ArgumentMatchers.argThat(effect -> effect.getType().equals(PotionEffectType.SLOWNESS)));
        verify(protectedTarget, never()).setFreezeTicks(anyInt());
        verify(protectedTarget, never()).addPotionEffect(any(PotionEffect.class));
    }

    @Test
    void smokeBlindsOthersButNotTheOwnerAndKeepsPulsing() {
        LivingEntity other = living(new Location(world, 16, 80, 16), UUID.randomUUID());
        LivingEntity owner = living(new Location(world, 15, 80, 15), context.owner());
        when(world.getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble(), any())).thenReturn(List.of(other, owner));
        List<Long> delays = new ArrayList<>();
        try (MockedStatic<FoliaScheduler> scheduler = mockStatic(FoliaScheduler.class)) {
            scheduler.when(() -> FoliaScheduler.isOwnedByCurrentRegion(any(org.bukkit.entity.Entity.class))).thenReturn(true);
            scheduler.when(() -> FoliaScheduler.runRegion(eq(plugin), any(Location.class), any(Runnable.class), anyLong())).thenAnswer(invocation -> {
                delays.add(invocation.getArgument(3));
                return true;
            });
            effects.explode(entity.getLocation(), profile("smoke", 6), context, managed.budget().generation(), new Vector(1, 0, 0));
        }
        verify(other).addPotionEffect(ArgumentMatchers.argThat(effect -> effect.getType().equals(PotionEffectType.BLINDNESS)));
        verify(owner, never()).addPotionEffect(any(PotionEffect.class));
        assertEquals(List.of(10L), delays);
        assertTrue(mockingDetails(world).getInvocations().stream().anyMatch(invocation -> invocation.getMethod().getName().equals("spawnParticle")
                && invocation.getArgument(0) == Particle.CAMPFIRE_COSY_SMOKE));
    }

    @Test
    void clearedGenerationStopsTheSmokeCloud() {
        when(managed.live(anyLong())).thenReturn(false);
        effects.explode(entity.getLocation(), profile("smoke", 6), context, managed.budget().generation(), new Vector(1, 0, 0));
        assertFalse(mockingDetails(world).getInvocations().stream().anyMatch(invocation -> invocation.getMethod().getName().equals("spawnParticle")));
    }

    private LivingEntity living(Location location, UUID id) {
        LivingEntity living = mock(LivingEntity.class);
        when(living.getLocation()).thenReturn(location);
        when(living.getUniqueId()).thenReturn(id);
        when(living.isValid()).thenReturn(true);
        return living;
    }

    private void assertLaunch(String effect, Sound sound, float pitch) {
        clearInvocations(world);
        effects.launch(entity, effect, effects.trail(entity, effect));
        verify(world).playSound(any(Location.class), eq(sound), eq(SoundCategory.MASTER), eq(1f), eq(pitch));
    }
}
