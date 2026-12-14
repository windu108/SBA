package io.github.pronze.sba.game.tasks;

import io.github.pronze.sba.MessageKeys;
import io.github.pronze.sba.config.SBAConfig;
import org.bukkit.entity.Player;
import org.screamingsandals.bedwars.api.Team;

import java.util.HashMap;
import java.util.Map;

public class CustomTrapTask extends BaseGameTask {
    private final double radius;

    public CustomTrapTask() {
        radius = Math.pow(SBAConfig.getInstance().node("upgrades", "trap-detection-range").getInt(7), 2);
    }

    private final Map<Team, Map<String, CustomTrap>> traps = new HashMap<>();

    public void registerTrap(Team team, CustomTrap trap) {
        traps.computeIfAbsent(team, ignored -> new HashMap<>()).put(trap.getIdentifier(), trap);
    }

    @Override
    public void run() {
        for (var team : arena.getGame().getActiveTeams()) {
            for (var id : arena.getStorage().enabledTraps(team)) {
                var trap = traps.getOrDefault(team, Map.of()).get(id);
                if (trap == null) continue;
                BaseDefense.intruder(arena, team, radius).ifPresent(player -> {
                    if (!BaseDefense.trigger(arena, team, player)) return;
                    arena.getStorage().setPurchasedTrap(team, false, id);
                    apply(trap, team, player);
                    BaseDefense.alert(arena, team, player, id, MessageKeys.TEAM_CUSTOM_TRAP_TRIGGERED_MESSAGE,
                            MessageKeys.TEAM_CUSTOM_TRAP_TRIGGERED_TITLE, MessageKeys.TEAM_CUSTOM_TRAP_TRIGGERED_SUBTITLE);
                });
            }
        }
    }

    static void apply(CustomTrap trap, Team team, Player intruder) {
        if ("enemy".equals(trap.target) || "all".equals(trap.target)) {
            trap.effects.forEach(intruder::addPotionEffect);
        }
        if ("team".equals(trap.target) || "all".equals(trap.target)) {
            team.getPlayers().stream().filter(member -> !member.isSpectator())
                    .map(member -> member.as(Player.class))
                    .forEach(member -> trap.effects.forEach(member::addPotionEffect));
        }
    }
}
