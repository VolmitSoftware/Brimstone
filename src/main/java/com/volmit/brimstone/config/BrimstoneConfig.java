package com.volmit.brimstone.config;

import art.arcane.volmlib.util.config.ConfigJson;
import art.arcane.volmlib.util.config.ConfigDescription;
import art.arcane.volmlib.util.config.ConfigDoc;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@ConfigDescription("Brimstone TNT launchers, effects, limits, and protection settings.")
public final class BrimstoneConfig {
    @ConfigDoc("Launch switch, server language, and update notices.")
    public General general = new General();
    @ConfigDoc("Anonymous bStats usage statistics.")
    public Metrics metrics = new Metrics();
    @ConfigDoc("Startup splash and editor feedback sounds.")
    public Presentation presentation = new Presentation();
    @ConfigDoc("Automatic reloading of brimstone.toml and language files.")
    public HotReload hotReload = new HotReload();
    @ConfigDoc("Debug report uploads.")
    public Debug debug = new Debug();
    @ConfigDoc("Crafting, launch cooldown, and default fuel.")
    public Gameplay gameplay = new Gameplay();
    @ConfigDoc("Worlds and protection checks that decide where TNT may act.")
    public Access access = new Access();
    @ConfigDoc("Caps on live TNT and the creepers and fireworks it spawns.")
    public Limits limits = new Limits();
    @ConfigDoc("Particle budgets, secondary entity lifetime, countdown labels, and creeper behavior.")
    public Effects effects = new Effects();
    @ConfigDoc("Volume and switches for Brimstone's own launch, flight, and detonation sounds.")
    public Sounds sounds = new Sounds();
    @ConfigDoc("Timing for launchers with regenerate = true.")
    public Regeneration regeneration = new Regeneration();
    @ConfigDoc("Crater, siren, and defusing for the nuke effect.")
    public Nuke nuke = new Nuke();
    @ConfigDoc("The remote detonator item.")
    public Detonator detonator = new Detonator();
    @ConfigDoc("Launcher definitions keyed by ID, from 1 to 64 entries.")
    public Map<String, Definition> definitions = defaults();

    public BrimstoneConfig copy() {
        return ConfigJson.fromJson(ConfigJson.toJson(this, false), BrimstoneConfig.class);
    }

