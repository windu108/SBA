package io.github.pronze.sba.game;

import io.github.pronze.sba.config.SBAConfig;
import io.github.pronze.sba.utils.ShopUtil;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** A player's purchased tier and enabled slots for this match. Never retain mutable inventory stacks. */
public record PermanentArmor(String tier, Material boots, Material leggings, Material chestplate, Material helmet) {
    public static PermanentArmor from(Material icon, SBAConfig.UpgradeConfig slots) {
        String tier = ShopUtil.getMaterialFromArmorOrTools(icon);
        if (!ShopUtil.isArmorTier(tier)) return null;
        if (!slots.boots() && !slots.leggings() && !slots.chestplate() && !slots.helmet()) return null;
        return new PermanentArmor(tier,
                slots.boots() ? Material.valueOf(tier + "_BOOTS") : null,
                slots.leggings() ? Material.valueOf(tier + "_LEGGINGS") : null,
                slots.chestplate() ? Material.valueOf(tier + "_CHESTPLATE") : null,
                slots.helmet() ? Material.valueOf(tier + "_HELMET") : null);
    }

    public boolean covers(String slot) {
        return switch (slot) {
            case "BOOTS" -> boots != null;
            case "LEGGINGS" -> leggings != null;
            case "CHESTPLATE" -> chestplate != null;
            case "HELMET" -> helmet != null;
            default -> false;
        };
    }

    public void equip(PlayerInventory inventory) {
        if (boots != null) inventory.setBoots(new ItemStack(boots));
        if (leggings != null) inventory.setLeggings(new ItemStack(leggings));
        if (chestplate != null) inventory.setChestplate(new ItemStack(chestplate));
        if (helmet != null) inventory.setHelmet(new ItemStack(helmet));
    }
}
