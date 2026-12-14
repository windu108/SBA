package io.github.pronze.sba.bedwars;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/** Bukkit equivalents of the BedWars team dye and text colors. */
public enum TeamColor {
    BLACK(ChatColor.BLACK), BLUE(ChatColor.DARK_BLUE), GREEN(ChatColor.DARK_GREEN),
    RED(ChatColor.RED), MAGENTA(ChatColor.DARK_PURPLE), ORANGE(ChatColor.GOLD),
    LIGHT_GRAY(ChatColor.GRAY), GRAY(ChatColor.DARK_GRAY), LIGHT_BLUE(ChatColor.BLUE),
    LIME(ChatColor.GREEN), CYAN(ChatColor.AQUA), PINK(ChatColor.LIGHT_PURPLE),
    YELLOW(ChatColor.YELLOW), WHITE(ChatColor.WHITE), BROWN(ChatColor.DARK_RED);

    public final ChatColor chatColor;

    TeamColor(ChatColor chatColor) {
        this.chatColor = chatColor;
    }

    public static TeamColor fromApiColor(org.screamingsandals.bedwars.api.TeamColor color) {
        return valueOf(color.name());
    }

    public ItemStack getWool() {
        return new ItemStack(Material.valueOf(name() + "_WOOL"));
    }
}
