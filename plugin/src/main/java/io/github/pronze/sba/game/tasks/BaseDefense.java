package io.github.pronze.sba.game.tasks;

import io.github.pronze.sba.SBA;
import io.github.pronze.sba.bedwars.BedWars;
import io.github.pronze.sba.bedwars.Sounds;
import io.github.pronze.sba.config.SBAConfig;
import io.github.pronze.sba.events.SBATeamTrapTriggeredEvent;
import io.github.pronze.sba.game.IArena;
import io.github.pronze.sba.lib.lang.LanguageService;
import io.github.pronze.sba.utils.SBAUtil;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.screamingsandals.bedwars.api.Team;
import org.screamingsandals.lib.player.Players;

import java.util.Objects;
import java.util.Optional;

final class BaseDefense {
    private BaseDefense() {}

    static boolean inRange(Location base, Location player, double radiusSquared) {
        return base != null && Objects.equals(base.getWorld(), player.getWorld())
                && base.distanceSquared(player) <= radiusSquared;
    }

    static Optional<Player> intruder(IArena arena, Team team, double radiusSquared) {
        var game = arena.getGame();
        var base = arena.getStorage().getTargetBlockLocation(team).orElse(null);
        return game.getConnectedPlayers().stream()
                .filter(player -> !player.isSpectator())
                .filter(player -> {
                    var other = game.getTeamOfPlayer(player);
                    return other != null && !team.equals(other);
                })
                .map(player -> player.as(Player.class))
                .filter(player -> inRange(base, player.getLocation(), radiusSquared))
                .findFirst();
    }

    static boolean trigger(IArena arena, Team team, Player player) {
        var event = new SBATeamTrapTriggeredEvent(player, team, arena);
        SBA.getPluginInstance().getServer().getPluginManager().callEvent(event);
        return !event.isCancelled();
    }

    static void alert(IArena arena, Team team, Player player, String trap,
                      String[] messageKey, String[] titleKey, String[] subtitleKey) {
        if (arena.isPlayerHidden(player)) arena.removeHiddenPlayer(player);
        var language = LanguageService.getInstance();
        language.get(messageKey).replace("%team%", team.getName()).replace("%trap%", trap)
                .send(Players.wrapPlayer(player));
        var title = language.get(titleKey).replace("%trap%", trap).toComponent();
        var subtitle = language.get(subtitleKey).replace("%trap%", trap).toComponent();
        var sound = SBAConfig.getInstance().getString("sounds.on_trap_triggered", "ENTITY_ENDER_DRAGON_GROWL");
        BedWars.players(team).forEach(member -> {
            Sounds.playSound(member, member.getLocation(), sound, Sound.ENTITY_ENDERMAN_TELEPORT, 1, 1);
            SBAUtil.sendTitle(Players.wrapPlayer(member), title, subtitle, 20, 60, 0);
        });
    }
}
