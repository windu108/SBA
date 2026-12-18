package io.github.pronze.sba.inventories;

import org.screamingsandals.bedwars.api.events.OpenShopEvent;
import io.github.pronze.sba.bedwars.BedWarsRuntime;
import io.github.pronze.sba.bedwars.BedWars;
import io.github.pronze.sba.MessageKeys;
import io.github.pronze.sba.SBA;
import io.github.pronze.sba.config.QuickBuyConfig;
import io.github.pronze.sba.config.SBAConfig;
import io.github.pronze.sba.game.IStoreInventory;
import io.github.pronze.sba.game.StoreType;
import io.github.pronze.sba.lib.lang.LanguageService;
import io.github.pronze.sba.utils.Logger;
import io.github.pronze.sba.utils.ShopUtil;
import io.github.pronze.sba.wrapper.SBAPlayerWrapper;
import lombok.RequiredArgsConstructor;
import net.md_5.bungee.api.ChatColor;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.screamingsandals.bedwars.api.game.ItemSpawnerType;
import org.screamingsandals.bedwars.api.game.GameStore;
import io.github.pronze.sba.bedwars.Sounds;
import org.screamingsandals.lib.item.builder.ItemStackFactory;
import org.screamingsandals.lib.player.Players;
import org.screamingsandals.lib.spectator.Component;
import org.screamingsandals.lib.utils.ConfigurateUtils;
import org.screamingsandals.lib.utils.annotations.methods.OnPostEnable;
import org.screamingsandals.simpleinventories.SimpleInventoriesCore;
import org.screamingsandals.simpleinventories.builder.InventorySetBuilder;
import org.screamingsandals.simpleinventories.events.ItemRenderEvent;
import org.screamingsandals.simpleinventories.events.OnTradeEvent;
import org.screamingsandals.simpleinventories.events.PreClickEvent;
import org.screamingsandals.simpleinventories.inventory.GenericItemInfo;
import org.screamingsandals.simpleinventories.inventory.Include;
import org.screamingsandals.simpleinventories.inventory.InventorySet;
import org.screamingsandals.simpleinventories.inventory.PlayerItemInfo;
import org.screamingsandals.simpleinventories.inventory.Price;
import org.screamingsandals.simpleinventories.inventory.SubInventory;
import org.screamingsandals.simpleinventories.loaders.ConfigurateLoader;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

@RequiredArgsConstructor
public abstract class AbstractStoreInventory implements IStoreInventory, Listener {
    private final Map<String, InventorySet> shopMap = new HashMap<>();
    @NotNull
    private final String shopPaths;

    @OnPostEnable
    public void onPostEnable() {
        if (SBA.isBroken())
            return;
        if (shopPaths.length() > 0)
            Arrays.stream(shopPaths.split(","))
                    .forEach(path -> {
                        SBAConfig.getInstance().saveShop(path, false);
                    });

        SBA.getInstance().registerListener(this);
        OpenShopEvent.handle(SBA.getPluginInstance(), this::onBedWarsOpenShop);
        reloadShopCache();
    }

    protected abstract void onBedWarsOpenShop(OpenShopEvent event);

    public Optional<InventorySet> getInventory(String key) {
        return Optional.ofNullable(shopMap.get(key));
    }

    public InventorySet iterate(@NotNull GameStore store) {
        return getOrLoad(ShopUtil.resolveShopFile(SBAConfig.getInstance().shopFolder, store));
    }

    private InventorySet getOrLoad(File file) {
        var key = file.getName().equals("shop.yml") ? "default" : file.getAbsolutePath();
        try {
            if (!shopMap.containsKey(key)) loadNewShop(key, file, true);
            return shopMap.get(key);
        } catch (RuntimeException ex) {
            Logger.error("Could not load SBA shop {}: {}", file, ex);
            return null;
        }
    }

    @Override
    public void openForPlayer(@NotNull SBAPlayerWrapper player, @NotNull GameStore store) {
        var shop = iterate(store);
        if (shop == null) {
            player.sendMessage("[SBA] Could not load this shop. Check the server log.");
            return;
        }
        player.openInventory(shop);
    }

