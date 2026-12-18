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
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public class GameStorage implements IGameStorage {
    private final Map<Team, GameTeamData> teamDataMap = new HashMap<>();
    private final Map<UUID, PermanentArmor> purchasedArmor = new HashMap<>();
    private final Map<Team, Integer> forgeLevels = new HashMap<>();
    private final Map<Team, Set<Double>> legacyForges = new HashMap<>();

    public GameStorage(LocalGame game) {
        game.getActiveTeams().forEach(team -> teamDataMap.put(team, GameTeamData.of(team)));
    }

    public PermanentArmor getPurchasedArmor(UUID player) {
        return purchasedArmor.get(player);
    }

    public void setPurchasedArmor(UUID player, PermanentArmor armor) {
        purchasedArmor.put(player, armor);
    }

    public int getForgeLevel(Team team) {
        return forgeLevels.getOrDefault(team, 0);
    }

    // Live intervals, in ticks. Index zero is the base speed for a new match.
    private static final Map<String, List<Integer>> FORGE_TICKS = Map.of(
            "iron", List.of(40, 30, 20, 20),
            "gold", List.of(280, 220, 180, 140));

    public static void initializeForges(List<? extends ItemSpawner> spawners) {
        for (var spawner : spawners) {
            var resource = spawner.getItemSpawnerType();
            if (resource == null) continue;
            var speeds = FORGE_TICKS.get(resource.configKey().toLowerCase(Locale.ROOT));
            if (speeds != null) spawner.setIntervalTicks(speeds.get(0));
        }
    }

    public boolean buyForge(Team team, List<? extends ItemSpawner> spawners,
                            List<String> types, double increment, int tier, boolean diamondForge) {
        if (tier != getForgeLevel(team) + 1 || !upgradeGenerators(team, spawners, types, increment, tier, diamondForge)) return false;
        forgeLevels.put(team, tier);
        return true;
    }

    // Custom shops can still use individual buttons with nonconsecutive max-level values.
    public boolean buyLegacyForge(Team team, List<? extends ItemSpawner> spawners,
                                  List<String> types, double increment, double maxLevel) {
        var purchased = legacyForges.computeIfAbsent(team, ignored -> new HashSet<>());
        if (maxLevel > 0 && purchased.contains(maxLevel)) return false;
        int tier = maxLevel == Math.rint(maxLevel) ? (int) maxLevel : -1;
        if (!upgradeGenerators(team, spawners, types, increment, tier, false)) return false;
        if (maxLevel > 0) purchased.add(maxLevel);
        return true;
    }

    private boolean upgradeGenerators(Team team, List<? extends ItemSpawner> spawners,
                                      List<String> types, double increment, int tier, boolean diamondForge) {
        if (team == null || increment <= 0 || !Double.isFinite(increment)) return false;
        var base = getTargetBlockLocation(team).orElse(null);
        if (base == null) return false;

        // Earlier menus specified [diamond, gold]. Never boost a map diamond generator.
        var targets = new HashSet<ItemSpawner>();
        for (String type : types) {
            if ("diamond".equalsIgnoreCase(type)) {
                diamondForge = true;
                continue;
            }
            var nearest = nearestSpawner(base, spawners, type);
            if (nearest != null) targets.add(nearest);
        }
        if (diamondForge) {
            var gold = nearestSpawner(base, spawners, "gold");
            if (gold == null || !gold.enableDiamondForge()) return false;
            targets.add(gold);
        }
        if (targets.isEmpty()) return false;
        for (var target : targets) {
            var speeds = FORGE_TICKS.get(target.getItemSpawnerType().configKey().toLowerCase(Locale.ROOT));
            if (speeds != null && tier > 0 && tier < speeds.size()) {
                // Do not slow down a shared generator if another team already upgraded it.
                long ticks = speeds.get(tier);
                if (target.getIntervalTicks() > ticks) target.setIntervalTicks(ticks);
            } else {
                // Preserve custom upgrades unrelated to the three standard Forge tiers.
                target.increaseLevel(increment);
            }
        }
        return true;
    }

    private static ItemSpawner nearestSpawner(Location base, List<? extends ItemSpawner> spawners, String type) {
        ItemSpawner nearest = null;
        double distance = Double.MAX_VALUE;
        for (var spawner : spawners) {
            var resource = spawner.getItemSpawnerType();
            if (resource == null || !type.equalsIgnoreCase(resource.configKey()) || spawner.getIntervalTicks() <= 0) continue;
            var location = spawner.getLocation().as(Location.class);
            if (!Objects.equals(base.getWorld(), location.getWorld())) continue;
            double candidate = base.distanceSquared(location);
            if (candidate < distance) {
                distance = candidate;
                nearest = spawner;
            }
        }
        return nearest;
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
