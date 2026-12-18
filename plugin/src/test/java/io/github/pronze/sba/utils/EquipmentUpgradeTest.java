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
    public void emptyBootSlotsHaveNoArmorTier() {
        assertEquals(-1, ShopUtil.armorLevel(null));
        assertEquals(-1, ShopUtil.armorLevel(Material.AIR));
        assertEquals(-1, ShopUtil.armorLevel(Material.STONE));
        assertEquals("AIR", ShopUtil.getMaterialFromArmorOrTools(Material.AIR));
        assertEquals("IRON", ShopUtil.getMaterialFromArmorOrTools(Material.IRON_BOOTS));
        assertTrue(ShopUtil.armorLevel(Material.LEATHER_BOOTS) < ShopUtil.armorLevel(Material.CHAINMAIL_BOOTS));
        assertTrue(ShopUtil.armorLevel(Material.CHAINMAIL_BOOTS) < ShopUtil.armorLevel(Material.IRON_BOOTS));
        assertTrue(ShopUtil.armorLevel(Material.IRON_BOOTS) < ShopUtil.armorLevel(Material.DIAMOND_BOOTS));
    }

    @Test
    public void copperReplacesChainmailBetweenLeatherAndIron() {
        assertTrue(ShopUtil.isArmorTier("COPPER"));
        assertTrue(ShopUtil.isArmorTier("CHAINMAIL"));
        assertFalse(ShopUtil.isArmorTier("STONE"));
        int copper = ShopUtil.getLevelFromMaterialName("COPPER_BOOTS", ShopUtil.orderOfArmor);
        assertEquals(ShopUtil.armorLevel(Material.CHAINMAIL_BOOTS), copper);
        assertTrue(ShopUtil.armorLevel(Material.LEATHER_BOOTS) < copper);
        assertTrue(copper < ShopUtil.armorLevel(Material.IRON_BOOTS));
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