    @Override
    public void loadNewShop(@NotNull String name, @Nullable File file, boolean useParent) {
        var shop = file == null ? ShopUtil.normalizeShopFile("shop.yml") : file.getAbsoluteFile();
        var source = shop.toString();
        InventorySet inventory;
        try {
            inventory = newShop();
            var main = inventory.getMainSubInventory();
            main.getWaitingQueue().add(Include.of(shop));
            main.process();
            requireItems(main);
        } catch (RuntimeException ex) {
            if (!useParent) throw ex;
            var resource = "/shops/" + ShopUtil.defaultShopFile(StoreType.of(shop.getName()));
            source = "bundled " + resource;
            Logger.warn("Could not load {}. Using {}. {}", shop, source, ex.getMessage());
            inventory = loadBundledShop(resource);
        }
        // Use the same price for display and payment even when an older team shop was customized.
        if (StoreType.of(shop.getName()) == StoreType.UPGRADES) {
            iterateShop(inventory, null, (price, item) -> {
                if (item.getProperties().stream().anyMatch(TeamUpgrade::handles)) {
                    price.setCurrency("emerald");
                }
            });
        }
        // SimpleInventories can silently ignore a string prefix when no component serializer is installed.
        if (inventory.getIds().containsKey("sba-team-forge")) {
            inventory.getMainSubInventory().getLocalOptions().setPrefix(Component.fromLegacy("§8§lTeam Upgrades"));
        }
        shopMap.put(name, inventory);
        Logger.info("Loaded SBA shop {} ({} entries)", source, inventory.getMainSubInventory().getContents().size());
    }

    private InventorySet loadBundledShop(String resource) {
        var inventory = newShop();
        var main = inventory.getMainSubInventory();
        try {
            var yaml = Objects.requireNonNull(SBAConfig.bundledShop(resource), resource);
            var root = YamlConfigurationLoader.builder()
                    .source(() -> new BufferedReader(new StringReader(yaml))).build().load();
            if (root.hasChild("options")) main.getLocalOptions().fromNode(root.node("options"));
            ConfigurateLoader.loadConfigurationNodeInto(main, root.node("data"));
            main.process();
            requireItems(main);
            return inventory;
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read bundled shop " + resource, e);
        }
    }

    private static void requireItems(SubInventory main) {
        // Include can succeed with zero entries when its file or data section is missing.
        if (main.getContents().stream().noneMatch(item -> item.isWritten() && item.isVisible()
                && item.getItem() != null && !item.getItem().getMaterial().isAir())) {
            throw new IllegalStateException("No displayable items in the shop's data section");
        }
    }

    private InventorySet newShop() {
        return getInventorySetBuilder()
                .genericShop(true)
                .genericShopPriceTypeRequired(true)
                .animationsEnabled(true)
                .preClick(this::onPreAction)
                .buy(this::onShopTransaction)
                .render(this::onGeneratingItem)
                .getInventorySet();
    }

    private void onShopTransaction(OnTradeEvent event) {
        if (event.isCancelled()) {
            return;
        }
        handlePrePurchase(event);
    }

    private void onPreAction(PreClickEvent event) {
        if (event.isCancelled()) {
            return;
        }

        var player = event.getPlayer().as(Player.class);
        if (!BedWars.isPlayerInGame(player)) {
            event.setCancelled(true);
            return;
        }

        if (BedWars.player(player).isSpectator()) {
            event.setCancelled(true);
        }
    }

    private Map<UUID, String> userInQuickBuy = new HashMap<>();

