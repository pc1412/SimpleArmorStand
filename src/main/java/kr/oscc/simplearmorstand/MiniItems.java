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

final class MiniItems {
    private final JavaPlugin plugin;
    private final NamespacedKey itemKey, shrinkKey, growKey;
    MiniItems(JavaPlugin plugin) {
        this.plugin = plugin;
        itemKey = new NamespacedKey(plugin, "mini");
        shrinkKey = new NamespacedKey(plugin, "mini_shrink");
        growKey = new NamespacedKey(plugin, "mini_grow");
    }
    ItemStack normal() { return ItemStack.of(Material.ARMOR_STAND); }
    ItemStack mini() { return mini(normal()); }
    /** Preserve vanilla custom names on recovery, while retaining a stable mini signature. */
    ItemStack mini(ItemStack base) {
        ItemStack result = base.clone();
        ArmorStandMeta meta = (ArmorStandMeta) result.getItemMeta();
        meta.setSmall(true);
        meta.setShowArms(true);
        meta.itemName(Component.text("Mini Armor Stand"));
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.BYTE, (byte)1);
        result.setItemMeta(meta);
        return result;
    }
    boolean isMini(ItemStack item) {
        return item != null && item.getType() == Material.ARMOR_STAND
            && item.getPersistentDataContainer().has(itemKey, PersistentDataType.BYTE);
    }
    void register() {
        ShapelessRecipe shrink = new ShapelessRecipe(shrinkKey, mini());
        shrink.addIngredient(RecipeChoice.exactChoice(normal()));
        shrink.addIngredient(Material.WARPED_FUNGUS);
        ShapelessRecipe grow = new ShapelessRecipe(growKey, normal());
        grow.addIngredient(RecipeChoice.exactChoice(mini()));
        grow.addIngredient(Material.CRIMSON_FUNGUS);
        if (!plugin.getServer().addRecipe(shrink)) throw new IllegalStateException("Mini shrink recipe registration failed");
        if (!plugin.getServer().addRecipe(grow)) {
            plugin.getServer().removeRecipe(shrinkKey);
            throw new IllegalStateException("Mini grow recipe registration failed");
        }
    }
    void unregister() {
        plugin.getServer().removeRecipe(shrinkKey);
        plugin.getServer().removeRecipe(growKey);
    }
}
