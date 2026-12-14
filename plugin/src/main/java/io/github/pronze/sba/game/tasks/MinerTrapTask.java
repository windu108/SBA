package io.github.pronze.sba.game.tasks;

import io.github.pronze.sba.MessageKeys;
import io.github.pronze.sba.game.IGameStorage;
import org.bukkit.entity.Player;
import org.screamingsandals.bedwars.api.Team;
import io.github.pronze.sba.config.SBAConfig;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public class MinerTrapTask extends BaseGameTask {
    private final double radius;

    public MinerTrapTask() {
        radius = Math.pow(SBAConfig.getInstance().node("upgrades", "trap-detection-range").getInt(7), 2);
    }

    @Override
    public void run() {
        if (!arena.getStorage().areMinerTrapEnabled()) {
            return;
        }

        arena.getGame().getActiveTeams().stream()
                .filter(arena.getStorage()::areMinerTrapEnabled)
                .forEach(team -> BaseDefense.intruder(arena, team, radius).ifPresent(player -> {
                    if (!BaseDefense.trigger(arena, team, player)) return;
                    activate(arena.getStorage(), team, player);
                    BaseDefense.alert(arena, team, player, "", MessageKeys.TEAM_MINER_TRAP_TRIGGERED_MESSAGE,
                            MessageKeys.TEAM_MINER_TRAP_TRIGGERED_TITLE, MessageKeys.TEAM_MINER_TRAP_TRIGGERED_SUBTITLE);
                }));
    }

    static void activate(IGameStorage storage, Team team, Player player) {
        storage.setPurchasedMinerTrap(team, false);
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_DIGGING, 20 * 10, 2));
    }
}
