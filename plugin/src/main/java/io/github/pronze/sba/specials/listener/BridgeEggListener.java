package io.github.pronze.sba.specials.listener;

import io.github.pronze.sba.bedwars.BedWars;
import io.github.pronze.sba.SBA;
import io.github.pronze.sba.specials.runners.BridgeEggRunnable;
import io.github.pronze.sba.utils.SBAUtil;
import org.bukkit.Material;
import org.bukkit.entity.Egg;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import io.github.pronze.sba.bedwars.ItemTags;
import org.screamingsandals.bedwars.api.game.LocalGame;
import org.screamingsandals.bedwars.api.game.GameStatus;
import org.screamingsandals.bedwars.api.player.BWPlayer;
import org.screamingsandals.lib.utils.annotations.Service;
import org.screamingsandals.lib.utils.annotations.methods.OnPostEnable;

import java.util.HashMap;
import java.util.Map;

@Service
public class BridgeEggListener implements Listener {
    private static final String BRIDGE_EGG_PREFIX = "bridgeegg";
    private final Map<Egg, BridgeEggRunnable> bridgeTasks = new HashMap<>();

    @OnPostEnable
    public void onPostEnable() {
        if(SBA.isBroken())return;
        SBA.getInstance().registerListener(this);
    }

    @EventHandler
    public void onEggUse(PlayerInteractEvent event) {
        final var player = event.getPlayer();
        if (!BedWars.isPlayerInGame(player)) {
            return;
        }

        BWPlayer gamePlayer = BedWars.player(player);
        LocalGame game = gamePlayer.getGame();
        if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            if (game.getStatus() == GameStatus.RUNNING && !gamePlayer.isSpectator() && event.getItem() != null) {
                ItemStack stack = event.getItem();
                if (ItemTags.has(stack, BRIDGE_EGG_PREFIX)) {
                    event.setCancelled(true);
                    if (stack.getAmount() > 1) {
                        stack.setAmount(stack.getAmount() - 1);
                    } else {
                        try {
                            if (player.getInventory().getItemInOffHand().equals(stack)) {
                                player.getInventory().setItemInOffHand(new ItemStack(Material.AIR));
                            } else {
                                player.getInventory().remove(stack);
                            }
                        } catch (Throwable e) {
                            player.getInventory().remove(stack);
                        }
                    }
                    player.updateInventory();
                    final var egg = player.launchProjectile(Egg.class);
                    final var playerTeam = game.getTeamOfPlayer(BedWars.player(player));
                    bridgeTasks.put(egg, new BridgeEggRunnable(egg, playerTeam, player, game));
                }
            }
        }
    }

    @EventHandler
    public void onProjectileHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Egg)) {
            return;
        }

        final var egg = (Egg) event.getEntity();
        if (bridgeTasks.containsKey(egg)) {
            egg.remove();
            SBAUtil.cancelTask(bridgeTasks.get(egg).getTask());
            bridgeTasks.remove(egg);
        }
    }

}