package kr.oscc.simplearmorstand;

import org.bukkit.Location;
import org.bukkit.entity.Player;

@FunctionalInterface
interface RegionAccess {
    boolean permits(Player player, Location target);
}
