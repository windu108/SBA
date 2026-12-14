package io.github.pronze.sba.game;

import io.github.pronze.sba.data.GameTeamData;
import org.bukkit.Location;
import org.jetbrains.annotations.NotNull;
import org.screamingsandals.bedwars.api.Team;
import org.screamingsandals.bedwars.api.game.ItemSpawner;
import org.screamingsandals.bedwars.api.game.LocalGame;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public class GameStorage implements IGameStorage {
    private final Map<Team, GameTeamData> teamDataMap = new HashMap<>();
    private final Map<Team, Set<Double>> purchasedForges = new HashMap<>();

    public GameStorage(LocalGame game) {
        game.getActiveTeams().forEach(team -> teamDataMap.put(team, GameTeamData.of(team)));
    }

    // BedWars 0.3 reports output per spawn as the level (normally 1 even before Forge I).
    // A shop tier is independent of that output and of timed generator upgrades.
    public boolean buyForge(Team team, List<? extends ItemSpawner> spawners,
                            List<String> types, double increment, double tier) {
        if (team == null || increment <= 0 || !Double.isFinite(increment)) return false;
        var purchased = purchasedForges.computeIfAbsent(team, ignored -> new HashSet<>());
        if (tier > 0 && purchased.contains(tier)) return false;

        var base = getTargetBlockLocation(team).orElse(null);
        var targets = new HashSet<ItemSpawner>();
        for (var type : types) {
            boolean owned = false;
            ItemSpawner nearest = null;
            double distance = Double.MAX_VALUE;
            for (var spawner : spawners) {
                var resource = spawner.getItemSpawnerType();
                if (resource == null || !type.equalsIgnoreCase(resource.configKey())) continue;
                if (team.equals(spawner.getTeam())) {
                    targets.add(spawner);
                    owned = true;
                } else if (spawner.getTeam() == null && base != null) {
                    var location = spawner.getLocation().as(Location.class);
                    if (!Objects.equals(base.getWorld(), location.getWorld())) continue;
                    double candidate = base.distanceSquared(location);
                    if (candidate < distance) {
                        distance = candidate;
                        nearest = spawner;
                    }
                }
            }
            if (!owned && nearest != null) targets.add(nearest);
        }
        if (targets.isEmpty()) return false;
        targets.forEach(spawner -> spawner.increaseLevel(increment));
        if (tier > 0) purchased.add(tier);
        return true;
    }

    @Override
    public Optional<Location> getTargetBlockLocation(@NotNull Team team) {
        if (team == null)
            return Optional.empty();
        if (!teamDataMap.containsKey(team)) {
            teamDataMap.put(team, GameTeamData.of(team));
        }
        return Optional.ofNullable(teamDataMap.get(team).getTargetBlockLoc());
    }

    @Override
    public Optional<Integer> getSharpnessLevel(@NotNull Team team) {
        if (team == null)
            return Optional.empty();
        if (!teamDataMap.containsKey(team)) {
            teamDataMap.put(team, GameTeamData.of(team));
        }
        return Optional.of(teamDataMap.get(team).getSharpness());
    }

    @Override
    public Optional<Integer> getProtectionLevel(@NotNull Team team) {
        if (team == null)
            return Optional.empty();
        if (!teamDataMap.containsKey(team)) {
            teamDataMap.put(team, GameTeamData.of(team));
        }
        return Optional.of(teamDataMap.get(team).getProtection());
    }

    @Override
    public Optional<Integer> getEfficiencyLevel(@NotNull Team team) {
        if (team == null)
            return Optional.empty();
        if (!teamDataMap.containsKey(team)) {
            teamDataMap.put(team, GameTeamData.of(team));
        }
        return Optional.of(teamDataMap.get(team).getEfficiency());
    }

    @Override
    public Optional<Integer> getKnockbackLevel(@NotNull Team team) {
        if (team == null)
            return Optional.empty();
        if (!teamDataMap.containsKey(team)) {
            teamDataMap.put(team, GameTeamData.of(team));
        }
        return Optional.of(teamDataMap.get(team).getKnockback());
    }

    @Override
    public Optional<Integer> getEnchantLevel(Team team, String propertyName) {
        if (team == null)
            return Optional.empty();
        if (!teamDataMap.containsKey(team)) {
            teamDataMap.put(team, GameTeamData.of(team));
        }
        var data = teamDataMap.get(team);
        return Optional.of(switch (propertyName.toLowerCase(java.util.Locale.ROOT)) {
            case "sharpness" -> data.getSharpness();
            case "knockback" -> data.getKnockback();
            case "efficiency" -> data.getEfficiency();
            case "protection" -> data.getProtection();
            default -> data.get(propertyName.toLowerCase(java.util.Locale.ROOT));
        });
    }

    @Override
    public void setEnchantLevel(Team team, String propertyName, @NotNull Integer level) {
        if (team == null)
            return;
        if (!teamDataMap.containsKey(team)) {
            throw new UnsupportedOperationException("Team: " + team.getName() + " has not been registered yet!");
        }
        var data = teamDataMap.get(team);
        switch (propertyName.toLowerCase(java.util.Locale.ROOT)) {
            case "sharpness" -> data.setSharpness(level);
            case "knockback" -> data.setKnockback(level);
            case "efficiency" -> data.setEfficiency(level);
            case "protection" -> data.setProtection(level);
            default -> data.set(propertyName.toLowerCase(java.util.Locale.ROOT), level);
        }
    }

    @Override
    public void setSharpnessLevel(@NotNull Team team, @NotNull Integer level) {
        if (team == null)
            return;
        if (!teamDataMap.containsKey(team)) {
            throw new UnsupportedOperationException("Team: " + team.getName() + " has not been registered yet!");
        }
        teamDataMap.get(team).setSharpness(level);
    }

    @Override
    public void setProtectionLevel(@NotNull Team team, @NotNull Integer level) {
        if (team == null)
            return;
        if (!teamDataMap.containsKey(team)) {
            throw new UnsupportedOperationException("Team: " + team.getName() + " has not been registered yet!");
        }
        teamDataMap.get(team).setProtection(level);
    }

    @Override
    public void setEfficiencyLevel(@NotNull Team team, @NotNull Integer level) {
        if (team == null)
            return;
        if (!teamDataMap.containsKey(team)) {
            throw new UnsupportedOperationException("Team: " + team.getName() + " has not been registered yet!");
        }
        teamDataMap.get(team).setEfficiency(level);
    }

    @Override
    public void setKnockbackLevel(@NotNull Team team, @NotNull Integer level) {
        if (team == null)
            return;
        if (!teamDataMap.containsKey(team)) {
            throw new UnsupportedOperationException("Team: " + team.getName() + " has not been registered yet!");
        }
        teamDataMap.get(team).setKnockback(level);
    }

    @Override
    public void setPurchasedBlindTrap(@NotNull Team team, boolean isBlindTrapEnabled) {
        if (team == null)
            return;
        if (!teamDataMap.containsKey(team)) {
            throw new UnsupportedOperationException("Team: " + team.getName() + " has not been registered yet!");
        }
        teamDataMap.get(team).setPurchasedBlindTrap(isBlindTrapEnabled);
    }

    @Override
    public void setPurchasedMinerTrap(@NotNull Team team, boolean isMinerTrapEnabled) {
        if (team == null)
            return;
        if (!teamDataMap.containsKey(team)) {
            throw new UnsupportedOperationException("Team: " + team.getName() + " has not been registered yet!");
        }
        teamDataMap.get(team).setPurchasedMinerTrap(isMinerTrapEnabled);
    }

    @Override
    public void setPurchasedPool(@NotNull Team team, boolean isPoolEnabled) {
        if (team == null)
            return;
        if (!teamDataMap.containsKey(team)) {
            throw new UnsupportedOperationException("Team: " + team.getName() + " has not been registered yet!");
        }
        teamDataMap.get(team).setPurchasedPool(isPoolEnabled);
    }

    @Override
    public void setPurchasedDragons(@NotNull Team team, boolean isDragonEnabled) {
        if (team == null)
            return;
        if (!teamDataMap.containsKey(team)) {
            throw new UnsupportedOperationException("Team: " + team.getName() + " has not been registered yet!");
        }
        teamDataMap.get(team).setPurchasedDragonUpgrade(isDragonEnabled);
    }

    @Override
    public boolean areBlindTrapEnabled(@NotNull Team team) {
        if (team == null)
            return false;
        if (!teamDataMap.containsKey(team)) {
            throw new UnsupportedOperationException("Team: " + team.getName() + " has not been registered yet!");
        }
        return teamDataMap.get(team).isPurchasedBlindTrap();
    }

    @Override
    public boolean areMinerTrapEnabled(@NotNull Team team) {
        if (team == null)
            return false;
        if (!teamDataMap.containsKey(team)) {
            throw new UnsupportedOperationException("Team: " + team.getName() + " has not been registered yet!");
        }
        return teamDataMap.get(team).isPurchasedMinerTrap();
    }

    @Override
    public boolean arePoolEnabled(@NotNull Team team) {
        if (team == null)
            return false;
        if (!teamDataMap.containsKey(team)) {
            throw new UnsupportedOperationException("Team: " + team.getName() + " has not been registered yet!");
        }
        return teamDataMap.get(team).isPurchasedPool();
    }

    @Override
    public void setPurchasedTrap(Team team, boolean b, String trap_identifier) {
        if (team == null)
            return;
        if (!teamDataMap.containsKey(team)) {
            throw new UnsupportedOperationException("Team: " + team.getName() + " has not been registered yet!");
        }
        teamDataMap.get(team).setPurchased(b, trap_identifier);
    }

    @Override
    public boolean areTrapEnabled(Team team, String trap_identifier) {
        if (team == null)
            return false;
        if (!teamDataMap.containsKey(team)) {
            throw new UnsupportedOperationException("Team: " + team.getName() + " has not been registered yet!");
        }
        return teamDataMap.get(team).isPuchased(trap_identifier);
    }
    @Override
    public Iterable<String> enabledTraps(Team team)
    {
        return teamDataMap.get(team).getEnabledTraps();
    }

    @Override
    public boolean areDragonsEnabled(@NotNull Team team) {
        if (team == null)
            return false;
        if (!teamDataMap.containsKey(team)) {
            throw new UnsupportedOperationException("Team: " + team.getName() + " has not been registered yet!");
        }
        return teamDataMap.get(team).isPurchasedDragonUpgrade();
    }

    @Override
    public boolean areDragonsEnabled() {
        return teamDataMap
                .values()
                .stream()
                .anyMatch(GameTeamData::isPurchasedDragonUpgrade);
    }

    @Override
    public boolean areBlindTrapEnabled() {
        return teamDataMap
                .values()
                .stream()
                .anyMatch(GameTeamData::isPurchasedBlindTrap);
    }

    @Override
    public boolean areMinerTrapEnabled() {
        return teamDataMap
                .values()
                .stream()
                .anyMatch(GameTeamData::isPurchasedMinerTrap);
    }

    @Override
    public boolean arePoolEnabled() {
        return teamDataMap
                .values()
                .stream()
                .anyMatch(GameTeamData::isPurchasedPool);
    }

}
