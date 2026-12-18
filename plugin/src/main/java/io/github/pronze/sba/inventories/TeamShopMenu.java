package io.github.pronze.sba.inventories;

import io.github.pronze.sba.game.IGameStorage;
import io.github.pronze.sba.utils.ShopUtil;
import org.screamingsandals.bedwars.api.Team;
import org.screamingsandals.lib.item.HideFlags;
import org.screamingsandals.lib.item.ItemStack;
import org.screamingsandals.lib.spectator.Component;
import org.screamingsandals.simpleinventories.inventory.PlayerItemInfo;

import java.util.List;
import java.util.StringJoiner;

/** Only the bundled menu opts into this layout. Custom shops keep their own lore. */
public final class TeamShopMenu {
    private TeamShopMenu() {}

    public static boolean usesLayout(PlayerItemInfo info) {
        return info.hasId() && info.getId().startsWith("sba-team-");
    }

    static String progression(TeamUpgrade offer) {
        var tiers = new StringJoiner(" §8› ");
        for (int i = 1; i <= offer.limit(); i++) {
            String color = i < offer.level() || !offer.available() ? "§a" : i == offer.level() ? "§b§l" : "§8";
            tiers.add(color + (i < ShopUtil.romanNumerals.size() ? ShopUtil.romanNumerals.get(i) : i));
        }
        return tiers.toString();
    }

    static String status(PlayerItemInfo info, IGameStorage storage, Team team, TeamUpgrade offer) {
        if (offer != null) return offer.available() ? null : "Maxed";
        for (var property : info.getProperties()) {
            if (!property.hasName()) continue;
            boolean owned = switch (property.getPropertyName()) {
                case "healpool" -> storage.arePoolEnabled(team);
                case "blindtrap" -> storage.areBlindTrapEnabled(team);
                case "minertrap" -> storage.areMinerTrapEnabled(team);
                case "trap" -> storage.areTrapEnabled(team, property.getPropertyData().node("identifier").getString(""));
                default -> false;
            };
            if (owned) return property.getPropertyName().equals("healpool") ? "Active" : "Armed";
        }
        return null;
    }

    public static ItemStack render(ItemStack item, List<Component> lore, PlayerItemInfo info,
                                   IGameStorage storage, Team team, TeamUpgrade offer) {
        var price = info.getOriginal().getPrices().get(0);
        var state = status(info, storage, team, offer);
        if (offer != null && offer.limit() > 1) {
            lore.add(Component.fromLegacy(progression(offer)));
        }
        lore.add(Component.empty());
        if (state != null) {
            lore.add(Component.fromLegacy("§a✔ " + state));
        } else {
            int cost = offer == null ? price.getAmount() : offer.price();
            String resource = price.getCurrency();
            boolean emerald = "emerald".equalsIgnoreCase(resource);
            if (emerald) resource = cost == 1 ? "Emerald" : "Emeralds";
            else if ("diamond".equalsIgnoreCase(resource)) resource = cost == 1 ? "Diamond" : "Diamonds";
            lore.add(Component.fromLegacy((emerald ? "§a◆ " : "§b◆ ") + cost + " " + resource));
            boolean trap = offer == null && info.getFirstPropertyByName("healpool").isEmpty();
            lore.add(Component.fromLegacy(trap ? "§eClick to arm" : "§eClick to upgrade"));
        }
        return item.withHideFlags(List.of(HideFlags.ATTRIBUTE_MODIFIERS, HideFlags.ENCHANTMENTS))
                .withItemLore(lore);
    }
}