    private static Map<String, Definition> defaults() {
        Map<String, Definition> result = new LinkedHashMap<>();
        result.put("notch", definition("notch", "&bNotch's Bomb", 0.5, 8, true, "COAL", 3,
                "&7Notch's long lost experimental, coal-powered bomb"));
        Definition creeper = definition("creeper", "&aCreeper Bomb", 2.5, 8, true, "GUNPOWDER", 8, "&7Hissss.....");
        creeper.lift = 1.0;
        result.put("creeper", creeper);
        Definition firework = definition("firework", "&bFirework Supreme", 1.0, 10, false, "FIREWORK_STAR", 4,
                "&7A firework trail with an explosive finish.");
        firework.lift = 1.5;
        result.put("firework", firework);
        Definition love = definition("love", "&cCupid's Love Bomb", 1.25, 3, true, "REDSTONE", 2,
                "&cSend your enemies some love.");
        love.fuelMaterial = "REDSTONE";
        result.put("love", love);
        result.put("dj", definition("dj", "&dDJ's Bass Drop", 1.69, 10, true, "DIAMOND", 1,
                "&7Drop the bass."));
        result.put("rainbow", definition("rainbow", "&cLuc&eky R&aain&bbow", 1.0, 15, false, "GOLD_INGOT", 3,
                "&7What lies at the end of the rainbow..?"));
        result.put("water", definition("water", "&bWater", 1.5, 5, false, "COD", 1,
                "&7A splash before the blast."));
        result.put("impact", tuned(definition("impact", "&6Impact Charge", 1.6, 4, false, "ARROW", 2,
                "&7Explodes on contact."), 0.1, 100));
        result.put("cluster", tuned(definition("cluster", "&cCluster Bomb", 1.0, 4, false, "IRON_NUGGET", 4,
                "&7Splits into four smaller charges."), 0.3, 60));
        result.put("bouncy", tuned(definition("bouncy", "&aBouncy Bomb", 1.0, 4, false, "SLIME_BALL", 2,
                "&7Bounces three times, then blows."), 0.4, 120));
        result.put("frost", tuned(definition("frost", "&bFrost Bomb", 1.2, 5, false, "SNOWBALL", 4,
                "&7Freezes and slows without breaking blocks."), 0.2, 60));
        result.put("smoke", tuned(definition("smoke", "&8Smoke Screen", 1.0, 6, false, "CHARCOAL", 3,
                "&7A blinding cloud that spares you."), 0.2, 60));
        Definition mining = tuned(definition("mining", "&7Mining Charge", 1.0, 3, false, "IRON_INGOT", 2,
                "&7Every broken block drops as an item."), 0.2, 60);
        mining.damageEntities = false;
        result.put("mining", mining);
        result.put("airstrike", tuned(definition("airstrike", "&cAirstrike Flare", 1.2, 3, false, "FEATHER", 3,
                "&7Marks a target for a line of bombs."), 0.4, 50));
        result.put("napalm", tuned(definition("napalm", "&6Napalm", 1.2, 2.5F, true, "BLAZE_POWDER", 2,
                "&7Spreads fire across the ground."), 0.3, 60));
        result.put("lightning", tuned(definition("lightning", "&eThunder Charge", 1.2, 2, false, "COPPER_INGOT", 3,
                "&7Calls lightning down on everything nearby."), 0.3, 60));
        result.put("blackhole", tuned(definition("blackhole", "&5Black Hole", 1.0, 6, false, "CRYING_OBSIDIAN", 1,
                "&7Pulls everything in, then lets go."), 0.3, 60));
        result.put("shockwave", tuned(definition("shockwave", "&fShockwave", 1.0, 6, false, "BREEZE_ROD", 1,
                "&7Throws everything outward without breaking blocks."), 0.3, 50));
        result.put("ender", tuned(definition("ender", "&3Ender Charge", 1.5, 5, false, "ENDER_PEARL", 2,
                "&7Takes you where it lands and scatters anyone there."), 0.3, 60));
        Definition nuke = tuned(definition("nuke", "&4&lNuke", 0.8, 8, true, "NETHER_STAR", 0,
                "&7A long siren, then a crater. Shears defuse it."), 0.4, 300);
        nuke.fuelCount = 8;
        result.put("nuke", nuke);
        return result;
    }

    private static Definition tuned(Definition definition, double lift, int fuseTicks) {
        definition.lift = lift;
        definition.fuseTicks = fuseTicks;
        return definition;
    }

    private static Definition definition(String effect, String name, double velocity, float radius, boolean fire,
                                         String material, int count, String description) {
        Definition definition = new Definition();
        definition.effect = effect;
        definition.name = name;
        definition.velocity = velocity;
        definition.radius = radius;
        definition.fire = fire;
        definition.craftingMaterial = material;
        definition.craftingCount = count;
        definition.lore = new ArrayList<>(List.of(description, "&7Left-click the air to launch."));
        return definition;
    }

    public static final class General {
        @ConfigDoc(value = "Allow new TNT launches.", impact = "TNT already in flight still finishes; crafting and commands stay available.")
        public boolean enabled = true;
        @ConfigDoc(value = "Server default language: en_US, a repository locale, or the name of any languages/<id>.toml file.", impact = "Repository languages download when selected and update without losing your edits; missing messages use English.")
        public String language = "en_US";
        @ConfigDoc(value = "Tell players with brimstone.update about newer Brimstone releases.", impact = "The check runs once at startup; nothing is downloaded or installed.")
        public boolean updateNotifications = true;
    }

