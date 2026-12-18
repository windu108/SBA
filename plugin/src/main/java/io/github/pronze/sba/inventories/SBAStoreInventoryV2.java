package io.github.pronze.sba.inventories;

import io.github.pronze.sba.bedwars.BedWars;
import io.github.pronze.sba.MessageKeys;
import io.github.pronze.sba.SBA;
import io.github.pronze.sba.config.SBAConfig;
import io.github.pronze.sba.game.ArenaManager;
import io.github.pronze.sba.game.GameStorage;
import io.github.pronze.sba.game.tasks.CustomTrap;
import io.github.pronze.sba.game.tasks.CustomTrapTask;
import io.github.pronze.sba.lib.lang.LanguageService;
import io.github.pronze.sba.utils.Logger;
import io.github.pronze.sba.utils.SBAUtil;
import io.github.pronze.sba.utils.ShopUtil;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.screamingsandals.bedwars.api.Team;
import org.screamingsandals.bedwars.api.events.OpenShopEvent;
import org.screamingsandals.bedwars.api.game.GameStore;
import org.screamingsandals.lib.player.Players;
import org.screamingsandals.lib.plugin.ServiceManager;
import org.screamingsandals.lib.spectator.Component;
import org.screamingsandals.lib.utils.Controllable;
import org.screamingsandals.lib.utils.annotations.Service;
import org.screamingsandals.lib.utils.annotations.ServiceDependencies;
import org.screamingsandals.simpleinventories.SimpleInventoriesCore;
import org.screamingsandals.simpleinventories.builder.InventorySetBuilder;
import org.screamingsandals.simpleinventories.events.ItemRenderEvent;
import org.screamingsandals.simpleinventories.inventory.PlayerItemInfo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

@Service
@ServiceDependencies(dependsOn = {
        SimpleInventoriesCore.class,
        SBAConfig.class
})
public class SBAStoreInventoryV2 extends AbstractStoreInventory {

    public static SBAStoreInventoryV2 getInstance() {
        return ServiceManager.get(SBAStoreInventoryV2.class);
    }

    public static List<Integer> sharpnessPrices = new ArrayList<>();
    public static List<Integer> protectionPrices = new ArrayList<>();
    public static List<Integer> efficiencyPrices = new ArrayList<>();
    public static List<Integer> knockbackPrices = new ArrayList<>();
    public static Map<String, List<Integer>> otherPrices = new HashMap<>();

    public SBAStoreInventoryV2(Controllable controllable) {
        super("");
    }

    @Override
    public void reloadShopCache() {
        loadPrices();
        super.reloadShopCache();
    }

    private void loadPrices() {
        sharpnessPrices.clear();
        protectionPrices.clear();
        efficiencyPrices.clear();
        knockbackPrices.clear();
        otherPrices.clear();
        // Price keys such as Prot-II can appear out of order after a config update.
        SBAConfig.getInstance().node("upgrades", "prices").childrenMap().entrySet().stream()
                .sorted(Comparator.comparingInt(entry -> {
                    var key = entry.getKey().toString();
                    return ShopUtil.romanNumerals.indexOf(key.substring(key.lastIndexOf('-') + 1).toUpperCase(Locale.ROOT));
                }))
                .forEach(entry -> {
                    final var castedKey = entry.getKey().toString().toLowerCase(Locale.ROOT);
                    final var value = entry.getValue().getInt(4);
                    if (castedKey.startsWith("sharpness")) {
                        sharpnessPrices.add(value);
                    } else if (castedKey.startsWith("prot")) {
                        protectionPrices.add(value);
                    } else if (castedKey.startsWith("efficiency")) {
                        efficiencyPrices.add(value);
                    } else if (castedKey.startsWith("knockback")) {
                        knockbackPrices.add(value);
                    } else {
                        final var otherKey = castedKey.split("-", 2)[0];
                        otherPrices.computeIfAbsent(otherKey, k -> new ArrayList<>());
                        otherPrices.get(otherKey).add(value);
                    }
                });
        if (sharpnessPrices.isEmpty())
            sharpnessPrices.add(4);
        if (protectionPrices.isEmpty())
            protectionPrices.add(4);
        if (efficiencyPrices.isEmpty())
            efficiencyPrices.add(4);
        if (knockbackPrices.isEmpty())
            knockbackPrices.add(4);
        Logger.trace("Protection prices: {}",
                protectionPrices.stream().map(String::valueOf).collect(Collectors.toList()));
        Logger.trace("Efficiency prices: {}",
                efficiencyPrices.stream().map(String::valueOf).collect(Collectors.toList()));
        Logger.trace("Sharpness prices: {}",
                sharpnessPrices.stream().map(String::valueOf).collect(Collectors.toList()));
        Logger.trace("knockback prices: {}",
                knockbackPrices.stream().map(String::valueOf).collect(Collectors.toList()));
    }

