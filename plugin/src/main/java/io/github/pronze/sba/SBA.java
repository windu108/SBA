package io.github.pronze.sba;

import io.github.pronze.sba.commands.CommandManager;
import io.github.pronze.sba.config.IConfigurator;
import io.github.pronze.sba.config.QuickBuyConfig;
import io.github.pronze.sba.config.SBAConfig;
import io.github.pronze.sba.fix.BaseFix;
import io.github.pronze.sba.fix.BungeecordNPC;
import io.github.pronze.sba.fix.CitizensFix;
import io.github.pronze.sba.fix.MagmaFix;
import io.github.pronze.sba.fix.MohistFix;
import io.github.pronze.sba.fix.PerWorldPluginFix;
import io.github.pronze.sba.fix.ViaVersionFix;
import io.github.pronze.sba.game.ArenaManager;
import io.github.pronze.sba.game.IGameStorage;
import io.github.pronze.sba.game.tasks.GameTaskManager;
import io.github.pronze.sba.inventories.GamesInventory;
import io.github.pronze.sba.inventories.SBAStoreInventoryV2;
import io.github.pronze.sba.lang.ILanguageService;
import io.github.pronze.sba.lib.lang.LanguageService;
import io.github.pronze.sba.listener.*;
import io.github.pronze.sba.manager.IArenaManager;
import io.github.pronze.sba.manager.IPartyManager;
import io.github.pronze.sba.party.PartyManager;
import io.github.pronze.sba.placeholderapi.SBAExpansion;
import io.github.pronze.sba.service.*;
import io.github.pronze.sba.specials.SpawnerProtection;
import io.github.pronze.sba.specials.listener.BridgeEggListener;
import io.github.pronze.sba.specials.listener.PopupTowerListener;
import io.github.pronze.sba.utils.DateUtils;
import io.github.pronze.sba.utils.FirstStartConfigReplacer;
import io.github.pronze.sba.utils.Logger;
import io.github.pronze.sba.utils.Logger.Level;
import io.github.pronze.sba.utils.citizens.FakeDeathTrait;
import io.github.pronze.sba.utils.citizens.HologramTrait;
import io.github.pronze.sba.utils.citizens.ReturnToStoreTrait;
import io.github.pronze.sba.visuals.LobbyScoreboardManager;
import io.github.pronze.sba.visuals.MainLobbyVisualsManager;
import io.github.pronze.sba.wrapper.SBAPlayerWrapper;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.jetbrains.annotations.NotNull;
import org.screamingsandals.bedwars.api.BedwarsAPI;
import org.screamingsandals.bedwars.api.game.LocalGame;
import org.screamingsandals.bedwars.lib.ext.bstats.bukkit.Metrics;
import org.screamingsandals.lib.event.EventManager;
import org.screamingsandals.lib.healthindicator.HealthIndicatorManager2;
import org.screamingsandals.lib.hologram.HologramManager;
import org.screamingsandals.lib.npc.NPCManager;
import org.screamingsandals.lib.packet.PacketMapper;
import org.screamingsandals.lib.placeholders.PlaceholderManager;
import org.screamingsandals.lib.player.Players;
import org.screamingsandals.lib.sidebar.SidebarManager;
import org.screamingsandals.lib.utils.PlatformType;
import org.screamingsandals.lib.utils.annotations.Init;
import org.screamingsandals.lib.utils.annotations.Plugin;
import org.screamingsandals.lib.utils.annotations.PluginDependencies;
import org.screamingsandals.lib.utils.annotations.methods.OnDisable;
import org.screamingsandals.lib.utils.annotations.methods.OnEnable;
import org.screamingsandals.lib.utils.annotations.methods.OnPostEnable;
import org.screamingsandals.simpleinventories.SimpleInventoriesCore;
import io.github.pronze.lib.pronzelib.scoreboards.ScoreboardManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static io.github.pronze.sba.utils.MessageUtils.showErrorMessage;

@Plugin(id = "SBA", authors = { "pronze",
        "boiscljo" }, loadTime = Plugin.LoadTime.POSTWORLD, version = VersionInfo.VERSION)
