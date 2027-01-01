package sas.audit;

import com.destroystokyo.paper.inventory.meta.ArmorStandMeta;
import java.util.Arrays;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.util.EulerAngle;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Barrel;
import org.bukkit.block.Dispenser;
import org.bukkit.block.data.Directional;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.entity.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class AuditPlugin extends JavaPlugin implements Listener {
    private World world;
    private ArmorStand target, miniStand, jumboStand;
    private ItemStack mini, jumbo;
    private Player player;
    private boolean deny, denied, cancelPlacement;
    private int expectedStage;
    private final NamespacedKey poseKey = new NamespacedKey("simplearmorstand","pose");
    private final NamespacedKey powerKey = new NamespacedKey("simplearmorstand","last_power");
    private final NamespacedKey jumboKey = new NamespacedKey("simplearmorstand","jumbo");
    private final NamespacedKey miniKey = new NamespacedKey("simplearmorstand","mini");
    private final NamespacedKey managedKey = new NamespacedKey("simplearmorstand","managed");
    private int dropTests;
    private int intermediateFrames;
    private YamlConfiguration presets;
    private final NamespacedKey pendingKey = new NamespacedKey("simplearmorstand","pose_pending");
    private EulerAngle[] angles(ArmorStand a) {
        return new EulerAngle[]{a.getHeadPose(),a.getBodyPose(),a.getLeftArmPose(),a.getRightArmPose(),a.getLeftLegPose(),a.getRightLegPose()};
    }
    private boolean matches(ArmorStand a,int index) {
        String[] parts={"head","body","left-arm","right-arm","left-leg","right-leg"};
        EulerAngle[] current=angles(a);
        for(int i=0;i<parts.length;i++){
            var expected=presets.getDoubleList("poses."+index+"."+parts[i]);
            if(expected.size()!=3) return false;
            double[] got={current[i].getX(),current[i].getY(),current[i].getZ()};
            for(int j=0;j<3;j++)
                if(Math.abs(Math.IEEEremainder(got[j]-Math.toRadians(expected.get(j)),2*Math.PI))>1e-5) return false;
        }
        return true;
    }
    boolean managed(ArmorStand s) {
        return s.getPersistentDataContainer().getOrDefault(managedKey,PersistentDataType.BYTE,(byte)0)==(byte)1;
    }
    @Override public void onEnable() {
        Bukkit.getPluginManager().registerEvents(this,this);
        getCommand("sascheck").setExecutor(this::command);
        Bukkit.getScheduler().runTaskLater(this,this::prepare,5);
    }
    void pass(String msg) { getLogger().info("SAS_PASS "+msg); }
    void verify(boolean condition,String msg) {
        if (!condition) throw new AssertionError(msg);
        pass(msg);
    }
    void fail(Throwable e) {
        getLogger().severe("SAS_FAIL "+e);
        e.printStackTrace();
        Bukkit.getScheduler().runTaskLater(this,Bukkit::shutdown,5);
    }
    void prepare() {
        try {
            world=Bukkit.getWorlds().getFirst();
            var plugin=Bukkit.getPluginManager().getPlugin("SimpleArmorStand");
            presets=YamlConfiguration.loadConfiguration(new java.io.File(plugin.getDataFolder(),"poses.yml"));
            Bukkit.getScheduler().runTaskTimer(this,()->{
                if(target!=null && target.isValid() && target.getPersistentDataContainer().has(pendingKey)
                    && pose(target)>=0 && !matches(target,pose(target))) intermediateFrames++;
            },1,1);
            world.setChunkForceLoaded(0,0,true);
            for (int x=4;x<=14;x++) for (int z=4;z<=14;z++) {
                world.getBlockAt(x,99,z).setType(Material.STONE,false);
                for (int y=100;y<=103;y++) world.getBlockAt(x,y,z).setType(Material.AIR,false);
            }
            world.setSpawnLocation(10,100,11);
            for (var e:world.getNearbyEntities(new Location(world,9,101,9),8,5,8))
                if (e instanceof ArmorStand || e instanceof Item) e.remove();
            var matrix = new ItemStack[9];
            Arrays.fill(matrix,ItemStack.empty());
            matrix[0]=ItemStack.of(Material.ARMOR_STAND); matrix[1]=ItemStack.of(Material.WARPED_FUNGUS);
            var result=Bukkit.craftItemResult(matrix,world);
            mini=result.getResult();
            verify(mini.getType()==Material.ARMOR_STAND && mini.getPersistentDataContainer().has(miniKey,PersistentDataType.BYTE),
                    "shapeless shrink PDC");
            var meta=(ArmorStandMeta) mini.getItemMeta();
            verify(meta.isSmall() && meta.shouldShowArms(),"mini native entity meta");
            matrix[0]=mini.clone(); matrix[1]=ItemStack.of(Material.RED_MUSHROOM);
            var grown=Bukkit.craftItemResult(matrix,world).getResult();
            verify(grown.isSimilar(ItemStack.of(Material.ARMOR_STAND)),"shapeless grow");
            matrix[1]=ItemStack.of(Material.WARPED_FUNGUS);
            verify(Bukkit.getCraftingRecipe(matrix,world)==null,"mini cannot shrink again");
            matrix[0]=ItemStack.of(Material.ARMOR_STAND); matrix[1]=ItemStack.of(Material.CRIMSON_FUNGUS);
            jumbo=Bukkit.craftItemResult(matrix,world).getResult();
            verify(jumbo.getType()==Material.ARMOR_STAND && jumbo.getPersistentDataContainer().has(jumboKey,PersistentDataType.BYTE),"normal + crimson produces jumbo");
            matrix[0]=jumbo.clone(); matrix[1]=ItemStack.of(Material.RED_MUSHROOM);
            verify(Bukkit.craftItemResult(matrix,world).getResult().isSimilar(ItemStack.of(Material.ARMOR_STAND)),"jumbo + red mushroom restores normal");
            matrix[1]=ItemStack.of(Material.WARPED_FUNGUS);
            verify(Bukkit.getCraftingRecipe(matrix,world)==null,"jumbo cannot directly shrink to mini");
            matrix[1]=ItemStack.of(Material.CRIMSON_FUNGUS);
            verify(Bukkit.getCraftingRecipe(matrix,world)==null,"jumbo cannot grow again");
            // A plugin-spawned stand must never be adopted; use native dispenser placement for target.
            ArmorStand unmanaged=world.spawn(new Location(world,5.5,100,5.5),ArmorStand.class);
            verify(!unmanaged.hasArms() && !managed(unmanaged),"plugin spawn remains unmanaged");
            unmanaged.remove();
            Block targetDisp=world.getBlockAt(10,100,7);
            targetDisp.setType(Material.DISPENSER);
            Directional targetDir=(Directional)targetDisp.getBlockData();
            targetDir.setFacing(BlockFace.SOUTH); targetDisp.setBlockData(targetDir,true);
            ((Dispenser)targetDisp.getState()).getInventory().setItem(0,ItemStack.of(Material.ARMOR_STAND));
            world.getBlockAt(11,100,7).setType(Material.REDSTONE_BLOCK);
            
            ArmorStand marker=world.spawn(new Location(world,5.5,100,5.5),ArmorStand.class,s->{s.setMarker(true);s.setVisible(false);});
            verify(!marker.hasArms(),"marker/invisible untouched");
            marker.remove();
            ArmorStand invul=world.spawn(new Location(world,5.5,100,5.5),ArmorStand.class,s->s.setInvulnerable(true));
            verify(!invul.hasArms(),"invulnerable untouched");
            invul.remove();
            // Test an actual analogue comparator feeding the target (no fabricated power).
            Block barrel=world.getBlockAt(8,100,8);
            barrel.setType(Material.BARREL);
            Block comp=world.getBlockAt(9,100,8);
            comp.setType(Material.COMPARATOR);
            Directional data=(Directional)comp.getBlockData();
            data.setFacing(BlockFace.WEST);
            comp.setBlockData(data,true);
            Bukkit.getScheduler().runTaskLater(this,()->{
                try {
                    target=world.getNearbyEntities(new Location(world,10.5,100,8.5),.8,1,.8).stream()
                        .filter(ArmorStand.class::isInstance).map(ArmorStand.class::cast).findFirst().orElseThrow();
                    verify(managed(target)&&target.hasArms(),"ordinary dispenser placement managed");
                    world.getBlockAt(11,100,7).setType(Material.AIR);
                    targetDisp.setType(Material.AIR);
                    checkStrength(0,barrel);
                }catch(Throwable t){fail(t);}
            },20);
        } catch(Throwable e){fail(e);}
    }
    void checkStrength(int strength,Block barrel) {
        try {
            // Comparator formula: empty=0, otherwise floor(1+14*fullness).
            var inv=((Barrel)barrel.getState()).getInventory();
            inv.clear();
            int total=strength==0?0:strength==15?27*64:(int)Math.floor((strength-1)*27*64/14.0)+1;
            for(int slot=0;total>0;slot++){
                int n=Math.min(total,64);
                inv.setItem(slot,ItemStack.of(Material.STONE,n));
                total-=n;
            }
            Bukkit.getScheduler().runTaskLater(this,()->{
                try{
                    if(strength==0) verify(target.hasArms()&&!target.isSmall(),"normal stand auto arms");
                    int seen=target.getPersistentDataContainer().getOrDefault(powerKey,PersistentDataType.INTEGER,-99);
                    verify(seen==strength,"redstone comparator strength "+strength+" (actual "+seen+")");
                    if(strength>0) {
                        int index=Math.min(12,Math.max(0,strength-1));
                        verify(pose(target)==index,"redstone pose at "+strength);
                        verify(matches(target,index) && !target.getPersistentDataContainer().has(pendingKey),"all six final joint angles at "+strength);
                    }
                    if(strength<15) checkStrength(strength+1,barrel);
                    else {
                        inv.clear();
                        Bukkit.getScheduler().runTaskLater(this,()->{
                            try{
                                verify(pose(target)==0 && target.getPersistentDataContainer().get(powerKey,PersistentDataType.INTEGER)==0,"falling edge resets pose");
                                world.getBlockAt(9,100,8).setType(Material.AIR);
                                barrel.setType(Material.AIR);
                                verify(matches(target,0),"falling edge final angles");
                                verify(intermediateFrames>0,"observed intermediate pose frames before final angles");
                                pass("SERVER_READY");
                            }catch(Throwable e){fail(e);}
                        },10);
                    }
                }catch(Throwable e){fail(e);}
            },10);
        } catch(Throwable e){fail(e);}
    }
    ArmorStand findJumbo(){
        return world.getNearbyEntities(new Location(world,11,100,9),1.1,4,1.1).stream()
            .filter(ArmorStand.class::isInstance).map(ArmorStand.class::cast)
            .filter(a->a.getPersistentDataContainer().has(jumboKey,PersistentDataType.BYTE)).findFirst().orElse(null);
    }
    int pose(ArmorStand stand) { return stand.getPersistentDataContainer().getOrDefault(poseKey,PersistentDataType.INTEGER,-1); }
    void held(Material m,int n){player.getInventory().setItemInMainHand(ItemStack.of(m,n));}
    void empty(){player.getInventory().setItemInMainHand(ItemStack.empty());}
    boolean is(ArmorStand stand,EquipmentSlot slot,Material m,int n){
        var item=stand.getItem(slot);
        return item.getType()==m && item.getAmount()==n;
    }
    boolean command(CommandSender who,Command cmd,String label,String[] args){
        if(!(who instanceof Player p)|| !p.getName().equals("SASTest")) return false;
        try {
            if(args.length!=1) throw new AssertionError("bad test command");
            int stage=Integer.parseInt(args[0]);
            if(stage!=expectedStage) throw new AssertionError("expected stage "+expectedStage+" got "+stage);
            switch(stage) {
                case 0 -> {
                    player=p;
                    p.setGameMode(GameMode.SURVIVAL);p.getInventory().clear();
                    p.teleport(new Location(world,10.5,100,11.2,180,0));
                    held(Material.IRON_SWORD,1);
                }
                case 1 -> {
                    verify(is(target,EquipmentSlot.HAND,Material.IRON_SWORD,1)&&p.getInventory().getItemInMainHand().isEmpty(),"right hand actual packet equip/consume");
                    held(Material.TORCH,32);
                }
                case 2 -> {
                    verify(is(target,EquipmentSlot.OFF_HAND,Material.TORCH,1)&&p.getInventory().getItemInMainHand().getAmount()==31,"left hand actual packet single from stack");
                    verify(is(target,EquipmentSlot.HAND,Material.IRON_SWORD,1),"right hand independent");
                    empty();
                }
                case 3 -> {
                    verify(target.getItem(EquipmentSlot.OFF_HAND).isEmpty()&&p.getInventory().getItemInMainHand().getType()==Material.TORCH,"retrieve left hand");
                    held(Material.IRON_PICKAXE,1);
                }
                case 4 -> {
                    verify(is(target,EquipmentSlot.HAND,Material.IRON_PICKAXE,1)&&p.getInventory().getItemInMainHand().getType()==Material.IRON_SWORD,"atomic swap right hand");
                    held(Material.TORCH,5);
                }
                case 5 -> {
                    verify(is(target,EquipmentSlot.HAND,Material.IRON_PICKAXE,1)&&p.getInventory().getItemInMainHand().getAmount()==5,"occupied slot rejects stacked replacement");
                    empty();
                }
                case 6 -> {
                    verify(pose(target)==1 && matches(target,1),"sneak pose advances once with duplicate offhand packet");
                }
                case 7 -> {
                    verify(pose(target)==0 && matches(target,0),"all 13 poses cycle");
                    deny=true;
                    held(Material.DIAMOND,1);
                }
                case 8 -> {
                    verify(denied&&target.getItem(EquipmentSlot.OFF_HAND).isEmpty()&&p.getInventory().getItemInMainHand().getType()==Material.DIAMOND,"manipulation protection cancellation");
                    deny=false;
                    target.addEquipmentLock(EquipmentSlot.OFF_HAND,ArmorStand.LockType.ADDING_OR_CHANGING);
                }
                case 9 -> {
                    verify(target.getItem(EquipmentSlot.OFF_HAND).isEmpty()&&p.getInventory().getItemInMainHand().getType()==Material.DIAMOND,"equipment lock honored");
                    target.removeEquipmentLock(EquipmentSlot.OFF_HAND,ArmorStand.LockType.ADDING_OR_CHANGING);
                    target.remove();
                    p.getInventory().setItemInMainHand(mini.clone());
                    cancelPlacement=true;
                }
                case 10 -> {
                    verify(world.getNearbyEntities(new Location(world,10.5,100,8.5),1,2,1).stream().noneMatch(e->e instanceof ArmorStand)
                           && p.getInventory().getItemInMainHand().isSimilar(mini),"placement protection cancellation keeps mini item");
                    cancelPlacement=false;
                }
                case 11 -> {
                    miniStand=world.getNearbyEntities(new Location(world,10.5,100,8.5),1,2,1).stream()
                        .filter(ArmorStand.class::isInstance).map(ArmorStand.class::cast).findFirst().orElseThrow();
                    verify(managed(miniStand)&&miniStand.isSmall()&&miniStand.hasArms()&&p.getInventory().getItemInMainHand().isEmpty(),"native mini placement by non-op player");
                    // Preserve equipment which happens to also be an armour stand item.
                    miniStand.setItem(EquipmentSlot.HAND,ItemStack.of(Material.ARMOR_STAND));
                }
                case 12 -> {
                    verify(!miniStand.isValid()&&dropTests==1,"mini recovery native break, separate equipment drop");
                    Block disp=world.getBlockAt(7,100,7);
                    disp.setType(Material.DISPENSER);
                    Directional d=(Directional)disp.getBlockData(); d.setFacing(BlockFace.EAST);disp.setBlockData(d,true);
                    ((Dispenser)disp.getState()).getInventory().setItem(0,mini.clone());
                    world.getBlockAt(7,100,6).setType(Material.REDSTONE_BLOCK);
                    Bukkit.getScheduler().runTaskLater(this,()->{
                        try {
                            var spawned=world.getNearbyEntities(new Location(world,8.5,100,7.5),0.8,1,0.8).stream()
                                .filter(ArmorStand.class::isInstance).map(ArmorStand.class::cast).findFirst().orElseThrow();
                            verify(managed(spawned)&&spawned.isSmall()&&spawned.hasArms(),"mini dispenser placement");
                            verify(((Dispenser)disp.getState()).getInventory().getItem(0)==null,"dispenser consumes exactly one");
                            pass("DISPENSER_READY");
                        }catch(Throwable e){fail(e);}
                    },20);
                    held(Material.ARMOR_STAND,1);
                }
                case 13 -> {
                    var placed=world.getNearbyEntities(new Location(world,12.5,100,8.5),.8,1,.8).stream()
                        .filter(ArmorStand.class::isInstance).map(ArmorStand.class::cast).findFirst().orElseThrow();
                    verify(managed(placed)&&placed.hasArms()&&!placed.isSmall()&&p.getInventory().getItemInMainHand().isEmpty(),"ordinary native player placement managed");
                    placed.remove();
                    // Prevent the previously placed mini dispenser test fixture obstructing jumbo.
                    world.getNearbyEntities(new Location(world,8.5,100,7.5),.8,1,.8).stream()
                        .filter(ArmorStand.class::isInstance).forEach(Entity::remove);
                    p.getInventory().setItemInMainHand(jumbo.clone());
                    world.getBlockAt(11,103,9).setType(Material.STONE);
                }
                case 14 -> {
                    verify(p.getInventory().getItemInMainHand().isSimilar(jumbo)&&findJumbo()==null,"jumbo obstructed opposite corner preserves item");
                    world.getBlockAt(11,103,9).setType(Material.AIR);
                }
                case 15 -> {
                    jumboStand=findJumbo();
                    verify(jumboStand!=null&&managed(jumboStand)&&jumboStand.hasArms()&&!jumboStand.isSmall()
                        && Math.abs(jumboStand.getAttribute(org.bukkit.attribute.Attribute.SCALE).getValue()-2)<.00001
                        && Math.abs(jumboStand.getHeight()-3.95)<.05 
                        && Math.abs(jumboStand.getLocation().getX()-11)<.01 && Math.abs(jumboStand.getLocation().getZ()-9)<.01
                        && p.getInventory().getItemInMainHand().isEmpty(),"jumbo native placement correct scale center and item consumption");
                    held(Material.IRON_SWORD,1);
                }
                case 16 -> {
                    verify(is(jumboStand,EquipmentSlot.HAND,Material.IRON_SWORD,1)&&p.getInventory().getItemInMainHand().isEmpty(),"jumbo right hand");
                    held(Material.TORCH,5);
                }
                case 17 -> {
                    verify(is(jumboStand,EquipmentSlot.OFF_HAND,Material.TORCH,1)&&is(jumboStand,EquipmentSlot.HAND,Material.IRON_SWORD,1)
                        && p.getInventory().getItemInMainHand().getAmount()==4,"jumbo independent left hand");
                    empty();
                }
                case 18 -> {
                    verify(pose(jumboStand)==1 && matches(jumboStand,1),"jumbo manual sneak pose");
                    world.getBlockAt(11,99,9).setType(Material.REDSTONE_BLOCK);
                }
                case 19 -> {
                    verify(jumboStand.getPersistentDataContainer().get(powerKey,PersistentDataType.INTEGER)==15 && pose(jumboStand)==12 && matches(jumboStand,12),"jumbo power from opposite footprint corner");
                    world.getBlockAt(11,99,9).setType(Material.STONE);
                }
                case 20 -> {
                    verify(jumboStand.getPersistentDataContainer().get(powerKey,PersistentDataType.INTEGER)==0 && pose(jumboStand)==0 && matches(jumboStand,0),"jumbo falling edge");
                }
                case 21 -> {
                    verify(!jumboStand.isValid()&&dropTests==2,"jumbo survival break recovered body and hands");
                    pass("ALL_REAL_SERVER_TESTS");
                    Bukkit.getScheduler().runTaskLater(this,Bukkit::shutdown,10);
                }
                default -> throw new AssertionError("unknown stage");
            }
            expectedStage++;
            pass("STEP "+stage);
        }catch(Throwable e){fail(e);}
        return true;
    }
    @EventHandler(priority=EventPriority.LOW)
    public void guard(PlayerArmorStandManipulateEvent e){if(deny&&e.getPlayer().equals(player)){denied=true;e.setCancelled(true);}}
    @EventHandler(priority=EventPriority.LOW)
    public void guardPlace(EntityPlaceEvent e){if(cancelPlacement&&e.getPlayer()!=null&&e.getPlayer().equals(player))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void death(EntityDeathEvent e){
        if(e.getEntity()==jumboStand){
            try{
                long bodies=e.getDrops().stream().filter(i->i.isSimilar(jumbo)).count();
                long sword=e.getDrops().stream().filter(i->i.getType()==Material.IRON_SWORD).count();
                long torch=e.getDrops().stream().filter(i->i.getType()==Material.TORCH).count();
                verify(bodies==1 && sword==1 && torch==1 && e.getDrops().size()==3,"jumbo exact body/hand drop list");
                dropTests++;
            }catch(Throwable t){fail(t);}
            return;
        }
        if(e.getEntity()!=miniStand)return;
        try {
            long minis=e.getDrops().stream().filter(i->i.getPersistentDataContainer().has(miniKey,PersistentDataType.BYTE)).count();
            long normal=e.getDrops().stream().filter(i->i.isSimilar(ItemStack.of(Material.ARMOR_STAND))).count();
            verify(minis==1&&normal==1,"drop list one mini plus one ordinary held item; no duplicates");
            dropTests++;
        }catch(Throwable t){fail(t);}
    }
}
