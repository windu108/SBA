package io.github.pronze.sba.game;

import io.github.pronze.sba.bedwars.BedWarsRuntime;
import io.github.pronze.sba.utils.ShopUtil;
import org.bukkit.entity.Cow;
import org.bukkit.entity.MushroomCow;
import org.screamingsandals.bedwars.api.game.GameStore;
import org.screamingsandals.bedwars.api.game.LocalGame;

import java.util.Objects;

/** Match-only presentation. The arena's saved shop type, name and file stay intact. */
public enum AnimalShopkeeper {
    SHOP(Cow.class, "§b§lShop"),
    UPGRADES(MushroomCow.class, "§d§lTeam Upgrades");

    public static final String TAG = "sba.shopkeeper";
    final Class<? extends Cow> species;
    final String label;

    AnimalShopkeeper(Class<? extends Cow> species, String label) {
        this.species = species;
        this.label = label;
    }

    static AnimalShopkeeper forStore(GameStore store) {
        return ShopUtil.storeType(store) == StoreType.UPGRADES ? UPGRADES : SHOP;
    }

    void configure(Cow animal) {
        // The name travels with the shop entity, including when a player starts tracking it mid-match.
        animal.setCustomName(label);
        animal.setCustomNameVisible(true);
        animal.setAdult();
        animal.setAgeLock(true);
        animal.setAI(false);
        animal.setGravity(false);
        animal.setCollidable(false);
        animal.setInvulnerable(true);
        animal.setSilent(true);
        animal.setRemoveWhenFarAway(false);
        animal.setPersistent(false);
        animal.addScoreboardTag(TAG);
    }

    void spawn(LocalGame game, GameStore store) {
        var location = store.getStoreLocation().as(org.bukkit.Location.class).clone();
        var animal = Objects.requireNonNull(location.getWorld()).spawn(location, species);
        try {
            if (!animal.isValid()) throw new IllegalStateException("Animal spawn was cancelled");
            configure(animal);
            BedWarsRuntime.replaceShopkeeper(game, store, animal);
        } catch (RuntimeException | LinkageError failure) {
            animal.remove();
            throw failure;
        }
    }
}