@PluginDependencies(platform = PlatformType.BUKKIT, dependencies = {}, softDependencies = { "BedWars", "ScreamingBedWars", "PlaceholderAPI", "ViaVersion", "Citizens", "Vulcan", "PerWorldPlugins" })
@Init(services = {
        Logger.class,
        PacketMapper.class,
        HologramManager.class,
        HealthIndicatorManager2.class,
        SimpleInventoriesCore.class,
        NPCManager.class,
        UpdateChecker.class,
        SBAConfig.class,
        LanguageService.class,
        CommandManager.class,
        ArenaManager.class,
        PartyManager.class,
        GameTaskManager.class,
        SBAStoreInventoryV2.class,
        GamesInventory.class,
        PlayerWrapperService.class,
        GamesInventoryService.class,
        HealthIndicatorService.class,
        PacketListener.class,
        DateUtils.class,
        BedWarsListener.class,
        GameChatListener.class,
        PartyListener.class,
        PlayerListener.class,
        GeneratorSplitterListener.class,
        ExplosionVelocityControlListener.class,
        LobbyScoreboardManager.class,
        MainLobbyVisualsManager.class,
        DynamicSpawnerLimiterService.class,
        BedwarsCustomMessageModifierListener.class,
        BridgeEggListener.class,
        PopupTowerListener.class,
        NPCStoreService.class,
        FirstStartConfigReplacer.class,
        GameModeListener.class,
        SpawnerProtection.class,
        SpawnerProtectionListener.class,
        SidebarManager.class,
        AntiCheatIntegration.class,
        QuickBuyConfig.class,
        PlaceholderManager.class, // required by shop
})
public class SBA implements AddonAPI {

    private static SBA instance;
    private List<BaseFix> fixs;
    public CitizensFix citizensFix;

    public static SBA getInstance() {
        return instance;
    }

    private JavaPlugin cachedPluginInstance;
    private org.screamingsandals.lib.plugin.Plugin pluginDescription;
    private final List<Listener> registeredListeners = new ArrayList<>();
    private Metrics metrics;

    public SBA(JavaPlugin cachedPluginInstance, org.screamingsandals.lib.plugin.Plugin pluginDescription) {
        this.cachedPluginInstance = cachedPluginInstance;
        this.pluginDescription = pluginDescription;
    }

    public static JavaPlugin getPluginInstance() {
        if (instance == null) {
            throw new UnsupportedOperationException("SBA has not yet been initialized!");
        }
        return instance.cachedPluginInstance;
    }

    @OnEnable
    public void enable() {
        instance = this;

        var bedWars = getBedwarsPlugin();
        if (bedWars == null || !bedWars.isEnabled() || !bedWars.getDescription().getVersion().startsWith("0.3.")
                || BedwarsAPI.getInstance() == null) {
            broken = true;
            cachedPluginInstance.getLogger().severe("SBA requires an enabled Screaming BedWars 0.3.x plugin.");
            Bukkit.getPluginManager().disablePlugin(cachedPluginInstance);
            return;
        }

        fixs = new ArrayList<>();
        fixs.add(BungeecordNPC.getInstance());
        fixs.add(new MohistFix());
        fixs.add(new ViaVersionFix());
        fixs.add(new MagmaFix());
        fixs.add(new PerWorldPluginFix());
        fixs.add(citizensFix = new CitizensFix());

        for (BaseFix fix : fixs) {
            fix.detect();
            if (fix.IsCritical())
                broken = true;
        }

        ScoreboardManager.init(cachedPluginInstance);

        int pluginId = 14804; // <-- Replace with the id of your plugin!
        metrics = new Metrics(cachedPluginInstance, pluginId);
    }

    @OnPostEnable
    public void postEnable() {

        if (broken) return;
        Logger.info("SBA initialized using BedWars {}", BedwarsAPI.getInstance().getPluginVersion());
        for (BaseFix fix : fixs) {
            fix.fix(SBAConfig.getInstance());
            if (fix.IsProblematic())
                fix.warn();
            if (fix.IsCritical()) {
                broken = true;
            }
        }
        if (!broken) {

            if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
                Logger.trace("Registering SBAExpansion...");
                new SBAExpansion().register();
            }
        }

        Logger.info("Plugin has finished loading!");
        registerAPI();
        Logger.info("SBA Initialized on JAVA {}", System.getProperty("java.version"));
        Logger.info("SBA Commit is on par with {}", VersionInfo.COMMIT);
        Logger.trace("API has been registered!");

        HologramManager
                .setPreferDisplayEntities(
                        SBA.bedWarsConfig().getBoolean("prefer-1-19-4-display-entities", true));

        Logger.setMode(Level.WARNING);
        if (!broken) {
            if (citizensFix.canEnable()) {
                CitizensTraits.enableCitizensTraits();
            }
        }

