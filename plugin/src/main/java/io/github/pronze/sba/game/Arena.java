package io.github.pronze.sba.game;

import io.github.pronze.sba.bedwars.BedWarsRuntime;
import io.github.pronze.sba.bedwars.BedWars;
import io.github.pronze.sba.MessageKeys;
import io.github.pronze.sba.SBA;
import io.github.pronze.sba.config.SBAConfig;
import io.github.pronze.sba.data.GamePlayerData;
import io.github.pronze.sba.game.tasks.BaseGameTask;
import io.github.pronze.sba.game.tasks.GameTaskManager;
import io.github.pronze.sba.lib.lang.LanguageService;
import io.github.pronze.sba.manager.ScoreboardManager;
import io.github.pronze.sba.service.DynamicSpawnerLimiterService;
import io.github.pronze.sba.service.NPCStoreService;
import io.github.pronze.sba.utils.Logger;
import io.github.pronze.sba.utils.SBAUtil;
import io.github.pronze.sba.utils.ShopUtil;
import io.github.pronze.sba.utils.citizens.HologramTrait;
import io.github.pronze.sba.utils.citizens.ReturnToStoreTrait;
import io.github.pronze.sba.visuals.GameScoreboardManager;
import net.citizensnpcs.trait.Gravity;
import net.citizensnpcs.trait.LookClose;
import net.citizensnpcs.trait.SkinTrait;
import org.screamingsandals.lib.player.Players;
import org.screamingsandals.lib.spectator.Component;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.screamingsandals.bedwars.api.Team;
import org.screamingsandals.bedwars.api.events.PlayerKilledEvent;
import org.screamingsandals.bedwars.api.events.GameTickEvent;
import org.screamingsandals.bedwars.api.events.PostRebuildingEvent;
import org.screamingsandals.bedwars.api.events.PostTargetInvalidatedEvent;
import org.screamingsandals.bedwars.api.game.LocalGame;
import org.screamingsandals.bedwars.api.game.GameStore;
import org.screamingsandals.bedwars.api.game.ItemSpawner;
import org.screamingsandals.lib.npc.NPC;
import org.screamingsandals.lib.tasker.DefaultThreads;
import org.screamingsandals.lib.tasker.Tasker;
import org.screamingsandals.lib.utils.reflect.Reflect;
import org.screamingsandals.lib.npc.skin.NPCSkin;
import org.screamingsandals.lib.world.Location;

import java.util.*;
import java.util.stream.Collectors;

public class Arena implements IArena {
    private final List<IRotatingGenerator> rotatingGenerators;
    private final Map<UUID, InvisiblePlayer> invisiblePlayers;
    private final Map<UUID, GamePlayerData> playerDataMap;
    private final Map<UUID, String> displayNames;
    private final MatchResults results;
    private final List<BaseGameTask> gameTasks;
    private final Map<GameStore, NPC> stores;
    private final GameScoreboardManager scoreboardManager;
    private final LocalGame game;
    private final IGameStorage storage;

    private CitizensWrapper citizens;

    public Arena(@NotNull LocalGame game) {
        this.game = game;
        this.rotatingGenerators = new ArrayList<>();
        this.invisiblePlayers = new HashMap<>();
        this.playerDataMap = new HashMap<>();
        this.results = new MatchResults(playerDataMap);
        this.displayNames = new HashMap<>();
        this.gameTasks = new ArrayList<>();
        // this.storeNPCS = new ArrayList<>();
        // this.upgradeStoreNPCS = new ArrayList<>();
        this.stores = new HashMap<>();

        this.storage = new GameStorage(game);
        this.gameTasks.addAll(GameTaskManager.getInstance().startTasks(this));
        this.scoreboardManager = new GameScoreboardManager(this);
        BedWars.players(this.game)
                .forEach(player -> registerPlayerData(player.getUniqueId(), GamePlayerData.of(player)));
    }