    @Override
    public void onPostGenerateItem(ItemRenderEvent event) {
        event.setStack(ShopUtil.applyTeamUpgradeEnchantsToItem(event.getStack(), event));
    }

    @Override
    public void onPreGenerateItem(ItemRenderEvent event) {
        // do nothing here
    }

    @Override
    public Map.Entry<Boolean, Boolean> handlePurchase(Player player, AtomicReference<ItemStack> newItem,
            PlayerItemInfo itemInfo, TeamUpgrade upgrade, AtomicReference<String[]> messageOnFail) {
        final var game = BedWars.gameOf(player);
        final var arena = ArenaManager.getInstance().get(game.getName()).orElseThrow();
        final var gameStorage = arena.getStorage();
        final var team = game.getTeamOfPlayer(BedWars.player(player));
        if (team == null) return Map.entry(false, false);
        if (upgrade != null) {
            if (!upgrade.available()) {
                messageOnFail.set(upgrade.maxMessage());
                return Map.entry(false, false);
            }
            if (upgrade.forge() != null) {
                var forge = upgrade.forge();
                boolean success = gameStorage instanceof GameStorage storage
                        && storage.buyForge(team, game.getItemSpawners(), forge.types(), forge.increment(), upgrade.level(), forge.diamondForge());
                if (!success) messageOnFail.set(MessageKeys.GREATEST_SPAWNER);
                return Map.entry(success, false);
            }
            gameStorage.setEnchantLevel(team, upgrade.name(), upgrade.level());
            var notice = LanguageService.getInstance().get(upgrade.message())
                    .replace("%player%", player.getDisplayName() + ChatColor.RESET);
            BedWars.players(team).forEach(member -> {
                ShopUtil.applyTeamUpgrades(member, game);
                notice.send(Players.wrapPlayer(member));
            });
            return Map.entry(true, false);
        }
        if (itemInfo.getProperties().isEmpty()) {
            final var typeName = newItem.get().getType().name();

            final var afterUnderscore = typeName.substring(typeName.contains("_") ? typeName.indexOf("_") + 1 : 0);
            /**
             * Apply enchants to item here according to TeamUpgrades.
             */
            ShopUtil.applyTeamEnchants(player, newItem.get());
            switch (afterUnderscore.toLowerCase()) {
                case "sword":
                    if (SBAConfig.getInstance().node("replace-sword-on-upgrade").getBoolean(true)) {
                        Arrays.stream(player.getInventory().getContents().clone())
                                .filter(Objects::nonNull)
                                .filter(itemStack -> itemStack.getType().name().endsWith("SWORD"))
                                .filter(itemStack -> !itemStack.isSimilar(newItem.get()))
                                .forEach(sword -> player.getInventory().removeItem(sword));
                    }
                    break;
                case "boots":
                case "chestplate":
                case "helmet":
                case "leggings":
                    // buyArmor already explains duplicate purchases and downgrades.
                    messageOnFail.set(null);
                    return Map.entry(ShopUtil.buyArmor(player, newItem.get().getType(), gameStorage, game), false);
            }

            return Map.entry(true, true);
        }
        // Metadata such as generated lore can precede the actual upgrade in custom menus.
        var property = itemInfo.getProperties().stream().filter(TeamUpgrade::handles).findFirst().orElse(null);
        if (property == null) {
            ShopUtil.applyTeamEnchants(player, newItem.get());
            return Map.entry(true, true);
        }
        var data = property.getPropertyData();
        switch (property.getPropertyName().toLowerCase(java.util.Locale.ROOT)) {
            case "trap" -> {
                String id = data.node("identifier").getString("");
                if (gameStorage.areTrapEnabled(team, id)) {
                    messageOnFail.set(MessageKeys.WAIT_FOR_TRAP);
                    return Map.entry(false, false);
                }
                var task = arena.getTask(CustomTrapTask.class);
                var trap = new CustomTrap();
                trap.setIdentifier(id);
                trap.setTarget(data.node("target").getString("enemy"));
                trap.setEffects(new ArrayList<>());
                try {
                    for (var effect : data.node("effects").childrenList()) {
                        trap.getEffects().add(CustomTrap.effect(effect.node("type").getString(""),
                                effect.node("duration").getInt(), effect.node("level").getInt()));
                    }
                } catch (RuntimeException ex) {
                    Logger.error("Cannot parse trap {}: {}", id, ex.getMessage());
                    return Map.entry(false, false);
                }
                if (task.isEmpty() || id.isBlank() || trap.getEffects().isEmpty()
                        || !List.of("team", "enemy", "all").contains(trap.getTarget())) {
                    return Map.entry(false, false);
                }
                task.get().registerTrap(team, trap);
                gameStorage.setPurchasedTrap(team, true, id);
                announceTrap(team, LanguageService.getInstance().get(MessageKeys.CUSTOM_TRAP_PURCHASED_TITLE)
                        .replace("%trap%", id).toComponent());
            }
            case "blindtrap" -> {
                if (gameStorage.areBlindTrapEnabled(team)) {
                    messageOnFail.set(MessageKeys.WAIT_FOR_TRAP);
                    return Map.entry(false, false);
                }
                gameStorage.setPurchasedBlindTrap(team, true);
                announceTrap(team, LanguageService.getInstance().get(MessageKeys.BLINDNESS_TRAP_PURCHASED_TITLE).toComponent());
            }
            case "minertrap" -> {
                if (gameStorage.areMinerTrapEnabled(team)) {
                    messageOnFail.set(MessageKeys.WAIT_FOR_TRAP);
                    return Map.entry(false, false);
                }
                gameStorage.setPurchasedMinerTrap(team, true);
                announceTrap(team, LanguageService.getInstance().get(MessageKeys.MINER_TRAP_PURCHASED_TITLE).toComponent());
            }
            case "healpool" -> {
                if (gameStorage.arePoolEnabled(team)) {
                    messageOnFail.set(MessageKeys.ALREADY_PURCHASED);
                    return Map.entry(false, false);
                }
                gameStorage.setPurchasedPool(team, true);
                var message = LanguageService.getInstance().get(MessageKeys.PURCHASED_HEAL_POOL_MESSAGE)
                        .replace("%player%", player.getDisplayName() + ChatColor.RESET).toComponent();
                BedWars.players(team).forEach(member -> Players.wrapPlayer(member).sendMessage(message));
            }
            case "forge" -> {
                var types = data.node("type").childrenList().stream().map(node -> node.getString("")).toList();
                if (!(gameStorage instanceof GameStorage storage) ||
                        !storage.buyLegacyForge(team, game.getItemSpawners(), types,
                                data.node("add-levels").getDouble(0.2), data.node("max-level").getDouble())) {
                    messageOnFail.set(MessageKeys.GREATEST_SPAWNER);
                    return Map.entry(false, false);
                }
            }
            default -> { return Map.entry(false, false); }
        }
        return Map.entry(true, false);
    }

