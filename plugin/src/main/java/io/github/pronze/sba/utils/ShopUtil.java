package io.github.pronze.sba.utils;

import io.github.pronze.sba.bedwars.BedWars;
import io.github.pronze.sba.MessageKeys;
import io.github.pronze.sba.SBA;
import io.github.pronze.sba.config.SBAConfig;
import io.github.pronze.sba.data.DegradableItem;
import io.github.pronze.sba.game.ArenaManager;
import io.github.pronze.sba.game.GameStorage;
import io.github.pronze.sba.game.IGameStorage;
import io.github.pronze.sba.game.PermanentArmor;
import io.github.pronze.sba.game.StoreType;
import io.github.pronze.sba.inventories.TeamUpgrade;
import io.github.pronze.sba.inventories.TeamShopMenu;
import io.github.pronze.sba.lang.Message;
import io.github.pronze.sba.lib.lang.LanguageService;
import io.github.pronze.sba.service.PlayerWrapperService;
import io.github.pronze.sba.wrapper.SBAPlayerWrapper;

import org.screamingsandals.lib.player.Players;
import org.screamingsandals.lib.spectator.Component;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.jetbrains.annotations.NotNull;
import org.screamingsandals.bedwars.api.BedwarsAPI;
import org.screamingsandals.bedwars.api.Team;
import org.screamingsandals.bedwars.api.TeamColor;
import org.screamingsandals.bedwars.api.game.GameStore;
import org.screamingsandals.bedwars.api.game.LocalGame;
import org.screamingsandals.bedwars.api.game.ItemSpawnerType;
import org.screamingsandals.bedwars.api.utils.ColorChanger;
import org.screamingsandals.simpleinventories.builder.LocalOptionsBuilder;
import org.screamingsandals.simpleinventories.events.ItemRenderEvent;
import org.screamingsandals.simpleinventories.inventory.PlayerItemInfo;
import org.spongepowered.configurate.ConfigurationNode;

