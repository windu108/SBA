package io.github.pronze.sba.listener;

import io.github.pronze.sba.bedwars.BedWars;
import io.github.pronze.sba.MessageKeys;
import io.github.pronze.sba.SBA;
import io.github.pronze.sba.lang.Message;
import io.github.pronze.sba.lib.lang.LanguageService;

import org.bukkit.ChatColor;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.screamingsandals.bedwars.api.events.BedDestroyedMessageSendEvent;
import org.screamingsandals.bedwars.api.events.PlayerDeathMessageSendEvent;
import io.github.pronze.sba.bedwars.TeamColor;
import org.screamingsandals.lib.player.Players;
import org.screamingsandals.lib.utils.annotations.Service;
import org.screamingsandals.lib.utils.annotations.methods.OnPostEnable;

import java.util.Random;

@Service
public class BedwarsCustomMessageModifierListener implements Listener {
    private static final Random RANDOM = new Random();

    @OnPostEnable
    public void onPostEnable() {
        if (SBA.isBroken())
            return;
        SBA.getInstance().registerListener(this);
        BedDestroyedMessageSendEvent.handle(SBA.getPluginInstance(), this::onBedWarsBedDestroyedMessageSendEvent);
        PlayerDeathMessageSendEvent.handle(SBA.getPluginInstance(), this::onBedWarsPlayerDeathEvent);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBedwarsPlayerDeath(PlayerDeathEvent event) {
        final var player = event.getEntity();
        final var game = BedWars.gameOf(player);
        if (game == null) {
            return;
        }
        final var playerTeam = game.getTeamOfPlayer(BedWars.player(player));
        if (playerTeam != null && !playerTeam.getTarget().isValid() &&
                BedWars.players(playerTeam).size() == 1 && BedWars.players(playerTeam).contains(player)) {
            final var teamColorStr = TeamColor.fromApiColor(playerTeam.getColor()).chatColor.toString();
            BedWars.players(game).forEach(gPlayer -> LanguageService
                    .getInstance()
                    .get(MessageKeys.TEAM_ELIMINATED_MESSAGE)
                    .replace("%team%", teamColorStr + playerTeam.getName())
                    .send(Players.wrapPlayer(gPlayer)));
        }
    }

    public void onBedWarsBedDestroyedMessageSendEvent(BedDestroyedMessageSendEvent event) {
        event.setCancelled(true);

        final var teamColorStr = TeamColor.fromApiColor(event.getTeam().getColor()).chatColor.toString();

        var destroyer = event.getDestroyer();
        var team = destroyer == null ? null : event.getGame().getTeamOfPlayer(destroyer);
        var destroyerTeamColorStr = team == null ? "" : TeamColor.fromApiColor(team.getColor()).chatColor.toString();
        var destroyerName = destroyer == null ? "--" : destroyer.as(org.bukkit.entity.Player.class).getDisplayName();

        final var messages = LanguageService
                .getInstance()
                .get(MessageKeys.BED_DESTROYED_MESSAGES)
                .replace("%team%", teamColorStr + event.getTeam().getName())
                .replace("%destroyer%", destroyerTeamColorStr + destroyerName)
                .toComponentList();

        final var randomlyChosen = messages.get(RANDOM.nextInt(messages.size()));
        event.getVictim().as(org.bukkit.entity.Player.class).sendMessage(" ");
        Players.wrapPlayer(event.getVictim().as(org.bukkit.entity.Player.class)).sendMessage(randomlyChosen);
        event.getVictim().as(org.bukkit.entity.Player.class).sendMessage(" ");
    }

    public void onBedWarsPlayerDeathEvent(PlayerDeathMessageSendEvent event) {
        final var victim = event.getVictim().as(org.bukkit.entity.Player.class);
        final var victimTeam = event.getGame().getTeamOfPlayer(BedWars.player(victim));
        if (victimTeam == null) return;
        final var victimTeamColorStr = TeamColor.fromApiColor(victimTeam.getColor()).chatColor.toString();

        Message message;
        final var messages = LanguageService
                .getInstance()
                .get(MessageKeys.DEATH_MESSAGES_PVP_REGULAR)
                .replace("%player%", victimTeamColorStr + event.getVictim().as(org.bukkit.entity.Player.class).getDisplayName() + ChatColor.RESET);

        final var killer = victim.getKiller();
        if (killer != null && BedWars.gameOf(killer) == event.getGame()) {
            final var killerTeam = event.getGame().getTeamOfPlayer(BedWars.player(killer));
            if (killerTeam == null) return;
            final var killerTeamColorStr = TeamColor.fromApiColor(killerTeam.getColor()).chatColor.toString();

            messages.replace("%killer%", killerTeamColorStr + killer.getDisplayName() + ChatColor.RESET);
            final var list = messages.toStringList();
            event.setStringMessage(list.get(RANDOM.nextInt(list.size())));

            final var lastDamageCause = victim.getLastDamageCause();
            if (lastDamageCause != null) {
                if (lastDamageCause.getCause() == EntityDamageEvent.DamageCause.VOID) {
                    message = LanguageService
                            .getInstance()
                            .get(MessageKeys.DEATH_MESSAGES_VOID_KILL)
                            .replace("%player%", victimTeamColorStr + victim.getDisplayName() + ChatColor.RESET)
                            .replace("%killer%", killerTeamColorStr + killer.getDisplayName() + ChatColor.RESET);
                    event.setStringMessage(message.toString());
                }
            }

        } else {
            message = LanguageService
                    .getInstance()
                    .get(MessageKeys.DEATH_MESSAGES_GENERIC)
                    .replace("%player%", victimTeamColorStr + victim.getDisplayName() + ChatColor.RESET);

            event.setStringMessage(message.toString());

            final var lastDamageCause = victim.getLastDamageCause();
            if (lastDamageCause != null) {
                if (lastDamageCause.getCause() == EntityDamageEvent.DamageCause.VOID) {
                    message = LanguageService
                            .getInstance()
                            .get(MessageKeys.DEATH_MESSAGES_VOID_DEATH)
                            .replace("%player%", victimTeamColorStr + victim.getDisplayName() + ChatColor.RESET);
                    event.setStringMessage(message.toString());
                }
            }
        }

        if (!victimTeam.getTarget().isValid()) {
            final var finalKillPrefix = LanguageService.getInstance().get(MessageKeys.FINAL_KILL_PREFIX).toString();
            event.setStringMessage(event.getStringMessage() + " " + finalKillPrefix);
        }
    }
}