    public static final class Metrics {
        @ConfigDoc(value = "Send anonymous Brimstone usage statistics to bStats.", impact = "The global plugins/bStats/config.yml opt-out still applies; changes apply without a restart.")
        public boolean enabled = true;
    }

    public static final class Presentation {
        @ConfigDoc(value = "Print the Brimstone banner with version and platform details when the server starts.", impact = "Read once at startup; the banner always prints when Brimstone fails to enable.")
        public boolean splashScreen = true;
        @ConfigDoc(value = "Allow an occasional alternate banner art on startup.", impact = "One start in ten uses an alternate when enabled; the detail rows never change.")
        public boolean alternateSplashes = true;
        @ConfigDoc(value = "Play a sound for command results, editor saves, menu clicks, and denied launches.", impact = "Paging and help stay silent.")
        public boolean commandSounds = true;
        @ConfigDoc(value = "Where launch denials appear: ACTION_BAR, CHAT, or OFF.", impact = "Players can also mute denials for themselves with /brimstone toggle notices.")
        public String denialChannel = "ACTION_BAR";
    }

    public static final class HotReload {
        @ConfigDoc(value = "Apply brimstone.toml and language file changes automatically.", impact = "Invalid edits keep the last valid settings; edits made while this is off are not replayed when it is turned back on.")
        public boolean enabled = true;
        @ConfigDoc("File watcher poll interval in milliseconds (250 to 60000).")
        public long pollIntervalMillis = 1000L;
        @ConfigDoc("Quiet period before a changed file is applied, in milliseconds (250 to 60000).")
        public long cooldownMillis = 1500L;
        @ConfigDoc(value = "Show players with brimstone.config an action bar notice when file changes are applied or rejected.", impact = "The console always logs the outcome.")
        public boolean notifyOperators = true;
    }

    public static final class Debug {
        @ConfigDoc(value = "Allow /brimstone debug dump upload=true to upload reports to mclo.gs.", impact = "Reports are always saved locally; uploads happen only when an operator asks for one.")
        public boolean uploadEnabled = true;
    }

    public static final class Gameplay {
        @ConfigDoc(value = "Register crafting recipes for launchers with a crafting count above zero.", impact = "Turning it off removes the recipes when the change applies.")
        public boolean craftingEnabled = true;
        @ConfigDoc(value = "Delay between launches by one player, in ticks (0 to 72000).", impact = "brimstone.bypass.cooldown skips it; leaving and rejoining does not reset it.")
        public int cooldownTicks = 30;
        @ConfigDoc(value = "Default fuel item spent on each launch.", impact = "A definition with an empty fuelMaterial uses this item.")
        public String fuelMaterial = "GUNPOWDER";
        @ConfigDoc(value = "Default number of fuel items spent on each launch (0 to 64).", impact = "A definition fuelCount of -1 uses this value.")
        public int fuelCount = 1;
        @ConfigDoc(value = "Allow players in spectator mode to launch, place, or detonate TNT.", impact = "Off blocks spectators even with bypass permissions.")
        public boolean spectatorLaunching = false;
        @ConfigDoc(value = "Allow launchers to be placed as blocks that keep their type when ignited.", impact = "Placing needs brimstone.place; a placed launcher only goes off while the player who placed it is online.")
        public boolean placeableLaunchers = true;
        @ConfigDoc(value = "Let dispensers fire launchers.", impact = "Only dispensers placed by a player fire launchers, and only while that player is online and could launch the type.")
        public boolean dispenserLaunchers = true;
    }

