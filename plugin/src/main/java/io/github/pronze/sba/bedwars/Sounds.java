package io.github.pronze.sba.bedwars;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

public final class Sounds {
    private Sounds() {}

    public static void playSound(Player player, Location location, String name, Sound fallback, float volume, float pitch) {
        player.playSound(location, resolve(name, fallback), volume, pitch);
    }

    public static void playSound(Location location, String name, Sound fallback, float volume, float pitch) {
        location.getWorld().playSound(location, resolve(name, fallback), volume, pitch);
    }

    private static Sound resolve(String name, Sound fallback) {
        if (name == null) return fallback;
        try {
            return Sound.valueOf(name.replace("minecraft:", "").replace('.', '_').toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }
}
