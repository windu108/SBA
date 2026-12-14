package io.github.pronze.sba.inventories;

import io.github.pronze.sba.MessageKeys;
import io.github.pronze.sba.config.SBAConfig;
import io.github.pronze.sba.game.IGameStorage;
import org.screamingsandals.bedwars.api.Team;
import org.screamingsandals.simpleinventories.inventory.Property;

import java.util.List;
import java.util.Locale;

/** The same offer drives the menu, the affordability check and the purchased level. */
public record TeamUpgrade(String name, int level, int price) {
    public static boolean handles(Property property) {
        if (!property.hasName()) return false;
        return switch (property.getPropertyName().toLowerCase(Locale.ROOT)) {
            case "blindtrap", "minertrap", "healpool", "forge" -> true;
            case "trap" -> property.getPropertyData().hasChild("identifier");
            default -> isEnchant(property.getPropertyName());
        };
    }

    private static boolean isEnchant(String name) {
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "sharpness", "protection", "efficiency", "knockback" -> true;
            default -> SBAConfig.getInstance().upgrades().enchants().keys().stream().anyMatch(name::equalsIgnoreCase);
        };
    }

    public static TeamUpgrade offer(List<Property> properties, IGameStorage storage, Team team, int basePrice) {
        for (var property : properties) {
            if (!property.hasName() || !isEnchant(property.getPropertyName())) continue;
            var name = property.getPropertyName().toLowerCase(Locale.ROOT);
            var data = property.getPropertyData();
            int current = storage.getEnchantLevel(team, name).orElse(0);
            if (data.hasChild("add-levels")) {
                int add = data.node("add-levels").getInt();
                return new TeamUpgrade(name, add > 0 ? current + add : 0, basePrice);
            }
            var prices = switch (name) {
                case "sharpness" -> SBAStoreInventoryV2.sharpnessPrices;
                case "protection" -> SBAStoreInventoryV2.protectionPrices;
                case "efficiency" -> SBAStoreInventoryV2.efficiencyPrices;
                case "knockback" -> SBAStoreInventoryV2.knockbackPrices;
                default -> SBAStoreInventoryV2.otherPrices.getOrDefault(name, List.of(basePrice));
            };
            int limit = SBAConfig.getInstance().node("upgrades", "limit").childrenMap().entrySet().stream()
                    .filter(entry -> name.equalsIgnoreCase(entry.getKey().toString()))
                    .mapToInt(entry -> entry.getValue().getInt(1)).findFirst().orElse(1);
            return next(name, current, limit, prices);
        }
        return null;
    }

    static TeamUpgrade next(String name, int current, int limit, List<Integer> prices) {
        if (current >= Math.min(limit, prices.size())) return new TeamUpgrade(name, 0, 0);
        return new TeamUpgrade(name, current + 1, prices.get(current));
    }

    public boolean available() {
        return level > 0 && price > 0;
    }

    public String[] message() {
        return switch (name) {
            case "sharpness" -> MessageKeys.UGPRADE_TEAM_SHARPNESS;
            case "protection" -> MessageKeys.UPGRADE_TEAM_PROTECTION;
            case "efficiency" -> MessageKeys.UPGRADE_TEAM_EFFICIENCY;
            case "knockback" -> MessageKeys.UPGRADE_TEAM_KNOCKBACK;
            default -> MessageKeys.UPGRADE_TEAM_ENCHANT;
        };
    }
}
