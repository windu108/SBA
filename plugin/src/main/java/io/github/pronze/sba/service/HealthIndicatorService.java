package io.github.pronze.sba.service;

import io.github.pronze.sba.bedwars.BedWars;
import io.github.pronze.sba.SBA;
import io.github.pronze.sba.config.SBAConfig;
import me.clip.placeholderapi.PlaceholderAPI;

import org.screamingsandals.lib.player.Players;
import org.screamingsandals.lib.spectator.Color;
import org.screamingsandals.lib.spectator.Component;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.screamingsandals.bedwars.api.events.GameEndingEvent;
import org.screamingsandals.bedwars.api.events.GameStartedEvent;
import org.screamingsandals.bedwars.api.events.PlayerLeaveEvent;
import org.screamingsandals.bedwars.api.game.LocalGame;
import org.screamingsandals.lib.healthindicator.HealthIndicator2;
import org.screamingsandals.lib.healthindicator.HealthIndicatorImpl2;
import org.screamingsandals.lib.healthindicator.HealthIndicatorManager2;
import org.screamingsandals.lib.tasker.TaskerTime;
import org.screamingsandals.lib.utils.annotations.Service;
import org.screamingsandals.lib.utils.annotations.ServiceDependencies;
import org.screamingsandals.lib.utils.annotations.methods.OnPostEnable;
import org.screamingsandals.lib.utils.annotations.methods.OnPreDisable;
import org.screamingsandals.lib.visuals.Visual;

import java.util.HashMap;
import java.util.Map;

@Service
@ServiceDependencies(dependsOn = {
        HealthIndicatorManager2.class
})
public class HealthIndicatorService implements Listener {
    private final Map<LocalGame, HealthIndicator2> healthIndicatorMap = new HashMap<>();

    private boolean tabEnabled;

    private String placeholderProvider = "%player%";
    final String defaultPlaceholderProvider = "%player%";

    @OnPostEnable
    public void postEnabled() {
        if(SBA.isBroken())return;
        this.tabEnabled = SBAConfig
                .getInstance()
                .node("show-health-in-tablist")
                .getBoolean();

        boolean tagEnabled = SBAConfig
                .getInstance()
                .node("show-health-under-player-name")
                .getBoolean();

        placeholderProvider = SBAConfig
                .getInstance()
                .node("game", "name-provider")
                .getString();

        if (!tagEnabled) {
            return;
        }

        HealthIndicatorImpl2.setNameProvider(this::placeholderProvider);
        SBA.getInstance().registerListener(this);
        GameStartedEvent.handle(SBA.getPluginInstance(), this::onGameStart);
        PlayerLeaveEvent.handle(SBA.getPluginInstance(), this::onPlayerLeave);
        GameEndingEvent.handle(SBA.getPluginInstance(), this::onBedwarsGameEndingEvent);
    }

    private String placeholderProvider(org.screamingsandals.lib.player.Player p) {
        if (defaultPlaceholderProvider.equals(placeholderProvider)) {
            return p.getName();
        }

        String str = placeholderProvider;
        if (Bukkit.getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            str = PlaceholderAPI.setPlaceholders(p.as(Player.class), str);
            if (placeholderProvider.equals(str))
                return p.getName();
            return str;
        }

        return p.getName();
    }

    @OnPreDisable
    public void onDestroy() {
        healthIndicatorMap.values().forEach(Visual::destroy);
        healthIndicatorMap.clear();
    }

    public void onGameStart(GameStartedEvent event) {
        final LocalGame game = event.getGame();
        final var healthIndicator = HealthIndicator2.of()
                .symbol(Component.text("\u2665", Color.RED))
                .showHealthInTabList(tabEnabled)
                .show()
                .startUpdateTask(2, TaskerTime.TICKS);

        BedWars.players(game)
                .stream()
                .map(Players::wrapPlayer)
                .forEach(healthIndicator::addViewer);

        BedWars.players(game)
                .stream()
                .map(Players::wrapPlayer)
                .forEach(healthIndicator::addTrackedPlayer);

        healthIndicatorMap.put(game, healthIndicator);
    }

    public void onPlayerLeave(PlayerLeaveEvent event) {
        final var playerWrapper = Players.wrapPlayer(event.getPlayer().as(Player.class));
        final var healthIndicator = healthIndicatorMap.get(event.getGame());
        if (healthIndicator != null) {
            healthIndicator.removeViewer(playerWrapper);
            healthIndicator.removeTrackedPlayer(playerWrapper);
        }
    }

    public void onBedwarsGameEndingEvent(GameEndingEvent event) {
        final var healthIndicator = healthIndicatorMap.remove(event.getGame());
        if (healthIndicator != null) {
            healthIndicator.destroy();
        }
    }

}
