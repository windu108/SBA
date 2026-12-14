package io.github.pronze.sba.game;

import io.github.pronze.sba.data.GamePlayerData;
import org.screamingsandals.bedwars.api.events.PlayerKilledEvent;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class MatchResults {
    private static final List<String> RANKS = List.of("first", "second", "third");
    private final Map<UUID, GamePlayerData> scores;
    private boolean announced;

    MatchResults(Map<UUID, GamePlayerData> scores) {
        this.scores = scores;
    }

    boolean recordDeath(PlayerKilledEvent event) {
        if (announced) return false;
        var victim = event.getPlayer();
        var victimData = scores.get(victim.getUuid());
        if (victimData != null) victimData.setDeaths(victimData.getDeaths() + 1);

        var killer = event.getKiller();
        if (killer == null || killer.getGame() != event.getGame() || killer.getUuid().equals(victim.getUuid())) {
            return false;
        }
        var data = scores.get(killer.getUuid());
        if (data == null) return false;
        data.setKills(data.getKills() + 1);
        // BedWars 0.3 removes eliminated players from their team before this event.
        if (!victim.isSpectator()) return false;
        data.setFinalKills(data.getFinalKills() + 1);
        return true;
    }

    boolean beginAnnouncement() {
        if (announced) return false;
        announced = true;
        return true;
    }

    Map<String, String> placeholders(Map<UUID, String> displayNames, String none) {
        var leaders = scores.entrySet().stream()
                .filter(entry -> entry.getValue().getKills() > 0)
                .sorted(Map.Entry.comparingByValue(Comparator.comparingInt(GamePlayerData::getKills)
                        .reversed().thenComparing(GamePlayerData::getName, String.CASE_INSENSITIVE_ORDER)))
                .limit(RANKS.size()).toList();
        var values = new LinkedHashMap<String, String>();
        for (int i = 0; i < RANKS.size(); i++) {
            var prefix = "%" + RANKS.get(i) + "_killer_";
            var entry = i < leaders.size() ? leaders.get(i) : null;
            var username = entry == null ? none : entry.getValue().getName();
            values.put(prefix + "name%", entry == null ? none : displayNames.getOrDefault(entry.getKey(), username));
            values.put(prefix + "username%", username);
            values.put(prefix + "score%", entry == null ? "0" : Integer.toString(entry.getValue().getKills()));
        }
        return values;
    }
}
