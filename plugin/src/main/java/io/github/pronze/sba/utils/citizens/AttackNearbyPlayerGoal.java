package io.github.pronze.sba.utils.citizens;

import io.github.pronze.sba.bedwars.BedWars;
import org.bukkit.GameMode;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.screamingsandals.bedwars.api.game.LocalGame;

import io.github.pronze.sba.utils.citizens.FakeDeathTrait.AiGoal;

public class AttackNearbyPlayerGoal implements FakeDeathTrait.AiGoal {
    /**
     *
     */
    private final FakeDeathTrait fakeDeathTrait;

    /**
     * @param fakeDeathTrait
     */
    AttackNearbyPlayerGoal(FakeDeathTrait fakeDeathTrait) {
        this.fakeDeathTrait = fakeDeathTrait;
    }

    Player target;

    @Override
    public boolean isAvailable() {
        target = null;
        double distance = Double.MAX_VALUE;

        int range = 25;
        if(fakeDeathTrait.getStrategy() == Strategy.AGRESSIVE)
            range = 5;
        var entities = this.fakeDeathTrait.getNearbyEntities(range);
        for (Entity entity : entities) {
            if (entity instanceof Player && !entity.equals(this.fakeDeathTrait.getNPC().getEntity())) {
                Player possibleTarget = (Player) entity;
                if (possibleTarget.getGameMode() != GameMode.SURVIVAL)
                    continue;
                LocalGame targetGame = BedWars.gameOf(possibleTarget);
                if (targetGame == null)
                    continue;
                var targetTeam = targetGame.getTeamOfPlayer(BedWars.player(possibleTarget));
                if (targetTeam == null)
                    continue;
                var ourTeam = targetGame.getTeamOfPlayer(BedWars.player((Player) this.fakeDeathTrait.getNPC().getEntity()));
                if (ourTeam == null)
                    continue;
                if (!ourTeam.getName().equals(targetTeam.getName())) {
                    double possibleDistance = possibleTarget.getLocation()
                            .distance(this.fakeDeathTrait.getNPC().getEntity().getLocation());
                    if (possibleDistance < distance) {
                        distance = possibleDistance;
                        target = possibleTarget;
                    }
                }
            }
        }
        Player aiPlayer = (Player) this.fakeDeathTrait.getNPC().getEntity();
        LocalGame g = BedWars.gameOf(aiPlayer);
        if (g != null && target == null) {
            var team = g.getTeamOfPlayer(BedWars.player(aiPlayer));
            if (team != null) {
                Block targetBlock = BedWars.target(team).getBlock();
                for (Entity entity : targetBlock.getWorld().getNearbyEntities(targetBlock.getLocation(), range,range,range)) {
                    if (entity instanceof Player && !entity.equals(this.fakeDeathTrait.getNPC().getEntity())) {
                        Player possibleTarget = (Player) entity;
                        if (possibleTarget.getGameMode() != GameMode.SURVIVAL)
                            continue;
                        LocalGame targetGame = BedWars.gameOf(possibleTarget);
                        if (targetGame == null)
                            continue;
                        var targetTeam = targetGame.getTeamOfPlayer(BedWars.player(possibleTarget));
                        if (targetTeam == null)
                            continue;
                        var ourTeam = targetGame.getTeamOfPlayer(BedWars.player((Player) this.fakeDeathTrait.getNPC().getEntity()));
                        if (ourTeam == null)
                            continue;
                        if (!ourTeam.getName().equals(targetTeam.getName())) {
                            double possibleDistance = possibleTarget.getLocation()
                                    .distance(this.fakeDeathTrait.getNPC().getEntity().getLocation());
                            if (possibleDistance < distance) {
                                distance = possibleDistance;
                                target = possibleTarget;
                            }
                        }
                    }
                }
            }
        }
        return target != null;
    }

    @Override
    public void doGoal() {
        this.fakeDeathTrait.getNPC().getNavigator().setTarget(target, true);
    }
}