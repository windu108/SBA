package io.github.pronze.sba.game;

import io.github.pronze.sba.listener.BedWarsListener;
import org.bukkit.ChatColor;
import org.bukkit.entity.Cow;
import org.bukkit.entity.MushroomCow;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerLeashEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.junit.Test;
import org.screamingsandals.bedwars.api.game.GameStore;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;

import static org.junit.Assert.*;

public class AnimalShopkeeperTest {
    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class[]{type}, handler));
    }

    private AnimalShopkeeper keeper(String file, String name) {
        return AnimalShopkeeper.forStore(proxy(GameStore.class, (obj, method, args) -> switch (method.getName()) {
            case "getShopFile" -> file;
            case "getShopCustomName" -> name;
            default -> throw new AssertionError(method);
        }));
    }

    @Test
    public void shopFileAndNameUseTheSameRoutingAsTheMenu() {
        var shop = keeper(null, null);
        assertEquals(Cow.class, shop.species);
        assertEquals("Shop", ChatColor.stripColor(shop.label));
        assertSame(shop, keeper("shop.yml", null));
        var upgrades = keeper("upgradeShop.yml", null);
        assertEquals(MushroomCow.class, upgrades.species);
        assertEquals("Team Upgrades", ChatColor.stripColor(upgrades.label));
        assertSame(upgrades, keeper("Team-Upgrades.yml", null));
        assertSame(upgrades, keeper(null, "TEAM UPGRADES"));
    }

    @Test
    public void shopkeepersStayInPlaceAndOrdinaryAnimalsRemainInteractive() {
        var player = proxy(Player.class, (obj, method, args) -> null);
        var listener = new BedWarsListener();
        for (var shop : AnimalShopkeeper.values()) {
            var tags = new HashSet<String>();
            var settings = new HashMap<String, Object>();
            Cow animal = proxy(shop.species, (obj, method, args) -> switch (method.getName()) {
                case "getScoreboardTags" -> tags;
                case "addScoreboardTag" -> tags.add((String) args[0]);
                default -> settings.put(method.getName(), args == null ? true : args[0]);
            });
            var click = new PlayerInteractEntityEvent(player, animal);
            listener.onAnimalInteraction(click);
            assertFalse(click.isCancelled());
            shop.configure(animal);
            assertEquals(shop.label, settings.get("setCustomName"));
            assertEquals(true, settings.get("setCustomNameVisible"));
            assertEquals(true, settings.get("setAdult"));
            assertEquals(true, settings.get("setInvulnerable"));
            assertEquals(false, settings.get("setAI"));
            assertEquals(false, settings.get("setCollidable"));
            assertEquals(false, settings.get("setPersistent"));
            listener.onAnimalInteraction(click);
            assertTrue(click.isCancelled());
            var leash = new PlayerLeashEntityEvent(animal, player, player);
            listener.onAnimalLeash(leash);
            assertTrue(leash.isCancelled());
        }
    }
}