    @NotNull
    @Override
    public List<Player> getInvisiblePlayers() {
        return invisiblePlayers
                .values()
                .stream()
                .map(InvisiblePlayer::getHiddenPlayer)
                .collect(Collectors.toList());
    }

    @Override
    public void addHiddenPlayer(@NotNull Player player) {
        if (invisiblePlayers.containsKey(player.getUniqueId())) {
            return;
        }
        final var invisiblePlayer = new InvisiblePlayerImpl(player, this);
        invisiblePlayers.put(player.getUniqueId(), invisiblePlayer);

        Tasker.run(DefaultThreads.GLOBAL_THREAD, invisiblePlayer::vanish);

    }

    public void updateHiddenPlayer(@NotNull Player player) {
        invisiblePlayers.get(player.getUniqueId()).refresh();
    }

    @Override
    public void removeHiddenPlayer(@NotNull Player player) {
        if (player == null)
            return;
        final var invisiblePlayer = invisiblePlayers.get(player.getUniqueId());
        if (invisiblePlayer != null) {
            invisiblePlayer.setHidden(false);
            invisiblePlayers.remove(player.getUniqueId());
        }
    }

    @Override
    public void registerPlayerData(@NotNull UUID uuid, @NotNull GamePlayerData data) {
        if (playerDataMap.containsKey(uuid)) {
            throw new UnsupportedOperationException("PlayerData of uuid: " + uuid + " is already registered!");
        }
        playerDataMap.put(uuid, data);
    }

    @Override
    public void unregisterPlayerData(@NotNull UUID uuid) {
        if (!playerDataMap.containsKey(uuid)) {
            throw new UnsupportedOperationException("PlayerData of uuid: " + uuid + " is not registered!");
        }
        playerDataMap.remove(uuid);
    }

    @Override
    public Optional<GamePlayerData> getPlayerData(@NotNull UUID uuid) {
        return Optional.ofNullable(playerDataMap.get(uuid));
    }

    @Override
    public @NotNull IGameStorage getStorage() {
        return storage;
    }

    @Override
    public @NotNull LocalGame getGame() {
        return game;
    }

    @NotNull
    @Override
    public ScoreboardManager getScoreboardManager() {
        return scoreboardManager;
    }

    @Override
    public boolean isPlayerHidden(@NotNull Player player) {
        return invisiblePlayers.containsKey(player.getUniqueId());
    }

