package io.github.pronze.sba.specials.runners;

import io.github.pronze.sba.bedwars.BedWars;
import org.screamingsandals.bedwars.api.types.server.LocationHolder;
import io.github.pronze.sba.SBA;
import io.github.pronze.sba.utils.SBAUtil;
import lombok.Getter;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Egg;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.screamingsandals.bedwars.api.Team;
import org.screamingsandals.bedwars.api.game.LocalGame;
import org.screamingsandals.bedwars.api.game.GameStatus;
import io.github.pronze.sba.bedwars.TeamColor;
import io.github.pronze.sba.bedwars.Sounds;
import org.screamingsandals.lib.utils.reflect.Reflect;

public class BridgeEggRunnable extends BukkitRunnable {
    @Getter
    private final BukkitTask task;
    private final Egg egg;
    private final Player thrower;
    private final LocalGame game;
    private final Team team;
    private final Material wool;
    private final byte legacyData;

    public BridgeEggRunnable(Egg egg, Team team, Player thrower, LocalGame game) {
        this.egg = egg;
        this.team = team;
        this.thrower = thrower;
        this.game = game;
        var wool = TeamColor.fromApiColor(team.getColor()).getWool();
        this.wool = wool.getType();
        this.legacyData = BedWars.isLegacy() ? wool.getData().getData() : 0;
        task = runTaskTimer(SBA.getPluginInstance(), 0L, 1L);
    }

    @Override
    public void run() {
        final var eggLocation = egg.getLocation();

        if (!BedWars.isPlayerInGame(thrower) || egg.isDead() || team.isDead() || game.getStatus() != GameStatus.RUNNING) {
            cancel();
            return;
        }

        if (eggLocation.distance(thrower.getLocation()) > 30.0D) {
            cancel();
            return;
        }

        final var b1 = eggLocation.clone().subtract(0.0D, 3.0D, 0.0D).getBlock();
        setBlock(b1);
        final var b2 = eggLocation.clone().subtract(1.0D, 3.0D, 0.0D).getBlock();
        setBlock(b2);
        final var b3 = eggLocation.clone().subtract(0.0D, 3.0D, 1.0D).getBlock();
        setBlock(b3);
    }

    public void setBlock(Block block) {
        if (block.getType() == Material.AIR && game.isLocationInArena(LocationHolder.of(block.getLocation()))) {
            block.setType(wool);

            if (BedWars.isLegacy() && legacyData != 0) {
                Reflect.getMethod(block, "setData", byte.class).invoke(legacyData);
            }

            game.getRegion().addBuiltDuringGame(LocationHolder.of(block.getLocation()));
            Sounds.playSound(block.getLocation(), "ENTITY_CHICKEN_EGG", org.bukkit.Sound.ENTITY_CHICKEN_EGG, 1, 1);
        }
    }

    public void cancel() {
        SBAUtil.cancelTask(task);
    }
}