    public void handlePrePurchase(OnTradeEvent event) {
        var player = event.getPlayer().as(Player.class);
        var game = BedWars.gameOf(player);
        if (game == null) return;
        var storage = SBA.getInstance().getGameStorage(game).orElse(null);
        if (storage == null) return;
        var profile = BedWars.player(player);
        var team = game.getTeamOfPlayer(profile);
        if (team == null || profile.isSpectator()) return;

        var clickType = event.getClickType();
        var itemInfo = event.getItem();
        var newItem = event.getStack().as(ItemStack.class);
        var price = event.getPrices().get(0);

        var isQuickBuy = itemInfo.getProperties().stream()
                .anyMatch(prop -> prop.hasName() && prop.getPropertyName().equals("quickbuy"));
        if (isQuickBuy && clickType.isRightClick()) {
            event.setCancelled(true);
            Logger.trace("Entering quickbuy edit mode");
            var quickBuyId = itemInfo.getProperties().stream()
                    .filter(prop -> prop.hasName() && prop.getPropertyName().equals("quickbuy")).findAny()
                    .map(x -> x.getPropertyData().childrenMap().get("id").getString()).orElse("");
            userInQuickBuy.put(player.getUniqueId(), quickBuyId);
            return;
        }
        if (!isQuickBuy && userInQuickBuy.containsKey(player.getUniqueId())) {
            Logger.trace("Setting up quick item as{} {}", price, newItem.getType());
            var quickBuyId = userInQuickBuy.get(player.getUniqueId());
            QuickBuyConfig.getInstance().of(player).set(quickBuyId,
                    itemInfo.getOriginal().getItem().as(ItemStack.class).getType(),
                    price).save();
            event.setCancelled(true);
            Logger.trace("Exiting quickbuy edit mode");
            userInQuickBuy.remove(player.getUniqueId());
            return;
        }
        if (isQuickBuy && !clickType.isRightClick()) {
            var quickBuyId = itemInfo.getProperties().stream()
                    .filter(prop -> prop.hasName() && prop.getPropertyName().equals("quickbuy")).findAny()
                    .map(x -> x.getPropertyData().childrenMap().get("id").getString()).orElse("");

            var quickBuyItem = QuickBuyConfig.getInstance().of(player).of(quickBuyId);
            if (quickBuyItem == null) {
                event.setCancelled(true);
                return;
            }
            var quickBuyPrice = Price.of(quickBuyItem.amount(), quickBuyItem.resource());
            var match = findInfo(quickBuyItem.material(), quickBuyPrice);
            if (match == null) {
                event.setCancelled(true);
                return;
            }
            itemInfo = new PlayerItemInfo(event.getPlayer(), match.item());
            newItem = itemInfo.getOriginal().getItem().clone().as(ItemStack.class);
            price = match.price();
        }

        ItemSpawnerType type = BedWars.getSpawnerType(game, price.getCurrency());
        if (type == null) {
            Logger.warn("Unknown BedWars currency {}", price.getCurrency());
            return;
        }

        var amount = newItem.getAmount();
        var priceAmount = price.getAmount();
        int inInventory = 0;
        var upgrade = TeamUpgrade.offer(itemInfo.getProperties(), storage, team, priceAmount);
        if (upgrade != null) {
            if (!upgrade.available()) {
                if (!SBAConfig.getInstance().node("shop", "removePurchaseMessages").getBoolean()) {
                    LanguageService.getInstance().get(upgrade.maxMessage()).send(event.getPlayer());
                }
                return;
            }
            priceAmount = upgrade.price();
        }

        var currencyChanger = itemInfo.getFirstPropertyByName("currencyChanger");
        if (currencyChanger.isPresent()) {
            var changeItemToName = currencyChanger.get().getPropertyData().getString();
            if (changeItemToName == null) {
                return;
            }
            String[] split = changeItemToName.trim().split(" ", 2);
            if (split.length == 2) {
                try {
                    amount = Integer.parseInt(split[0]);
                    changeItemToName = split[1].trim();
                    if (changeItemToName.startsWith("of ")) {
                        changeItemToName = changeItemToName.substring(3).trim();
                    }
                } catch (NumberFormatException ignored) {
                }
            }
            ItemSpawnerType changeItemType = BedWars.getSpawnerType(game, changeItemToName);
            if (changeItemType == null) {
                return;
            }

            newItem = changeItemType.getItem(amount).as(ItemStack.class);
        }

        var originalMaxStackSize = newItem.getType().getMaxStackSize();
        if (!event.isHasAnyExecutions()
                && clickType.isShiftClick()
                && itemInfo.getProperties().stream().noneMatch(TeamUpgrade::handles)
                && originalMaxStackSize > 1
                && !itemInfo.getFirstPropertyByName("disableShiftBuying")
                        .map(v -> v.getPropertyData().getBoolean(false)).orElse(false)) {
            double priceOfOne = (double) priceAmount / amount;
            double maxStackSize;
            int finalStackSize;

            for (ItemStack itemStack : player.getInventory().getContents()) {
                if (itemStack != null && itemStack.isSimilar(type.getItem().as(ItemStack.class))) {
                    inInventory = inInventory + itemStack.getAmount();
                }
            }
            if (SBA.bedWarsConfig().getBoolean("sell-max-64-per-click-in-shop")) {
                maxStackSize = Math.min(inInventory / priceOfOne, originalMaxStackSize);
            } else {
                maxStackSize = inInventory / priceOfOne;
            }

            finalStackSize = (int) maxStackSize;
            if (finalStackSize > amount) {
                priceAmount = (int) (priceOfOne * finalStackSize);
                newItem.setAmount(finalStackSize);
                amount = finalStackSize;
                newItem.setAmount(amount);
            }
        }

        var materialItem = Objects.requireNonNull(ItemStackFactory.build(type.getItem(priceAmount).as(ItemStack.class)));

        // purchase failed, player does not have enough resources to purchase
        if (!event.hasPlayerInInventory(materialItem)) {
            if (!SBAConfig.getInstance().node("shop", "removePurchaseMessages").getBoolean()) {
                LanguageService
                        .getInstance()
                        .get(MessageKeys.CANNOT_BUY)
                        .replace("%material%", type.getName())
                        .send(event.getPlayer());
            }
            return;
        }

        final boolean shouldSellStack;
        final boolean shouldBuyStack;
        AtomicReference<String[]> messageOnFail = new AtomicReference<>(MessageKeys.CANNOT_BUY);

        if (event.isHasAnyExecutions()) {
            event.setRunExecutions(true); // SIv2 will handle that when this is set to true
            shouldSellStack = true;
            shouldBuyStack = false;
        } else {
            for (var property : itemInfo.getProperties()) {
                if (property.hasName() && !TeamUpgrade.handles(property)) {
                    var converted = ConfigurateUtils.raw(property.getPropertyData());
                    if (!(converted instanceof Map)) {
                        converted = ShopUtil.nullValuesAllowingMap("value", converted);
                    }
                    // noinspection unchecked
                    var propertyData = (Map<String, Object>) converted;

                    // temporary fix
                    propertyData.putIfAbsent("name", property.getPropertyName());

                    newItem = BedWarsRuntime.applyProperty(game, player, newItem,
                            property.getPropertyName(), propertyData, true);
                }
            }

            AtomicReference<ItemStack> newItemRef = new AtomicReference<ItemStack>(newItem);
            final var result = handlePurchase(player, newItemRef, itemInfo, upgrade, messageOnFail);

            newItem = newItemRef.get();
            shouldSellStack = result.getKey();
            shouldBuyStack = result.getValue();
        }

        // purchase failed, player does not have enough resources to purchase
        if (!shouldBuyStack && !shouldSellStack) {
            if (!SBAConfig.getInstance().node("shop", "removePurchaseMessages").getBoolean()) {
                if (messageOnFail.get() != null)
                    LanguageService
                            .getInstance()
                            .get(messageOnFail.get())
                            .replace("%thing%", ShopUtil.getNameOrCustomNameOfItem(event.getStack()))
                            .replace("%material%", type.getName())
                            .send(event.getPlayer());
            }
            return;
        }

        if (shouldBuyStack) {
            attemptLoreRemoval(newItem);
            buyStack(newItem, player);
        }

        if (shouldSellStack) {
            event.sellStack(materialItem);
            if (upgrade != null || TeamShopMenu.usesLayout(itemInfo)) {
                // SimpleInventories refreshes the buyer after the click. Refresh teammates viewing the same menu.
                var menu = itemInfo.getParent();
                for (var member : BedWars.players(team)) {
                    if (member.equals(player)) continue;
                    SimpleInventoriesCore.getInventoryRenderer(Players.wrapPlayer(member))
                            .filter(renderer -> renderer.getSubInventory() == menu)
                            .ifPresent(renderer -> renderer.render());
                }
            }

            if (!SBAConfig.getInstance().node("shop", "removePurchaseMessages").getBoolean()) {
                LanguageService
                        .getInstance()
                        .get(MessageKeys.SHOP_PURCHASE_SUCCESS)
                        .replace("%item%",
                                ShopUtil.getNameOrCustomNameOfItem(upgrade != null ? itemInfo.getStack()
                                        : Objects.requireNonNull(ItemStackFactory.build(newItem))))
                        .replace("%material%", type.getName())
                        .send(event.getPlayer());
            }
            Sounds.playSound(player, player.getLocation(),
                    SBA.bedWarsConfig().getString("sounds.item_buy.sound"), org.bukkit.Sound.ENTITY_ITEM_PICKUP,
                    (float) SBA.bedWarsConfig().getDouble("sounds.item_buy.volume"),
                    (float) SBA.bedWarsConfig().getDouble("sounds.item_buy.pitch"));
        }
    }

