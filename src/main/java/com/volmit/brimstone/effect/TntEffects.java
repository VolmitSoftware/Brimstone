package com.volmit.brimstone.effect;

import art.arcane.volmlib.util.scheduling.FoliaScheduler;
import com.volmit.brimstone.config.RuntimeConfig;
import com.volmit.brimstone.config.SoundSettings;
import com.volmit.brimstone.diagnostics.EffectDiagnostics.SecondarySuppression;
import com.volmit.brimstone.gameplay.EntityBudget;
import com.volmit.brimstone.gameplay.ExplosiveTags;
import com.volmit.brimstone.gameplay.ManagedEffects;
import com.volmit.brimstone.gameplay.RegenerationService;
import com.volmit.brimstone.integration.BlockLogger;
import com.volmit.brimstone.protection.LaunchContext;
import com.volmit.brimstone.protection.ProtectionKind;
import com.volmit.brimstone.protection.ProtectionService;
import net.md_5.bungee.api.ChatColor;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.logging.Level;

public final class TntEffects {
    private static final Color[] COLORS = {Color.AQUA, Color.BLUE, Color.YELLOW, Color.FUCHSIA, Color.GRAY,
            Color.WHITE, Color.TEAL, Color.RED, Color.PURPLE, Color.GREEN, Color.ORANGE, Color.OLIVE,
            Color.NAVY, Color.MAROON, Color.LIME};
    private static final FireworkEffect.Type[] FIREWORK_SHAPES = {FireworkEffect.Type.BALL,
            FireworkEffect.Type.BURST, FireworkEffect.Type.BALL_LARGE, FireworkEffect.Type.STAR};
    private static final Color AIRSTRIKE_TRAIL = Color.fromRGB(255, 48, 48);
    private static final Color NUKE_TRAIL = Color.fromRGB(158, 42, 42);
    private static final String COUNTDOWN_CALM = "#fff1d0";
    private static final String COUNTDOWN_URGENT = "#ff6b6b";
    private static final double TNT_CENTER = 0.49;
    private static final double TRAIL_SPACING = 0.5;
    private static final double TRAIL_SPREAD = 0.15;
    private static final int[] BURST_DELAYS = {0, 2, 4};
    private static final double[] BURST_SCALES = {0.45, 0.75, 1.0};
    private static final int FIREWORK_STAGGER_TICKS = 3;
    private static final int PLACEMENT_SEARCH = 3;
    private static final int FRAGMENTS = 4;
    private static final int BOUNCES = 3;
    private static final int FROST_FREEZE_TICKS = 300;
    private static final int FROST_SLOW_TICKS = 100;
    private static final int SMOKE_TICKS = 160;
    private static final int SMOKE_PULSE_TICKS = 10;
    private static final int SMOKE_BLIND_TICKS = 50;
    private static final double SMOKE_MAX_REACH = 8;
    private final JavaPlugin plugin;
    private final Supplier<RuntimeConfig> configuration;
    private final ProtectionService protection;
    private final ManagedEffects managed;
    private final ExplosiveTags tags;
    private final EffectSounds sounds;
    private final RegenerationService regeneration;
    private final Supplier<BlockLogger> blockLogger;
    private final AreaEffects area;
    private final NukeCrater crater;

    public TntEffects(JavaPlugin plugin, Supplier<RuntimeConfig> configuration, ProtectionService protection, ManagedEffects managed,
                      ExplosiveTags tags, EffectSounds sounds, RegenerationService regeneration, Supplier<BlockLogger> blockLogger) {
        this.plugin = plugin;
        this.configuration = configuration;
        this.protection = protection;
        this.managed = managed;
        this.tags = tags;
        this.sounds = sounds;
        this.regeneration = regeneration;
        this.blockLogger = blockLogger;
        area = new AreaEffects(this);
        crater = new NukeCrater(this);
    }

