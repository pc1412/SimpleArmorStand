package kr.oscc.simplearmorstand;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.logging.Logger;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.AnaloguePowerable;

/**
 * Paper 26.4.1's Bukkit Block#getBlockPower reports 15 for many non-wire sources.
 * Resolve the version's real signal reader once, so comparator strength remains
 * exact. No NMS library is bundled; if mappings change, use a logged API fallback.
 */
final class RedstoneReader {
    private final Logger log;
    private MethodHandle worldHandle, blockPos, signal;
    RedstoneReader(Logger log) {
        this.log = log;
        try {
            var lookup = MethodHandles.publicLookup();
            Class<?> craftWorld = Class.forName("org.bukkit.craftbukkit.CraftWorld");
            Class<?> serverLevel = Class.forName("net.minecraft.server.level.ServerLevel");
            Class<?> pos = Class.forName("net.minecraft.core.BlockPos");
            Class<?> getter = Class.forName("net.minecraft.world.level.SignalGetter");
            worldHandle = lookup.findVirtual(craftWorld, "getHandle", MethodType.methodType(serverLevel));
            blockPos = lookup.findConstructor(pos, MethodType.methodType(void.class, int.class, int.class, int.class));
            signal = lookup.findVirtual(getter, "getBestOwnOrNeighbourSignal", MethodType.methodType(int.class, pos));
            log.info("Exact redstone signal reader enabled.");
        } catch (ReflectiveOperationException | LinkageError e) {
            fallback(e);
        }
    }
    boolean exact() { return signal != null; }
    private void fallback(Throwable e) {
        signal = null;
        log.warning("Exact redstone reader unavailable; Bukkit fallback may treat non-wire analogue signals as 15: " + e);
    }
    /** -1 means defer; never generate/load adjacent chunks just to read power. */
    int power(Location at) {
        World w = at.getWorld();
        if (w == null) return -1;
        int x = at.getBlockX(), y = at.getBlockY(), z = at.getBlockZ();
        if (y < w.getMinHeight() || y >= w.getMaxHeight()) return 0;
        // Signal can look through a conducting neighbour, so also check its neighbour.
        for (int cx = (x-2)>>4; cx <= (x+2)>>4; cx++)
            for (int cz = (z-2)>>4; cz <= (z+2)>>4; cz++)
                if (!w.isChunkLoaded(cx, cz)) return -1;
        if (signal != null) {
            try {
                Object level = worldHandle.invoke(w);
                int feet = (int) signal.invoke(level, blockPos.invoke(x,y,z));
                int below = y > w.getMinHeight() ? (int) signal.invoke(level, blockPos.invoke(x,y-1,z)) : 0;
                return Math.clamp(Math.max(feet, below),0,15);
            } catch (Throwable e) {
                if (e instanceof Error err && !(err instanceof LinkageError)) throw err;
                fallback(e);
            }
        }
        var feet = w.getBlockAt(x,y,z);
        int strength = feet.getBlockPower();
        if (feet.getBlockData() instanceof AnaloguePowerable a) strength = Math.max(strength,a.getPower());
        if (y > w.getMinHeight()) {
            var below = feet.getRelative(BlockFace.DOWN);
            strength = Math.max(strength,below.getBlockPower());
            if (below.getBlockData() instanceof AnaloguePowerable a) strength = Math.max(strength,a.getPower());
        }
        return Math.clamp(strength,0,15);
    }
}
