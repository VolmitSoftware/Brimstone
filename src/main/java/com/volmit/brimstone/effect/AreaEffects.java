package com.volmit.brimstone.effect;

import art.arcane.volmlib.util.scheduling.EntityTeleports;
import art.arcane.volmlib.util.scheduling.FoliaScheduler;
import com.volmit.brimstone.config.SoundSettings;
import com.volmit.brimstone.gameplay.EntityBudget;
import com.volmit.brimstone.gameplay.ExplosiveTags;
import com.volmit.brimstone.gameplay.ManagedEffects;
import com.volmit.brimstone.protection.LaunchContext;
import com.volmit.brimstone.protection.ProtectionKind;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.util.Vector;

import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;

final class AreaEffects {
    private static final int AIRSTRIKE_BOMBS = 5;
    private static final int AIRSTRIKE_DELAY_TICKS = 30;
    private static final int AIRSTRIKE_HEIGHT = 24;
    private static final int LIGHTNING_TARGETS = 4;
    private static final double LIGHTNING_DAMAGE = 5;
    private static final int VORTEX_TICKS = 80;
    private static final int VORTEX_STEP = 2;
    private static final int SHOCKWAVE_STEPS = 6;
    private static final int NAPALM_FIRE_TICKS = 100;
    private static final Color FLARE = Color.fromRGB(255, 48, 48);
    private final TntEffects effects;

    AreaEffects(TntEffects effects) {
        this.effects = effects;
    }

    void airstrike(Location location, float radius, ExplosiveTags.Flags flags, LaunchContext context, long generation, Vector heading) {
        World world = location.getWorld();
        effects.sounds().play(location, Sound.ITEM_GOAT_HORN_SOUND_0, SoundSettings.Stage.DETONATION, 3, 1.2f);
        effects.dust(location.clone().add(0, 1, 0), effects.particles(24), FLARE, 2, 0.4, 1.5);
        Vector direction = new Vector(heading.getX(), 0, heading.getZ());
        if (direction.lengthSquared() < 1.0E-4) {
            double angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
            direction = new Vector(Math.cos(angle), 0, Math.sin(angle));
        }
        Vector step = direction.normalize().multiply(Math.max(2.5, radius));
        ManagedEffects.Job job = effects.managed().job(context.owner(), world.getUID(), generation);
        double top = world.getMaxHeight() - 2;
        for (int index = 0; index < AIRSTRIKE_BOMBS; index++) {
            double offset = index - (AIRSTRIKE_BOMBS - 1) / 2.0;
            Location ground = location.clone().add(step.clone().multiply(offset));
            Location spawn = new Location(world, ground.getX(), Math.min(top, location.getY() + AIRSTRIKE_HEIGHT), ground.getZ());
            boolean last = index == AIRSTRIKE_BOMBS - 1;
            boolean scheduled = FoliaScheduler.runRegion(effects.plugin(), spawn, () -> {
                boolean live = job.live();
                if (last) {
                    job.finish();
                }
                if (!live) {
                    return;
                }
                EntityBudget.Ticket ticket = effects.reserve(spawn, context, job.generation());
                if (ticket != null) {
                    effects.sounds().play(spawn, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, SoundSettings.Stage.DETONATION, 2, 0.5f);
                    effects.spawnFragment(spawn, new Vector(0, -0.8, 0), 160, radius, context, ticket, flags, true);
                }
            }, AIRSTRIKE_DELAY_TICKS + (long) index * 4);
            if (!scheduled && last) {
                job.finish();
            }
        }
    }

