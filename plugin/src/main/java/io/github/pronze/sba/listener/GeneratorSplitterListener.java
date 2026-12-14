package io.github.pronze.sba.listener;

import io.github.pronze.sba.bedwars.BedWars;
import io.github.pronze.sba.SBA;
import io.github.pronze.sba.config.SBAConfig;
import lombok.SneakyThrows;
import org.bukkit.Material;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerPickupItemEvent;
import org.bukkit.inventory.ItemStack;
import io.github.pronze.sba.bedwars.ItemTags;
import org.screamingsandals.bedwars.api.events.ResourceSpawnEvent;
import io.github.pronze.sba.bedwars.Sounds;
import org.screamingsandals.lib.impl.bukkit.utils.Version;
import org.screamingsandals.lib.utils.annotations.Service;
import org.screamingsandals.lib.utils.annotations.methods.OnPostEnable;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class GeneratorSplitterListener implements Listener {
    private static List<Material> allowedMaterials = new ArrayList<>();
    private static final String SPLITTER_HASH = "SPLITTABLE";

    @SneakyThrows
    @OnPostEnable
    public void onPostEnable() {
        if(SBA.isBroken())return;
        if (Version.isVersion(1, 12)) {
            SBA.getInstance().registerListener(new GeneratorSplitterListener112());
        } else {
            SBA.getInstance().registerListener(new GeneratorSplitterListenerBefore112());
        }
        allowedMaterials = Objects.requireNonNull(SBAConfig.getInstance().node("generator-splitter", "allowed-materials").
                        getList(String.class))
                .stream()
                .map(matName -> Material.valueOf(matName.toUpperCase().trim()))
                .collect(Collectors.toList());
        SBA.getInstance().registerListener(this);
        ResourceSpawnEvent.handle(SBA.getPluginInstance(), this::onResourceSpawn);
    }

    public void onResourceSpawn(ResourceSpawnEvent event) {
        final var resource = event.getResource().as(ItemStack.class);
        if (allowedMaterials.contains(resource.getType())) {
            ItemTags.set(resource, SPLITTER_HASH);
            event.setResource(org.screamingsandals.bedwars.api.types.server.ItemStackHolder.of(resource));
        }
    }

    public static void onPickup(Player player, Item item) {
        if (BedWars.isPlayerInGame(player)) {
            final var game = BedWars.gameOf(player);
            final var playerTeam = game.getTeamOfPlayer(BedWars.player(player));

            if (playerTeam == null || !ItemTags.has(item.getItemStack(), SPLITTER_HASH)) {
                //Logger.trace("GSL: Not spawned item!");
                return;
            }

            var picked = item.getItemStack();
            ItemTags.clear(picked);
            item.setItemStack(picked);
            //Logger.trace("GSL: Hit spawned item!");
            player.getWorld().getNearbyEntities(player.getLocation(), 3, 3, 3)
                    .stream()
                    .filter(entity -> !entity.equals(player))
                    .filter(entity -> entity instanceof Player)
                    .map(entity -> (Player) entity)
                    .filter(nearby -> BedWars.gameOf(nearby) == game)
                    .forEach(nearbyPlayer -> {
                        final var nearbyPlayerTeam = game.getTeamOfPlayer(BedWars.player(nearbyPlayer));
                        if (nearbyPlayerTeam == playerTeam) {
                            nearbyPlayer.getInventory().addItem(item.getItemStack().clone());
                            Sounds.playSound(nearbyPlayer, nearbyPlayer.getLocation(),
                                    "ENTITY_ITEM_PICKUP",
                                    org.bukkit.Sound.ENTITY_ITEM_PICKUP, 1, 1);
                        }
                    });
        }
    }

    private static class GeneratorSplitterListener112 implements Listener {
        @EventHandler(priority = EventPriority.LOWEST)
        public void onPickup(EntityPickupItemEvent event) {
            if (!((event.getEntity()) instanceof Player)) {
                return;
            }
            GeneratorSplitterListener.onPickup((Player) event.getEntity(), event.getItem());
        }
    }

    private static class GeneratorSplitterListenerBefore112 implements Listener {
        @EventHandler(priority = EventPriority.LOWEST)
        public void onPickup(PlayerPickupItemEvent event) {
            GeneratorSplitterListener.onPickup(event.getPlayer(), event.getItem());
        }
    }
}
