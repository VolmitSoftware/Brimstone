package com.volmit.brimstone.gameplay;

import com.volmit.brimstone.config.TntDefinition;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.Set;

public final class ExplosiveTags {
    public static final String FRAGMENT = "fragment";
    private static final Set<String> HARMLESS = Set.of("frost", "smoke", "airstrike", "blackhole", "shockwave", "ender");
    private final NamespacedKey idKey;
    private final NamespacedKey effectKey;
    private final NamespacedKey radiusKey;
    private final NamespacedKey fireKey;
    private final NamespacedKey flagsKey;

    public ExplosiveTags(Plugin plugin) {
        idKey = new NamespacedKey(plugin, "tnt-id");
        effectKey = new NamespacedKey(plugin, "effect");
        radiusKey = new NamespacedKey(plugin, "radius");
        fireKey = new NamespacedKey(plugin, "fire");
        flagsKey = new NamespacedKey(plugin, "flags");
    }

    public void write(Entity entity, String id, String effect, float radius, boolean fire, Flags flags) {
        PersistentDataContainer data = entity.getPersistentDataContainer();
        data.set(idKey, PersistentDataType.STRING, id);
        data.set(effectKey, PersistentDataType.STRING, effect);
        data.set(radiusKey, PersistentDataType.FLOAT, radius);
        data.set(fireKey, PersistentDataType.BYTE, (byte) (fire ? 1 : 0));
        writeFlags(entity, flags);
    }

    public void writeFlags(Entity entity, Flags flags) {
        entity.getPersistentDataContainer().set(flagsKey, PersistentDataType.BYTE, flags.encode());
    }

    public Flags flagged(Entity entity) {
        Byte encoded = entity.getPersistentDataContainer().get(flagsKey, PersistentDataType.BYTE);
        return encoded == null ? null : Flags.decode(encoded);
    }

    public Flags flags(Entity entity) {
        Byte encoded = entity.getPersistentDataContainer().get(flagsKey, PersistentDataType.BYTE);
        return encoded == null ? Flags.DEFAULT : Flags.decode(encoded);
    }

    public Profile read(Entity entity) {
        PersistentDataContainer data = entity.getPersistentDataContainer();
        String id = data.get(idKey, PersistentDataType.STRING);
        String effect = data.get(effectKey, PersistentDataType.STRING);
        Float radius = data.get(radiusKey, PersistentDataType.FLOAT);
        Byte fire = data.get(fireKey, PersistentDataType.BYTE);
        if (id == null || effect == null || !(TntDefinition.EFFECTS.contains(effect) || effect.equals(FRAGMENT)) || radius == null
                || !Float.isFinite(radius) || radius < 0 || radius > 32 || fire == null) {
            return null;
        }
        return new Profile(id, effect, radius, fire == 1, flags(entity));
    }

    public static boolean harmless(String effect) {
        return HARMLESS.contains(effect);
    }

    public record Flags(boolean breakBlocks, boolean damageEntities, boolean regenerate) {
        public static final Flags DEFAULT = new Flags(true, true, false);

        public static Flags of(TntDefinition definition) {
            return new Flags(definition.breakBlocks(), definition.damageEntities(), definition.regenerate());
        }

        byte encode() {
            return (byte) ((breakBlocks ? 1 : 0) | (damageEntities ? 2 : 0) | (regenerate ? 4 : 0));
        }

        static Flags decode(byte value) {
            return new Flags((value & 1) != 0, (value & 2) != 0, (value & 4) != 0);
        }
    }

    public record Profile(String id, String effect, float radius, boolean fire, Flags flags) {
        public float blastRadius() {
            return harmless(effect) ? 0 : radius;
        }

        public boolean blastFire() {
            return fire && !harmless(effect) && flags.breakBlocks() && !flags.regenerate();
        }
    }
}
