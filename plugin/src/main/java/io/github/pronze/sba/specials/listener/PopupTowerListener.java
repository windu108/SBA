package io.github.pronze.sba.specials.listener;

import io.github.pronze.sba.bedwars.BedWars;
import io.github.pronze.sba.SBA;
import io.github.pronze.sba.specials.PopupTower;
import io.github.pronze.sba.specials.SpawnerProtection;
import io.github.pronze.sba.utils.SBAUtil;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import io.github.pronze.sba.bedwars.ItemTags;
import org.screamingsandals.bedwars.api.game.LocalGame;
import org.screamingsandals.bedwars.api.game.GameStatus;
import org.screamingsandals.bedwars.api.player.BWPlayer;
import io.github.pronze.sba.bedwars.TeamColor;
import org.screamingsandals.lib.utils.annotations.Service;
import org.screamingsandals.lib.utils.annotations.methods.OnPostEnable;

@Service
public class PopupTowerListener implements Listener {
    private static final String POPUP_TOWER_PREFIX = "popuptower";

    @OnPostEnable
    public void onPostEnable() {
        if(SBA.isBroken())return;
        SBA.getInstance().registerListener(this);
    }

    @EventHandler
    public void onPopupTowerUse(PlayerInteractEvent event) {
        final var player = event.getPlayer();
        if (!BedWars.isPlayerInGame(player)) {
            return;
        }

        BWPlayer gamePlayer = BedWars.player(player);
        LocalGame game = gamePlayer.getGame();
        if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            if (game.getStatus() == GameStatus.RUNNING && !gamePlayer.isSpectator() && event.getItem() != null) {
                ItemStack stack = event.getItem();
                if (ItemTags.has(stack, POPUP_TOWER_PREFIX)) {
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
                    final var team = game.getTeamOfPlayer(BedWars.player(player));
                    final var playerFace = SBAUtil.yawToFace(player.getLocation().getYaw(), false);
                    final var wool =  TeamColor.fromApiColor(team.getColor()).getWool();
                    PopupTower tower = new PopupTower(
                            game,
                            wool.getType(),
                            BedWars.isLegacy() ? wool.getData().getData() : 0,
                            player.getLocation().getBlock().getRelative(playerFace).getRelative(BlockFace.DOWN)
                                    .getLocation(),
                            playerFace);
                    if (!SpawnerProtection.getInstance().isProtected(game, player.getLocation().getBlock()
                            .getRelative(playerFace).getRelative(BlockFace.DOWN).getLocation()))
                        tower.createTower();
                }
            }
        }
    }

}