    public static final class Access {
        @ConfigDoc(value = "World filter mode: ALL, ALLOWLIST, or DENYLIST.", impact = "ALLOWLIST permits only the listed worlds; DENYLIST blocks them.")
        public String worldMode = "ALL";
        @ConfigDoc("Exact world names used by the world filter (at most 128 unique, nonblank names of up to 128 characters).")
        public List<String> worlds = new ArrayList<>();
        @ConfigDoc(value = "WorldGuard checks: AUTO, REQUIRED, or DISABLED.", impact = "REQUIRED denies launches while WorldGuard is missing; AUTO checks only when it is installed.")
        public String worldGuard = "AUTO";
        @ConfigDoc(value = "Check other protection plugins by asking whether the launching player could break the block at each affected spot.", impact = "Covers the launch spot, TNT flight and explosion, every destroyed block, fire, secondary spawns, and damage. Effects are denied while the player is offline. WorldGuard is checked through access.worldGuard instead.")
        public boolean protectionPlugins = true;
    }

    public static final class Limits {
        @ConfigDoc(value = "Live launched TNT per player (0 to 10000).", impact = "Zero denies new launches.")
        public int tntPerPlayer = 8;
        @ConfigDoc(value = "Live launched TNT per world (0 to 10000).", impact = "Zero denies new launches.")
        public int tntPerWorld = 64;
        @ConfigDoc(value = "Live launched TNT on the server (0 to 10000).", impact = "Zero denies new launches.")
        public int tntPerServer = 256;
        @ConfigDoc("Live creepers and fireworks spawned by one player's TNT (0 to 50000).")
        public int secondaryPerPlayer = 16;
        @ConfigDoc("Live creepers and fireworks spawned by TNT in one world (0 to 50000).")
        public int secondaryPerWorld = 128;
        @ConfigDoc("Live creepers and fireworks spawned by TNT on the server (0 to 50000).")
        public int secondaryPerServer = 512;
    }

    public static final class Effects {
        @ConfigDoc(value = "Ticks between particle trail pulses (1 to 200).", impact = "Sound timing is independent.")
        public int trailIntervalTicks = 2;
        @ConfigDoc("Particles in each trail pulse (0 to 256).")
        public int trailParticles = 4;
        @ConfigDoc("Particles in each explosion burst (0 to 4096).")
        public int burstParticles = 60;
        @ConfigDoc(value = "Particles Brimstone may emit per tick across the server (0 to 65536).", impact = "Output beyond the budget is suppressed.")
        public int particlesPerTick = 4096;
        @ConfigDoc("Ticks before a secondary creeper or firework is removed (1 to 72000).")
        public int secondaryLifetimeTicks = 600;
        @ConfigDoc(value = "Give creepers from the creeper effect normal AI so they chase and explode near players.", impact = "When off, the charged creepers stand still and cannot explode; they are removed after secondaryLifetimeTicks.")
        public boolean creeperAI = true;
        @ConfigDoc(value = "Show the time left above primed launcher TNT.", impact = "Every nearby player sees the label.")
        public boolean countdown = true;
    }

    public static final class Sounds {
        @ConfigDoc(value = "Play Brimstone's own sounds.", impact = "Vanilla explosion sounds always play.")
        public boolean enabled = true;
        @ConfigDoc("Volume multiplier for Brimstone sounds (0 to 2).")
        public double volume = 1.0;
        @ConfigDoc("Play a sound when TNT is launched.")
        public boolean launch = true;
        @ConfigDoc("Play sounds while TNT is in flight, such as the DJ melody, the creeper hiss, and the nuke siren.")
        public boolean flight = true;
        @ConfigDoc("Play the extra sounds an effect adds when it detonates.")
        public boolean detonation = true;
    }

    public static final class Regeneration {
        @ConfigDoc(value = "Ticks after an explosion before blocks start to come back (20 to 72000).", impact = "Applies to launchers with regenerate = true.")
        public int delayTicks = 200;
        @ConfigDoc("Blocks restored per tick in each chunk (1 to 512).")
        public int blocksPerTick = 16;
    }