    void napalm(Location location, float radius, ExplosiveTags.Flags flags, LaunchContext context) {
        double reach = Math.clamp(radius * 2.5, 3, 12);
        effects.sounds().play(location, Sound.ITEM_FIRECHARGE_USE, SoundSettings.Stage.DETONATION, 2, 0.6f);
        effects.sounds().play(location, Sound.BLOCK_FIRE_AMBIENT, SoundSettings.Stage.DETONATION, 2, 0.8f);
        effects.emit(location, Particle.LAVA, effects.particles(Math.max(4, effects.burstParticles() / 3)), reach * 0.4, 0.5);
        if (flags.breakBlocks() && !flags.regenerate()) {
            ThreadLocalRandom random = ThreadLocalRandom.current();
            int spots = Math.clamp((int) (reach * reach * 0.8), 8, 96);
            for (int index = 0; index < spots; index++) {
                double angle = random.nextDouble(Math.PI * 2);
                double distance = Math.sqrt(random.nextDouble()) * reach;
                Location column = location.clone().add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance);
                if (!FoliaScheduler.isOwnedByCurrentRegion(column)) {
                    continue;
                }
                Block target = surface(column);
                if (target == null) {
                    continue;
                }
                Location spot = target.getLocation();
                if (effects.protection().allows(spot, context, ProtectionKind.TNT)
                        && effects.protection().allows(spot, context, ProtectionKind.FIRE)) {
                    target.setType(Material.FIRE);
                    effects.blockLogger().placed(context.name(), spot, target.getBlockData());
                }
            }
        }
        if (!flags.damageEntities()) {
            return;
        }
        for (LivingEntity target : TntEffects.nearby(location, reach)) {
            effects.act(target, () -> {
                if (target.isValid() && effects.protection().affects(target, context)) {
                    target.setFireTicks(Math.max(target.getFireTicks(), NAPALM_FIRE_TICKS));
                }
            });
        }
    }

    void lightning(Location location, float radius, ExplosiveTags.Flags flags, LaunchContext context, long generation) {
        World world = location.getWorld();
        double reach = Math.clamp(radius * 3, 6, 16);
        world.strikeLightningEffect(location);
        List<LivingEntity> targets = TntEffects.nearby(location, reach).stream()
                .filter(target -> !target.getUniqueId().equals(context.owner()))
                .sorted(Comparator.comparingDouble(target -> target.getLocation().distanceSquared(location)))
                .limit(LIGHTNING_TARGETS).toList();
        if (targets.isEmpty()) {
            return;
        }
        ManagedEffects.Job job = effects.managed().job(context.owner(), world.getUID(), generation);
        for (int index = 0; index < targets.size(); index++) {
            LivingEntity target = targets.get(index);
            boolean last = index == targets.size() - 1;
            boolean scheduled = FoliaScheduler.runEntity(effects.plugin(), target, () -> {
                boolean live = job.live();
                if (last) {
                    job.finish();
                }
                if (!live || !target.isValid()) {
                    return;
                }
                target.getWorld().strikeLightningEffect(target.getLocation());
                if (flags.damageEntities() && effects.protection().affects(target, context)) {
                    target.damage(LIGHTNING_DAMAGE, DamageSource.builder(DamageType.LIGHTNING_BOLT).build());
                }
            }, 3L + index * 4L, () -> {
                if (last) {
                    job.finish();
                }
            });
            if (!scheduled && last) {
                job.finish();
            }
        }
    }

    void blackhole(Location location, float radius, LaunchContext context, long generation) {
        double reach = Math.clamp(radius * 1.5, 3, 12);
        ManagedEffects.Job job = effects.managed().job(context.owner(), location.getWorld().getUID(), generation);
        effects.sounds().play(location, Sound.BLOCK_END_PORTAL_SPAWN, SoundSettings.Stage.DETONATION, 1.5f, 1.6f);
        vortex(location.clone(), reach, context, job, 0);
    }

    private void vortex(Location center, double reach, LaunchContext context, ManagedEffects.Job job, int age) {
        if (!job.live()) {
            job.finish();
            return;
        }
        boolean collapsing = age >= VORTEX_TICKS;
        int count = effects.particles(10);
        for (int index = 0; index < count; index++) {
            double angle = age * 0.35 + index * Math.PI * 2 / count;
            double ring = reach * (1 - (age % 20) / 20.0);
            effects.emit(center.clone().add(Math.cos(angle) * ring, Math.sin(age * 0.2 + index) * 0.6, Math.sin(angle) * ring),
                    Particle.REVERSE_PORTAL, 1, 0, 0);
        }
        effects.emit(center, Particle.PORTAL, effects.particles(4), 0.3, 0.3);
        if (age % 20 == 0 && !collapsing) {
            effects.sounds().play(center, Sound.BLOCK_PORTAL_AMBIENT, SoundSettings.Stage.DETONATION, 1.5f, 0.5f);
        }
        for (Entity target : center.getWorld().getNearbyEntities(center, reach, reach, reach,
                candidate -> candidate.getLocation().distanceSquared(center) <= reach * reach)) {
            if (target.getUniqueId().equals(context.owner()) || target instanceof Player player && player.getGameMode() == GameMode.SPECTATOR) {
                continue;
            }
            effects.act(target, () -> {
                if (!target.isValid() || (target instanceof LivingEntity || target instanceof Vehicle)
                        && !effects.protection().affects(target, context)) {
                    return;
                }
                Vector toward = center.toVector().subtract(target.getLocation().toVector());
                double distance = toward.length();
                if (collapsing) {
                    Vector away = distance < 0.1 ? new Vector(0, 1, 0) : toward.normalize().multiply(-0.9);
                    target.setVelocity(away.setY(0.5));
                    return;
                }
                if (distance < 0.6) {
                    target.setVelocity(new Vector(0, 0.05, 0));
                } else {
                    Vector pull = toward.normalize().multiply(0.18 + 0.3 * (1 - distance / reach));
                    Vector velocity = target.getVelocity().multiply(0.6).add(pull);
                    target.setVelocity(velocity.setY(Math.clamp(velocity.getY(), -0.4, 0.4)));
                }
                target.setFallDistance(0);
            });
        }
        if (collapsing) {
            effects.sounds().play(center, Sound.ENTITY_ENDER_EYE_DEATH, SoundSettings.Stage.DETONATION, 2, 0.5f);
            effects.emit(center, Particle.REVERSE_PORTAL, effects.particles(effects.burstParticles()), reach * 0.3, 0.6);
            job.finish();
            return;
        }
        if (!FoliaScheduler.runRegion(effects.plugin(), center, () -> vortex(center, reach, context, job, age + VORTEX_STEP), VORTEX_STEP)) {
            job.finish();
        }
    }

    void shockwave(Location location, float radius, ExplosiveTags.Flags flags, LaunchContext context, long generation) {
        double reach = Math.clamp(radius * 2, 4, 16);
        effects.sounds().play(location, Sound.ENTITY_BREEZE_WIND_BURST, SoundSettings.Stage.DETONATION, 3, 0.7f);
        effects.sounds().play(location, Sound.ENTITY_WARDEN_SONIC_BOOM, SoundSettings.Stage.DETONATION, 1.5f, 1.4f);
        effects.emit(location, Particle.SONIC_BOOM, effects.particles(1), 0, 0);
        ManagedEffects.Job job = effects.managed().job(context.owner(), location.getWorld().getUID(), generation);
        ring(location.clone(), reach, job, 0);
        for (Entity target : location.getWorld().getNearbyEntities(location, reach, reach, reach,
                candidate -> candidate.getLocation().distanceSquared(location) <= reach * reach)) {
            if (target instanceof Player player && player.getGameMode() == GameMode.SPECTATOR) {
                continue;
            }
            boolean owner = target.getUniqueId().equals(context.owner());
            effects.act(target, () -> {
                if (!target.isValid() || (target instanceof LivingEntity || target instanceof Vehicle)
                        && !effects.protection().affects(target, context)) {
                    return;
                }
                Vector out = target.getLocation().toVector().subtract(location.toVector()).setY(0);
                double distance = out.length();
                double falloff = 1 - Math.min(1, distance / reach);
                if (distance < 0.1) {
                    double angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
                    out = new Vector(Math.cos(angle), 0, Math.sin(angle));
                }
                target.setVelocity(out.normalize().multiply(1.6 * falloff + 0.4).setY(0.5 + 0.5 * falloff));
                if (!owner && flags.damageEntities() && target instanceof LivingEntity living) {
                    living.damage(2 + 4 * falloff);
                }
            });
        }
    }

    private void ring(Location center, double reach, ManagedEffects.Job job, int step) {
        if (!job.live() || step >= SHOCKWAVE_STEPS) {
            job.finish();
            return;
        }
        double radius = reach * (step + 1) / SHOCKWAVE_STEPS;
        int points = effects.particles(Math.clamp((int) (radius * 6), 8, 64));
        for (int index = 0; index < points; index++) {
            double angle = index * Math.PI * 2 / Math.max(1, points);
            effects.emit(center.clone().add(Math.cos(angle) * radius, 0.2, Math.sin(angle) * radius), Particle.CLOUD, 1, 0, 0);
        }
        if (!FoliaScheduler.runRegion(effects.plugin(), center, () -> ring(center, reach, job, step + 1), 1)) {
            job.finish();
        }
    }

    void ender(Location location, float radius, LaunchContext context) {
        double reach = Math.clamp(radius * 1.5, 3, 10);
        effects.sounds().play(location, Sound.ENTITY_ENDERMAN_TELEPORT, SoundSettings.Stage.DETONATION, 2, 0.8f);
        effects.emit(location, Particle.PORTAL, effects.particles(Math.max(8, effects.burstParticles())), 1, 1);
        for (LivingEntity target : TntEffects.nearby(location, reach)) {
            if (target.getUniqueId().equals(context.owner()) || target instanceof Player player && player.getGameMode() == GameMode.SPECTATOR) {
                continue;
            }
            Location destination = scatter(location);
            if (destination == null) {
                continue;
            }
            effects.act(target, () -> {
                if (target.isValid() && effects.protection().affects(target, context)) {
                    teleport(target, destination);
                }
            });
        }
        Player owner = effects.plugin().getServer().getPlayer(context.owner());
        Location arrival = standable(location.getWorld(), location.getBlockX(), location.getBlockY(), location.getBlockZ(), 3);
        if (owner == null || arrival == null || !effects.protection().allows(arrival, context, ProtectionKind.TNT)) {
            return;
        }
        effects.act(owner, () -> {
            if (owner.isOnline() && owner.getGameMode() != GameMode.SPECTATOR && owner.getWorld().equals(arrival.getWorld())) {
                Location facing = arrival.clone();
                facing.setYaw(owner.getLocation().getYaw());
                facing.setPitch(owner.getLocation().getPitch());
                teleport(owner, facing);
            }
        });
    }

    private void teleport(Entity target, Location destination) {
        EntityTeleports.teleport(effects.plugin(), target, destination, PlayerTeleportEvent.TeleportCause.ENDER_PEARL)
                .whenComplete((moved, failure) -> {
                    if (failure != null) {
                        effects.plugin().getLogger().log(Level.WARNING, "Ender charge could not move " + target.getUniqueId(), failure);
                    }
                });
        effects.emit(destination, Particle.PORTAL, effects.particles(12), 0.4, 0.8);
    }

    private Location scatter(Location origin) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int attempt = 0; attempt < 8; attempt++) {
            double angle = random.nextDouble(Math.PI * 2);
            double distance = random.nextDouble(6, 12);
            int x = (int) Math.floor(origin.getX() + Math.cos(angle) * distance);
            int z = (int) Math.floor(origin.getZ() + Math.sin(angle) * distance);
            Location column = new Location(origin.getWorld(), x, origin.getY(), z);
            if (!FoliaScheduler.isOwnedByCurrentRegion(column) || !origin.getWorld().isChunkLoaded(x >> 4, z >> 4)) {
                continue;
            }
            Location spot = standable(origin.getWorld(), x, origin.getBlockY(), z, 6);
            if (spot != null) {
                return spot;
            }
        }
        return null;
    }

    private static Location standable(World world, int x, int y, int z, int search) {
        for (int distance = 0; distance <= search; distance++) {
            for (int offset : distance == 0 ? new int[]{0} : new int[]{distance, -distance}) {
                int candidate = y + offset;
                if (TntEffects.passable(world, x, candidate, z) && TntEffects.passable(world, x, candidate + 1, z)
                        && candidate - 1 >= world.getMinHeight() && world.getBlockAt(x, candidate - 1, z).getType().isSolid()) {
                    return new Location(world, x + 0.5, candidate, z + 0.5);
                }
            }
        }
        return null;
    }

    private static Block surface(Location column) {
        World world = column.getWorld();
        int x = column.getBlockX();
        int z = column.getBlockZ();
        for (int y = column.getBlockY() + 3; y >= column.getBlockY() - 4; y--) {
            if (y - 1 < world.getMinHeight() || y >= world.getMaxHeight()) {
                continue;
            }
            Block block = world.getBlockAt(x, y, z);
            if (block.isEmpty() && world.getBlockAt(x, y - 1, z).getType().isSolid()) {
                return block;
            }
        }
        return null;
    }
}
