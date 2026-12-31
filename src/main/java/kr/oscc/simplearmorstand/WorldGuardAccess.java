package kr.oscc.simplearmorstand;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import org.bukkit.Bukkit;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;

import java.util.logging.Logger;

/**
 * Optional, isolated WorldGuard 7 adapter. The requested legacy flag name is
 * supported, but its ALLOW cannot widen native protection or cancel another
 * plugin's denial. WorldGuard resolves priorities, inheritance and group flags.
 */
final class WorldGuardAccess implements RegionAccess {
    private final WorldGuard wg;
    private final StateFlag use;
    private final Logger log;
    private boolean warned;

    // Called from onLoad, before WorldGuard freezes its flag registry.
    WorldGuardAccess(Logger log) {
        this.log = log;
        wg = WorldGuard.getInstance();
        var registry = wg.getFlagRegistry();
        var existing = registry.get("armorStandUse");
        if (existing == null) {
            use = new StateFlag("armorStandUse", true);
            registry.register(use);
        } else if (existing instanceof StateFlag state) {
            use = state;
        } else {
            throw new IllegalStateException("armorStandUse exists but is not a StateFlag");
        }
    }

    @Override public boolean permits(Player player, ArmorStand target) {
        try {
            if (!Bukkit.getPluginManager().isPluginEnabled("WorldGuard"))
                throw new IllegalStateException("WorldGuard is installed but disabled");
            var location = BukkitAdapter.adapt(target.getLocation());
            var world = BukkitAdapter.adapt(target.getWorld());
            var platform = wg.getPlatform();
            if (!platform.getGlobalStateManager().get(world).useRegions) return true;
            var actor = WorldGuardPlugin.inst().wrapPlayer(player);
            if (platform.getSessionManager().hasBypass(actor,world)) return true;
            var query = platform.getRegionContainer().createQuery();
            // Armor stand editing is a build-like action in WorldGuard. Do not
            // override BUILD with a custom ALLOW, including at region borders.
            return query.testBuild(location,actor)
                && query.queryState(location,actor,Flags.INTERACT) != StateFlag.State.DENY
                && query.queryState(location,actor,use) != StateFlag.State.DENY;
        } catch (RuntimeException | LinkageError e) {
            if (!warned) {
                warned = true;
                log.warning("WorldGuard query failed; custom stand interactions denied: " + e);
            }
            return false;
        }
    }
}
