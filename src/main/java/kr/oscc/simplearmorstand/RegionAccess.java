package kr.oscc.simplearmorstand;

import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;

@FunctionalInterface
interface RegionAccess {
    boolean permits(Player player, ArmorStand target);
}
