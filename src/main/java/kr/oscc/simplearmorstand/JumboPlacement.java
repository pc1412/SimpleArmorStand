package kr.oscc.simplearmorstand;

import java.lang.reflect.Method;
import java.util.List;
import java.util.logging.Logger;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Vehicle;
import org.bukkit.util.BoundingBox;

/** Reserve a 2x2x4 placement envelope for a single native, scaled armor stand. */
final class JumboPlacement {
    static final double SCALE = 2.0;
    private final Method handle, snapTo;
    JumboPlacement(Logger log) {
        Method h = null, s = null;
        try {
            h = Class.forName("org.bukkit.craftbukkit.entity.CraftEntity").getMethod("getHandle");
            s = Class.forName("net.minecraft.world.entity.Entity").getMethod(
                "snapTo",double.class,double.class,double.class,float.class,float.class);
        } catch (ReflectiveOperationException | LinkageError e) {
            log.warning("Jumbo placement is unavailable on this server: " + e);
        }
        handle = h;
        snapTo = s;
    }
    static List<Location> feet(Location center) {
        return List.of(center.clone().add(-.5,0,-.5),center.clone().add(-.5,0,.5),
                       center.clone().add(.5,0,-.5),center.clone().add(.5,0,.5));
    }
    static boolean permitted(Player player, Location center, RegionAccess access) {
        for (Location cell : feet(center))
            for (int dy = 0; dy < 4; dy++)
                if (!access.permits(player,cell.clone().add(0,dy,0))) return false;
        return true;
    }
    String prepare(ArmorStand stand, Player player, RegionAccess access) {
        if (handle == null || snapTo == null || stand.isValid() || stand.getAttribute(Attribute.SCALE) == null)
            return "Jumbo placement is unavailable.";
        Location original = stand.getLocation();
        var world = original.getWorld();
        int x=original.getBlockX(), y=original.getBlockY(), z=original.getBlockZ();
        Location center = new Location(world,x+1.0,original.getY(),z+1.0,original.getYaw(),original.getPitch());
        String space = "Jumbo Armor Stand requires a clear 2×2×4 space with a solid floor.";
        if (Math.abs(original.getY()-y) > 0.00001 || y <= world.getMinHeight() || y+3 >= world.getMaxHeight())
            return space;
        for (int dx = 0; dx < 2; dx++) for (int dz = 0; dz < 2; dz++) {
            int bx=x+dx,bz=z+dz;
            if (!world.isChunkLoaded(bx>>4,bz>>4) ||
                    !world.getWorldBorder().isInside(new Location(world,bx+.5,y,bz+.5)) ||
                    !world.getBlockAt(bx,y-1,bz).getType().isSolid()) return space;
            for (int dy=0;dy<4;dy++) {
                var block=world.getBlockAt(bx,y+dy,bz);
                if (!block.isPassable() || block.isLiquid()) return space;
            }
        }
        if (!permitted(player,center,access)) return "You cannot place a Jumbo Armor Stand across protected space.";
        BoundingBox box = new BoundingBox(x,y,z,x+2,y+4,z+2);
        if (!world.getNearbyEntities(box,e -> e != stand &&
                (e instanceof LivingEntity || e instanceof Vehicle || e instanceof Hanging)).isEmpty()) return space;
        // EntityPlaceEvent occurs before insertion; Bukkit teleport rejects an invalid
        // entity. Use the same native positioning method as ArmorStandItem.useOn.
        try {
            snapTo.invoke(handle.invoke(stand),center.getX(),center.getY(),center.getZ(),center.getYaw(),center.getPitch());
        } catch (ReflectiveOperationException | LinkageError e) {
            return "Jumbo placement is unavailable.";
        }
        stand.setSmall(false);
        stand.getAttribute(Attribute.SCALE).setBaseValue(SCALE);
        return null;
    }
}
