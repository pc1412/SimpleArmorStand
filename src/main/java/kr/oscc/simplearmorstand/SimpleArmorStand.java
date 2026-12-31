package kr.oscc.simplearmorstand;

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public final class SimpleArmorStand extends JavaPlugin implements Listener {
    private final Map<UUID, Tracked> stands = new HashMap<>();
    private final Map<UUID, Recent> recent = new HashMap<>();
    private record Recent(UUID stand, int tick) {}
    private static final class Tracked {
        final ArmorStand stand;
        int lastPower;
        Tracked(ArmorStand stand, int lastPower) { this.stand = stand; this.lastPower = lastPower; }
    }
    private NamespacedKey poseKey, powerKey;
    private MiniItems items;
    private RedstoneReader redstone;
    private BukkitTask task;
    private boolean ignoreInvulnerable, redstoneEnabled, dualHands, manualPoses;

    @Override public void onEnable() {
        saveDefaultConfig();
        ignoreInvulnerable = getConfig().getBoolean("ignore-invulnerable", true);
        redstoneEnabled = getConfig().getBoolean("redstone.enabled", true);
        dualHands = getConfig().getBoolean("dual-hands", true);
        manualPoses = getConfig().getBoolean("manual-poses", true);
        int interval = Math.clamp(getConfig().getInt("redstone.check-interval-ticks", 1), 1, 20);
        poseKey = new NamespacedKey(this, "pose");
        powerKey = new NamespacedKey(this, "last_power");
        items = new MiniItems(this);
        items.register();
        if (redstoneEnabled) redstone = new RedstoneReader(getLogger());
        Bukkit.getPluginManager().registerEvents(this,this);
        for (var world : Bukkit.getWorlds()) {
            for (ArmorStand stand : world.getEntitiesByClass(ArmorStand.class)) attach(stand);
        }
        // All entity operations remain on the primary Paper thread. Nothing is forced loaded.
        if (redstoneEnabled) task = Bukkit.getScheduler().runTaskTimer(this,this::checkPower,1,interval);
        getLogger().info("Enabled: 13 poses, reversible mini stands, independent hands, redstone=" + redstoneEnabled);
    }

    @Override public void onDisable() {
        if (task != null) task.cancel();
        stands.clear();
        recent.clear();
        if (items != null) items.unregister();
    }

    private boolean eligible(ArmorStand stand) {
        // Do not change invisible/marker displays, NPCs, or explicitly invulnerable stands.
        return !stand.isMarker() && stand.isVisible() && (!ignoreInvulnerable || !stand.isInvulnerable());
    }

    private void attach(ArmorStand stand) {
        if (!eligible(stand)) return;
        if (!stand.hasArms()) stand.setArms(true);
        if (redstoneEnabled) {
            stands.putIfAbsent(stand.getUniqueId(),new Tracked(stand,
                stand.getPersistentDataContainer().getOrDefault(powerKey,PersistentDataType.INTEGER,-1)));
        }
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void onPlace(EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ArmorStand stand) || !eligible(stand)) return;
        stand.setArms(true);
        Player player = event.getPlayer();
        if (player != null && event.getHand() != null
                && items.isMini(player.getInventory().getItem(event.getHand()))) {
            // Explicit in case a server implementation ignores the item's native entity data.
            stand.setSmall(true);
        }
        // Native placement owns item consumption, cancellation, collision and spawning.
        // The add-to-world event registers the entity only after successful addition.
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void onSpawn(EntitySpawnEvent event) {
        if (event.getEntity() instanceof ArmorStand stand && eligible(stand) && !stand.hasArms())
            stand.setArms(true);
    }
    @EventHandler
    public void onAdd(EntityAddToWorldEvent event) {
        // New and loaded entities can be mid-section-update inside this callback;
        // changing synced armor-stand flags refreshes entity dimensions.
        if (event.getEntity() instanceof ArmorStand stand)
            Bukkit.getScheduler().runTask(this, () -> {
                if (stand.isValid() && !stand.isDead()) attach(stand);
            });
    }
    @EventHandler
    public void onRemove(EntityRemoveFromWorldEvent event) {
        if (event.getEntity() instanceof ArmorStand) stands.remove(event.getEntity().getUniqueId());
    }
    @EventHandler
    public void onQuit(PlayerQuitEvent event) { recent.remove(event.getPlayer().getUniqueId()); }

    private void checkPower() {
        Iterator<Tracked> iterator = stands.values().iterator();
        while (iterator.hasNext()) {
            Tracked t = iterator.next();
            ArmorStand stand = t.stand;
            if (!stand.isValid() || stand.isDead()) { iterator.remove(); continue; }
            if (!eligible(stand)) continue;
            int power = redstone.power(stand.getLocation());
            if (power < 0 || power == t.lastPower) continue;
            // Unpowered existing/manual stands retain their poses on initial load.
            // A real falling edge deliberately returns to the default pose.
            if (power > 0 || t.lastPower > 0) applyPose(stand,Poses.fromPower(power));
            t.lastPower = power;
            stand.getPersistentDataContainer().set(powerKey,PersistentDataType.INTEGER,power);
        }
    }

    private void applyPose(ArmorStand stand, int index) {
        Poses.apply(stand,index);
        stand.getPersistentDataContainer().set(poseKey,PersistentDataType.INTEGER,index);
    }

    private boolean justHandled(Player p, ArmorStand stand) {
        Recent r = recent.get(p.getUniqueId());
        if (r == null || !r.stand.equals(stand.getUniqueId())) return false;
        int delta = Bukkit.getCurrentTick()-r.tick;
        return delta >= 0 && delta <= 1;
    }

    private void handled(PlayerInteractAtEntityEvent event, ArmorStand stand) {
        recent.put(event.getPlayer().getUniqueId(),new Recent(stand.getUniqueId(),Bukkit.getCurrentTick()));
        event.setCancelled(true);
    }

    /**
     * Forward Bukkit's usual armour-stand manipulation event before custom changes.
     * Protection and equipment plugins can veto either event. Do not reapply an
     * item change if another plugin replaced either stack while processing the event.
     */
    private boolean permitted(Player p, ArmorStand stand, EquipmentSlot slot, EquipmentSlot hand,
                              ItemStack held, ItemStack old) {
        var guard = new PlayerArmorStandManipulateEvent(p,stand,HandTransfer.copy(held),
            HandTransfer.copy(old),slot,hand);
        Bukkit.getPluginManager().callEvent(guard);
        return !guard.isCancelled() && stand.isValid() && !stand.isDead()
            && HandTransfer.copy(p.getInventory().getItem(hand)).equals(HandTransfer.copy(held))
            && HandTransfer.copy(stand.getItem(slot)).equals(HandTransfer.copy(old));
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void onInteract(PlayerInteractAtEntityEvent event) {
        if (!(event.getRightClicked() instanceof ArmorStand stand) || !eligible(stand)) return;
        Player p = event.getPlayer();
        if (p.getGameMode() == GameMode.SPECTATOR || !p.hasPermission("simplearmorstand.use")) return;
        EquipmentSlot hand = event.getHand();
        if (justHandled(p,stand)) { event.setCancelled(true); return; }
        if (hand != EquipmentSlot.HAND) {
            // Sneak-click is one gesture, even if an offhand packet follows it.
            if (manualPoses && p.isSneaking()) event.setCancelled(true);
            return;
        }
        if (!stand.hasArms()) return;

        ItemStack held = HandTransfer.copy(p.getInventory().getItem(hand));
        if (manualPoses && p.isSneaking()) {
            handled(event,stand);
            if (!permitted(p,stand,EquipmentSlot.HAND,hand,held,HandTransfer.copy(stand.getItem(EquipmentSlot.HAND)))) return;
            Tracked t = stands.get(stand.getUniqueId());
            if (redstoneEnabled) {
                int power = redstone.power(stand.getLocation());
                // Active redstone has precedence over manual cycling.
                if (power > 0 || (power < 0 && t != null && t.lastPower > 0)) return;
            }
            int previous = stand.getPersistentDataContainer().getOrDefault(poseKey,PersistentDataType.INTEGER,0);
            applyPose(stand,Poses.next(Math.clamp(previous,0,Poses.count()-1)));
            return;
        }
        if (!dualHands || held.getType() == Material.NAME_TAG || HandTransfer.armorItem(held)) return;
        var click = event.getClickedPosition();
        EquipmentSlot slot = HandTransfer.side(click,stand.getLocation().getYaw(),stand.isSmall());
        if (slot == null) return; // center = normal vanilla behavior
        // Keep the head, feet and lower legs available for vanilla armour removal.
        if (HandTransfer.empty(held)) {
            double fraction = click.getY() / Math.max(0.01,stand.getHeight());
            if (fraction < .35 || fraction > .83) return;
        }
        ItemStack old = HandTransfer.copy(stand.getItem(slot));
        handled(event,stand);
        if (HandTransfer.locked(stand,slot,held,old)) return;
        HandTransfer.Exchange transfer = HandTransfer.plan(held,old,p.getGameMode()==GameMode.CREATIVE);
        if (transfer == null || !permitted(p,stand,slot,hand,held,old)) return;
        if (HandTransfer.locked(stand,slot,held,old)) return;
        stand.setItem(slot,transfer.standAfter());
        p.getInventory().setItem(hand,transfer.playerAfter());
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void onGenericInteract(PlayerInteractEntityEvent event) {
        // Exact-click events carry relative coordinates. Do not act twice if a
        // generic interact or a second hand packet accompanies the same click.
        if (event instanceof PlayerInteractAtEntityEvent || event instanceof PlayerArmorStandManipulateEvent) return;
        if (event.getRightClicked() instanceof ArmorStand stand
                && justHandled(event.getPlayer(),stand)) event.setCancelled(true);
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void onDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof ArmorStand stand) || !stand.isSmall() || !eligible(stand)) return;
        // Paper 26.4.1 inserts a broken stand's own ordinary item first, then
        // equipment. Only transform that native drop; never create an extra drop.
        var drops = event.getDrops();
        if (drops.isEmpty()) return;
        ItemStack expected = items.normal();
        if (stand.customName() != null) {
            expected.editMeta(m -> m.customName(stand.customName()));
        }
        ItemStack first = drops.getFirst();
        if (first.getAmount()!=1 || !first.isSimilar(expected)) return;
        // If equipment itself contains a stand item but the body was destroyed
        // (e.g. explosion), do not misidentify that equipment as the stand drop.
        int equipmentMatches=0, dropMatches=0;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HAND,EquipmentSlot.OFF_HAND,
                EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET}) {
            ItemStack s=stand.getItem(slot);
            if (!HandTransfer.empty(s) && s.isSimilar(expected)) equipmentMatches+=s.getAmount();
        }
        for (ItemStack s:drops) if (s.isSimilar(expected)) dropMatches+=s.getAmount();
        if (dropMatches > equipmentMatches) drops.set(0,items.mini(first));
    }
}