    public void onGameStarted() {
        // BedWars starts the actual spawners before firing GameStartedEvent.
        GameStorage.initializeForges(game.getItemSpawners());
        // send game start message
        LanguageService
                .getInstance()
                .get(MessageKeys.GAME_START_MESSAGE)
                .send(BedWars.players(game).stream().map(Players::wrapPlayer)
                        .toArray(org.screamingsandals.lib.player.Player[]::new));

        // spawn rotating generators
        if (SBAConfig.getInstance().node("floating-generator", "enabled").getBoolean()) {
            game.getItemSpawners()
                    .forEach(itemSpawner -> {
                        var type = itemSpawner.getItemSpawnerType().toSpawnerType(game);
                        if (type == null) {
                            // Spawners with no valid type should be skipped
                            return;
                        }

                        boolean found = false;
                        for (var entry : SBAConfig.getInstance().node("floating-generator", "mapping").childrenMap()
                                .entrySet()) {
                            if (type.getItem().as(ItemStack.class).getType().name()
                                    .equalsIgnoreCase(((String) entry.getKey()).toUpperCase())) {
                                found = true;
                                var material = Material.valueOf(entry.getValue().getString("AIR"));
                                createRotatingGenerator(itemSpawner, material);
                            }
                        }
                        if (!found)
                            createRotatingGenerator(itemSpawner, Material.AIR);
                    });
        }

        if (SBAConfig.getInstance().node("animal-shopkeepers").getBoolean(true)) {
            for (var store : game.getGameStores()) {
                try {
                    AnimalShopkeeper.forStore(store).spawn(game, store);
                } catch (RuntimeException | LinkageError failure) {
                    Logger.warn("Could not set up animal shopkeeper in {}: {}", game.getName(), failure);
                }
            }
        } else if (SBAConfig.getInstance().replaceStoreWithNpc()) {
            try {
                if (game.getGameStores().size() == 0) {
                    Logger.error(
                            "Game does not contain GameStore, is something preventing the spawning of the stores?");
                }
                game.getGameStores().forEach(store -> {
                    Logger.trace("Replacing store {}", store);
                    try {
                        BedWarsRuntime.removeShopkeeper(store);
                    } catch (Throwable t) {
                        Logger.error(
                                "SBA cannot unspawn the store, is something preventing the spawning of the stores?");
                        t.printStackTrace();
                    }

                    List<Component> name = new ArrayList<Component>();
                    NPCSkin skin = null;
                    try {
                        if (ShopUtil.storeType(store) == StoreType.UPGRADES) {
                            skin = NPCStoreService.getInstance().getUpgradeShopSkin();
                            name = NPCStoreService.getInstance().getUpgradeShopText();
                        } else {
                            skin = NPCStoreService.getInstance().getShopSkin();
                            name = NPCStoreService.getInstance().getShopText();
                        }
                    } catch (Throwable t) {
                        t.printStackTrace();
                    }

                    final var npc = NPC.of(Objects.requireNonNull(Location.fromPlatform(store.getStoreLocation().as(org.bukkit.Location.class))))
                            .displayName(name)
                            .lookAtPlayer(true)
                            .skin(skin)
                            .touchable(true);

                    stores.putIfAbsent(store, npc);

                    BedWars.players(game)
                            .stream()
                            .map(Players::wrapPlayer)
                            .forEach(npc::addViewer);
                    npc.show();
                });
            } catch (Throwable t) {
                Logger.warn("Disabling NPC due to an exception during creation of NPC: {}. ", t);
            }
        } else if (SBAConfig.getInstance().replaceStoreWithCitizen()) {
            try {
                citizens = new CitizensWrapper();

                if (game.getGameStores().size() == 0) {
                    Logger.error(
                            "Game does not contain GameStore, is something preventing the spawning of the stores?");
                }

                game.getGameStores().forEach(store -> {
                    Logger.trace("Replacing store {}", store);
                    net.citizensnpcs.api.npc.NPC npc;
                    try {
                        var type = store.getEntityType().as(EntityType.class);
                        if (type != null) {
                            BedWarsRuntime.removeShopkeeper(store);
                            npc = citizens.getCitizenRegistry().createNPC(type, "Name");
                            LookClose look = npc.getOrAddTrait(net.citizensnpcs.trait.LookClose.class);
                            look.lookClose(true);
                            Gravity gravity = npc.getOrAddTrait(net.citizensnpcs.trait.Gravity.class);
                            try {
                                // TODO: is this supposed to be enable gravity or disable gravity? because the old methods were just inverted
                                gravity.setHasGravity(false);
                            } catch (Throwable t) {
                                Reflect.getMethod(gravity, "gravitate", boolean.class).invoke(true);
                                Reflect.getMethod(gravity, "setEnabled", boolean.class).invoke(true);
                            }
                            if (type == EntityType.PLAYER) {
                                SkinTrait trait = npc.getOrAddTrait(SkinTrait.class);
                                trait.setSkinName(store.getSkinName());
                            }
                            try {
                                npc.data().setPersistent(net.citizensnpcs.api.npc.NPC.Metadata.SWIM, false);
                            } catch (Throwable t) {
                                // old citizens
                                npc.data().setPersistent((net.citizensnpcs.api.npc.NPC.Metadata) Reflect.getField(net.citizensnpcs.api.npc.NPC.Metadata.class, "SWIMMING"), false);
                            }
                            npc.spawn(store.getStoreLocation().as(org.bukkit.Location.class));
                            npc.getOrAddTrait(ReturnToStoreTrait.class);
                            LivingEntity entity = (LivingEntity) npc.getEntity();
                            entity.setCustomNameVisible(false);
                            npc.data().setPersistent(net.citizensnpcs.api.npc.NPC.Metadata.NAMEPLATE_VISIBLE, false);

                            npc.getNavigator().setTarget(store.getStoreLocation().as(org.bukkit.Location.class));

                            List<Component> name = new ArrayList<Component>();
                            NPCSkin skin = null;
                            try {
                                if (ShopUtil.storeType(store) == StoreType.UPGRADES) {
                                    skin = NPCStoreService.getInstance().getUpgradeShopSkin();
                                    name = NPCStoreService.getInstance().getUpgradeShopText();
                                } else {
                                    skin = NPCStoreService.getInstance().getShopSkin();
                                    name = NPCStoreService.getInstance().getShopText();
                                }
                            } catch (Throwable t) {
                                t.printStackTrace();
                            }

                            HologramTrait holo = npc.getOrAddTrait(HologramTrait.class);
                            holo.setLines(name);

                            citizens.getCitizensStores().putIfAbsent(store, npc);
                        }
                    } catch (Throwable t) {
                        Logger.error(
                                "SBA cannot unspawn the store, is something preventing the spawning of the stores?");
                        t.printStackTrace();
                    }
                });
            } catch (Throwable t) {
                Logger.warn("Disabling NPC due to an exception during creation of NPC: {}. ", t);
            }
        }
        BedWars.players(game).forEach(p -> {
            this.displayNames.put(p.getUniqueId(), p.getDisplayName() + ChatColor.RESET);
        });
    }

