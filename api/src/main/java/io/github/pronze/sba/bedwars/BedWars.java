package io.github.pronze.sba.bedwars;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.screamingsandals.bedwars.api.BedwarsAPI;
import org.screamingsandals.bedwars.api.Team;
import org.screamingsandals.bedwars.api.game.Game;
import org.screamingsandals.bedwars.api.game.ItemSpawnerType;
import org.screamingsandals.bedwars.api.game.LocalGame;
import org.screamingsandals.bedwars.api.game.target.TargetBlock;
import org.screamingsandals.bedwars.api.player.BWPlayer;
import org.screamingsandals.bedwars.api.statistics.PlayerStatistic;

import java.util.List;
import java.util.Locale;

/** Convert between Bukkit objects and BedWars 0.3's platform-independent API. */
public final class BedWars {
    private BedWars() {}

    public static boolean isLegacy() {
        return org.bukkit.Material.getMaterial("WHITE_WOOL") == null;
    }

    public static BWPlayer player(Player player) {
        var manager = BedwarsAPI.getInstance().getPlayerManager();
        var existing = manager.getPlayer(player.getUniqueId());
        if (existing.isPresent()) return existing.get();
        // The API only knows registered players. A first join (including a Citizens NPC)
        // needs the same native profile that BedWars creates for its join command.
        return ((org.screamingsandals.bedwars.player.PlayerManagerImpl) manager).getPlayerOrCreate(
                org.screamingsandals.bedwars.lib.player.Players.wrapPlayer(player));
    }

    public static LocalGame gameOf(Player player) {
        return BedwarsAPI.getInstance().getPlayerManager().getGameOfPlayer(player.getUniqueId()).orElse(null);
    }

    public static boolean isPlayerInGame(Player player) {
        return gameOf(player) != null;
    }

    // Remote arenas do not expose the local players, shops or world needed by SBA.
    public static LocalGame getGame(String name) {
        return BedwarsAPI.getInstance().getGameManager().getGame(name)
                .filter(LocalGame.class::isInstance).map(LocalGame.class::cast).orElse(null);
    }

    public static List<String> getGameNames() {
        return BedwarsAPI.getInstance().getGameManager().getLocalGames().stream().map(Game::getName).toList();
    }

    public static List<Player> players(LocalGame game) {
        return game.getConnectedPlayers().stream().map(p -> p.as(Player.class)).toList();
    }

    public static List<Player> players(Team team) {
        return team.getPlayers().stream().map(p -> p.as(Player.class)).toList();
    }

    public static Location spawn(Team team) {
        return team.getRandomSpawn().as(Location.class);
    }

    public static Location target(Team team) {
        if (team.getTarget() instanceof TargetBlock block && block.getTargetBlock() != null) {
            return block.getTargetBlock().as(Location.class);
        }
        return spawn(team);
    }

    public static ItemSpawnerType getSpawnerType(String name) {
        return BedwarsAPI.getInstance().getItemSpawnerTypeByName(name.toLowerCase(Locale.ROOT));
    }

    public static ItemSpawnerType getSpawnerType(LocalGame game, String name) {
        if (game != null && game.getGameVariant() != null) {
            var type = game.getGameVariant().getItemSpawnerType(name.toLowerCase(Locale.ROOT));
            if (type != null) return type;
        }
        return getSpawnerType(name);
    }

    public static PlayerStatistic statistics(Player player) {
        var manager = BedwarsAPI.getInstance().getStatisticsManager();
        if (manager == null) return null;
        var stats = manager.getStatistic(player.getUniqueId());
        return stats != null ? stats : manager.loadStatistic(player.getUniqueId());
    }
}
