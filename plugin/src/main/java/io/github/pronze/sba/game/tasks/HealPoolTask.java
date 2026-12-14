package io.github.pronze.sba.game.tasks;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.screamingsandals.bedwars.api.Team;
import io.github.pronze.sba.config.SBAConfig;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public class HealPoolTask extends BaseGameTask {
    private final double radius;

    public HealPoolTask() {
        radius = Math.pow(SBAConfig.getInstance().node("upgrades", "trap-detection-range").getInt(7), 2);
    }

    @Override
    public void run() {
        if (!arena.getStorage().arePoolEnabled()) {
            return;
        }

        arena.getGame().getActiveTeams()
                .stream()
                .filter(arena.getStorage()::arePoolEnabled)
                .forEach(team -> heal(team, arena.getStorage().getTargetBlockLocation(team).orElse(null), radius));
    }

    static void heal(Team team, Location base, double radiusSquared) {
        team.getPlayers().stream().filter(member -> !member.isSpectator())
                .map(member -> member.as(Player.class))
                .filter(player -> BaseDefense.inRange(base, player.getLocation(), radiusSquared))
                .forEach(player -> player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 30, 1)));
    }
}
