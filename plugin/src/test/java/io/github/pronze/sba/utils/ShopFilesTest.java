package io.github.pronze.sba.utils;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.screamingsandals.bedwars.api.game.GameStore;

import java.io.File;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;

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
            var shop = ShopUtil.resolveShopFile(relative, store(name, null));
            assertTrue(shop.isAbsolute());
            var loaded = include.getMethod("of", File.class).invoke(null, shop);
            assertEquals(target, include.getMethod("getPath").invoke(loaded));
            var config = new YamlConfiguration();
            config.load(shop);
            var entries = config.getMapList("data");
            if (name.equals("shop.yml")) {
                assertTrue(entries.stream().anyMatch(entry -> "blocks".equals(entry.get("id"))));
                assertTrue(entries.stream().anyMatch(entry -> "4 of iron".equals(entry.get("price"))));
            } else {
                assertTrue(entries.stream().anyMatch(entry -> "protection".equals(entry.get("properties"))));
                assertTrue(entries.stream().anyMatch(entry -> "sharpness".equals(entry.get("properties"))));
            }
        }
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
