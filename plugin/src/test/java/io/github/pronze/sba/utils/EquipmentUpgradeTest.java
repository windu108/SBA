package io.github.pronze.sba.utils;

import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.junit.Test;

import java.util.IdentityHashMap;
import java.util.List;

import static org.junit.Assert.*;

public class EquipmentUpgradeTest {
    private static class Gear extends ItemStack {
        final IdentityHashMap<Enchantment, Integer> levels = new IdentityHashMap<>();
        Gear(Material material) { super(material); }
        @Override public int getEnchantmentLevel(Enchantment key) { return levels.getOrDefault(key, 0); }
        @Override public void addUnsafeEnchantment(Enchantment key, int level) { levels.put(key, level); }
    }

    @Test
    public void appliesTeamLevelsOnlyToMatchingGearAndKeepsStrongerEnchants() {
        var upgrades = List.of(
                new ShopUtil.EquipmentUpgrade(ShopUtil.enchantment("sharpness"), 1, List.of("SWORD")),
                new ShopUtil.EquipmentUpgrade(ShopUtil.enchantment("knockback"), 2, List.of("SWORD")),
                new ShopUtil.EquipmentUpgrade(ShopUtil.enchantment("efficiency"), 2, List.of("PICK")),
                new ShopUtil.EquipmentUpgrade(ShopUtil.enchantment("protection"), 4,
                        List.of("HELMET", "BOOT", "CHESTPLATE", "LEGGINGS")));
        for (var material : List.of(Material.LEATHER_HELMET, Material.IRON_CHESTPLATE,
                Material.DIAMOND_LEGGINGS, Material.CHAINMAIL_BOOTS)) {
            var armor = new Gear(material);
            ShopUtil.applyEnchants(armor, upgrades);
            assertEquals(1, armor.levels.size());
            assertEquals(4, armor.getEnchantmentLevel(Enchantment.PROTECTION_ENVIRONMENTAL));
        }
        var sword = new Gear(Material.WOODEN_SWORD);
        ShopUtil.applyEnchants(sword, upgrades);
        ShopUtil.applyEnchants(sword, upgrades);
        assertEquals(2, sword.levels.size());
        assertEquals(1, sword.getEnchantmentLevel(Enchantment.DAMAGE_ALL));
        assertEquals(2, sword.getEnchantmentLevel(Enchantment.KNOCKBACK));
        var pick = new Gear(Material.IRON_PICKAXE);
        ShopUtil.applyEnchants(pick, upgrades);
        assertEquals(1, pick.levels.size());
        assertEquals(2, pick.getEnchantmentLevel(Enchantment.DIG_SPEED));
        pick.addUnsafeEnchantment(Enchantment.DIG_SPEED, 5);
        ShopUtil.applyEnchants(pick, upgrades);
        assertEquals(5, pick.getEnchantmentLevel(Enchantment.DIG_SPEED));
        var wool = new Gear(Material.WHITE_WOOL);
        ShopUtil.applyEnchants(wool, upgrades);
        assertTrue(wool.levels.isEmpty());
    }
}