    public void onTargetBlockDestroyed(PostTargetInvalidatedEvent e) {
        final var team = e.getTeam();
        // send bed destroyed message to all players of the team
        final var title = LanguageService
                .getInstance()
                .get(MessageKeys.BED_DESTROYED_TITLE)
                .toComponent();
        final var subtitle = LanguageService
                .getInstance()
                .get(MessageKeys.BED_DESTROYED_SUBTITLE)
                .toComponent();

        BedWars.players(team)
                .forEach(player -> SBAUtil.sendTitle(Players.wrapPlayer(player), title, subtitle, 0, 40, 20));

        final var destroyer = e.getInitiator() == null ? null : e.getInitiator().as(Player.class);
        if (destroyer != null) {
            // increment bed destroy data for the destroyer
            getPlayerData(destroyer.getUniqueId())
                    .ifPresent(destroyerData -> destroyerData.setBedDestroys(destroyerData.getBedDestroys() + 1));
        }
    }

    public void onOver(PostRebuildingEvent e) {
        scoreboardManager.destroy();
        gameTasks.forEach(BaseGameTask::stop);
        gameTasks.clear();

        rotatingGenerators.forEach(IRotatingGenerator::destroy);
        rotatingGenerators.clear();

        stores.values().forEach(NPC::destroy);
        stores.clear();

        if (citizens != null) {
            citizens.destroy();
        }

        getInvisiblePlayers().forEach(this::removeHiddenPlayer);

    }

    public void removeVisualsForPlayer(Player player) {
        rotatingGenerators.forEach(gen -> {
            if (((RotatingGenerator) gen).getStack().getType() != Material.AIR)
                gen.removeViewer(player);
        });
        stores.values().forEach(npc -> npc.removeViewer(Players.wrapPlayer(player)));
    }

    public void addVisualsForPlayer(Player player) {
        rotatingGenerators.forEach(gen -> {
            if (((RotatingGenerator) gen).getStack().getType() != Material.AIR)
                gen.addViewer(player);
        });
        stores.values().forEach(npc -> npc.addViewer(Players.wrapPlayer(player)));
    }

    public void removePlayerFromGame(Player player) {
        scoreboardManager.removeScoreboard(player);
        removeVisualsForPlayer(player);

    }

    public boolean recordDeath(PlayerKilledEvent event) {
        return results.recordDeath(event);
    }

