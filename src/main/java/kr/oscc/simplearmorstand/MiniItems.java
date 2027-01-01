package kr.oscc.simplearmorstand;

import com.destroystokyo.paper.inventory.meta.ArmorStandMeta;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.ArrayList;
import java.util.List;

final class MiniItems {
    private final JavaPlugin plugin;
    private final NamespacedKey itemKey, jumboKey;
    private final List<NamespacedKey> registered = new ArrayList<>();
    MiniItems(JavaPlugin plugin) {
        this.plugin = plugin;
        itemKey = new NamespacedKey(plugin, "mini");
        jumboKey = new NamespacedKey(plugin, "jumbo");
    }
    ItemStack normal() { return ItemStack.of(Material.ARMOR_STAND); }
    ItemStack mini() { return mini(normal()); }
    ItemStack jumbo() { return jumbo(normal()); }
    ItemStack mini(ItemStack base) { return sized(base,true); }
    ItemStack jumbo(ItemStack base) { return sized(base,false); }
    /** Preserve native custom names on recovery and keep the 1.0.x mini signature. */
    private ItemStack sized(ItemStack base, boolean small) {
        ItemStack result = base.clone();
        ArmorStandMeta meta = (ArmorStandMeta) result.getItemMeta();
        meta.setSmall(small);
        meta.setShowArms(true);
        meta.itemName(Component.text(small ? "Mini Armor Stand" : "Jumbo Armor Stand"));
        meta.getPersistentDataContainer().remove(small ? jumboKey : itemKey);
        meta.getPersistentDataContainer().set(small ? itemKey : jumboKey,PersistentDataType.BYTE,(byte)1);
        result.setItemMeta(meta);
        return result;
    }
    boolean isMini(ItemStack item) { return has(item,itemKey); }
    boolean isJumbo(ItemStack item) { return has(item,jumboKey); }
    private boolean has(ItemStack item, NamespacedKey key) {
        return item != null && item.getType() == Material.ARMOR_STAND
            && item.getPersistentDataContainer().getOrDefault(key,PersistentDataType.BYTE,(byte)0) == (byte)1;
    }
    private void recipe(String name, ItemStack result, ItemStack base, Material fungus) {
        NamespacedKey key = new NamespacedKey(plugin,name);
        ShapelessRecipe recipe = new ShapelessRecipe(key,result);
        recipe.addIngredient(RecipeChoice.exactChoice(base));
        recipe.addIngredient(fungus);
        if (!plugin.getServer().addRecipe(recipe)) throw new IllegalStateException("Recipe registration failed: " + key);
        registered.add(key);
    }
    void register() {
        try {
            recipe("mini_shrink",mini(),normal(),Material.WARPED_FUNGUS);
            recipe("mini_grow",normal(),mini(),Material.RED_MUSHROOM);
            recipe("jumbo_grow",jumbo(),normal(),Material.CRIMSON_FUNGUS);
            recipe("jumbo_shrink",normal(),jumbo(),Material.RED_MUSHROOM);
        } catch (RuntimeException e) {
            unregister();
            throw e;
        }
    }
    void unregister() {
        registered.forEach(plugin.getServer()::removeRecipe);
        registered.clear();
    }
}
