package com.volmit.brimstone;

import art.arcane.volmlib.integration.ReloadAware;
import art.arcane.volmlib.util.config.BukkitConfigEditor;
import art.arcane.volmlib.util.config.ConfigEditorDocument;
import art.arcane.volmlib.util.diagnostics.BukkitDebugDump;
import art.arcane.volmlib.util.diagnostics.DebugDumpContributor;
import art.arcane.volmlib.util.localization.BukkitLanguageSwitcher;
import art.arcane.volmlib.util.localization.LanguageUpstreamSync;
import art.arcane.volmlib.util.localization.MessageArgs;
import art.arcane.volmlib.util.plugin.ComponentMessenger;
import art.arcane.volmlib.util.scheduling.FoliaScheduler;
import art.arcane.volmlib.util.update.BukkitUpdateService;
import com.volmit.brimstone.command.CommandService;
import com.volmit.brimstone.command.ConfigEditorLayout;
import com.volmit.brimstone.command.PlayerMenus;
import com.volmit.brimstone.config.ConfigHotReloadService;
import com.volmit.brimstone.config.ConfigPreset;
import com.volmit.brimstone.config.ConfigRepository;
import com.volmit.brimstone.config.ConfigService;
import com.volmit.brimstone.config.DenialChannel;
import com.volmit.brimstone.config.RuntimeConfig;
import com.volmit.brimstone.diagnostics.EffectDiagnostics;
import com.volmit.brimstone.gameplay.LaunchFeedback;
import com.volmit.brimstone.gameplay.PlayerPreferences;
import com.volmit.brimstone.gameplay.RegenerationService;
import com.volmit.brimstone.gameplay.TntService;
import com.volmit.brimstone.integration.BlockLogService;
import com.volmit.brimstone.integration.BrimstoneIntegrationService;
import com.volmit.brimstone.integration.PlaceholderService;
import com.volmit.brimstone.integration.PlaceholderSource;
import com.volmit.brimstone.localization.LanguageService;
import com.volmit.brimstone.metrics.MetricsService;
import com.volmit.brimstone.presentation.BrimstoneTheme;
import com.volmit.brimstone.presentation.ChoiceMenu;
import com.volmit.brimstone.presentation.SplashScreen;
import io.github.slimjar.app.builder.SpigotApplicationBuilder;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public final class Brimstone extends JavaPlugin implements ReloadAware {
    private final Object configurationLock = new Object();
    private final Set<String> pendingLanguageInstalls = ConcurrentHashMap.newKeySet();
    private ConfigService configuration;
    private LanguageService language;
    private TntService tnt;
    private PlayerPreferences preferences;
    private BlockLogService blockLog;
    private RegenerationService regeneration;
    private PlaceholderService placeholders;
    private ChoiceMenu menus;
    private PlayerMenus playerMenus;
    private BukkitConfigEditor configEditor;
    private BukkitLanguageSwitcher languageSwitcher;
    private BukkitDebugDump debugDump;
    private MetricsService metrics;
    private BukkitUpdateService updates;
    private BrimstoneIntegrationService integration;
    private ConfigHotReloadService hotReload;
    private volatile boolean stopping;
    private boolean stopped;

    public Brimstone() {
        SupportedRuntime.requireSupported(getServer().getBukkitVersion(), Runtime.version().feature());
        getLogger().info("Loading libraries...");
        new SpigotApplicationBuilder(this).build();
        getLogger().info("Libraries loaded.");
    }

    @Override
    public void onEnable() {
        long started = System.nanoTime();
        try {
            configuration = new ConfigService(getDataFolder());
            ConfigRepository.PreparedConfig prepared = configuration.prepareFromDisk();
            configuration.install(prepared);
            metrics = new MetricsService(this);
            metrics.reconfigure(configuration.runtime().metricsEnabled());
            updates = BukkitUpdateService.register(this, new BukkitUpdateService.Options(
                    "VolmitSoftware", "Brimstone", "brimstone.update", () -> configuration.runtime().updateNotifications()));
            language = new LanguageService(getDataFolder(), getLogger());
            try {
                language.install(language.prepare(configuration.runtime().language()));
            } catch (IOException | RuntimeException exception) {
                getLogger().log(Level.WARNING, "Configured language could not load; using English", exception);
                language.install(language.englishFallback(configuration.runtime().language()));
            }
            language.initializeSelections(() -> configuration.runtime().language(), (locale, snapshot) -> {
                synchronized (configurationLock) {
                    if (stopping) {
                        throw new IOException("Brimstone is stopping");
                    }
                    configuration.update(config -> config.general.language = locale);
                    language.install(new LanguageService.PreparedLanguage(locale, language.languageFile(locale), snapshot));
                    hotReload.requestReconfigure();
                }
            });
            preferences = new PlayerPreferences(this);
            preferences.register();
            blockLog = new BlockLogService(this);
            blockLog.register();
            regeneration = new RegenerationService(this, configuration::runtime, () -> blockLog);
            regeneration.register();
            tnt = new TntService(this, configuration::runtime, new Feedback(), preferences, regeneration, () -> blockLog);
            tnt.register();
            menus = new ChoiceMenu(this, (player, key) -> language.render(player, key, MessageArgs.empty()).legacy());
            menus.register();
            playerMenus = new PlayerMenus(this);
            placeholders = new PlaceholderService(this, new Placeholders());
            placeholders.register();
            integration = new BrimstoneIntegrationService(getDescription().getVersion(), this::integrationSnapshot, tnt::diagnostics);
            integration.register(this);
            hotReload = new ConfigHotReloadService(configuration, language, getLogger(), this::reloadFromDisk,
                    this::notifyHotReload);
            configEditor = ConfigEditorLayout.register(this);
            languageSwitcher = BukkitLanguageSwitcher.register(this, language.selections(),
                    new BukkitLanguageSwitcher.Options("brimstone", "brimstone.config", BrimstoneTheme.theme(),
                            language.directorResolver(), language.editorOptions(), null, language.updateAction(),
                            language.displayNames()));
            debugDump = BukkitDebugDump.create(this, new BukkitDebugDump.Options(
                    () -> configuration.runtime().debugUploadEnabled(), this::captureDebugReport,
                    new BukkitDebugDump.Presentation("/brimstone debug dump", "/brimstone debug", BrimstoneTheme.theme(),
                            (key, args) -> language.render(getServer().getConsoleSender(), key, args))));
            new CommandService(this).register();
            hotReload.start();
            language.sourceFailure().ifPresent(failure -> getLogger().log(Level.WARNING,
                    "Language source is unavailable; built-in English and installed language files remain active", failure));
            language.startUpstreamCheck();
            requestConfiguredLanguage();
            integration.markReady();
            long startupMillis = (System.nanoTime() - started) / 1_000_000L;
            RuntimeConfig runtime = configuration.runtime();
            if (runtime.splashScreen()) {
                SplashScreen.print(this, SupportedRuntime.minecraftRange(), runtime.alternateSplashes(), false);
            }
            getLogger().info("Brimstone ready in " + startupMillis + " ms with " + schedulerName()
                    + " scheduling and " + runtime.definitions().size() + " TNT types.");
        } catch (Exception exception) {
            getLogger().log(Level.SEVERE, "Brimstone could not enable", exception);
            SplashScreen.print(this, SupportedRuntime.minecraftRange(), false, true);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        stop();
    }

    @Override
    public CompletionStage<Void> commitReload(PreUnloadReason reason) {
        return stop();
    }

    public String schedulerName() {
        return FoliaScheduler.isFoliaThreading(getServer()) ? "Folia region" : "Bukkit main-thread";
    }

    private synchronized CompletionStage<Void> stop() {
        if (stopped) {
            return CompletableFuture.completedFuture(null);
        }
        stopped = true;
        stopping = true;
        if (integration != null) {
            integration.close();
        }
        if (updates != null) {
            updates.close();
        }
        if (metrics != null) {
            metrics.close();
        }
        if (hotReload != null) {
            hotReload.close();
        }
        synchronized (configurationLock) {
            if (configEditor != null) {
                configEditor.close();
            }
            if (languageSwitcher != null) {
                languageSwitcher.close();
            }
            if (debugDump != null) {
                debugDump.close();
            }
            if (placeholders != null) {
                placeholders.shutdown();
            }
            if (menus != null) {
                menus.close();
            }
            if (tnt != null) {
                tnt.shutdown();
            }
            if (regeneration != null) {
                regeneration.shutdown();
            }
            if (blockLog != null) {
                blockLog.shutdown();
            }
            if (preferences != null) {
                preferences.shutdown();
            }
            if (language != null) {
                language.close();
            }
        }
        HandlerList.unregisterAll(this);
        return CompletableFuture.completedFuture(null);
    }

    public ConfigEditorDocument applyEditorEdit(ConfigEditorDocument.Edit edit) throws IOException {
        synchronized (configurationLock) {
            if (stopping) {
                throw new IOException("Brimstone is stopping");
            }
            ConfigRepository.PreparedConfig candidate = configuration.prepareEditorEdit(edit);
            LanguageService.PreparedLanguage selected = language.prepare(candidate.runtime().language());
            configuration.commitPrepared(candidate);
            language.install(selected);
            tnt.updateRecipes();
            metrics.reconfigure(configuration.runtime().metricsEnabled());
            updates.reconfigure();
            hotReload.requestReconfigure();
            requestConfiguredLanguage();
            return configuration.loadEditorDocument();
        }
    }

    public void applyPreset(CommandSender sender, ConfigPreset preset) {
        CompletableFuture.runAsync(() -> {
            try {
                synchronized (configurationLock) {
                    if (stopping) {
                        throw new IOException("Brimstone is stopping");
                    }
                    configuration.commitPrepared(configuration.prepareChanges(preset.changes()));
                    tnt.updateRecipes();
                    metrics.reconfigure(configuration.runtime().metricsEnabled());
                    updates.reconfigure();
                    hotReload.requestReconfigure();
                }
                feedback(sender, "command.feedback.preset_done", MessageArgs.builder()
                        .trusted("preset", language.render(sender, "preset." + preset.id() + ".name", MessageArgs.empty()).miniMessage()).build(), true);
            } catch (IOException | RuntimeException exception) {
                getLogger().log(Level.SEVERE, "Could not apply the " + preset.id() + " preset", exception);
                feedback(sender, "command.feedback.failed", MessageArgs.empty(), false);
            }
        });
    }

    public void feedback(CommandSender sender, String key, MessageArgs arguments, boolean success) {
        send(sender, key, arguments);
        commandSound(sender, success);
    }

    public void commandSound(CommandSender sender, boolean success) {
        if (!(sender instanceof Player player) || !configuration.runtime().commandSounds()
                || preferences != null && preferences.muted(player.getUniqueId())) {
            return;
        }
        FoliaScheduler.runEntity(this, player, () -> {
            if (success) {
                player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.MASTER, 0.6F, 1.4F);
            } else {
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.MASTER, 0.7F, 0.6F);
            }
        });
    }

    public void send(CommandSender sender, String key) {
        send(sender, key, MessageArgs.empty());
    }

    public void send(CommandSender sender, String key, MessageArgs arguments) {
        Runnable deliver = () -> ComponentMessenger.send(sender, language.render(sender, key, arguments));
        if (sender instanceof Player player) {
            FoliaScheduler.runEntity(this, player, deliver);
        } else {
            deliver.run();
        }
    }

    public ConfigService configuration() {
        return configuration;
    }

    public LanguageService language() {
        return language;
    }

    public TntService tnt() {
        return tnt;
    }

    public RegenerationService regeneration() {
        return regeneration;
    }

    public BlockLogService blockLog() {
        return blockLog;
    }

    public PlaceholderService placeholders() {
        return placeholders;
    }

    public ChoiceMenu menus() {
        return menus;
    }

    public PlayerMenus playerMenus() {
        return playerMenus;
    }

    public BukkitConfigEditor configEditor() {
        return configEditor;
    }

    public BukkitLanguageSwitcher languageSwitcher() {
        return languageSwitcher;
    }

    public BukkitDebugDump debugDump() {
        return debugDump;
    }

    private BrimstoneIntegrationService.RuntimeSnapshot integrationSnapshot() {
        return new BrimstoneIntegrationService.RuntimeSnapshot(!stopping && tnt.ready(), tnt.activeCount(),
                tnt.secondaryCount(), configuration.runtime().definitions().size(), tnt.registeredRecipeCount(), tnt.placedCount(),
                regeneration.pendingCount());
    }

    private DebugDumpContributor.Report captureDebugReport() {
        RuntimeConfig snapshot = configuration.runtime();
        int active = tnt.activeCount();
        int secondary = tnt.secondaryCount();
        boolean metricsInitialized = metrics.initialized();
        EffectDiagnostics.Snapshot counters = tnt.diagnostics();
        String suiteHeartbeat = integration.heartbeat().toString();
        String worldGuard = tnt.protection().worldGuardState().name().toLowerCase(Locale.ROOT)
                + " (" + tnt.protection().worldGuardVersion() + ", mode " + snapshot.access().worldGuard() + ")";
        String languageSource = language.sourceDescription();
        Optional<LanguageUpstreamSync.Status> languageStatus = language.upstreamStatus();
        String languageRevision = languageStatus.flatMap(LanguageUpstreamSync.Status::revision).orElse("none");
        String languageChecked = languageStatus.filter(status -> status.checkedMillis() > 0L)
                .map(status -> Instant.ofEpochMilli(status.checkedMillis()).toString()).orElse("never");
        String languageError = languageStatus.flatMap(LanguageUpstreamSync.Status::lastError).orElse("none");
        return () -> "Definitions: " + snapshot.definitions().keySet()
                + "\nActive TNT: " + active + "\nSecondary effects: " + secondary
                + "\nEntity limits: " + snapshot.limits() + "\nEffect settings: " + snapshot.effects()
                + "\nbStats setting: " + (snapshot.metricsEnabled() ? "enabled" : "disabled")
                + "\nbStats integration: " + (metricsInitialized ? "initialized" : "not initialized")
                + "\nCrafting: " + snapshot.craftingEnabled()
                + "\nUpdate notifications: " + (snapshot.updateNotifications() ? "enabled" : "disabled")
                + "\nUpdate repository: VolmitSoftware/Brimstone"
                + "\nLanguage source: " + languageSource + "\nLanguage revision: " + languageRevision
                + "\nLanguage last check: " + languageChecked + "\nLanguage last error: " + languageError
                + "\nCooldown ticks: " + snapshot.cooldownTicks() + "\nLanguage: " + snapshot.language()
                + "\nLaunches: " + (snapshot.enabled() ? "enabled" : "disabled by general.enabled")
                + "\nWorldGuard: " + worldGuard
                + "\nProtection plugins: " + (snapshot.access().protectionPlugins() ? "checked" : "not checked")
                + "\nScheduler: " + schedulerName()
                + "\nSuite heartbeat: " + suiteHeartbeat
                + "\nSession launch attempts: " + counters.launchAttempts()
                + "\nSession launch successes: " + counters.launchSuccesses()
                + "\nLaunch rejections: " + counters.launchRejections()
                + "\nQuota rejections: " + counters.quotaRejections()
                + "\nSecondary suppressions: " + counters.secondarySuppressions()
                + "\nParticles requested: " + counters.particlesRequested()
                + "\nParticles granted: " + counters.particlesGranted()
                + "\nParticles suppressed: " + counters.particlesSuppressed();
    }

    private boolean reloadFromDisk() {
        synchronized (configurationLock) {
            if (stopping) {
                return false;
            }
            try {
                ConfigRepository.PreparedConfig candidate = configuration.prepareFromDisk();
                List<LanguageService.PreparedLanguage> prepared = language.prepareReload(candidate.runtime().language());
                configuration.install(candidate);
                language.installReload(prepared, candidate.runtime().language());
                tnt.updateRecipes();
                metrics.reconfigure(configuration.runtime().metricsEnabled());
                updates.reconfigure();
                hotReload.requestReconfigure();
                requestConfiguredLanguage();
                return true;
            } catch (IOException | RuntimeException exception) {
                getLogger().log(Level.SEVERE, "Rejected Brimstone file changes; the last known good settings remain active", exception);
                return false;
            }
        }
    }

    private void notifyHotReload(boolean applied) {
        String key = applied ? "runtime.hot_reload.success" : "runtime.hot_reload.failed";
        FoliaScheduler.runGlobal(this, () -> {
            for (Player player : getServer().getOnlinePlayers()) {
                if (player.hasPermission("brimstone.config")) {
                    FoliaScheduler.runEntity(this, player, () ->
                            ComponentMessenger.sendActionBar(player, language.render(player, key, MessageArgs.empty())));
                }
            }
        });
    }

    private void requestConfiguredLanguage() {
        String requested = configuration.runtime().language();
        if (language.languageFile(requested).isFile() || !language.isRepositoryLocale(requested)
                || !pendingLanguageInstalls.add(requested)) {
            return;
        }
        language.requestInstall(requested).whenComplete((content, failure) -> {
            pendingLanguageInstalls.remove(requested);
            if (failure != null) {
                getLogger().log(Level.WARNING, "Could not install Brimstone language " + requested
                        + "; English remains active", failure);
                return;
            }
            if (!stopping && requested.equals(configuration.runtime().language())) {
                hotReload.reloadNow();
            }
        });
    }

    private final class Feedback implements LaunchFeedback {
        @Override
        public void deny(Player player, String key, MessageArgs arguments) {
            RuntimeConfig runtime = configuration.runtime();
            commandSound(player, false);
            if (runtime.denialChannel() == DenialChannel.OFF || !preferences.enabled(player.getUniqueId(), PlayerPreferences.Toggle.NOTICES)) {
                return;
            }
            Runnable deliver = () -> {
                if (runtime.denialChannel() == DenialChannel.ACTION_BAR) {
                    ComponentMessenger.sendActionBar(player, language.render(player, key, arguments));
                } else {
                    ComponentMessenger.send(player, language.render(player, key, arguments));
                }
            };
            if (FoliaScheduler.isOwnedByCurrentRegion(player)) {
                deliver.run();
            } else {
                FoliaScheduler.runEntity(Brimstone.this, player, deliver);
            }
        }

        @Override
        public void notice(Player player, String key, MessageArgs arguments) {
            send(player, key, arguments);
        }

        @Override
        public String text(String key) {
            return language.render(getServer().getConsoleSender(), key, MessageArgs.empty()).legacy();
        }
    }

    private final class Placeholders implements PlaceholderSource {
        @Override
        public boolean available() {
            return !stopping && tnt != null && tnt.ready();
        }

        @Override
        public long cooldownMillis(UUID player) {
            return tnt.cooldownRemainingMillis(player);
        }

        @Override
        public int activeTnt(UUID player) {
            return tnt.activeCount(player);
        }

        @Override
        public int tntLimit() {
            return configuration.runtime().limits().tntPerPlayer();
        }

        @Override
        public int launches(UUID player) {
            return tnt.sessionLaunches(player);
        }

        @Override
        public boolean launching(UUID player) {
            return preferences.enabled(player, PlayerPreferences.Toggle.LAUNCHING);
        }

        @Override
        public int activeTnt() {
            return tnt.activeCount();
        }

        @Override
        public int activeSecondary() {
            return tnt.secondaryCount();
        }

        @Override
        public int types() {
            return configuration.runtime().definitions().size();
        }

        @Override
        public boolean launchesEnabled() {
            return configuration.runtime().enabled();
        }

        @Override
        public int regenerationPending() {
            return regeneration.pendingCount();
        }

        @Override
        public int placedLaunchers() {
            return tnt.placedCount();
        }
    }
}
