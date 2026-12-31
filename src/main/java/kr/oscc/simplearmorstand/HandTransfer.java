package kr.oscc.simplearmorstand;

import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.Material;
import org.bukkit.entity.ArmorStand;
import org.bukkit.util.Vector;

final class HandTransfer {
    private HandTransfer() {}
    record Exchange(ItemStack playerAfter, ItemStack standAfter) {}
    static boolean empty(ItemStack stack) { return stack == null || stack.isEmpty(); }
    static ItemStack copy(ItemStack stack) { return empty(stack) ? ItemStack.empty() : stack.clone(); }
    /** A player's click vector is world-axis relative to the entity origin. */
    static EquipmentSlot side(Vector relative, float yaw, boolean small) {
        double theta = Math.toRadians(yaw);
        double lateral = relative.getX()*Math.cos(theta) + relative.getZ()*Math.sin(theta);
        double threshold = small ? 0.025 : 0.05;
        if (lateral < -threshold) return EquipmentSlot.HAND; // entity's right
        if (lateral > threshold) return EquipmentSlot.OFF_HAND;
        return null;
    }
    static boolean armorItem(ItemStack held) {
        if (empty(held)) return false;
        var equippable = held.getData(DataComponentTypes.EQUIPPABLE);
        if (equippable == null) return false;
        return switch (equippable.slot()) {
            case HEAD, CHEST, LEGS, FEET -> true;
            default -> false;
        };
    }
    static boolean locked(ArmorStand stand, EquipmentSlot slot, ItemStack held, ItemStack old) {
        return stand.isSlotDisabled(slot)
            || (!empty(old) && stand.hasEquipmentLock(slot, ArmorStand.LockType.REMOVING_OR_CHANGING))
            || (!empty(held) && stand.hasEquipmentLock(slot, ArmorStand.LockType.ADDING_OR_CHANGING));
    }
    /**
     * Like vanilla, exchange is rejected when a stack of >1 would replace an
     * occupied hand. Remove the old item first. No item is dropped on the ground.
     */
    static Exchange plan(ItemStack held, ItemStack old, boolean creative) {
        if (empty(held)) return empty(old) ? null : new Exchange(copy(old), ItemStack.empty());
        if (!empty(old)) {
            if (held.getAmount() != 1) return null;
            return new Exchange(copy(old), copy(held));
        }
        ItemStack one = held.clone();
        one.setAmount(1);
        ItemStack remaining = held.clone();
        if (!creative) {
            if (remaining.getAmount() == 1) remaining = ItemStack.empty();
            else remaining.setAmount(remaining.getAmount()-1);
        }
        return new Exchange(remaining, one);
    }
}