    public static final class Nuke {
        @ConfigDoc(value = "Radius of the crater dug after the blast (0 to 32).", impact = "Zero leaves only the normal explosion. Protection checks apply to every block.")
        public int craterRadius = 14;
        @ConfigDoc("Ticks between crater layers (1 to 20).")
        public int layerTicks = 2;
        @ConfigDoc("Sound a siren while the nuke's fuse burns.")
        public boolean siren = true;
        @ConfigDoc(value = "Let players defuse a primed nuke by right-clicking it with the defuse item.", impact = "Any player can defuse; a defused nuke drops nothing.")
        public boolean defusable = true;
        @ConfigDoc("Item used to defuse a primed nuke.")
        public String defuseItem = "SHEARS";
    }

    public static final class Detonator {
        @ConfigDoc(value = "Allow the remote detonator.", impact = "Right-click with it to set off your own launched TNT and placed launchers in range.")
        public boolean enabled = true;
        @ConfigDoc("Detonator reach in blocks (8 to 256).")
        public int range = 64;
        @ConfigDoc(value = "Register the detonator recipe: one tripwire hook, one redstone torch, and one iron ingot.", impact = "Operators can always give one with /brimstone give detonator.")
        public boolean crafting = true;
        @ConfigDoc("Ticks between detonator uses by one player (0 to 1200).")
        public int cooldownTicks = 20;
    }

    public static final class Definition {
        @ConfigDoc(value = "Built-in effect: notch, creeper, firework, love, dj, rainbow, water, impact, cluster, bouncy, frost, smoke, mining, airstrike, napalm, lightning, blackhole, shockwave, ender, or nuke.", impact = "The effect sets the trail, sound, and payload.")
        public String effect = "notch";
        @ConfigDoc(value = "Item display name with & color codes, up to 256 characters.", impact = "Renaming does not change the launcher's ID.")
        public String name = "&6Notch TNT";
        @ConfigDoc("Item lore lines with & color codes (at most 16 lines of up to 512 characters each).")
        public List<String> lore = new ArrayList<>(List.of("&7Left-click the air to launch."));
        @ConfigDoc("Launch speed in blocks per tick (0 to 4).")
        public double velocity = 1.5;
        @ConfigDoc(value = "Extra upward launch speed in blocks per tick (0 to 2).", impact = "Added to the aimed direction, so the TNT arcs upward even when aimed level.")
        public double lift = 0.0;
        @ConfigDoc(value = "Explosion radius (0 to 16).", impact = "Zero still runs the effect payload. Frost and smoke use it as their area and never break blocks.")
        public float radius = 3.0F;
        @ConfigDoc(value = "Set fire to blocks around the explosion.", impact = "Protection checks still apply.")
        public boolean fire = false;
        @ConfigDoc("Fuse length in ticks (1 to 1200).")
        public int fuseTicks = 80;
        @ConfigDoc(value = "Ingredient combined with one TNT in the crafting recipe.", impact = "Must be an item material.")
        public String craftingMaterial = "TNT";
        @ConfigDoc(value = "Number of ingredient items in the recipe (0 to 8).", impact = "Zero omits the recipe.")
        public int craftingCount = 8;
        @ConfigDoc(value = "Fuel item for this launcher.", impact = "Empty uses gameplay.fuelMaterial.")
        public String fuelMaterial = "";
        @ConfigDoc(value = "Fuel items spent on each launch (-1 to 64).", impact = "-1 uses gameplay.fuelCount.")
        public int fuelCount = -1;
        @ConfigDoc(value = "Let the explosion break blocks.", impact = "Off also turns off fire. The blast, knockback, and effect payload still happen.")
        public boolean breakBlocks = true;
        @ConfigDoc(value = "Let the explosion and its effects damage players, animals, and vehicles.", impact = "Off keeps the blast harmless; status effects such as frost and smoke still apply.")
        public boolean damageEntities = true;
        @ConfigDoc(value = "Put broken blocks back after regeneration.delayTicks.", impact = "Broken blocks drop nothing, containers and other block entities are left standing, and fire is off.")
        public boolean regenerate = false;
    }
}
