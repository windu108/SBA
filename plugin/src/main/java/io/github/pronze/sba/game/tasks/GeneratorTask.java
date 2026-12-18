package io.github.pronze.sba.game.tasks;

import io.github.pronze.sba.bedwars.BedWarsRuntime;
import io.github.pronze.sba.bedwars.BedWars;
import io.github.pronze.sba.MessageKeys;
import io.github.pronze.sba.config.SBAConfig;
import io.github.pronze.sba.events.SBASpawnerTierUpgradeEvent;
import io.github.pronze.sba.game.*;
import io.github.pronze.sba.lib.lang.LanguageService;
import io.github.pronze.sba.service.DynamicSpawnerLimiterService;
import org.screamingsandals.bedwars.api.game.ItemSpawner;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.screamingsandals.lib.player.Players;


public class GeneratorTask extends BaseGameTask {
    private final double multiplier;
    private final boolean showUpgradeMessage;
    private GameTierEvent nextEvent;
    private int elapsedTime;

    public GeneratorTask() {
        var config = SBAConfig.getInstance();
        nextEvent = config.getBoolean("upgrades.timer-upgrades-enabled", true)
                ? GameTierEvent.first() : GameTierEvent.GAME_END;
        showUpgradeMessage = config.getBoolean("upgrades.show-upgrade-message", true);
        multiplier = config.getDouble("upgrades.multiplier", 0.25);
    }

    @Override
    public void run() {
        elapsedTime++;
        // Both resources may be scheduled for the same second in an existing config.
        while (nextEvent != GameTierEvent.GAME_END && nextEvent.getTime() <= elapsedTime) {
            var due = nextEvent;
            nextEvent = due.getNextEvent();
            upgrade(due);
        }
    }

    private void upgrade(GameTierEvent due) {
        var key = due.getKey().split("-", 2)[0];
        var limits = DynamicSpawnerLimiterService.getInstance();
        var displays = arena.getRotatingGenerators();
        boolean upgraded = false;
        for (var spawner : game.getItemSpawners()) {
            var type = spawner.getItemSpawnerType();
            if (type == null || !key.equalsIgnoreCase(type.configKey()) || spawner.getIntervalTicks() <= 0) continue;
            var display = displays.stream()
                    .filter(RotatingGenerator.class::isInstance).map(RotatingGenerator.class::cast)
                    .filter(generator -> generator.getItemSpawner() == spawner).findFirst().orElse(null);
            if (display != null) {
                var event = new SBASpawnerTierUpgradeEvent(game, display);
                Bukkit.getPluginManager().callEvent(event);
                if (event.isCancelled()) continue;
            }
            int tier = spawner.getTier() + 1;
            applyRate(spawner, tier - limits.getStartingTier(game, spawner), multiplier);
            limits.applyTier(spawner, tier);
            if (display != null) display.setTierLevel(tier);
            upgraded = true;
        }
        if (upgraded && showUpgradeMessage) {
            var name = resourceName(key);
            LanguageService.getInstance().get(MessageKeys.GENERATOR_UPGRADE_MESSAGE)
                    .replace("%MatName%", name)
                    .replace("%tier%", tierName(due, name))
                    .send(BedWars.players(game).stream().map(Players::wrapPlayer)
                            .toArray(org.screamingsandals.lib.player.Player[]::new));
        }
    }

    // Apply the configured increase to production rate, without also increasing stack size.
    static void applyRate(ItemSpawner spawner, int upgrades, double multiplier) {
        if (upgrades <= 0 || multiplier <= 0 || !Double.isFinite(multiplier)) return;
        long base = spawner.getInitialIntervalTicks();
        long ticks = Math.max(1L, Math.round(base / (1 + upgrades * multiplier)));
        if (base > 0 && ticks < spawner.getIntervalTicks()) spawner.setIntervalTicks(ticks);
    }

    public record UpcomingEvent(String name, String time) {}

    // A simultaneous generator upgrade still runs, but the arena event takes display priority.
    public UpcomingEvent upcomingEvent() {
        var match = BedWarsRuntime.nextMatchEvent(game);
        if (nextEvent != GameTierEvent.GAME_END) {
            int seconds = Math.max(0, nextEvent.getTime() - elapsedTime);
            if (seconds < match.seconds()) {
                var key = nextEvent.getKey().split("-", 2)[0];
                return new UpcomingEvent(tierName(nextEvent, resourceName(key)), BedWarsRuntime.formatTime(seconds));
            }
        }
        var label = switch (match.phase()) {
            case BEDS_BREAK -> MessageKeys.BEDS_BREAK_MESSAGE;
            case SUDDEN_DEATH -> MessageKeys.SUDDEN_DEATH_MESSAGE;
            case GAME_END -> MessageKeys.GAME_END_MESSAGE;
        };
        return new UpcomingEvent(LanguageService.getInstance().get(label).toString(),
                BedWarsRuntime.formatTime(match.seconds()));
    }

    public String getTimeLeftForNextEvent() {
        return upcomingEvent().time();
    }

    private String resourceName(String key) {
        var type = BedWars.getSpawnerType(game, key);
        return type == null ? key : type.getName();
    }

    private String tierName(GameTierEvent event, String name) {
        var parts = event.getKey().split("-", 2);
        return ChatColor.stripColor(name) + (parts.length == 2 ? "-" + parts[1] : "");
    }

    public String getNextTierName() {
        return upcomingEvent().name();
    }
}