import java.io.File;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public class ShopUtil {

    public static final List<String> romanNumerals = List.of("NONE", "I", "II", "III", "IV", "V", "VI", "VII", "VIII",
            "IX", "X");
    public static final List<String> orderOfArmor = List.of("GOLDEN,GOLD", "COPPER,CHAINMAIL", "IRON", "DIAMOND", "NETHERITE");
    public static final List<String> orderOfTools = List.of("WOODEN,WOOD", "STONE", "GOLDEN,GOLD", "IRON", "DIAMOND");

    @NotNull
    public static Integer getLevelFromMaterialName(@NotNull String name, final List<String> list) {
        name = name.substring(0, name.contains("_") ? name.lastIndexOf("_") : name.length());
        return Math.max(0, tierIndex(name, list));
    }

    private static int tierIndex(String name, List<String> tiers) {
        for (int i = 0; i < tiers.size(); i++) {
            for (String alias : tiers.get(i).split(",")) {
                if (alias.equalsIgnoreCase(name)) return i;
            }
        }
        return -1;
    }

    public static boolean isArmorTier(String name) {
        return "LEATHER".equals(name) || tierIndex(name, orderOfArmor) >= 0;
    }

    @NotNull
    public static String getMaterialFromLevel(int level, DegradableItem itemType) {
        final var list = itemType == DegradableItem.ARMOR ? orderOfArmor : orderOfTools;
        var obj = list.get(level);
        if (obj == null) {
            obj = list.get(0);
        }

        final var toTest = itemType == DegradableItem.ARMOR ? "_BOOTS" : "_AXE";
        var toParse = obj.split(",");
        for (String matName : toParse) {
            try {
                Material.valueOf(matName + toTest);
                return matName;
            } catch (IllegalArgumentException ignored) {
            }
        }

        return list.get(0);
    }

    @NotNull
    public static String getMaterialFromArmorOrTools(@NotNull String material) {
        int separator = material.indexOf('_');
        return (separator < 0 ? material : material.substring(0, separator)).toUpperCase(Locale.ROOT);
    }

    @NotNull
    public static String getMaterialFromArmorOrTools(@NotNull Material material) {
        return getMaterialFromArmorOrTools(material.name());
    }

    static int armorLevel(Material material) {
        // Paper may represent an empty slot with an AIR stack instead of null.
        if (material == null || material.isAir() || !material.name().endsWith("_BOOTS")) return -1;
        return getLevelFromMaterialName(getMaterialFromArmorOrTools(material), orderOfArmor);
    }

    public static boolean buyArmor(Player player, Material icon, IGameStorage gameStorage, LocalGame game) {
        if (!(gameStorage instanceof GameStorage storage)) return false;
        var config = SBAConfig.getInstance();
        var upgrade = PermanentArmor.from(icon, config.upgrades());
        if (upgrade == null) return false;

        var inventory = player.getInventory();
        var boots = inventory.getBoots();
        int current = armorLevel(boots == null ? null : boots.getType());
        var purchased = storage.getPurchasedArmor(player.getUniqueId());
        if (purchased != null) {
            current = Math.max(current, getLevelFromMaterialName(purchased.tier(), orderOfArmor));
        }
        int next = getLevelFromMaterialName(upgrade.tier(), orderOfArmor);
        if (current > next && !config.getBoolean("can-downgrade-item", false)) {
            LanguageService.getInstance().get(MessageKeys.CANNOT_DOWNGRADE_ITEM)
                    .replace("%item%", "armor").send(Players.wrapPlayer(player));
            return false;
        }
        if (current == next) {
            LanguageService.getInstance().get(MessageKeys.ALREADY_PURCHASED)
                    .replace("%thing%", "armor").send(Players.wrapPlayer(player));
            return false;
        }

        upgrade.equip(inventory);
        storage.setPurchasedArmor(player.getUniqueId(), upgrade);
        applyTeamUpgrades(player, game);
        return true;
    }

    public static ItemStack applyTeamEnchants(Player player, ItemStack item) {
        var game = BedWars.gameOf(player);
        var team = game.getTeamOfPlayer(BedWars.player(player));
        var storage = SBA.getInstance().getGameStorage(game).orElseThrow();
        applyEnchants(item, equipmentUpgrades(storage, team));
        return item;
    }

    record EquipmentUpgrade(Enchantment enchantment, int level, List<String> materials) {}

    private static List<EquipmentUpgrade> equipmentUpgrades(IGameStorage storage, Team team) {
        var config = SBAConfig.getInstance().upgrades().enchants();
        var upgrades = new ArrayList<EquipmentUpgrade>();
        for (var key : config.keys()) {
            var level = storage.getEnchantLevel(team, key).orElse(0);
            if (level <= 0) continue;
            var enchantment = enchantment(key);
            if (enchantment != null) upgrades.add(new EquipmentUpgrade(enchantment, level, config.of(key)));
        }
        return upgrades;
    }

    static Enchantment enchantment(String key) {
        return switch (key.toLowerCase(Locale.ROOT)) {
            case "sharpness" -> Enchantment.DAMAGE_ALL;
            case "knockback" -> Enchantment.KNOCKBACK;
            case "efficiency" -> Enchantment.DIG_SPEED;
            case "protection" -> Enchantment.PROTECTION_ENVIRONMENTAL;
            default -> Arrays.stream(Enchantment.values())
                    .filter(e -> e.getKey().getKey().equalsIgnoreCase(key) || e.getName().equalsIgnoreCase(key))
                    .findFirst().orElse(null);
        };
    }

    static void applyEnchants(ItemStack item, List<EquipmentUpgrade> upgrades) {
        for (var upgrade : upgrades) {
            if (upgrade.materials().stream().noneMatch(part -> item.getType().name().contains(part.toUpperCase(Locale.ROOT)))) {
                continue;
            }
            if (item.getEnchantmentLevel(upgrade.enchantment()) < upgrade.level()) {
                item.addUnsafeEnchantment(upgrade.enchantment(), upgrade.level());
            }
        }
    }

    static <K, V> List<K> getAllKeysForValue(Map<K, V> mapOfWords, V value) {
        return mapOfWords.entrySet()
                .stream()
                .filter((entry) -> entry.getValue().equals(value))
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
    }

    public static <K, V> K getKey(Map<K, V> map, V value) {
        return map.keySet()
                .stream()
                .filter(key -> value.equals(map.get(key)))
                .findAny()
                .orElse(null);
    }

    public static void giveItemToPlayer(@NotNull List<ItemStack> itemStackList, Player player, TeamColor teamColor) {
        itemStackList.forEach(itemStack -> {
            if (itemStack == null) {
                return;
            }

            ColorChanger colorChanger = BedwarsAPI.getInstance().getColorChanger();

            final String materialName = itemStack.getType().toString();
            final PlayerInventory playerInventory = player.getInventory();

            if (materialName.contains("HELMET")) {
                playerInventory.setHelmet(colorChanger.applyColor(teamColor, org.screamingsandals.bedwars.api.types.server.ItemStackHolder.of(itemStack)).as(ItemStack.class));
            } else if (materialName.contains("CHESTPLATE")) {
                playerInventory.setChestplate(colorChanger.applyColor(teamColor, org.screamingsandals.bedwars.api.types.server.ItemStackHolder.of(itemStack)).as(ItemStack.class));
            } else if (materialName.contains("LEGGINGS")) {
                playerInventory.setLeggings(colorChanger.applyColor(teamColor, org.screamingsandals.bedwars.api.types.server.ItemStackHolder.of(itemStack)).as(ItemStack.class));
            } else if (materialName.contains("BOOTS")) {
                playerInventory.setBoots(colorChanger.applyColor(teamColor, org.screamingsandals.bedwars.api.types.server.ItemStackHolder.of(itemStack)).as(ItemStack.class));
            } else if (materialName.contains("PICKAXE")) {
                playerInventory.setItem(7, itemStack);
            } else if (materialName.contains("AXE")) {
                playerInventory.setItem(8, itemStack);
            } else if (materialName.contains("SWORD")) {
                playerInventory.setItem(0, itemStack);
            } else {
                playerInventory.addItem(colorChanger.applyColor(teamColor, org.screamingsandals.bedwars.api.types.server.ItemStackHolder.of(itemStack)).as(ItemStack.class));
            }
        });

    }

    public static ItemStack downgradeItem(ItemStack currentItem, DegradableItem itemType) {
        final var currentItemName = getMaterialFromArmorOrTools(currentItem.getType());
        final int currentItemLevel = getLevelFromMaterialName(currentItemName, orderOfTools);

        if (currentItemLevel == 0) {
            return currentItem;
        }

        final var newItemLevel = currentItemLevel - 1;
        final var newMaterialName = getMaterialFromLevel(newItemLevel, itemType);
        final var newMaterial = Material.valueOf(newMaterialName
                + currentItem.getType().name().substring(currentItem.getType().name().lastIndexOf("_")).toUpperCase());
        final var newStack = new ItemStack(newMaterial);
        newStack.addEnchantments(currentItem.getEnchantments());
        return newStack;
    }

    public static int getIntFromMode(String mode) {
        if (mode == null) {
            return 0;
        }

        return switch (mode.trim().toLowerCase()) {
            case "solo", "solos", "duel", "duels", "triple", "triples" -> 1;
            case "double", "doubles", "duo", "duos" -> 2;
            case "squad", "squads" -> 4;
            default -> 0;
        };
    }

    public static String translateColors(String s) {
        return ChatColor.translateAlternateColorCodes('&', s);
    }

    public static void sendMessage(Player player, List<String> message) {
        message.forEach(st -> player.sendMessage(translateColors(st)));
    }

    public static StoreType storeType(GameStore store) {
        var name = store.getShopFile();
        return StoreType.of(name == null || name.isBlank() ? store.getShopCustomName() : name);
    }

    public static String defaultShopFile(StoreType type) {
        return type == StoreType.UPGRADES ? "upgradeShop.yml" : "shop.yml";
    }

    public static File resolveShopFile(File folder, GameStore store) {
        var name = store.getShopFile();
        if (name != null && !name.isBlank()) {
            var named = normalizeShopFile(folder, name);
            if (named.isFile()) return named;
        }
        return normalizeShopFile(folder, defaultShopFile(storeType(store)));
    }

    public static File normalizeShopFile(String name) {
        return normalizeShopFile(SBAConfig.getInstance().shopFolder, name);
    }

    private static File normalizeShopFile(File folder, String name) {
        // SimpleInventories resolves relative paths against the plugin data folder again.
        var root = folder.toPath().toAbsolutePath().normalize();
        var fileName = new File(name.trim().replace('\\', '/')).getName();
        if (fileName.contains(".")) return root.resolve(fileName).toFile();
        var groovy = root.resolve(fileName + ".groovy").toFile();
        return groovy.isFile() ? groovy : root.resolve(fileName + ".yml").toFile();
    }

    public static Map<?, ?> nullValuesAllowingMap(Object... objects) {
        var map = new HashMap<>();
        Object key = null;
        for (var object : objects) {
            if (key == null) {
                key = Objects.requireNonNull(object);
            } else {
                map.put(key, object);
                key = null;
            }
        }
        return map;
    }

    public static org.screamingsandals.lib.item.ItemStack setLore(org.screamingsandals.lib.item.ItemStack item, PlayerItemInfo itemInfo, String price, ItemSpawnerType type, Player player) {
        if (TeamShopMenu.usesLayout(itemInfo)) return item;
        var enabled = itemInfo.getFirstPropertyByName("generateLore")
                .map(property -> property.getPropertyData().getBoolean())
                .orElseGet(() -> SBA.bedWarsConfig().getBoolean("lore.generate-automatically", true));

        if (enabled) {
            final var originalList = item.getLore();

            final var game = BedWars.gameOf(player);
            var storage = ArenaManager.getInstance().getGameStorage(game.getName()).orElseThrow();
            var upgrade = TeamUpgrade.offer(itemInfo.getProperties(), storage,
                    game.getTeamOfPlayer(BedWars.player(player)), Integer.parseInt(price));
            if (upgrade != null) {
                if (!upgrade.available()) {
                    return item; // The final render keeps the last title and replaces the lore.
                }
                price = String.valueOf(upgrade.price());
            }

            String finalPrice = price;
            final var newList = itemInfo.getFirstPropertyByName("generatedLoreText")
                    .map(property -> property.getPropertyData().childrenList().stream()
                            .map(ConfigurationNode::getString))
                    .orElseGet(() -> SBA.bedWarsConfig().getStringList("lore.text").stream())
                    .map(s -> s
                            .replaceAll("%price%", finalPrice)
                            .replaceAll("%resource%", type.getName())
                            .replaceAll("%amount%", Integer.toString(itemInfo.getStack().getAmount())))
                    .map(s -> ChatColor.translateAlternateColorCodes('&', s))
                    .map(Component::fromLegacy)
                    .collect(Collectors.toCollection((Supplier<ArrayList<Component>>) ArrayList::new));
            if (upgrade != null && newList.isEmpty()) {
                newList.add(Component.fromLegacy("§b" + finalPrice + " " + type.getName()));
            }
            newList.addAll(originalList);

            return item.withItemLore(newList);
        }
        return item;
    }

    public static Component getNameOrCustomNameOfItem(org.screamingsandals.lib.item.ItemStack item) {
        try {
            if (item.getDisplayName() != null) {
                return (item.getDisplayName());
            }
            /*
             * if (item.getLocalizedName() != null) {
             * return AdventureHelper.toLegacy(item.getLocalizedName());
             * }
             */
        } catch (Throwable ignored) {
        }

        var normalItemName = item.getMaterial().platformName().replace("_", " ").toLowerCase();
        var sArray = normalItemName.split(" ");
        var stringBuilder = new StringBuilder();

        for (var s : sArray) {
            stringBuilder.append(Character.toUpperCase(s.charAt(0))).append(s.substring(1)).append(" ");
        }
        return Message.of(List.of(stringBuilder.toString().trim())).toComponent();
    }

    public static org.screamingsandals.lib.item.ItemStack applyTeamUpgradeEnchantsToItem(
            org.screamingsandals.lib.item.ItemStack item, ItemRenderEvent event) {
        var prices = event.getInfo().getOriginal().getPrices();
        if (prices.isEmpty()) return item;
        var player = event.getPlayer().as(Player.class);
        var game = BedWars.gameOf(player);
        if (game == null) return item;
        var team = game.getTeamOfPlayer(BedWars.player(player));
        var storage = SBA.getInstance().getGameStorage(game);
        if (team == null || storage.isEmpty()) return item;

        var offer = TeamUpgrade.offer(event.getOriginalInfo().getProperties(), storage.get(), team, prices.get(0).getAmount());
        var lore = new ArrayList<>(item.getLore());
        if (offer != null) {
            if (offer.forge() != null) {
                item = item.withDisplayName(Component.fromLegacy("§b" + offer.forge().title()));
                if (!offer.forge().description().isBlank()) {
                    lore.add(Component.fromLegacy("§7" + offer.forge().description()));
                }
            } else if (offer.level() > 0) {
                var name = item.getDisplayName();
                if (name != null && offer.level() < romanNumerals.size()) {
                    var original = name.toLegacy();
                    var title = original.replaceFirst(" [IVX]+$", " " + romanNumerals.get(offer.level()));
                    if (!title.equals(original)) item = item.withDisplayName(Component.fromLegacy(title));
                }
                var enchantment = enchantment(offer.name());
                if (enchantment != null) {
                    item = item.withEnchantment(org.screamingsandals.lib.item.meta.Enchantment.of(enchantment).withLevel(offer.level()));
                }
            }
        }
        if (TeamShopMenu.usesLayout(event.getInfo())) {
            return TeamShopMenu.render(item, lore, event.getInfo(), storage.get(), team, offer);
        }
        if (offer != null && !offer.available()) {
            var key = offer.forge() == null ? MessageKeys.SHOP_MAX_ENCHANT : MessageKeys.GREATEST_SPAWNER;
            return item.withItemLore(LanguageService.getInstance().get(key).toComponentList());
        }
        lore.add(LanguageService.getInstance().get(MessageKeys.CLICK_TO_PURCHASE).toComponent());
        return item.withItemLore(lore);
    }

    // TODO:
    public static void generateOptions(LocalOptionsBuilder localOptionsBuilder) {
        final var backItem = SBA.bedWarsItem("shopback", "BARRIER");
        final var backItemMeta = backItem.getItemMeta();

        // backItemMeta.setDisplayName(Message.of());
        //
        // backItem.setDisplayName(Message.of(LangKeys.IN_GAME_SHOP_SHOP_BACK).asComponent());
        // localOptionsBuilder.backItem(backItem);

        // final var pageBackItem = MainConfig.getInstance().readDefinedItem("pageback",
        // "ARROW");
        // pageBackItem.setDisplayName(Message.of(LangKeys.IN_GAME_SHOP_PAGE_BACK).asComponent());
        // localOptionsBuilder.pageBackItem(pageBackItem);

        // final var pageForwardItem =
        // MainConfig.getInstance().readDefinedItem("pageforward", "ARROW");
        // pageForwardItem.setDisplayName(Message.of(LangKeys.IN_GAME_SHOP_PAGE_FORWARD).asComponent());
        // localOptionsBuilder.pageForwardItem(pageForwardItem);

        // final var cosmeticItem =
        // MainConfig.getInstance().readDefinedItem("shopcosmetic", "AIR");
        localOptionsBuilder
                // .cosmeticItem(cosmeticItem)
                .renderHeaderStart(600)
                .renderFooterStart(600)
                .renderOffset(9)
                .rows(4)
                .renderActualRows(4)
                .showPageNumber(false);
    }

    public static String ChatColorChanger(Player player) {
        final SBAPlayerWrapper db = PlayerWrapperService.getInstance().get(player).orElseThrow();
        if (db.getLevel() > 100 || player.isOp()) {
            return "§f";
        } else {
            return "§7";
        }
    }

    public static void applyTeamUpgrades(@NotNull Player player, LocalGame game) {
        if (game == null)
            return;
        final var team = game.getTeamOfPlayer(BedWars.player(player));
        if (team == null)
            return;
        var storage = ArenaManager.getInstance().getGameStorage(game.getName());
        if (storage.isEmpty()) return;
        var upgrades = equipmentUpgrades(storage.get(), team);
        if (upgrades.isEmpty()) return;
        // PlayerInventory includes worn armor and the off hand. Write back changed copies as well.
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            var item = inventory.getItem(slot);
            if (item == null || item.getType().isAir()) continue;
            var updated = item.clone();
            applyEnchants(updated, upgrades);
            if (!updated.equals(item)) inventory.setItem(slot, updated);
        }
    }
}