    private void attemptLoreRemoval(ItemStack newItem) {
        if (newItem.getItemMeta() != null) {
            ItemMeta meta = newItem.getItemMeta();
            if (!meta.hasLore()) {
                meta.setLore(null);
            }
            if (meta.hasLore() && meta.getLore().size() == 0) {
                meta.setLore(null);
            }
            if (meta.hasLore() && meta.getLore().size() == 1 && meta.getLore().get(0).trim().length() == 0) {
                meta.setLore(null);
            }
            if (meta.hasLore() && meta.getLore().size() == 1
                    && ChatColor.stripColor(meta.getLore().get(0)).trim().length() == 0) {
                meta.setLore(null);
            }
            if (meta.hasLore() && meta.getLore().size() > 0) {
                meta.getLore().forEach(loreLine -> {
                    Logger.trace("ITEM LORE {}", loreLine);
                });
            }
            newItem.setItemMeta(meta);
        }
    }

    private void buyStack(ItemStack newItem, Player player) {
        final HashMap<Integer, ItemStack> noFit = player.getInventory().addItem(newItem);
        if (!noFit.isEmpty()) {
            noFit.forEach((i, stack) -> player.getLocation().getWorld().dropItem(player.getLocation(), stack));
        }
    }

    private void iterateShops(Consumer<SubInventory> consumer,
            BiConsumer<Price, GenericItemInfo> itemConsumer) {
        shopMap.forEach((key, value) -> {
            iterateShop(value, consumer, itemConsumer);
        });
    }

