package io.github.pronze.sba.game;

import io.github.pronze.sba.data.GamePlayerData;
import org.junit.Test;
import org.screamingsandals.bedwars.api.events.PlayerKilledEvent;
import org.screamingsandals.bedwars.api.game.LocalGame;
import org.screamingsandals.bedwars.api.player.BWPlayer;

import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import static org.junit.Assert.*;

public class MatchResultsTest {
    private final Map<UUID, GamePlayerData> players = new LinkedHashMap<>();
    private final MatchResults results = new MatchResults(players);
    private final LocalGame game = stub(LocalGame.class, method -> null);

    private static <T> T stub(Class<T> type, Function<String, Object> handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (self, method, args) -> handler.apply(method.getName())));
    }

    private BWPlayer player(String name, boolean eliminated) {
        var id = UUID.randomUUID();
        players.put(id, GamePlayerData.of(name));
        return stub(BWPlayer.class, method -> switch (method) {
            case "getUuid" -> id;
            case "getGame" -> game;
            case "isSpectator" -> eliminated;
            default -> throw new AssertionError(method);
        });
    }

    private boolean kill(BWPlayer killer, BWPlayer victim) {
        return results.recordDeath(stub(PlayerKilledEvent.class, method -> switch (method) {
            case "getGame" -> game;
            case "getKiller" -> killer;
            case "getPlayer" -> victim;
            default -> throw new AssertionError(method);
        }));
    }

    @Test
    public void countsRegularAndFinalKillsWithoutRequiringVictimsTeam() {
        var first = player("Windu108", false);
        var second = player("Zoe", false);
        var third = player("Ari", false);
        var eliminated = player("Lee", true);
        assertFalse(kill(second, third));
        assertFalse(kill(third, second));
        assertFalse(kill(first, second));
        assertTrue(kill(first, eliminated));
        assertEquals(2, players.get(second.getUuid()).getDeaths());
        assertEquals(1, players.get(first.getUuid()).getFinalKills());
        var values = results.placeholders(Map.of(first.getUuid(), "Display name"), "None");
        assertEquals(9, values.size());
        assertEquals("Display name", values.get("%first_killer_name%"));
        assertEquals("Windu108", values.get("%first_killer_username%"));
        assertEquals("2", values.get("%first_killer_score%"));
        assertEquals("Ari", values.get("%second_killer_name%"));
        assertEquals("Zoe", values.get("%third_killer_name%"));
        assertEquals("1", values.get("%third_killer_score%"));
    }

    @Test
    public void noKillGameHasFallbacksAndOnlyOneAnnouncement() {
        var player = player("Windu108", false);
        assertFalse(kill(null, player));
        assertFalse(kill(player, player));
        assertTrue(results.beginAnnouncement());
        assertFalse(results.beginAnnouncement());
        assertFalse(kill(player, player("Late", true)));
        assertEquals(2, players.get(player.getUuid()).getDeaths());
        var values = results.placeholders(Map.of(), "None");
        for (var rank : new String[]{"first", "second", "third"}) {
            assertEquals("None", values.get("%" + rank + "_killer_name%"));
            assertEquals("0", values.get("%" + rank + "_killer_score%"));
        }
    }
}