    public void launch(TNTPrimed entity, String effect, Runnable trail) {
        Sound sound = switch (effect) {
            case "creeper", "firework" -> Sound.ENTITY_FIREWORK_ROCKET_LAUNCH;
            case "love" -> Sound.BLOCK_AMETHYST_BLOCK_CHIME;
            case "dj" -> Sound.BLOCK_PISTON_EXTEND;
            case "rainbow" -> Sound.ENTITY_HORSE_JUMP;
            case "water" -> Sound.ENTITY_GENERIC_SWIM;
            case "impact" -> Sound.ENTITY_ARROW_SHOOT;
            case "bouncy" -> Sound.ENTITY_SLIME_JUMP;
            case "frost" -> Sound.ENTITY_SNOWBALL_THROW;
            case "smoke" -> Sound.BLOCK_FIRE_EXTINGUISH;
            case "mining" -> Sound.BLOCK_DEEPSLATE_BREAK;
            case "airstrike" -> Sound.ENTITY_FIREWORK_ROCKET_SHOOT;
            case "napalm" -> Sound.ITEM_FIRECHARGE_USE;
            case "lightning" -> Sound.ENTITY_LIGHTNING_BOLT_IMPACT;
            case "blackhole" -> Sound.BLOCK_RESPAWN_ANCHOR_CHARGE;
            case "shockwave" -> Sound.ENTITY_BREEZE_SHOOT;
            case "ender" -> Sound.ENTITY_ENDER_PEARL_THROW;
            case "nuke" -> Sound.BLOCK_BEACON_ACTIVATE;
            default -> Sound.ENTITY_TNT_PRIMED;
        };
        float pitch = switch (effect) {
            case "love", "cluster" -> 1.2f;
            case "water", "nuke", "blackhole" -> 0.5f;
            case "dj", "rainbow" -> 0.6f;
            case "bouncy", "shockwave", "ender" -> 1.0f;
            case "lightning" -> 1.6f;
            default -> 0.8f;
        };
        Location location = center(entity);
        sounds.play(location, sound, SoundSettings.Stage.LAUNCH, 1, pitch);
        if (effect.equals("creeper") || effect.equals("firework")) {
            emit(location, Particle.LARGE_SMOKE, particles(configuration.get().effects().trailParticles()), 0.2, 0.2);
        } else {
            trail.run();
        }
    }

    public Runnable trail(TNTPrimed entity, String effect) {
        TrailPath path = new TrailPath(center(entity));
        return () -> pulse(entity, effect, path);
    }

    public Runnable motion(TNTPrimed entity, String effect, UUID owner) {
        return switch (effect) {
            case "impact" -> new ImpactMotion(entity, owner)::tick;
            case "bouncy" -> new BounceMotion(this, entity)::tick;
            default -> null;
        };
    }

    public Runnable label(TNTPrimed entity) {
        if (!configuration.get().effects().countdown()) {
            return null;
        }
        CountdownLabel label = new CountdownLabel(entity);
        return label::tick;
    }

    public static String countdown(int fuseTicks) {
        double seconds = Math.max(0, fuseTicks) / 20.0;
        String value = seconds >= 10 ? (int) Math.ceil(seconds) + "s" : String.format(Locale.ROOT, "%.1fs", seconds);
        return ChatColor.of(seconds <= 3 ? COUNTDOWN_URGENT : COUNTDOWN_CALM) + value;
    }

    public int soundInterval(String effect) {
        return switch (effect) {
            case "nuke" -> configuration.get().nuke().siren() ? 10 : 0;
            case "dj" -> DjMelody.STEP_TICKS;
            case "creeper" -> 5;
            case "rainbow" -> 2;
            default -> 0;
        };
    }

    public void sound(TNTPrimed entity, String effect, int elapsedTicks) {
        Location location = center(entity);
        switch (effect) {
            case "dj" -> {
                float pitch = DjMelody.pitch(elapsedTicks - DjMelody.STEP_TICKS);
                if (pitch > 0) {
                    sounds.play(location, Sound.BLOCK_NOTE_BLOCK_HARP, SoundSettings.Stage.FLIGHT, 4, pitch);
                }
            }
            case "nuke" -> sounds.play(location, Sound.BLOCK_NOTE_BLOCK_BIT, SoundSettings.Stage.FLIGHT, 4,
                    (elapsedTicks / 10) % 2 == 0 ? 0.7f : 1.1f);
            case "creeper" -> sounds.play(location, Sound.ENTITY_CREEPER_PRIMED, SoundSettings.Stage.FLIGHT, 3, 1);
            case "rainbow" -> {
                float progress = elapsedTicks / (float) Math.max(1, elapsedTicks + entity.getFuseTicks());
                float pitch = Math.clamp((float) Math.pow(2, 1 - 2 * progress), 0.5f, 2);
                sounds.play(location, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundSettings.Stage.FLIGHT, 3, pitch);
            }
            default -> { }
        }
    }