    private void iterateShop(@NotNull InventorySet is, @Nullable Consumer<SubInventory> consumer,
            @Nullable BiConsumer<Price, GenericItemInfo> itemConsumer) {
        iterateShop(is.getMainSubInventory(), consumer, itemConsumer, new ArrayList<>());
    }

    private void iterateShop(@NotNull SubInventory inv, @Nullable Consumer<SubInventory> consumer,
            @Nullable BiConsumer<Price, GenericItemInfo> itemConsumer, @NotNull List<SubInventory> visited) {
        if (visited.contains(inv)) {
            return; // prevent infinite loop
        }
        visited.add(inv);

        if (consumer != null) {
            consumer.accept(inv);
        }

        for (var item : inv.getContents()) {
            for (var price : item.getPrices()) {
                if (itemConsumer != null) {
                    itemConsumer.accept(price, item);
                }
            }
            var childInventory = item.getChildInventory();
            if (childInventory != null) {
                iterateShop(childInventory, consumer, itemConsumer, visited);
            }
        }
    }

    private record QuickBuyMatch(GenericItemInfo item, Price price) {}

    private QuickBuyMatch findInfo(Material m, Price p) {
        AtomicReference<QuickBuyMatch> ref = new AtomicReference<>();
        iterateShops(null, (pr, gii) -> {
            if (pr.getAmount() == p.getAmount() && pr.getCurrency().equals(p.getCurrency())) {
                if (gii.getItem().as(ItemStack.class).getType() == m) {
                    var clone = gii.clone();
                    clone.setItem(clone.getItem().clone());
                    ref.set(new QuickBuyMatch(clone, pr));
                }
            }
        });
        // Prefer exact matches in custom shops, then follow the old default slot to copper.
        if (ref.get() == null && m == Material.CHAINMAIL_BOOTS) {
            var copper = Material.getMaterial("COPPER_BOOTS");
            if (copper != null) return findInfo(copper, p);
        }
        // Existing Quick Buy records contain the currency from when the player saved the slot.
        if (ref.get() == null && "emerald".equalsIgnoreCase(p.getCurrency())) {
            return findInfo(m, Price.of(p.getAmount(), "diamond"));
        }
        return ref.get();
    }