        if (broken) {
            new BukkitRunnable() {
                public void run() {
                    Bukkit.getServer().getPluginManager().disablePlugin(getPluginInstance());
                }
            }.runTaskLater(getJavaPlugin(), 20);
        }
    }

    private static class CitizensTraits {

        private static void enableCitizensTraits() {
            if (net.citizensnpcs.api.CitizensAPI.getTraitFactory().getTrait("SBAHologramTrait") == null) {
                net.citizensnpcs.api.CitizensAPI.getTraitFactory()
                        .registerTrait(net.citizensnpcs.api.trait.TraitInfo.create(HologramTrait.class)
                                .withName("SBAHologramTrait"));
                net.citizensnpcs.api.CitizensAPI.getTraitFactory()
                        .registerTrait(net.citizensnpcs.api.trait.TraitInfo.create(ReturnToStoreTrait.class)
                                .withName("ReturnToStoreTrait"));
                net.citizensnpcs.api.CitizensAPI.getTraitFactory()
                        .registerTrait(net.citizensnpcs.api.trait.TraitInfo.create(FakeDeathTrait.class)
                                .withName("FakeDeathTrait"));

                AIService aiService = new AIService();
                aiService.onPostEnabled();
            }
        }

    }

    public void registerListener(@NotNull Listener listener) {
        if (registeredListeners.contains(listener)) {
            return;
        }
        Bukkit.getServer().getPluginManager().registerEvents(listener, getPluginInstance());
        registeredListeners.add(listener);
        Logger.trace("Registered listener: {}", listener.getClass().getSimpleName());
    }

    public void unregisterListener(@NotNull Listener listener) {
        if (!registeredListeners.contains(listener)) {
            return;
        }
        HandlerList.unregisterAll(listener);
        registeredListeners.remove(listener);
        Logger.trace("Unregistered listener: {}", listener.getClass().getSimpleName());
    }

    public List<Listener> getRegisteredListeners() {
        return List.copyOf(registeredListeners);
    }

    private void registerAPI() {
        if (Bukkit.getServer().getServicesManager().getRegistration(AddonAPI.class) == null) {
            Bukkit.getServer().getServicesManager().register(AddonAPI.class, this, cachedPluginInstance,
                    ServicePriority.Normal);
        }
    }

    @OnDisable
    public void disable() {
        EventManager.getDefaultEventManager().unregisterAll();
        EventManager.getDefaultEventManager().destroy();
        Bukkit.getServer().getServicesManager().unregisterAll(getPluginInstance());
    }

    @Override
    public Optional<IGameStorage> getGameStorage(LocalGame game) {
        return ArenaManager.getInstance().getGameStorage(game.getName());
    }

    @Override
    public SBAPlayerWrapper getPlayerWrapper(Player player) {
        return PlayerWrapperService.getInstance().get(player)
                .orElseGet(() -> Players.wrapPlayer(player).as(SBAPlayerWrapper.class));
    }

    @Override
    public boolean isDebug() {
        return SBAConfig.getInstance().getBoolean("debug.enabled", false);
    }

    @Override
    public boolean isSnapshot() {
        return getVersion().contains("SNAPSHOT") || getVersion().contains("dev");
    }

    @Override
    public String getVersion() {
        return pluginDescription.version();
    }

    @Override
    public IArenaManager getArenaManager() {
        return ArenaManager.getInstance();
    }

    @Override
    public IPartyManager getPartyManager() {
        return PartyManager.getInstance();
    }

    @Override
    public WrapperService<Player, SBAPlayerWrapper> getPlayerWrapperService() {
        return PlayerWrapperService.getInstance();
    }

    @Override
    public IConfigurator getConfigurator() {
        return SBAConfig.getInstance();
    }

    @Override
    public boolean isPendingUpgrade() {
        return !getVersion().equalsIgnoreCase(SBAConfig.getInstance().node("version").getString());
    }

    @Override
    public ILanguageService getLanguageService() {
        return LanguageService.getInstance();
    }

    @Override
    public JavaPlugin getJavaPlugin() {
        return instance.cachedPluginInstance;
    }

    private static org.bukkit.configuration.file.YamlConfiguration bedWarsConfig;

    public static org.bukkit.configuration.file.YamlConfiguration bedWarsConfig() {
        if (bedWarsConfig == null) {
            var file = new java.io.File(getBedwarsPlugin().getDataFolder(), "config.yml");
            bedWarsConfig = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file);
        }
        return bedWarsConfig;
    }

    public static org.bukkit.inventory.ItemStack bedWarsItem(String key, String fallback) {
        var name = bedWarsConfig().getString("items." + key, fallback);
        var material = org.bukkit.Material.matchMaterial(name);
        return new org.bukkit.inventory.ItemStack(material == null ? org.bukkit.Material.valueOf(fallback) : material);
    }

    public static org.bukkit.plugin.Plugin getBedwarsPlugin() {
        var plugin = Bukkit.getPluginManager().getPlugin("ScreamingBedWars");
        if (plugin != null) {
            return plugin;
        }
        return Bukkit.getPluginManager().getPlugin("BedWars");
    }

    public boolean isPendingUpdate() {
        return UpdateChecker.getInstance().isPendingUpdate();
    }

    public void update(@NotNull CommandSender sender) {
        UpdateChecker.getInstance().update(sender);
    }

    private static boolean broken = false;

    public static boolean isBroken() {
        return broken;
    }
}
