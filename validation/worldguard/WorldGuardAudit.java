package sas.worldguard;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class WorldGuardAudit extends JavaPlugin {
    private final NamespacedKey pose = new NamespacedKey("simplearmorstand","pose");
    private final NamespacedKey managed = new NamespacedKey("simplearmorstand","managed");
    private World world;
    private ArmorStand stand;
    private ItemStack jumbo;
    private ProtectedCuboidRegion region, overlap;
    private RegionManager manager;
    private StateFlag custom;
    private int expected, lastPose;
    private void check(boolean b,String msg) {
        if (!b) throw new AssertionError(msg);
        getLogger().info("WG_PASS "+msg);
    }
    private void fail(Throwable t){
        getLogger().severe("WG_FAIL "+t);
        t.printStackTrace();
        Bukkit.getScheduler().runTaskLater(this,Bukkit::shutdown,5);
    }
    int pose(){return stand.getPersistentDataContainer().getOrDefault(pose,PersistentDataType.INTEGER,0);}
    @Override public void onEnable(){
        getCommand("wgcheck").setExecutor(this::command);
        Bukkit.getScheduler().runTaskLater(this,()->{
            try{
                world=Bukkit.getWorlds().getFirst();
                world.setChunkForceLoaded(0,0,true);
                for(int x=4;x<=14;x++)for(int z=4;z<=14;z++){
                    world.getBlockAt(x,99,z).setType(Material.STONE,false);
                    for(int y=100;y<=103;y++)world.getBlockAt(x,y,z).setType(Material.AIR,false);
                }
                world.setSpawnLocation(10,100,11);
                stand=world.spawn(new Location(world,10.5,100,8.5),ArmorStand.class,s->{
                    s.setArms(true);
                    s.setGravity(false);
                    // Explicit managed test fixture; never used in a production world.
                    s.getPersistentDataContainer().set(managed,PersistentDataType.BYTE,(byte)1);
                    s.getPersistentDataContainer().set(pose,PersistentDataType.INTEGER,0);
                });
                var wg=WorldGuard.getInstance();
                custom=(StateFlag) wg.getFlagRegistry().get("armorStandUse");
                check(custom!=null,"legacy armorStandUse flag registered");
                manager=wg.getPlatform().getRegionContainer().get(BukkitAdapter.adapt(world));
                region=new ProtectedCuboidRegion("sas_protected",BlockVector3.at(9,99,7),BlockVector3.at(11,103,9));
                manager.addRegion(region);
                check(manager.getApplicableRegions(BlockVector3.at(10,100,8)).size()==1,"target protected");
                check(manager.getApplicableRegions(BlockVector3.at(10,100,11)).size()==0,"outside click origin");
                check(Bukkit.getPluginManager().isPluginEnabled("SimpleArmorStand"),"SAS active with real WorldGuard");
                getLogger().info("WG_PASS SERVER_READY");
            }catch(Throwable t){fail(t);}
        },10);
    }
    boolean command(CommandSender sender,Command cmd,String label,String[] args){
        if(!(sender instanceof Player p)||!p.getName().equals("SASTest")) return false;
        try{
            int stage=Integer.parseInt(args[0]);
            if(stage!=expected++)throw new AssertionError("unexpected stage "+stage);
            switch(stage){
                case 0 -> {
                    p.setGameMode(GameMode.SURVIVAL);
                    p.getInventory().clear();
                    p.teleport(new Location(world,10.5,100,11.2,180,0));
                    check(!p.isOp(),"non-op test player");
                    lastPose=pose();
                }
                case 1 -> {
                    check(pose()==lastPose,"outside guest cannot change pose inside");
                    region.getMembers().addPlayer(p.getUniqueId());
                }
                case 2 -> {
                    check(pose()==(lastPose+1)%13,"region member can change pose");
                    lastPose=pose();
                    region.setFlag(custom,StateFlag.State.DENY);
                }
                case 3 -> {
                    check(pose()==lastPose,"custom deny blocks member");
                    region.setFlag(custom,StateFlag.State.ALLOW);
                    region.setFlag(Flags.INTERACT,StateFlag.State.DENY);
                }
                case 4 -> {
                    check(pose()==lastPose,"native interact deny blocks member");
                    region.setFlag(Flags.INTERACT,null);
                    overlap=new ProtectedCuboidRegion("sas_overlap",BlockVector3.at(9,99,7),BlockVector3.at(11,103,9));
                    overlap.getMembers().addPlayer(p.getUniqueId());
                    overlap.setFlag(custom,StateFlag.State.DENY);
                    manager.addRegion(overlap);
                }
                case 5 -> {
                    check(pose()==lastPose,"equal-priority overlapping deny wins");
                    region.setPriority(10);
                }
                case 6 -> {
                    check(pose()==(lastPose+1)%13,"higher-priority allow beats lower custom deny");
                    lastPose=pose();
                    region.getMembers().removePlayer(p.getUniqueId());
                }
                case 7 -> {
                    check(pose()==lastPose,"custom allow does not bypass native build protection");
                    region.getMembers().addPlayer(p.getUniqueId());
                    region.setFlag(custom,StateFlag.State.DENY);
                    p.getInventory().setItemInMainHand(ItemStack.of(Material.TORCH,5));
                }
                case 8 -> {
                    check(p.getInventory().getItemInMainHand().getAmount()==5 &&
                        stand.getItem(EquipmentSlot.OFF_HAND).isEmpty() && stand.getItem(EquipmentSlot.HAND).isEmpty(),
                        "custom deny prevents hand item transfer");
                    region.setFlag(custom,StateFlag.State.ALLOW);
                }
                case 9 -> {
                    check(p.getInventory().getItemInMainHand().getAmount()==4 &&
                        stand.getItem(EquipmentSlot.OFF_HAND).getType()==Material.TORCH,
                        "allowed member can equip one item");
                    p.getInventory().clear();
                    region.getMembers().removePlayer(p.getUniqueId());
                    region.getOwners().addPlayer(p.getUniqueId());
                }
                case 10 -> {
                    check(pose()==(lastPose+1)%13,"owner can change pose");
                    stand.remove();
                    manager.removeRegion(region.getId());
                    manager.removeRegion(overlap.getId());
                    // The original clicked block is outside this region. Only the
                    // opposite corner of the jumbo footprint is protected.
                    overlap=new ProtectedCuboidRegion("jumbo_corner",BlockVector3.at(11,100,9),BlockVector3.at(11,103,9));
                    manager.addRegion(overlap);
                    ItemStack[] matrix=new ItemStack[9];
                    java.util.Arrays.fill(matrix,ItemStack.empty());
                    matrix[0]=ItemStack.of(Material.ARMOR_STAND);
                    matrix[1]=ItemStack.of(Material.CRIMSON_FUNGUS);
                    jumbo=Bukkit.craftItemResult(matrix,world).getResult();
                    p.getInventory().setItemInMainHand(jumbo.clone());
                }
                case 11 -> {
                    check(p.getInventory().getItemInMainHand().isSimilar(jumbo)
                        && world.getNearbyEntities(new Location(world,11,100,9),1,4,1).stream().noneMatch(e->e instanceof ArmorStand),
                        "protected opposite footprint corner denies jumbo placement without consuming item");
                    overlap.getMembers().addPlayer(p.getUniqueId());
                }
                case 12 -> {
                    stand=world.getNearbyEntities(new Location(world,11,100,9),1,4,1).stream()
                        .filter(ArmorStand.class::isInstance).map(ArmorStand.class::cast).findFirst().orElseThrow();
                    check(stand.getAttribute(org.bukkit.attribute.Attribute.SCALE).getValue()==2
                        && p.getInventory().getItemInMainHand().isEmpty(),"member can place jumbo across region corner");
                    overlap.setFlag(custom,StateFlag.State.DENY);
                    lastPose=pose();
                }
                case 13 -> {
                    check(pose()==lastPose,"opposite footprint corner custom deny prevents jumbo pose edit");
                    overlap.setFlag(custom,StateFlag.State.ALLOW);
                }
                case 14 -> {
                    check(pose()==(lastPose+1)%13,"allowed jumbo pose edit");
                    getLogger().info("WG_PASS ALL_WORLDGUARD_TESTS");
                    Bukkit.getScheduler().runTaskLater(this,Bukkit::shutdown,10);
                }
                default -> throw new AssertionError("unexpected command");
            }
            getLogger().info("WG_PASS STEP "+stage);
        }catch(Throwable t){fail(t);}
        return true;
    }
}