    private void onGeneratingItem(ItemRenderEvent event) {
        onPreGenerateItem(event);
        try {
            var itemInfo = event.getItem();

            var isQuickBuy = itemInfo.getProperties().stream()
                    .anyMatch(prop -> prop.hasName() && prop.getPropertyName().equals("quickbuy"));

            if (isQuickBuy) {
                var quickBuyId = itemInfo.getProperties().stream()
                        .filter(prop -> prop.hasName() && prop.getPropertyName().equals("quickbuy")).findAny()
                        .map(x -> x.getPropertyData().childrenMap().get("id").getString()).orElse("");

                var quickBuyItem = QuickBuyConfig.getInstance().of(event.getPlayer().as(Player.class)).of(quickBuyId);

                if (quickBuyItem != null) {
                    var quickBuyPrice = Price.of(quickBuyItem.amount(), quickBuyItem.resource());
                    var match = findInfo(quickBuyItem.material(), quickBuyPrice);
                    if (match != null) {
                        itemInfo = new PlayerItemInfo(event.getPlayer(), match.item());

                        event.setStack(itemInfo.getStack());
                        return;
                    }
                }
            }
            var item = itemInfo.getStack();
            var player = event.getPlayer().as(Player.class);
            var game = BedWars.gameOf(player);

            if (itemInfo.getStack().getMaterial().is(Material.POTION)) {
                var itemB = item.as(ItemStack.class);
                Logger.trace("{}", itemB);
            }
            var prices = itemInfo.getOriginal().getPrices();
            if (!prices.isEmpty()) {
                var priceObject = prices.get(0);
                var price = priceObject.getAmount();
                var type = BedWars.getSpawnerType(game, priceObject.getCurrency());
                if (type == null) {
                    return;
                }
                event.setStack(item = ShopUtil.setLore(item, itemInfo, String.valueOf(price), type, player));
            }
            event.setStack(item);

            itemInfo.getProperties().forEach(property -> {
                if (property.hasName() && !TeamUpgrade.handles(property)) {
                    var converted = ConfigurateUtils.raw(property.getPropertyData());
                    if (!(converted instanceof Map)) {
                        converted = ShopUtil.nullValuesAllowingMap("value", converted);
                    }

                    // noinspection unchecked
                    var propertyData = (Map<String, Object>) converted;

                    // temporary fix
                    propertyData.putIfAbsent("name", property.getPropertyName());

                    var displayed = BedWarsRuntime.applyProperty(game, player, event.getStack().as(ItemStack.class),
                            property.getPropertyName(), propertyData, false);
                    event.setStack(Objects.requireNonNullElse(ItemStackFactory.build(displayed), event.getStack()));
                }
            });

            onPostGenerateItem(event);
        } catch (Throwable t) {
            Logger.trace("{}", t.getMessage());
        }
    }

    public abstract void onPostGenerateItem(ItemRenderEvent event);

    public abstract void onPreGenerateItem(ItemRenderEvent event);

    public abstract Map.Entry<Boolean, Boolean> handlePurchase(Player player, AtomicReference<ItemStack> newItem,
            PlayerItemInfo itemInfo, TeamUpgrade upgrade, AtomicReference<String[]> messageOnFail);

    @NotNull
    public abstract InventorySetBuilder getInventorySetBuilder();

    public void reloadShopCache() {
        shopMap.clear();
        getOrLoad(ShopUtil.normalizeShopFile("shop.yml"));
        getOrLoad(ShopUtil.normalizeShopFile("upgradeShop.yml"));
    }
}
