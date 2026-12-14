package io.github.pronze.sba.listener;

import io.github.pronze.sba.bedwars.BedWars;
import io.github.pronze.sba.bedwars.BedWarsRuntime;
import org.bukkit.entity.Player;
import org.junit.BeforeClass;
import org.junit.Test;
import org.screamingsandals.bedwars.api.BedwarsAPI;
import org.screamingsandals.bedwars.api.Team;
import org.screamingsandals.bedwars.api.events.GameStartedEvent;
import org.screamingsandals.bedwars.api.events.PlayerRespawnedEvent;
import org.screamingsandals.bedwars.api.events.PlayerKilledEvent;
import org.screamingsandals.bedwars.api.events.GameEndEvent;
import org.screamingsandals.bedwars.api.events.GameEndingEvent;
import org.screamingsandals.bedwars.api.events.PostRebuildingEvent;
import org.screamingsandals.bedwars.api.game.GameManager;
import org.screamingsandals.bedwars.api.game.LocalGame;
import org.screamingsandals.bedwars.api.game.RemoteGame;
import org.screamingsandals.bedwars.api.player.BWPlayer;
import org.screamingsandals.bedwars.api.player.PlayerManager;
import org.screamingsandals.bedwars.events.GameStartedEventImpl;
import org.screamingsandals.bedwars.events.PlayerRespawnedEventImpl;
import org.screamingsandals.bedwars.events.PlayerKilledEventImpl;
import org.screamingsandals.bedwars.events.GameEndEventImpl;
import org.screamingsandals.bedwars.events.GameEndingEventImpl;
import org.screamingsandals.bedwars.events.PostRebuildingEventImpl;
import org.screamingsandals.bedwars.lib.event.EventManager;
import org.screamingsandals.bedwars.lib.plugin.Plugin;
import org.screamingsandals.bedwars.utils.EventUtilsImpl;

import java.lang.reflect.Proxy;
import java.io.File;
import java.util.jar.JarFile;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;

import static org.junit.Assert.*;

public class BedWarsIntegrationTest {
    private static Player player;
    private static BWPlayer profile;
    private static LocalGame game;

    private static <T> T stub(Class<T> type, BiFunction<String, Object[], Object> calls) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> calls.apply(method.getName(), args)));
    }

    @BeforeClass
    public static void setUp() {
        var id = UUID.randomUUID();
        player = stub(Player.class, (method, args) -> id);
        profile = stub(BWPlayer.class, (method, args) -> method.equals("as") ? player : id);
        game = stub(LocalGame.class, (method, args) -> switch (method) {
            case "getName" -> "duos";
            case "getConnectedPlayers" -> List.of(profile);
            default -> throw new AssertionError(method);
        });
        var remote = stub(RemoteGame.class, (method, args) -> "remote");
        var games = stub(GameManager.class, (method, args) -> switch (method) {
            case "getLocalGames" -> List.of(game);
            case "getGame" -> Optional.of("duos".equals(args[0]) ? game : remote);
            default -> throw new AssertionError(method);
        });
        var players = stub(PlayerManager.class, (method, args) -> {
            assertEquals(id, args[0]);
            return Optional.of(method.equals("getGameOfPlayer") ? game : profile);
        });
        var events = new EventUtilsImpl();
        BedwarsAPI.Internal.setBedWarsAPI(stub(BedwarsAPI.class, (method, args) -> switch (method) {
            case "getGameManager" -> games;
            case "getPlayerManager" -> players;
            case "getEventUtils" -> events;
            case "getStatisticsManager" -> null;
            default -> throw new AssertionError(method);
        }));
        EventManager.init(() -> new EventManager() {
            @Override public boolean isServerThread() { return true; }
        });
    }

    @Test
    public void packagedPluginLoadsAfterEitherBedWarsBuild() throws Exception {
        var location = BedWars.class.getProtectionDomain().getCodeSource().getLocation();
        try (var jar = new JarFile(new File(location.toURI()))) {
            var descriptor = new org.bukkit.plugin.PluginDescriptionFile(jar.getInputStream(jar.getJarEntry("plugin.yml")));
            assertTrue(descriptor.getSoftDepend().containsAll(List.of("BedWars", "ScreamingBedWars")));
            assertNull(jar.getEntry("org/screamingsandals/bedwars/api/BedwarsAPI.class"));
            var loader = BedWars.class.getClassLoader();
            Class.forName(descriptor.getMain(), false, loader).asSubclass(org.bukkit.plugin.java.JavaPlugin.class);
            var inventories = Class.forName("sba.si.bukkit.SimpleInventoriesBukkit", true, loader);
            var plugin = stub(org.bukkit.plugin.Plugin.class, (method, args) -> java.util.logging.Logger.getAnonymousLogger());
            inventories.getConstructor(org.bukkit.plugin.Plugin.class).newInstance(plugin);
            assertSame(plugin, inventories.getMethod("getPlugin").invoke(null));
        }
    }

    @Test
    public void routesBedWarsEventsThroughTheNativeDispatcher() {
        var received = new ArrayList<Object>();
        var listener = new BedWarsListener() {
            @Override public void onStarted(GameStartedEvent event) { received.add(event); }
            @Override public void onKilled(PlayerKilledEvent event) { received.add(event); }
            @Override public void onRespawned(PlayerRespawnedEvent event) { received.add(event); }
            @Override public void onOver(GameEndingEvent event) { received.add(event); }
            @Override public void onEnd(GameEndEvent event) { received.add(event); }
            @Override public void onPostRebuildingEvent(PostRebuildingEvent event) { received.add(event); }
        };
        listener.registerBedWarsEvents(stub(Plugin.class, (method, args) -> true));
        var start = new GameStartedEventImpl(null);
        var rebuilt = new PostRebuildingEventImpl(null);
        var death = new PlayerKilledEventImpl(null, null, null, List.of());
        var respawn = new PlayerRespawnedEventImpl(null, null, null);
        var winner = new GameEndingEventImpl(null, null);
        var end = new GameEndEventImpl(null);
        EventManager.fire(start);
        EventManager.fire(death);
        EventManager.fire(respawn);
        EventManager.fire(winner);
        EventManager.fire(end);
        EventManager.fire(rebuilt);
        assertEquals(List.of(start, death, respawn, winner, end, rebuilt), received);
    }

    @Test
    public void excludesRemoteGamesFromLocalArenaOperations() {
        assertEquals(List.of("duos"), BedWars.getGameNames());
        assertSame(game, BedWars.getGame("duos"));
        assertNull(BedWars.getGame("remote"));
    }

    @Test
    public void resolvesBukkitPlayersAndHandlesDisabledStatistics() {
        var team = stub(Team.class, (method, args) -> List.of(profile));
        assertSame(profile, BedWars.player(player));
        assertSame(game, BedWars.gameOf(player));
        assertSame(player, BedWars.players(game).get(0));
        assertSame(player, BedWars.players(team).get(0));
        assertNull(BedWars.statistics(player));
    }

    @Test
    public void usesBedWarsCountdownFormatting() {
        assertEquals("01:15", BedWarsRuntime.formatTime(75));
    }
}
