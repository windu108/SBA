package io.github.pronze.sba.utils;

import io.github.pronze.sba.config.SBAConfig;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.screamingsandals.bedwars.api.game.GameStore;

import java.io.File;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

public class ShopFilesTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();

    private GameStore store(String file, String label) {
        return (GameStore) Proxy.newProxyInstance(GameStore.class.getClassLoader(), new Class<?>[]{GameStore.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getShopFile" -> file;
                    case "getShopCustomName" -> label;
                    default -> throw new AssertionError(method);
                });
    }

    @Test
    public void relativePluginFolderLoadsBothPackagedShopsWithoutRepeatingThePath() throws Exception {
        var dir = temp.newFolder("plugins", "SBA", "shops").toPath().toAbsolutePath();
        var relative = Path.of("").toAbsolutePath().relativize(dir).toFile();
        var include = Class.forName("sba.si.inventory.Include");
        for (String name : new String[]{"shop.yml", "upgradeShop.yml"}) {
            var target = dir.resolve(name);
            try (var input = getClass().getResourceAsStream("/shops/" + name)) {
                assertNotNull(input);
                Files.copy(input, target);
            }
            String yaml = Files.readString(target);
            var shop = ShopUtil.resolveShopFile(relative, store(name, null));
            assertTrue(shop.isAbsolute());
            var loaded = include.getMethod("of", File.class).invoke(null, shop);
            assertEquals(target, include.getMethod("getPath").invoke(loaded));
            var config = new YamlConfiguration();
            config.load(shop);
            var entries = config.getMapList("data");
            if (name.equals("shop.yml")) {
                assertFalse(yaml.contains("of emerald"));
                assertFalse(yaml.contains("CHAINMAIL"));
                assertTrue(yaml.contains("COPPER_BOOTS;1;§aArmor;"));
                assertTrue(yaml.contains("of diamond"));
                assertTrue(entries.stream().anyMatch(entry -> "blocks".equals(entry.get("id"))));
                assertTrue(entries.stream().anyMatch(entry -> "4 of iron".equals(entry.get("price"))));
            } else {
                assertEquals(List.of("4 of emerald", "4 of emerald", "4 of emerald", "4 of emerald",
                                "8 of emerald", "2 of emerald", "2 of emerald", "2 of emerald"),
                        entries.stream().map(entry -> entry.get("price")).toList());
                assertTrue(entries.stream().anyMatch(entry -> "protection".equals(entry.get("properties"))));
                assertTrue(entries.stream().anyMatch(entry -> "sharpness".equals(entry.get("properties"))));
            }
        }
    }

    @Test
    public void armorOffersKeepTheirBootIconsAndPricesInBothMenus() throws Exception {
        var shop = new YamlConfiguration();
        try (var input = getClass().getResourceAsStream("/shops/shop.yml")) {
            assertNotNull(input);
            shop.load(new java.io.InputStreamReader(input, java.nio.charset.StandardCharsets.UTF_8));
        }
        var main = shop.getMapList("data");
        var armor = main.stream().filter(row -> "armor".equals(row.get("id"))).findFirst().orElseThrow();
        var offers = (List<?>) armor.get("items");
        assertArmorOffer(offers, "Copper", "40 of iron");
        assertArmorOffer(offers, "Iron", "12 of gold");
        assertArmorOffer(offers, "Diamond", "4 of diamond");
        assertArmorOffer(main, "Copper", "40 of iron");
        assertArmorOffer(main, "Iron", "12 of gold");
    }

    private static void assertArmorOffer(List<?> entries, String tier, String price) {
        var stack = tier.toUpperCase(java.util.Locale.ROOT) + "_BOOTS;1;§aPerma Armor (" + tier + ")";
        assertTrue(tier, entries.stream().anyMatch(entry -> entry instanceof Map<?, ?> row
                && stack.equals(row.get("stack")) && price.equals(row.get("price"))));
    }

    @Test
    public void generatingShopsLeavesCustomFilesAlone() throws Exception {
        var config = new SBAConfig(null) {
            @Override public void loadDefaults() {}
        };
        config.shopFolder = temp.newFolder("shops");
        for (String name : new String[]{"shop.yml", "upgradeShop.yml"}) {
            var target = config.shopFolder.toPath().resolve(name);
            config.saveShop(name, false);
            String generated = Files.readString(target);
            String currency = name.equals("shop.yml") ? "of diamond" : "of emerald";
            assertTrue(generated.contains(currency));
            String custom = "# custom\n" + generated.replace(currency, "of gold");
            Files.writeString(target, custom);
            config.saveShop(name, false);
            assertEquals(custom, Files.readString(target));
            assertFalse(Files.exists(target.resolveSibling(name + ".bak")));
        }
    }

    @Test
    public void migratesStockChainmailShopOnlyWhenCopperIsAvailable() throws Exception {
        var config = new SBAConfig(null) {
            @Override public void loadDefaults() {}
        };
        config.shopFolder = new File(temp.newFolder("shops"), ".");
        var target = config.shopFolder.toPath().resolve("shop.yml");
        var backup = target.resolveSibling("shop.yml.bak");
        String copper;
        try (var input = getClass().getResourceAsStream("/shops/shop.yml")) {
            assertNotNull(input);
            copper = new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        var previous = copper.replace("COPPER_BOOTS", "CHAINMAIL_BOOTS")
                .replace("Perma Armor (Copper)", "Perma Armor (Chainmail)");
        Files.writeString(target, previous);
        config.saveShop("shop.yml", false);
        config.saveShop("shop.yml", false);
        if (Material.getMaterial("COPPER_BOOTS") != null) {
            assertEquals(copper, Files.readString(target));
            assertEquals(previous, Files.readString(backup));
        } else {
            assertEquals(previous, Files.readString(target));
            assertFalse(Files.exists(backup));
        }
    }

    @Test
    public void upgradesPreviousDiamondMenuWithBackupAndNoPriceChanges() throws Exception {
        var config = new SBAConfig(null) {
            @Override public void loadDefaults() {}
        };
        config.shopFolder = temp.newFolder("shops");
        var target = config.shopFolder.toPath().resolve("upgradeShop.yml");
        config.saveShop("upgradeShop.yml", false);
        var expected = Files.readString(target);
        var previous = expected.replace(" of emerald", " of diamond");
        Files.writeString(target, previous);
        config.saveShop("upgradeShop.yml", false);
        assertEquals(expected, Files.readString(target));
        assertEquals(previous, Files.readString(target.resolveSibling("upgradeShop.yml.bak")));
    }

    @Test
    public void selectsMatchingSbaDefaultWhenTheBedWarsFileIsAbsent() {
        var folder = temp.getRoot();
        assertEquals("shop.yml", ShopUtil.resolveShopFile(folder, store(null, null)).getName());
        assertEquals("shop.yml", ShopUtil.resolveShopFile(folder, store("items.groovy", null)).getName());
        assertEquals("upgradeShop.yml", ShopUtil.resolveShopFile(folder, store("Team-Upgrades.yml", null)).getName());
        assertEquals("upgradeShop.yml", ShopUtil.resolveShopFile(folder, store(null, "TEAM UPGRADES")).getName());
    }

    @Test
    public void matchingCustomSbaFileWinsAndStaysInTheSbaFolder() throws Exception {
        var custom = temp.newFile("duo-upgrades.yml");
        var folder = temp.getRoot();
        assertEquals(custom, ShopUtil.resolveShopFile(folder, store("duo-upgrades", null)));
        assertEquals(custom, ShopUtil.resolveShopFile(folder, store("../BedWars/shop/duo-upgrades.yml", null)));
    }
}