    public void sendResults(Team winner) {
        // The winner event precedes the end event. Timeouts only fire the latter.
        if (!results.beginAnnouncement()) return;
        var language = LanguageService.getInstance();
        var none = language.get(MessageKeys.NONE).toString();
        var players = BedWars.players(game);
        players.forEach(player -> displayNames.put(player.getUniqueId(), player.getDisplayName() + ChatColor.RESET));
        var winners = winner == null ? List.<Player>of() : BedWars.players(winner);
        var names = winners.stream().map(player -> player.getDisplayName() + ChatColor.RESET)
                .collect(Collectors.joining(", "));
        var message = language.get(MessageKeys.OVERSTATS_MESSAGE)
                .replace("%color%", winner == null ? "" : io.github.pronze.sba.bedwars.TeamColor
                        .fromApiColor(winner.getColor()).chatColor.toString())
                .replace("%win_team%", winner == null ? none : winner.getName())
                .replace("%winners%", names.isEmpty() ? none : names);
        results.placeholders(displayNames, none).forEach(message::replace);
        message.send(players.stream().map(Players::wrapPlayer)
                .toArray(org.screamingsandals.lib.player.Player[]::new));

        if (winner != null) {
            var victoryTitle = language.get(MessageKeys.VICTORY_TITLE).toComponent();
            winners.forEach(player -> SBAUtil.sendTitle(Players.wrapPlayer(player), victoryTitle,
                    Component.empty(), 0, 90, 0));
        }
    }

    @Override
    public void createRotatingGenerator(@NotNull ItemSpawner itemSpawner, @NotNull Material rotationMaterial) {
        final var generator = new RotatingGenerator(itemSpawner, new ItemStack(rotationMaterial),
                itemSpawner.getLocation().as(org.bukkit.Location.class));
        if (generator.getStack().getType() != Material.AIR)
            generator.spawn(BedWars.players(game));

        var dyn = DynamicSpawnerLimiterService.getInstance();
        generator.setTierLevel(dyn.getStartingTier(game, itemSpawner));

        rotatingGenerators.add(generator);
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T extends BaseGameTask> Optional<T> getTask(@NotNull Class<T> taskClass) {
        return (Optional<T>) getGameTasks()
                .stream()
                .filter(gameTask -> gameTask.getClass().isAssignableFrom(taskClass))
                .findAny();
    }

    @Override
    public List<BaseGameTask> getGameTasks() {
        return List.copyOf(gameTasks);
    }

    @Override
    public List<IRotatingGenerator> getRotatingGenerators() {
        return List.copyOf(rotatingGenerators);
    }

    @Override
    public Optional<InvisiblePlayer> getHiddenPlayer(UUID playerUUID) {
        return Optional.ofNullable(invisiblePlayers.get(playerUUID));
    }

    @Override
    public @NotNull Map<GameStore, NPC> getStores() {
        return Map.copyOf(stores);
    }

    @Override
    public @NotNull Map<GameStore, net.citizensnpcs.api.npc.NPC> getCitizensStores() {
        return citizens == null ? Map.of() : Map.copyOf(citizens.getCitizensStores());
    }

    Map<Player, Player> tracking = new HashMap<>();

    public void track(Player source, Player target) {
        if (!game.isPlayerInAnyTeam(BedWars.player(source)))
            return;
        if (!game.isPlayerInAnyTeam(BedWars.player(target)))
            return;
        tracking.put(source, target);
    }

    public void onGameTick(GameTickEvent e) {
        LocalGame game = e.getGame();
        for (var p : BedWars.players(game)) {
            Player target = tracking.get(p);
            if (target != null) {
                if (BedWars.players(game).contains(target)) {
                    p.setCompassTarget(target.getLocation());
                } else
                    tracking.remove(p);
            } else {
                Team rt = game.getTeamOfPlayer(BedWars.player(p));
                if (rt != null) {
                    if (rt.getTarget().isValid())
                        p.setCompassTarget(BedWars.target(rt));
                    else
                        p.setCompassTarget(BedWars.spawn(rt));
                }
            }
        }
    }
}
