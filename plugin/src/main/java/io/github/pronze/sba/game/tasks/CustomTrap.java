package io.github.pronze.sba.game.tasks;

import java.util.List;

import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import lombok.Data;

@Data
public class CustomTrap {
    public String identifier;
    /*Possible values: enemy, team, all */
    public String target = "enemy";
    public List<PotionEffect> effects;

    public static PotionEffect effect(String key, int duration, int amplifier) {
        // The shop uses modern Minecraft IDs, but older Bukkit versions call jump boost JUMP.
        var type = switch (key.toLowerCase(java.util.Locale.ROOT)) {
            case "jump_boost", "jump" -> PotionEffectType.JUMP;
            case "regeneration" -> PotionEffectType.REGENERATION;
            default -> {
                var effect = org.screamingsandals.lib.item.meta.PotionEffectType.ofNullable(key);
                yield effect != null ? effect.as(PotionEffectType.class) : PotionEffectType.getByName(key);
            }
        };
        if (type == null || duration <= 0 || amplifier < 0) {
            throw new IllegalArgumentException("Invalid trap effect " + key);
        }
        return new PotionEffect(type, duration, amplifier);
    }
}