    private static void announceTrap(Team team, Component title) {
        var config = SBAConfig.getInstance();
        BedWars.players(team).forEach(member -> {
            var player = Players.wrapPlayer(member);
            if (config.trapTitleEnabled()) SBAUtil.sendTitle(player, title, Component.empty(), 20, 40, 20);
            if (config.trapMessageEnabled()) player.sendMessage(title);
        });
    }

    @Override
    public @NotNull InventorySetBuilder getInventorySetBuilder() {
        return SimpleInventoriesCore
                .builder()
                .categoryOptions(localOptionsBuilder -> localOptionsBuilder
                        .backItem(
                                SBAConfig.getInstance().readDefinedItem(
                                        SBAConfig.getInstance().node("shop", "shopback"), "BARRIER"),
                                itemBuilder -> itemBuilder.name(
                                        LanguageService.getInstance().get(MessageKeys.SHOP_PAGE_BACK).toComponent()))
                        .pageBackItem(
                                SBAConfig.getInstance().readDefinedItem(
                                        SBAConfig.getInstance().node("shop", "pageback"), "ARROW"),
                                itemBuilder -> itemBuilder.name(
                                        LanguageService.getInstance().get(MessageKeys.SHOP_PAGE_BACK).toComponent()))
                        .pageForwardItem(
                                SBAConfig.getInstance().readDefinedItem(
                                        SBAConfig.getInstance().node("shop", "pageforward"), "BARRIER"),
                                itemBuilder -> itemBuilder.name(
                                        LanguageService.getInstance().get(MessageKeys.SHOP_PAGE_FORWARD).toComponent()))
                        .cosmeticItem(SBAConfig.getInstance().readDefinedItem(
                                SBAConfig.getInstance().node("shop", "shopcosmetic"),
                                "AIR"))
                        .rows(SBAConfig.getInstance().node("shop", "rows").getInt(6))
                        .renderActualRows(
                                SBAConfig.getInstance().node("shop", "render-actual-rows").getInt(6))
                        .renderOffset(SBAConfig.getInstance().node("shop", "render-offset").getInt(0))
                        .renderHeaderStart(
                                SBAConfig.getInstance().node("shop", "render-header-start").getInt(9))
                        .renderFooterStart(
                                SBAConfig.getInstance().node("shop", "render-footer-start").getInt(600))
                        .itemsOnRow(SBAConfig.getInstance().node("shop", "items-on-row").getInt(9))
                        .showPageNumber(SBAConfig.getInstance().node("shop", "show-page-numbers")
                                .getBoolean(false))
                        .inventoryType(SBAConfig.getInstance().node("shop", "inventory-type")
                                .getString("CHEST"))
                        .prefix(LanguageService.getInstance().get(MessageKeys.SHOP_NAME).toComponent()))
                .allowAccessToConsole(
                        SBA.bedWarsConfig().getBoolean("shop.allow-execution-of-console-commands", true))

                // old shop format compatibility (SIv1, SBW 0.2.x)
                .variableToProperty("upgrade", "upgrade")
                .variableToProperty("generate-lore", "generateLore")
                .variableToProperty("generated-lore-text", "generatedLoreText")
                .variableToProperty("currency-changer", "currencyChanger")
                .variableToProperty("disable-shift-buying", "disableShiftBuying");
    }

    @Override
    public void onBedWarsOpenShop(OpenShopEvent event) {
        if (event.getResult() != OpenShopEvent.Result.ALLOW || !(event.getGameStore() instanceof GameStore store)) return;
        if (event.getPlayer().isSpectator() || event.getGame().getTeamOfPlayer(event.getPlayer()) == null) return;
        event.setResult(OpenShopEvent.Result.DISALLOW_THIRD_PARTY_SHOP);
        openForPlayer(SBA.getInstance().getPlayerWrapper(event.getPlayer().as(Player.class)), store);
    }
}
