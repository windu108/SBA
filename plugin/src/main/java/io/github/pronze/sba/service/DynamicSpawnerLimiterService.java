package io.github.pronze.sba.service;

import io.github.pronze.sba.bedwars.BedWarsRuntime;
import io.github.pronze.sba.SBA;
import io.github.pronze.sba.config.SBAConfig;
import io.github.pronze.sba.utils.Logger;
import lombok.Getter;

import org.screamingsandals.bedwars.api.events.GameStartedEvent;
import org.screamingsandals.bedwars.api.game.LocalGame;
import org.screamingsandals.bedwars.api.game.ItemSpawner;
import org.screamingsandals.lib.plugin.ServiceManager;
import org.screamingsandals.lib.utils.annotations.Service;
import org.screamingsandals.lib.utils.annotations.methods.OnPostEnable;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class DynamicSpawnerLimiterService {
    @Getter
    private final Map<String, Map<Integer, Integer>> limiters = new HashMap<>();

    public static DynamicSpawnerLimiterService getInstance() {
        return ServiceManager.get(DynamicSpawnerLimiterService.class);
    }

    public static final int romanToInteger2(String s) {

        Map<Character, Integer> values = new LinkedHashMap<>();
        values.put('0', 0);
        values.put('I', 1);
        values.put('V', 5);
        values.put('X', 10);
        values.put('L', 50);
        values.put('C', 100);
        values.put('D', 500);
        values.put('M', 1000);

        int number = 0;
        for (int i = 0; i < s.length(); i++) {
            if (i + 1 == s.length() || values.get(s.charAt(i)) >= values.get(s.charAt(i + 1))) {
                number += values.get(s.charAt(i));
            } else {
                number -= values.get(s.charAt(i));
            }
        }
        return number;
    }

    @OnPostEnable
    public void onPostEnable() {
        if(SBA.isBroken())return;
        GameStartedEvent.handle(SBA.getPluginInstance(), this::onGameStart);
        load();
    }

    public void reload() {
        limiters.clear();
        load();
    }

    private void load() {
        var subkeys = SBAConfig.getInstance().getSubKeys("upgrades.limit");
        for (var key : subkeys) {
            try {
                var parts = key.split("-");
                var item = parts[0].toLowerCase();
                var number = romanToInteger2(parts.length > 1 ? parts[1] : "I");
                if (!limiters.containsKey(item)) {
                    limiters.put(item, new HashMap<>());
                }
                limiters.get(item).putIfAbsent(number,
                        SBAConfig.getInstance().node("upgrades", "limit", key).getInt(1));
            } catch (Throwable t) {
                Logger.error("Key not in right format {};Expecting RESSOURCE-ROMAN_NUMERAL:TIME;{}", key, t);
            }
        }
    }

    public void onGameStart(GameStartedEvent event) {
        final var game = event.getGame();
        for (var spawner : game.getItemSpawners()) {
            if (spawner.getItemSpawnerType() != null) {
                applyTier(spawner, getStartingTier(game, spawner));
            }
        }
    }

    public int getStartingTier(LocalGame game, ItemSpawner spawner)
    {
        var material = spawner.getItemSpawnerType().configKey().toLowerCase();
        if (limiters.containsKey(material)) {
            var limiter = limiters.get(material);
            if (limiter.containsKey(0))
                return 0;
        }
        return 1;
    }

    // Apply only after the upgrade was accepted, even if floating holograms are off.
    public void applyTier(ItemSpawner spawner, int tier) {
        if (spawner.getTier() != tier) spawner.setTier(tier);
        var material = spawner.getItemSpawnerType().configKey().toLowerCase(java.util.Locale.ROOT);
        var limit = limiters.getOrDefault(material, Map.of()).get(tier);
        if (limit != null) BedWarsRuntime.setLimit(spawner, limit);
    }
}