    public void explode(Location location, ExplosiveTags.Profile profile, LaunchContext context, long generation, Vector heading) {
        String effect = profile.effect();
        float radius = profile.radius();
        ExplosiveTags.Flags flags = profile.flags();
        if (effect.equals("creeper")) {
            firework(location.clone().add(0, 3, 0), true, context, generation, flags);
            int count = Math.min(8, Math.max(1, (int) Math.ceil(radius / 2)));
            for (int index = 0; index < count; index++) {
                double angle = index * Math.PI * 2 / count;
                Location spawn = location.clone().add(Math.cos(angle) * Math.min(radius, 4), 1, Math.sin(angle) * Math.min(radius, 4));
                EntityBudget.Ticket ticket = reserve(spawn, context, generation);
                if (ticket != null && !FoliaScheduler.runRegion(plugin, spawn, () -> spawnCreeper(spawn, context, ticket, flags), 2)) {
                    managed.budget().diagnostics().secondarySuppressed(SecondarySuppression.SCHEDULER);
                    managed.budget().release(ticket);
                }
            }
            return;
        }
        if (effect.equals("firework")) {
            for (int index = 0; index < 5; index++) {
                ThreadLocalRandom random = ThreadLocalRandom.current();
                double angle = random.nextDouble(Math.PI * 2);
                double distance = Math.sqrt(random.nextDouble()) * radius * 1.5;
                Location spawn = location.clone().add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance);
                EntityBudget.Ticket ticket = reserve(spawn, context, generation);
                if (ticket != null && !FoliaScheduler.runRegion(plugin, spawn, () -> spawnFirework(spawn, false, context, ticket, flags),
                        (long) index * FIREWORK_STAGGER_TICKS)) {
                    managed.budget().diagnostics().secondarySuppressed(SecondarySuppression.SCHEDULER);
                    managed.budget().release(ticket);
                }
            }
            return;
        }
        if (effect.equals("smoke")) {
            sounds.play(location, Sound.BLOCK_FIRE_EXTINGUISH, SoundSettings.Stage.DETONATION, 2, 0.5f);
            ManagedEffects.Job job = managed.job(context.owner(), location.getWorld().getUID(), generation);
            smoke(location, Math.clamp(radius, 1.5, SMOKE_MAX_REACH), context, job, 0);
            return;
        }
        switch (effect) {
            case "water" -> sounds.play(location, Sound.ENTITY_GENERIC_SWIM, SoundSettings.Stage.DETONATION, 1, 1);
            case "dj" -> {
                sounds.play(location, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, SoundSettings.Stage.DETONATION, 4, 0.5f);
                sounds.play(location, Sound.BLOCK_NOTE_BLOCK_BASS, SoundSettings.Stage.DETONATION, 4, 0.5f);
            }
            case "frost" -> {
                sounds.play(location, Sound.BLOCK_GLASS_BREAK, SoundSettings.Stage.DETONATION, 2, 0.6f);
                frost(location, Math.max(1.5, radius), context);
            }
            case "cluster" -> fragments(location, radius, context, generation, flags);
            case "mining" -> sounds.play(location, Sound.BLOCK_DEEPSLATE_BREAK, SoundSettings.Stage.DETONATION, 2, 0.6f);
            case "airstrike" -> area.airstrike(location, radius, flags, context, generation, heading);
            case "napalm" -> area.napalm(location, radius, flags, context);
            case "lightning" -> area.lightning(location, radius, flags, context, generation);
            case "blackhole" -> area.blackhole(location, radius, context, generation);
            case "shockwave" -> area.shockwave(location, radius, flags, context, generation);
            case "ender" -> area.ender(location, radius, context);
            case "nuke" -> crater.detonate(location, radius, flags, context, generation);
            default -> { }
        }
        burst(location, effect, radius);
    }

    private void fragments(Location location, float radius, LaunchContext context, long generation, ExplosiveTags.Flags flags) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        float fragmentRadius = Math.max(1, radius * 0.4f);
        double offset = random.nextDouble(Math.PI * 2);
        Location spawn = location.clone().add(0, 0.5, 0);
        for (int index = 0; index < FRAGMENTS; index++) {
            double angle = offset + index * Math.PI * 2 / FRAGMENTS + random.nextDouble(-0.3, 0.3);
            Vector velocity = new Vector(Math.cos(angle) * 0.45, random.nextDouble(0.5, 0.65), Math.sin(angle) * 0.45);
            int fuse = random.nextInt(18, 31);
            EntityBudget.Ticket ticket = reserve(spawn, context, generation);
            if (ticket != null && !FoliaScheduler.runRegion(plugin, spawn,
                    () -> spawnFragment(spawn, velocity, fuse, fragmentRadius, context, ticket, flags, false), 1)) {
                managed.budget().diagnostics().secondarySuppressed(SecondarySuppression.SCHEDULER);
                managed.budget().release(ticket);
            }
        }
    }

    void spawnFragment(Location requested, Vector velocity, int fuse, float radius, LaunchContext context,
                       EntityBudget.Ticket ticket, ExplosiveTags.Flags flags, boolean impact) {
        Location location = admitted(requested, context, ticket, ProtectionKind.TNT, TntEffects::open);
        if (location == null) {
            managed.budget().release(ticket);
            return;
        }
        try {
            TNTPrimed entity = location.getWorld().spawn(location, TNTPrimed.class, tnt -> {
                tnt.setFuseTicks(fuse);
                tnt.setVelocity(velocity);
                tags.write(tnt, ExplosiveTags.FRAGMENT, ExplosiveTags.FRAGMENT, radius, false, flags);
                protection.tag(tnt, context, ProtectionKind.TNT);
                managed.prepare(tnt, ticket);
            });
            Runnable motion = impact ? new ImpactMotion(entity, context.owner())::tick : null;
            ManagedEffects.Presentation presentation = new ManagedEffects.Presentation(trail(entity, ExplosiveTags.FRAGMENT),
                    elapsed -> { }, 0, motion, null);
            if (!managed.track(entity, ticket, presentation)) {
                managed.budget().diagnostics().secondarySuppressed(SecondarySuppression.TRACKING_FAILED);
            }
        } catch (RuntimeException exception) {
            failed(ticket, exception);
        }
    }

    private void frost(Location location, double reach, LaunchContext context) {
        for (LivingEntity target : nearby(location, reach)) {
            act(target, () -> {
                if (target.isValid() && protection.affects(target, context)) {
                    target.setFreezeTicks(Math.max(target.getFreezeTicks(), FROST_FREEZE_TICKS));
                    target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, FROST_SLOW_TICKS, 1));
                }
            });
        }
    }

    private void smoke(Location location, double reach, LaunchContext context, ManagedEffects.Job job, int age) {
        if (!job.live()) {
            job.finish();
            return;
        }
        int count = particles(Math.max(1, configuration.get().effects().burstParticles() / 3));
        if (count > 0) {
            location.getWorld().spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, location.clone().add(0, 0.5, 0), count,
                    reach * 0.6, 0.8, reach * 0.6, 0.005);
        }
        if (age % 20 == 0) {
            for (LivingEntity target : nearby(location, reach)) {
                if (target.getUniqueId().equals(context.owner())) {
                    continue;
                }
                act(target, () -> {
                    if (target.isValid() && protection.affects(target, context)) {
                        target.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, SMOKE_BLIND_TICKS, 0));
                    }
                });
            }
        }
        if (age + SMOKE_PULSE_TICKS >= SMOKE_TICKS || !FoliaScheduler.runRegion(plugin, location,
                () -> smoke(location, reach, context, job, age + SMOKE_PULSE_TICKS), SMOKE_PULSE_TICKS)) {
            job.finish();
        }
    }

    static List<LivingEntity> nearby(Location location, double reach) {
        double limit = reach * reach;
        return location.getWorld().getNearbyEntities(location, reach, reach, reach,
                        entity -> entity instanceof LivingEntity && entity.getLocation().distanceSquared(location) <= limit)
                .stream().map(LivingEntity.class::cast).toList();
    }

    void act(Entity target, Runnable action) {
        if (FoliaScheduler.isOwnedByCurrentRegion(target)) {
            action.run();
        } else {
            FoliaScheduler.runEntity(plugin, target, action);
        }
    }

    private void bounced(TNTPrimed entity, int bounce) {
        Location location = center(entity);
        sounds.play(location, Sound.ENTITY_SLIME_JUMP, SoundSettings.Stage.FLIGHT, 1, 0.8f + 0.15f * bounce);
        emit(location, Particle.ITEM_SLIME, particles(configuration.get().effects().trailParticles() * 2), 0.3, 0.1);
    }

    private void pulse(TNTPrimed entity, String effect, TrailPath path) {
        Location current = center(entity);
        Location previous = path.previous;
        path.previous = current;
        int count = particles(configuration.get().effects().trailParticles());
        if (count <= 0) {
            return;
        }
        double distance = previous.getWorld() == current.getWorld() ? previous.distance(current) : 0;
        int steps = (int) Math.clamp((long) Math.ceil(distance / TRAIL_SPACING), 1, count);
        for (int step = 1; step <= steps; step++) {
            double progress = (double) step / steps;
            Location point = steps == 1 ? current : previous.clone().add(
                    (current.getX() - previous.getX()) * progress,
                    (current.getY() - previous.getY()) * progress,
                    (current.getZ() - previous.getZ()) * progress);
            int amount = count / steps + (step <= count % steps ? 1 : 0);
            trailPoint(point, effect, amount, step);
        }
    }

    private void trailPoint(Location location, String effect, int amount, int step) {
        switch (effect) {
            case "rainbow" -> rainbow(location, amount, TRAIL_SPREAD, TRAIL_SPREAD, 1);
            case "airstrike" -> dust(location, amount, AIRSTRIKE_TRAIL, 1.2f, TRAIL_SPREAD, TRAIL_SPREAD);
            case "nuke" -> {
                dust(location, (amount + 1) / 2, NUKE_TRAIL, 1.6f, TRAIL_SPREAD, TRAIL_SPREAD);
                emit(location, Particle.LARGE_SMOKE, amount / 2, TRAIL_SPREAD, TRAIL_SPREAD);
            }
            case "notch", "water" -> {
                Particle primary = effect.equals("notch") ? Particle.FLAME : Particle.DRIPPING_WATER;
                Particle secondary = effect.equals("notch") ? Particle.SMOKE : Particle.SPLASH;
                if (amount == 1) {
                    emit(location, step % 2 == 1 ? primary : secondary, 1, TRAIL_SPREAD, TRAIL_SPREAD);
                } else {
                    emit(location, primary, (amount + 1) / 2, TRAIL_SPREAD, TRAIL_SPREAD);
                    emit(location, secondary, amount / 2, TRAIL_SPREAD, TRAIL_SPREAD);
                }
            }
            default -> emit(location, switch (effect) {
                case "creeper" -> Particle.CLOUD;
                case "firework" -> Particle.FIREWORK;
                case "love" -> Particle.HEART;
                case "dj" -> Particle.NOTE;
                case "impact" -> Particle.CRIT;
                case "cluster" -> Particle.SMALL_FLAME;
                case "bouncy" -> Particle.ITEM_SLIME;
                case "frost" -> Particle.SNOWFLAKE;
                case "smoke", ExplosiveTags.FRAGMENT -> Particle.SMOKE;
                case "mining" -> Particle.SCRAPE;
                case "napalm" -> Particle.DRIPPING_LAVA;
                case "lightning" -> Particle.ELECTRIC_SPARK;
                case "blackhole" -> Particle.REVERSE_PORTAL;
                case "shockwave" -> Particle.WHITE_ASH;
                case "ender" -> Particle.PORTAL;
                default -> Particle.FLAME;
            }, amount, TRAIL_SPREAD, TRAIL_SPREAD);
        }
    }

    private void burst(Location location, String effect, float radius) {
        int total = configuration.get().effects().burstParticles() / (effect.equals(ExplosiveTags.FRAGMENT) ? FRAGMENTS : 1);
        double horizontal = Math.max(0.5, radius * 0.35);
        for (int wave = 0; wave < BURST_DELAYS.length; wave++) {
            int requested = total / BURST_DELAYS.length + (wave < total % BURST_DELAYS.length ? 1 : 0);
            if (requested <= 0) {
                continue;
            }
            double scale = BURST_SCALES[wave];
            Runnable emission = () -> burstWave(location, effect, requested, horizontal * scale, 1.5 * scale);
            if (BURST_DELAYS[wave] == 0) {
                emission.run();
            } else {
                FoliaScheduler.runRegion(plugin, location, emission, BURST_DELAYS[wave]);
            }
        }
    }

    private void burstWave(Location location, String effect, int requested, double horizontal, double vertical) {
        int count = particles(requested);
        if (count <= 0) {
            return;
        }
        switch (effect) {
            case "rainbow" -> rainbow(location, count, horizontal, vertical, 1.5f);
            case "love" -> {
                emit(location, Particle.HEART, (count + 1) / 2, horizontal, vertical);
                emit(location, Particle.CRIT, count / 2, horizontal, vertical);
            }
            default -> emit(location, switch (effect) {
                case "dj" -> Particle.NOTE;
                case "water" -> Particle.SPLASH;
                case "impact" -> Particle.CRIT;
                case "bouncy" -> Particle.ITEM_SLIME;
                case "frost" -> Particle.SNOWFLAKE;
                case "mining", "shockwave" -> Particle.CLOUD;
                case "napalm" -> Particle.LAVA;
                case "lightning" -> Particle.ELECTRIC_SPARK;
                case "blackhole" -> Particle.REVERSE_PORTAL;
                case "ender" -> Particle.PORTAL;
                case "airstrike" -> Particle.SMOKE;
                case "nuke" -> Particle.EXPLOSION;
                default -> Particle.FLAME;
            }, count, horizontal, vertical);
        }
    }

    private void spawnCreeper(Location requested, LaunchContext context, EntityBudget.Ticket ticket, ExplosiveTags.Flags flags) {
        Location location = admitted(requested, context, ticket, ProtectionKind.CREEPER, TntEffects::ground);
        if (location == null) {
            managed.budget().release(ticket);
            return;
        }
        try {
            Creeper entity = location.getWorld().spawn(location, Creeper.class, creeper -> {
                creeper.setPowered(true);
                creeper.setAI(configuration.get().effects().creeperAI());
                protection.tag(creeper, context, ProtectionKind.CREEPER);
                tags.writeFlags(creeper, flags);
                managed.prepare(creeper, ticket);
            });
            if (!managed.track(entity, ticket, null)) {
                managed.budget().diagnostics().secondarySuppressed(SecondarySuppression.TRACKING_FAILED);
            }
        } catch (RuntimeException exception) {
            failed(ticket, exception);
        }
    }

    private void firework(Location location, boolean creeper, LaunchContext context, long generation, ExplosiveTags.Flags flags) {
        EntityBudget.Ticket ticket = reserve(location, context, generation);
        if (ticket != null && !FoliaScheduler.runRegion(plugin, location, () -> spawnFirework(location, creeper, context, ticket, flags))) {
            managed.budget().diagnostics().secondarySuppressed(SecondarySuppression.SCHEDULER);
            managed.budget().release(ticket);
        }
    }

    private void spawnFirework(Location requested, boolean creeper, LaunchContext context, EntityBudget.Ticket ticket,
                               ExplosiveTags.Flags flags) {
        Location location = admitted(requested, context, ticket, ProtectionKind.FIREWORK, TntEffects::open);
        if (location == null) {
            managed.budget().release(ticket);
            return;
        }
        try {
            Firework entity = location.getWorld().spawn(location, Firework.class, firework -> {
                configureFirework(firework, creeper);
                protection.tag(firework, context, ProtectionKind.FIREWORK);
                tags.writeFlags(firework, flags);
                managed.prepare(firework, ticket);
            });
            if (!managed.track(entity, ticket, null)) {
                managed.budget().diagnostics().secondarySuppressed(SecondarySuppression.TRACKING_FAILED);
            }
            if (creeper && managed.current(ticket)) {
                entity.detonate();
            }
        } catch (RuntimeException exception) {
            failed(ticket, exception);
        }
    }

    EntityBudget.Ticket reserve(Location location, LaunchContext context, long generation) {
        EntityBudget.Admission admission = managed.budget().reserve(context.owner(), location.getWorld().getUID(), EntityBudget.Kind.SECONDARY,
                configuration.get().limits(), generation);
        if (admission.ticket() == null) {
            managed.budget().diagnostics().secondarySuppressed(admission.denial() == EntityBudget.Denial.STOPPED
                    ? SecondarySuppression.STOPPED : SecondarySuppression.QUOTA);
        }
        return admission.ticket();
    }

    private Location admitted(Location requested, LaunchContext context, EntityBudget.Ticket ticket, ProtectionKind kind,
                              UnaryOperator<Location> placement) {
        SecondarySuppression reason;
        if (!managed.current(ticket)) {
            reason = SecondarySuppression.STOPPED;
        } else if (!requested.getWorld().isChunkLoaded(requested.getBlockX() >> 4, requested.getBlockZ() >> 4)) {
            reason = SecondarySuppression.UNLOADED_CHUNK;
        } else {
            Location location = placement.apply(requested);
            if (protection.allows(location, context, kind)) {
                return location;
            }
            reason = SecondarySuppression.PROTECTION;
        }
        managed.budget().diagnostics().secondarySuppressed(reason);
        return null;
    }

    private static Location ground(Location start) {
        World world = start.getWorld();
        int x = start.getBlockX();
        int z = start.getBlockZ();
        for (int distance = 0; distance <= PLACEMENT_SEARCH; distance++) {
            int[] offsets = distance == 0 ? new int[]{0} : new int[]{-distance, distance};
            for (int offset : offsets) {
                int y = start.getBlockY() + offset;
                if (passable(world, x, y, z) && passable(world, x, y + 1, z) && !passable(world, x, y - 1, z)) {
                    return new Location(world, start.getX(), y, start.getZ());
                }
            }
        }
        return start;
    }

    private static Location open(Location start) {
        World world = start.getWorld();
        for (int rise = 0; rise <= PLACEMENT_SEARCH; rise++) {
            if (passable(world, start.getBlockX(), start.getBlockY() + rise, start.getBlockZ())) {
                return start.clone().add(0, rise, 0);
            }
        }
        return start;
    }

    static boolean passable(World world, int x, int y, int z) {
        return y >= world.getMinHeight() && y < world.getMaxHeight() && world.getBlockAt(x, y, z).isPassable();
    }

    private static Location center(TNTPrimed entity) {
        return entity.getLocation().add(0, TNT_CENTER, 0);
    }

    int particles(int requested) {
        return managed.budget().particles(requested, configuration.get().effects().particlesPerTick());
    }

    int burstParticles() {
        return configuration.get().effects().burstParticles();
    }

    EffectSounds sounds() {
        return sounds;
    }

    ManagedEffects managed() {
        return managed;
    }

    ProtectionService protection() {
        return protection;
    }

    JavaPlugin plugin() {
        return plugin;
    }

    Supplier<RuntimeConfig> configuration() {
        return configuration;
    }

    RegenerationService regeneration() {
        return regeneration;
    }

    BlockLogger blockLogger() {
        return blockLogger.get();
    }

    private void failed(EntityBudget.Ticket ticket, RuntimeException exception) {
        managed.budget().diagnostics().secondarySuppressed(SecondarySuppression.SPAWN_FAILED);
        managed.budget().release(ticket);
        plugin.getLogger().log(Level.SEVERE, "Could not spawn secondary TNT effect in world " + ticket.world(), exception);
    }

    private void configureFirework(Firework firework, boolean creeper) {
        FireworkMeta meta = firework.getFireworkMeta();
        meta.setPower(creeper ? 3 : 0);
        if (creeper) {
            meta.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.CREEPER).withColor(Color.GREEN).flicker(true).build());
        } else {
            ThreadLocalRandom random = ThreadLocalRandom.current();
            int count = random.nextInt(1, 4);
            for (int index = 0; index < count; index++) {
                FireworkEffect.Builder builder = FireworkEffect.builder().with(FIREWORK_SHAPES[random.nextInt(FIREWORK_SHAPES.length)]);
                int colors = random.nextInt(1, 4);
                for (int color = 0; color < colors; color++) {
                    builder.withColor(COLORS[random.nextInt(COLORS.length)]);
                }
                builder.withFade(COLORS[random.nextInt(COLORS.length)]);
                boolean flicker = random.nextBoolean();
                meta.addEffect(builder.flicker(flicker).trail(!flicker).build());
            }
        }
        firework.setFireworkMeta(meta);
    }

    private void rainbow(Location location, int count, double horizontal, double vertical, float size) {
        int groups = Math.min(count, 7);
        for (int index = 0; index < groups; index++) {
            int amount = count / groups + (index < count % groups ? 1 : 0);
            location.getWorld().spawnParticle(Particle.DUST, location, amount, horizontal, vertical, horizontal, 0,
                    new Particle.DustOptions(randomColor(), size));
        }
    }

    void emit(Location location, Particle particle, int count, double horizontal, double vertical) {
        if (count > 0) {
            location.getWorld().spawnParticle(particle, location, count, horizontal, vertical, horizontal, 0.01);
        }
    }

    void dust(Location location, int count, Color color, float size, double horizontal, double vertical) {
        if (count > 0) {
            location.getWorld().spawnParticle(Particle.DUST, location, count, horizontal, vertical, horizontal, 0,
                    new Particle.DustOptions(color, size));
        }
    }

    private static Color randomColor() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        return Color.fromRGB(random.nextInt(125, 256), random.nextInt(125, 256), random.nextInt(125, 256));
    }

    private static boolean slowed(Vector previous, Vector current) {
        double before = previous.lengthSquared();
        return before > 0.04 && current.lengthSquared() < before * 0.25;
    }

    private static final class CountdownLabel {
        private final TNTPrimed entity;
        private int shownTenths = Integer.MIN_VALUE;

        private CountdownLabel(TNTPrimed entity) {
            this.entity = entity;
        }

        private void tick() {
            int fuse = entity.getFuseTicks();
            int tenths = fuse >= 200 ? (int) Math.ceil(fuse / 20.0) * 10 : fuse / 2;
            if (tenths == shownTenths) {
                return;
            }
            shownTenths = tenths;
            entity.setCustomName(countdown(fuse));
            entity.setCustomNameVisible(true);
        }
    }

    private static final class ImpactMotion {
        private final TNTPrimed entity;
        private final UUID owner;
        private Vector previous;
        private boolean triggered;

        private ImpactMotion(TNTPrimed entity, UUID owner) {
            this.entity = entity;
            this.owner = owner;
        }

        private void tick() {
            if (triggered) {
                return;
            }
            Vector velocity = entity.getVelocity();
            if (previous != null && (entity.isOnGround() || slowed(previous, velocity) || touching())) {
                triggered = true;
                entity.setFuseTicks(0);
                return;
            }
            previous = velocity;
        }

        private boolean touching() {
            return !entity.getWorld().getNearbyEntities(entity.getBoundingBox().expand(0.25),
                    other -> other instanceof LivingEntity && !other.getUniqueId().equals(owner)).isEmpty();
        }
    }

    private static final class BounceMotion {
        private final TntEffects effects;
        private final TNTPrimed entity;
        private Vector previous;
        private int bounces;
        private boolean finished;

        private BounceMotion(TntEffects effects, TNTPrimed entity) {
            this.effects = effects;
            this.entity = entity;
        }

        private void tick() {
            if (finished) {
                return;
            }
            Vector velocity = entity.getVelocity();
            if (previous == null) {
                previous = velocity;
                return;
            }
            double x = velocity.getX();
            double z = velocity.getZ();
            boolean wall = false;
            if (Math.abs(previous.getX()) > 0.1 && Math.abs(x) < 0.02) {
                x = -previous.getX() * 0.7;
                wall = true;
            }
            if (Math.abs(previous.getZ()) > 0.1 && Math.abs(z) < 0.02) {
                z = -previous.getZ() * 0.7;
                wall = true;
            }
            if (entity.isOnGround() && previous.getY() < -0.08) {
                if (bounces >= BOUNCES) {
                    finished = true;
                    entity.setFuseTicks(0);
                    return;
                }
                bounces++;
                Vector bounce = new Vector(wall ? x : previous.getX() * 0.8, Math.clamp(-previous.getY() * 0.75, 0.3, 1.0),
                        wall ? z : previous.getZ() * 0.8);
                entity.setVelocity(bounce);
                effects.bounced(entity, bounces);
                previous = bounce;
                return;
            }
            if (wall) {
                Vector reflected = new Vector(x, velocity.getY(), z);
                entity.setVelocity(reflected);
                effects.bounced(entity, bounces);
                previous = reflected;
                return;
            }
            previous = velocity;
        }
    }

    private static final class TrailPath {
        private Location previous;

        private TrailPath(Location previous) {
            this.previous = previous;
        }
    }
}
