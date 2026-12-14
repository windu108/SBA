package io.github.pronze.sba.visuals;

import io.github.pronze.sba.bedwars.BedWarsRuntime;
import io.github.pronze.sba.bedwars.BedWars;
import io.github.pronze.sba.MessageKeys;
import io.github.pronze.sba.lib.lang.LanguageService;
import me.clip.placeholderapi.PlaceholderAPI;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scoreboard.Team.Option;
import org.bukkit.scoreboard.Team.OptionStatus;
import org.screamingsandals.bedwars.api.events.PlayerJoinedEvent;
import org.screamingsandals.bedwars.api.events.PlayerLeaveEvent;
import org.screamingsandals.bedwars.api.game.LocalGame;
import org.screamingsandals.bedwars.api.game.GameStatus;
import io.github.pronze.sba.bedwars.TeamColor;
import org.screamingsandals.lib.plugin.ServiceManager;
import org.screamingsandals.lib.utils.annotations.Service;
import org.screamingsandals.lib.utils.annotations.methods.OnPostEnable;
import io.github.pronze.sba.config.SBAConfig;
import io.github.pronze.sba.SBA;
import io.github.pronze.lib.pronzelib.scoreboards.Scoreboard;
import io.github.pronze.lib.pronzelib.scoreboards.ScoreboardManager;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class LobbyScoreboardManager implements Listener {
    private final Map<UUID, Scoreboard> scoreboardMap = new HashMap<>();
    private boolean enabled = false;

    public static LobbyScoreboardManager getInstance() {
        return ServiceManager.get(LobbyScoreboardManager.class);
    }

    @OnPostEnable
    public void registerListener() {
        if (SBA.isBroken())
            return;
        if (!(enabled = SBAConfig.getInstance().node("lobby-scoreboard", "enabled").getBoolean(true))) {
            return;
        }
        SBA.getInstance().registerListener(this);
        PlayerJoinedEvent.handle(SBA.getPluginInstance(), this::onPlayerJoin);
        PlayerLeaveEvent.handle(SBA.getPluginInstance(), this::onPlayerLeave);
    }

    public void onPlayerJoin(PlayerJoinedEvent e) {
        final var player = e.getPlayer().as(Player.class);
        if (BedWars.players(e.getGame()).contains(player))
            if (e.getGame().getStatus() == GameStatus.WAITING) {
                Bukkit.getScheduler().runTaskLater(SBA.getPluginInstance(), () -> createBoard(player, e.getGame()), 3L);
            }
    }

    private void createBoard(Player player, LocalGame game) {
        if (!enabled)
            return;
        final var scoreboardOptional = ScoreboardManager.getInstance()
                .fromCache(player.getUniqueId());
        scoreboardOptional.ifPresent(Scoreboard::destroy);

        var animatedTitle = LanguageService
                .getInstance()
                .get(MessageKeys.ANIMATED_BEDWARS_TITLE)
                .toStringList();

        final var scoreboard = Scoreboard.builder()
                .animate(true)
                .player(player)
                .displayObjective("bwa-lobby")
                .updateInterval(20L)
                .animationInterval(2L)
                .animatedTitle(animatedTitle)
                .updateCallback(board -> {
                    board.setLines(process(player, game, board));
                    return true;
                })
                .build();
        scoreboardMap.put(player.getUniqueId(), scoreboard);
    }

    public void onPlayerLeave(PlayerLeaveEvent e) {
        remove(e.getPlayer().as(Player.class));
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent e) {
        remove(e.getPlayer());
    }

    private void remove(Player player) {
        if (scoreboardMap.containsKey(player.getUniqueId())) {
            final var scoreboard = scoreboardMap.get(player.getUniqueId());
            if (scoreboard != null) {
                scoreboard.destroy();
                scoreboardMap.remove(player.getUniqueId());
            }
        }
    }

    private List<String> process(Player player, LocalGame game, Scoreboard scoreboard) {
        final var lines = new ArrayList<String>();
        String state = LanguageService
                .getInstance()
                .get(MessageKeys.LOBBY_SCOREBOARD_STATE_WAITING)
                .toString();

        int needplayers = game.getMinPlayers() - game.countConnectedPlayers();
        needplayers = Math.max(needplayers, 0);
        String mode;

        int s = game.getAvailableTeams().get(0).getMaxPlayers();

        if (game.getAvailableTeams().stream().allMatch(t -> t.getMaxPlayers() == 1)) {
            mode = LanguageService
                    .getInstance()
                    .get(MessageKeys.LOBBY_SCOREBOARD_SOLO_PREFIX)
                    .toString();
        } else if (game.getAvailableTeams().stream().allMatch(t -> t.getMaxPlayers() == 2)) {
            mode = LanguageService
                    .getInstance()
                    .get(MessageKeys.LOBBY_SCOREBOARD_DOUBLES_PREFIX)
                    .toString();
        } else if (game.getAvailableTeams().stream().allMatch(t -> t.getMaxPlayers() == 3)) {
            mode = LanguageService
                    .getInstance()
                    .get(MessageKeys.LOBBY_SCOREBOARD_TRIPLES_PREFIX)
                    .toString();
        } else if (game.getAvailableTeams().stream().allMatch(t -> t.getMaxPlayers() == 4)) {
            mode = LanguageService
                    .getInstance()
                    .get(MessageKeys.LOBBY_SCOREBOARD_SQUADS_PREFIX)
                    .toString();
        } else {
            List<String> teamSize = game.getAvailableTeams().stream().map(m -> m.getMaxPlayers()).map(String::valueOf)
                    .collect(Collectors.toList());
            mode = String.join("v", teamSize);
        }
        // mode = s + "v" + s + "v" + s + "v" + s;

        if (game.countConnectedPlayers() >= game.getMinPlayers()
                && game.getStatus() == GameStatus.WAITING) {
            final var time = BedWarsRuntime.timeLeft(game);
            if (!time.contains("0-1")) {
                final var units = time.split(":");
                var seconds = Integer.parseInt(units[1]) + 1 + Integer.parseInt(units[0]) * 60;
                state = LanguageService
                        .getInstance()
                        .get(MessageKeys.LOBBY_SCOREBOARD_STATE)
                        .replace("%countdown%",
                                seconds <= 60 ? String.valueOf(seconds) : BedWarsRuntime.timeLeft(game))
                        .toString();
            }
        }

        final var finalState = state;
        final var finalNeedplayers = needplayers;

        var lobbyScoreboardLines = LanguageService
                .getInstance()
                .get(MessageKeys.LOBBY_SCOREBOARD_LINES)
                .toStringList();

        lobbyScoreboardLines.forEach(line -> {
            line = line
                    .replace("%state%", finalState)
                    .replace("%game%", game.getName())
                    .replace("%players%", String.valueOf(game.countConnectedPlayers()))
                    .replace("%maxplayers%", String.valueOf(game.getMaxPlayers()))
                    .replace("%minplayers%", String.valueOf(game.getMinPlayers()))
                    .replace("%needplayers%", String.valueOf(finalNeedplayers))
                    .replace("%mode%", mode);
            if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI"))
                line = PlaceholderAPI.setPlaceholders(player, line);
            lines.add(line);
        });
        final var holder = scoreboard.getHolder().of(player);
        if (holder != null) {
            game.getActiveTeams().forEach(team -> {
                if (!holder.hasTeamEntry(team.getName())) {
                    holder.addTeam(team.getName(), TeamColor.fromApiColor(team.getColor()).chatColor);
                }
                final var scoreboardTeam = holder.getTeamOrRegister(team.getName());
                try {
                    scoreboardTeam.setOption(Option.COLLISION_RULE, OptionStatus.NEVER);
                } catch (Throwable t) {
                    // 1.8.8
                }
                
                new HashSet<>(scoreboardTeam.getEntries())
                        .stream()
                        .filter(Objects::nonNull)
                        .map(Bukkit::getPlayerExact)
                        .filter(Objects::nonNull)
                        .forEach(teamPlayer -> {
                            if (!BedWars.players(team).contains(teamPlayer)) {
                                scoreboardTeam.removeEntry(teamPlayer.getName());
                            }
                        });

                BedWars.players(team)
                        .stream()
                        .map(Player::getName)
                        .filter(playerName -> !scoreboardTeam.hasEntry(playerName))
                        .forEach(scoreboardTeam::addEntry);
            });
        }

        return lines;
    }
}
