package io.github.pronze.sba.events;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.screamingsandals.bedwars.api.Team;
import org.screamingsandals.bedwars.api.game.LocalGame;
import org.screamingsandals.bedwars.api.game.ItemSpawnerType;

@RequiredArgsConstructor
@Getter
public class PlayerToolUpgradeEvent extends Event implements Cancellable {
    private static final HandlerList handlers = new HandlerList();
    private final Player player;
    private final ItemStack stack;
    private final String name;
    private final Team team;
    private final LocalGame game;
    private final ItemSpawnerType type;
    @Setter
    private String price = null;
    private boolean isCancelled = false;

    public ItemStack getStackFromPrice(int price){
        return type.getItem(price).as(ItemStack.class);
    }

    @Override
    public boolean isCancelled() {
        return isCancelled;
    }

    @Override
    public void setCancelled(boolean b) {
        isCancelled = b;
    }

    @NotNull
    @Override
    public HandlerList getHandlers() {
        return PlayerToolUpgradeEvent.handlers;
    }

    public static HandlerList getHandlerList() {
        return PlayerToolUpgradeEvent.handlers;
    }
}
