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
import org.bukkit.Location;
import org.bukkit.block.data.Directional;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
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
    private record BlockPosition(UUID world, int x, int y, int z) {
        static BlockPosition of(Location l) {
            return new BlockPosition(l.getWorld().getUID(),l.getBlockX(),l.getBlockY(),l.getBlockZ());
        }
    }
    private record Dispense(int tick, boolean mini) {}
    private final Map<BlockPosition, Dispense> dispenses = new HashMap<>();
    private static final class Tracked {
        final ArmorStand stand;
        int lastPower;
        Tracked(ArmorStand stand, int lastPower) { this.stand = stand; this.lastPower = lastPower; }
    }
    private NamespacedKey poseKey, powerKey, managedKey, pendingKey, jumboKey;
    private Poses poses;
    private int transitionTicks;
    private final Map<UUID, PoseTransition> transitions = new HashMap<>();
    private MiniItems items;
    private JumboPlacement jumboPlacement;
    private RedstoneReader redstone;
    private BukkitTask task, transitionTask;
    private boolean ignoreInvulnerable, redstoneEnabled, dualHands, manualPoses;
    private RegionAccess regionAccess = (player, stand) -> true;

    @Override public void onLoad() {
        if (Bukkit.getPluginManager().getPlugin("WorldGuard") == null) return;
        try {
            regionAccess = new WorldGuardAccess(getLogger());
            getLogger().info("WorldGuard armorStandUse integration registered.");
        } catch (RuntimeException | LinkageError e) {
            // Never downgrade to an allow-all policy when an installed WG hook fails.
            regionAccess = (player, stand) -> false;
            getLogger().severe("WorldGuard integration failed; custom player interactions disabled: " + e);
        }
    }

    @Override public void onEnable() {
        saveDefaultConfig();
        ignoreInvulnerable = getConfig().getBoolean("ignore-invulnerable", true);
        redstoneEnabled = getConfig().getBoolean("redstone.enabled", true);
        dualHands = getConfig().getBoolean("dual-hands", true);
        manualPoses = getConfig().getBoolean("manual-poses", true);
        int interval = Math.clamp(getConfig().getInt("redstone.check-interval-ticks", 1), 1, 20);
        managedKey = new NamespacedKey(this, "managed");
        poseKey = new NamespacedKey(this, "pose");
        powerKey = new NamespacedKey(this, "last_power");
        pendingKey = new NamespacedKey(this, "pose_pending");
        jumboKey = new NamespacedKey(this, "jumbo");
        jumboPlacement = new JumboPlacement(getLogger());
        poses = Poses.load(this);
        transitionTicks = Math.clamp(getConfig().getInt("pose-transition-ticks", 2), 0, 20);
        items = new MiniItems(this);
        items.register();
        if (redstoneEnabled) redstone = new RedstoneReader(getLogger());
        Bukkit.getPluginManager().registerEvents(this,this);
        for (var world : Bukkit.getWorlds()) {
            for (ArmorStand stand : world.getEntitiesByClass(ArmorStand.class)) attach(stand);
        }
        // All entity operations remain on the primary Paper thread. Nothing is forced loaded.
        if (redstoneEnabled) task = Bukkit.getScheduler().runTaskTimer(this,this::checkPower,1,interval);
        transitionTask = Bukkit.getScheduler().runTaskTimer(this,this::tickTransitions,1,1);
        getLogger().info("Enabled: newly placed stands only; 13 poses, reversible mini and jumbo stands, independent hands, redstone=" + redstoneEnabled);
    }

    @Override public void onDisable() {
        if (task != null) task.cancel();
        if (transitionTask != null) transitionTask.cancel();
        // A pending PDC target survives shutdown; only these explicit requests resume.
        transitions.clear();
        stands.clear();
        recent.clear();
        dispenses.clear();
        if (items != null) items.unregister();
    }

    private boolean eligible(ArmorStand stand) {
        // Do not change invisible/marker displays, NPCs, or explicitly invulnerable stands.
        return !stand.isMarker() && stand.isVisible() && (!ignoreInvulnerable || !stand.isInvulnerable());
    }

    // Fail closed: old entities, including those changed by 1.0.0, are never adopted.
    private boolean managed(ArmorStand stand) {
        return stand.getPersistentDataContainer().getOrDefault(managedKey,PersistentDataType.BYTE,(byte)0) == (byte)1;
    }

    private boolean active(ArmorStand stand) {
        return managed(stand) && eligible(stand);
    }

    private boolean jumbo(ArmorStand stand) {
        return stand.getPersistentDataContainer().getOrDefault(jumboKey,PersistentDataType.BYTE,(byte)0) == (byte)1;
    }

    private int readPower(ArmorStand stand) {
        if (!jumbo(stand)) return redstone.power(stand.getLocation());
        int max = 0;
        boolean missing = false;
        for (Location foot : JumboPlacement.feet(stand.getLocation())) {
            int value = redstone.power(foot);
            if (value < 0) missing = true;
            else max = Math.max(max,value);
        }
        return missing && max < 15 ? -1 : max;
    }

    private boolean regionPermits(Player p, ArmorStand stand) {
        return jumbo(stand) ? JumboPlacement.permitted(p,stand.getLocation(),regionAccess)
            : regionAccess.permits(p,stand.getLocation());
    }

    private void activateNew(ArmorStand stand, boolean mini) {
        if (!eligible(stand)) return;
        stand.setArms(true);
        if (mini) stand.setSmall(true);
        stand.getPersistentDataContainer().set(managedKey,PersistentDataType.BYTE,(byte)1);
    }

    private void attach(ArmorStand stand) {
        // Ordinary loading never changes state. Only explicitly interrupted poses resume.
        if (!active(stand)) return;
        if (redstoneEnabled) {
            stands.putIfAbsent(stand.getUniqueId(),new Tracked(stand,
                stand.getPersistentDataContainer().getOrDefault(powerKey,PersistentDataType.INTEGER,-1)));
        }
        var data = stand.getPersistentDataContainer();
        if (data.getOrDefault(pendingKey,PersistentDataType.BYTE,(byte)0) == (byte)1
                && !transitions.containsKey(stand.getUniqueId())) {
            int target = data.getOrDefault(poseKey,PersistentDataType.INTEGER,0);
            applyPose(stand,Math.clamp(target,0,Poses.count()-1));
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void onJumboPlace(EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ArmorStand stand) || stand.isValid()) return;
        Player player = event.getPlayer();
        if (player == null || event.getHand() == null) return;
        ItemStack held = player.getInventory().getItem(event.getHand());
        if (!items.isJumbo(held)) return;
        String error = eligible(stand) ? jumboPlacement.prepare(stand,player,regionAccess) : "Invalid Jumbo Armor Stand.";
        if (error != null) {
            event.setCancelled(true);
            player.sendMessage(net.kyori.adventure.text.Component.text(error,net.kyori.adventure.text.format.NamedTextColor.RED));
            return;
        }
        activateNew(stand,false);
        stand.getPersistentDataContainer().set(jumboKey,PersistentDataType.BYTE,(byte)1);
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void onJumboDispense(BlockDispenseEvent event) {
        // No player is available for the expanded WorldGuard footprint check.
        if (event.getBlock().getType() == Material.DISPENSER && items.isJumbo(event.getItem()))
            event.setCancelled(true);
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void onPlace(EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ArmorStand stand) || stand.isValid() || !eligible(stand)) return;
        Player player = event.getPlayer();
        if (player == null || event.getHand() == null) return;
        ItemStack held = player.getInventory().getItem(event.getHand());
        if (held == null || held.getType() != Material.ARMOR_STAND) return;
        if (items.isJumbo(held)) return;
        activateNew(stand,items.isMini(held));
        // Native placement owns collision, cancellation, item consumption and actual addition.
    }

    // 26.4.1's dispenser supplies DEFAULT as its Bukkit spawn reason; match only an
    // uncancelled armor stand dispense, in the exact destination block and same tick.
    // No load event can consume this: only the fresh spawn event below can.
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void onDispense(BlockDispenseEvent event) {
        if (event.getBlock().getType() != Material.DISPENSER ||
            event.getItem().getType() != Material.ARMOR_STAND ||
            !(event.getBlock().getBlockData() instanceof Directional direction)) return;
        BlockPosition at = BlockPosition.of(event.getBlock().getRelative(direction.getFacing()).getLocation());
        Dispense attempt = new Dispense(Bukkit.getCurrentTick(),items.isMini(event.getItem()));
        dispenses.put(at,attempt);
        Bukkit.getScheduler().runTask(this,()->dispenses.remove(at,attempt));
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void onSpawn(EntitySpawnEvent event) {
        if (!(event.getEntity() instanceof ArmorStand stand) || managed(stand) ||
            !(event instanceof CreatureSpawnEvent creature) ||
            (creature.getSpawnReason() != CreatureSpawnEvent.SpawnReason.DEFAULT &&
             creature.getSpawnReason() != CreatureSpawnEvent.SpawnReason.DISPENSE_EGG)) return;
        BlockPosition at = BlockPosition.of(stand.getLocation());
        Dispense attempt = dispenses.get(at);
        if (attempt == null || attempt.tick() != Bukkit.getCurrentTick()) return;
        dispenses.remove(at,attempt);
        activateNew(stand,attempt.mini());
    }
    @EventHandler
    public void onAdd(EntityAddToWorldEvent event) {
        // New and loaded entities can be mid-section-update inside this callback;
        // changing synced armor-stand flags refreshes entity dimensions.
        if (event.getEntity() instanceof ArmorStand stand && managed(stand))
            Bukkit.getScheduler().runTask(this, () -> {
                if (stand.isValid() && !stand.isDead()) attach(stand);
            });
    }
    @EventHandler
    public void onRemove(EntityRemoveFromWorldEvent event) {
        if (event.getEntity() instanceof ArmorStand) {
            UUID id = event.getEntity().getUniqueId();
            stands.remove(id);
            transitions.remove(id);
        }
    }
    @EventHandler
    public void onQuit(PlayerQuitEvent event) { recent.remove(event.getPlayer().getUniqueId()); }

    private void checkPower() {
        Iterator<Tracked> iterator = stands.values().iterator();
        while (iterator.hasNext()) {
            Tracked t = iterator.next();
            ArmorStand stand = t.stand;
            if (!stand.isValid() || stand.isDead()) { iterator.remove(); continue; }
            if (!active(stand)) { iterator.remove(); continue; }
            int power = readPower(stand);
            if (power < 0 || power == t.lastPower) continue;
            // Unpowered existing/manual stands retain their poses on initial load.
            // A real falling edge deliberately returns to the default pose.
            if ((power > 0 || t.lastPower > 0) &&
                    (t.lastPower <= 0 || power == 0 || Poses.fromPower(power) != Poses.fromPower(t.lastPower)))
                applyPose(stand,Poses.fromPower(power));
            t.lastPower = power;
            stand.getPersistentDataContainer().set(powerKey,PersistentDataType.INTEGER,power);
        }
    }

    private void applyPose(ArmorStand stand, int index) {
        if (!active(stand) || !stand.isValid() || stand.isDead()) return;
        var data = stand.getPersistentDataContainer();
        data.set(poseKey,PersistentDataType.INTEGER,index);
        UUID id = stand.getUniqueId();
        if (transitionTicks <= 0) {
            transitions.remove(id);
            Poses.apply(stand,poses.target(index));
            data.remove(pendingKey);
        } else {
            data.set(pendingKey,PersistentDataType.BYTE,(byte)1);
            // Retarget from the actual current frame, not from the previous preset.
            transitions.put(id,new PoseTransition(stand,poses.target(index),transitionTicks));
        }
    }

    private void tickTransitions() {
        Iterator<PoseTransition> it = transitions.values().iterator();
        while (it.hasNext()) {
            PoseTransition transition = it.next();
            ArmorStand stand = transition.stand;
            if (!stand.isValid() || stand.isDead()) { it.remove(); continue; }
            if (!active(stand)) {
                // Stop if a different plugin intentionally changed eligibility.
                if (managed(stand)) stand.getPersistentDataContainer().remove(pendingKey);
                it.remove();
                continue;
            }
            if (transition.tick()) {
                stand.getPersistentDataContainer().remove(pendingKey);
                it.remove();
            }
        }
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
        if (!regionPermits(p,stand)) {
            p.sendMessage(net.kyori.adventure.text.Component.text("You cannot edit this armor stand here.",
                net.kyori.adventure.text.format.NamedTextColor.RED));
            return false;
        }
        var guard = new PlayerArmorStandManipulateEvent(p,stand,HandTransfer.copy(held),
            HandTransfer.copy(old),slot,hand);
        Bukkit.getPluginManager().callEvent(guard);
        return !guard.isCancelled() && stand.isValid() && !stand.isDead() && active(stand)
            && regionPermits(p,stand)
            && HandTransfer.copy(p.getInventory().getItem(hand)).equals(HandTransfer.copy(held))
            && HandTransfer.copy(stand.getItem(slot)).equals(HandTransfer.copy(old));
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void onInteract(PlayerInteractAtEntityEvent event) {
        if (!(event.getRightClicked() instanceof ArmorStand stand) || !active(stand)) return;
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
                int power = readPower(stand);
                // Active redstone has precedence over manual cycling.
                if (power > 0 || (power < 0 && t != null && t.lastPower > 0)) return;
            }
            int previous = stand.getPersistentDataContainer().getOrDefault(poseKey,PersistentDataType.INTEGER,0);
            applyPose(stand,Poses.next(Math.clamp(previous,0,Poses.count()-1)));
            return;
        }
        if (!dualHands || held.getType() == Material.NAME_TAG || HandTransfer.armorItem(held)) return;
        var click = event.getClickedPosition();
        EquipmentSlot slot = HandTransfer.side(click,stand.getLocation().getYaw(),stand.getWidth());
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
                && active(stand) && justHandled(event.getPlayer(),stand)) event.setCancelled(true);
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void onDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof ArmorStand stand) || (!stand.isSmall() && !jumbo(stand)) || !active(stand)) return;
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
        if (dropMatches > equipmentMatches) drops.set(0,jumbo(stand) ? items.jumbo(first) : items.mini(first));
    }
}
