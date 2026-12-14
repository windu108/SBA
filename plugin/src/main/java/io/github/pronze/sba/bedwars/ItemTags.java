package io.github.pronze.sba.bedwars;

import io.github.pronze.sba.SBA;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/** Keep SBA's item properties separate from BedWars' own item metadata. */
public final class ItemTags {
    private ItemTags() {}

    private static NamespacedKey key() {
        return new NamespacedKey(SBA.getPluginInstance(), "item_property");
    }

    public static void set(ItemStack stack, String tag) {
        var meta = stack.getItemMeta();
        if (meta == null) return;
        meta.getPersistentDataContainer().set(key(), PersistentDataType.STRING, tag);
        stack.setItemMeta(meta);
    }

    public static boolean has(ItemStack stack, String tag) {
        var meta = stack.getItemMeta();
        return meta != null && tag.equals(meta.getPersistentDataContainer().get(key(), PersistentDataType.STRING));
    }

    public static void clear(ItemStack stack) {
        var meta = stack.getItemMeta();
        if (meta == null) return;
        meta.getPersistentDataContainer().remove(key());
        stack.setItemMeta(meta);
    }
}
