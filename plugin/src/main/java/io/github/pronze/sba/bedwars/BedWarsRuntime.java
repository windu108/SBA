package io.github.pronze.sba.bedwars;

import io.github.pronze.sba.SBA;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.screamingsandals.bedwars.BedWarsPlugin;
import org.screamingsandals.bedwars.api.BedwarsAPI;
import org.screamingsandals.bedwars.api.game.GameStore;
import org.screamingsandals.bedwars.api.game.ItemSpawner;
import org.screamingsandals.bedwars.game.GameFinale;
import org.screamingsandals.bedwars.api.game.LocalGame;
import org.screamingsandals.bedwars.api.types.server.ItemStackHolder;
import org.screamingsandals.bedwars.events.ApplyPropertyToBoughtItemEventImpl;
import org.screamingsandals.bedwars.events.ApplyPropertyToDisplayedItemEventImpl;
import org.screamingsandals.bedwars.game.GameImpl;
import org.screamingsandals.bedwars.game.GameStoreImpl;
import org.screamingsandals.bedwars.game.ItemSpawnerImpl;
import org.screamingsandals.bedwars.lib.block.Block;
import org.screamingsandals.bedwars.lib.event.EventManager;
import org.screamingsandals.bedwars.lib.entity.Entities;
import org.screamingsandals.bedwars.player.BedWarsPlayer;

import java.util.Map;

/** Operations that require the distributed 0.3 plugin beyond its public API. */
public final class BedWarsRuntime {
    private BedWarsRuntime() {}

    public static void openShop(LocalGame game, Player player, GameStore store) {
        if (store == null) return;
        Bukkit.getScheduler().runTask(SBA.getPluginInstance(), () -> {
            if (BedWars.gameOf(player) != game || !game.getGameStores().contains(store)) return;
            var profile = BedWars.player(player);
            if (!profile.isSpectator()) {
                BedwarsAPI.getInstance().getStoreManager().tryOpenStore(profile, store);
            }
        });
    }

    public static ItemStack applyProperty(LocalGame game, Player player, ItemStack item, String name,
                                          Map<String, Object> properties, boolean purchase) {
        // Both plugins implement these two properties. Use only SBA's handler for its shop.
        if (purchase && ("bridgeegg".equalsIgnoreCase(name) || "popuptower".equalsIgnoreCase(name))) {
            ItemTags.set(item, name.toLowerCase(java.util.Locale.ROOT));
            return item;
        }
        var profile = (BedWarsPlayer) BedWars.player(player);
        var stack = ItemStackHolder.of(item).as(org.screamingsandals.bedwars.lib.item.ItemStack.class);
        var event = purchase
                ? new ApplyPropertyToBoughtItemEventImpl((GameImpl) game, profile, name, properties, stack)
                : new ApplyPropertyToDisplayedItemEventImpl((GameImpl) game, profile, name, properties, stack);
        EventManager.fire(event);
        return event.getStack().as(ItemStack.class);
    }

    public static void replaceShopkeeper(LocalGame game, GameStore store, org.bukkit.entity.Cow animal) {
        var liveStore = (GameStoreImpl) store;
        var keeper = java.util.Objects.requireNonNull(Entities.wrapEntityLiving(animal));
        var manager = BedwarsAPI.getInstance().getEntitiesManager();
        var registered = manager.addEntityToGame(keeper, game);
        try {
            removeShopkeeper(store);
            // BedWars uses this reference for shop clicks, team restrictions and cleanup.
            liveStore.setEntity(keeper);
        } catch (RuntimeException | LinkageError failure) {
            manager.removeEntityFromGame(registered);
            throw failure;
        }
    }

    public static void removeShopkeeper(GameStore store) {
        var entity = ((GameStoreImpl) store).kill();
        if (entity != null) BedwarsAPI.getInstance().getEntitiesManager().removeEntityFromGame(entity);
    }

    public static boolean isBreakableBlock(Material material) {
        return BedWarsPlugin.isBreakableBlock(Block.of(material));
    }

    public static void endProtection(LocalGame game, Player player) {
        ((GameImpl) game).removeProtectedPlayer((BedWarsPlayer) BedWars.player(player));
    }

    public static GameFinale.Countdown nextMatchEvent(LocalGame game) {
        return GameFinale.next((GameImpl) game);
    }

    public static String timeLeft(LocalGame game) {
        return ((GameImpl) game).getFormattedTimeLeft();
    }

    public static String formatTime(int seconds) {
        return GameImpl.getFormattedTimeLeft(seconds);
    }

    public static void setLimit(ItemSpawner spawner, int limit) {
        ((ItemSpawnerImpl) spawner).setMaxSpawnedResources(limit);
    }

    public static boolean isFull(ItemSpawner spawner) {
        var generator = (ItemSpawnerImpl) spawner;
        return generator.getMaxSpawnedResources() > 0
                && generator.getSpawnedItemsCount() >= generator.getMaxSpawnedResources();
    }

    public static int secondsRemaining(ItemSpawner spawner) {
        var generator = (ItemSpawnerImpl) spawner;
        long cycle = generator.getCurrentCycle();
        if (cycle <= 0) return 0;
        long elapsed = Math.max(0, generator.getElapsedTime() - 1 - generator.getCountdownDelay());
        return (int) ((cycle - Math.floorMod(elapsed, cycle) + 19) / 20);
    }
}
