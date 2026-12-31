package sas.regression;
import java.nio.file.*;
import org.bukkit.*;
import org.bukkit.block.Dispenser;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.ArmorStand;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.EulerAngle;

public final class LegacyAudit extends JavaPlugin {
    private final NamespacedKey managed=new NamespacedKey("simplearmorstand","managed");
    private final NamespacedKey pose=new NamespacedKey("simplearmorstand","pose");
    private final NamespacedKey pending=new NamespacedKey("simplearmorstand","pose_pending");
    private final NamespacedKey power=new NamespacedKey("simplearmorstand","last_power");
    private final EulerAngle custom=new EulerAngle(.25,.5,.75);
    private World world;
    private Path stage;
    private void check(boolean b,String what) {
        if(!b) throw new AssertionError(what);
        getLogger().info("LEGACY_PASS "+what);
    }
    private void fail(Throwable t) {
        getLogger().severe("LEGACY_FAIL "+t);
        t.printStackTrace();
        Bukkit.shutdown();
    }
    @Override public void onEnable() {
        Bukkit.getScheduler().runTaskLater(this,()->{
            try {
                world=Bukkit.getWorlds().getFirst();
                stage=getDataFolder().toPath().resolve("stage");
                Files.createDirectories(stage.getParent());
                int phase=Files.exists(stage)?Integer.parseInt(Files.readString(stage)):0;
                if(phase==0) seed();
                else if(phase==1) verifyAndPlace();
                else if(phase==2) verifyRestart();
                else throw new AssertionError("unknown stage");
            }catch(Throwable t){fail(t);}
        },10);
    }
    Location pos(int x,int z){return new Location(world,x+.5,100,z+.5);}
    void floor(int x,int z){
        world.getBlockAt(x,99,z).setType(Material.STONE,false);
        world.getBlockAt(x,100,z).setType(Material.AIR,false);
        world.getBlockAt(x,101,z).setType(Material.AIR,false);
    }
    ArmorStand make(String tag,int x,int z,boolean arms,boolean small) {
        floor(x,z);
        return world.spawn(pos(x,z),ArmorStand.class,s->{
            s.addScoreboardTag(tag);s.setGravity(false);s.setArms(arms);s.setSmall(small);
            s.setHeadPose(custom);s.setItem(EquipmentSlot.HEAD,ItemStack.of(Material.IRON_HELMET));
        });
    }
    ArmorStand find(String tag,int x,int z){
        return java.util.Arrays.stream(world.getChunkAt(x>>4,z>>4).getEntities())
            .filter(ArmorStand.class::isInstance).map(ArmorStand.class::cast)
            .filter(s->s.getScoreboardTags().contains(tag)).findFirst().orElseThrow();
    }
    void finish(int phase)throws Exception{
        Files.writeString(stage,Integer.toString(phase));
        world.save();
        Bukkit.shutdown();
    }
    void seed()throws Exception{
        check(Bukkit.getPluginManager().getPlugin("SimpleArmorStand")==null,"seed world before installation");
        world.setSpawnLocation(0,100,0);
        world.setChunkForceLoaded(0,0,true);
        make("legacy_plain",4,4,false,false);
        var armed=make("legacy_armed",6,4,true,true);
        armed.setItem(EquipmentSlot.HAND,ItemStack.of(Material.IRON_SWORD));
        armed.getPersistentDataContainer().set(pose,PersistentDataType.INTEGER,5);
        armed.getPersistentDataContainer().set(power,PersistentDataType.INTEGER,0);
        make("legacy_distant",160,160,false,false);
        world.getBlockAt(7,100,4).setType(Material.REDSTONE_BLOCK);
        check(!find("legacy_plain",4,4).hasArms(),"original armless stand");
        finish(1);
    }
    boolean poseMatches(ArmorStand s){
        EulerAngle a=s.getHeadPose();
        return Math.abs(a.getX()-custom.getX())<1e-5 && Math.abs(a.getY()-custom.getY())<1e-5 && Math.abs(a.getZ()-custom.getZ())<1e-5;
    }
    void verifyPlain(ArmorStand s,String label){
        check(!s.hasArms()&&!s.isSmall()&&!s.getPersistentDataContainer().has(managed)
            &&!s.getPersistentDataContainer().has(power)&&!s.getPersistentDataContainer().has(pose)
            &&poseMatches(s)&&s.getItem(EquipmentSlot.HEAD).getType()==Material.IRON_HELMET,label);
    }
    void verifyExisting(){
        verifyPlain(find("legacy_plain",4,4),"existing loaded stand unchanged");
        var s=find("legacy_armed",6,4);
        check(s.hasArms()&&s.isSmall()&&poseMatches(s)
            &&s.getItem(EquipmentSlot.HEAD).getType()==Material.IRON_HELMET
            &&s.getItem(EquipmentSlot.HAND).getType()==Material.IRON_SWORD
            &&!s.getPersistentDataContainer().has(managed)
            &&s.getPersistentDataContainer().getOrDefault(pose,PersistentDataType.INTEGER,-1)==5
            &&s.getPersistentDataContainer().getOrDefault(power,PersistentDataType.INTEGER,-1)==0,
            "existing armed mini with v1.0.0 PDC and redstone unchanged");
        verifyPlain(find("legacy_distant",160,160),"existing distant chunk stand unchanged");
    }
    void verifyAndPlace()throws Exception{
        check(Bukkit.getPluginManager().isPluginEnabled("SimpleArmorStand"),"plugin enabled on saved world");
        verifyExisting();
        floor(10,10);
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(),"summon minecraft:armor_stand 10.5 100 10.5 {ShowArms:0b,NoGravity:1b,Tags:[\"legacy_command\"]}");
        var summoned=find("legacy_command",10,10);
        check(!summoned.hasArms()&&!summoned.getPersistentDataContainer().has(managed),"command summon preserves NBT");
        floor(12,12);
        var b=world.getBlockAt(12,100,11);
        b.setType(Material.DISPENSER);
        var d=(Directional)b.getBlockData();d.setFacing(BlockFace.SOUTH);b.setBlockData(d,true);
        ((Dispenser)b.getState()).getInventory().setItem(0,ItemStack.of(Material.ARMOR_STAND));
        world.getBlockAt(13,100,11).setType(Material.REDSTONE_BLOCK);
        Bukkit.getScheduler().runTaskLater(this,()->{
            try{
                verifyExisting();
                var target=world.getNearbyEntities(pos(12,12),.9,1,.9).stream().filter(ArmorStand.class::isInstance).map(ArmorStand.class::cast).findFirst().orElseThrow();
                check(target.hasArms()&&target.getPersistentDataContainer().getOrDefault(managed,PersistentDataType.BYTE,(byte)0)==1,"new dispenser stand marked");
                target.addScoreboardTag("new_managed");
                target.setGravity(false);
                b.setType(Material.AIR);
                world.getBlockAt(13,100,11).setType(Material.AIR);
                Bukkit.getScheduler().runTaskLater(this,()->{
                    try {
                        target.setHeadPose(custom);
                        // Simulate a saved transition just before its next tick. Only the
                        // explicitly managed fixture should resume, never an unmanaged entity.
                        var pendingStand=make("pending_managed",14,14,true,false);
                        pendingStand.getPersistentDataContainer().set(managed,PersistentDataType.BYTE,(byte)1);
                        pendingStand.getPersistentDataContainer().set(pose,PersistentDataType.INTEGER,1);
                        pendingStand.getPersistentDataContainer().set(pending,PersistentDataType.BYTE,(byte)1);
                        var unmanagedPending=make("pending_unmanaged",15,14,false,false);
                        unmanagedPending.getPersistentDataContainer().set(pose,PersistentDataType.INTEGER,1);
                        unmanagedPending.getPersistentDataContainer().set(pending,PersistentDataType.BYTE,(byte)1);
                        finish(2);
                    }catch(Throwable t){fail(t);}
                },10);
            }catch(Throwable t){fail(t);}
        },30);
    }
    void verifyRestart()throws Exception{
        verifyExisting();
        var target=find("new_managed",12,12);
        check(target.hasArms()&&target.getPersistentDataContainer().getOrDefault(managed,PersistentDataType.BYTE,(byte)0)==1&&poseMatches(target),"new stand flags and custom pose persist across restart");
        world.getBlockAt(13,100,12).setType(Material.REDSTONE_BLOCK);
        Bukkit.getScheduler().runTaskLater(this,()->{
            try {
                check(target.getPersistentDataContainer().getOrDefault(power,PersistentDataType.INTEGER,-1)==15,"managed stand redstone resumes after restart");
                verifyExisting();
                var resumed=find("pending_managed",14,14);
                check(!resumed.getPersistentDataContainer().has(pending) &&
                      Math.abs(resumed.getHeadPose().getX())<1e-5 &&
                      Math.abs(resumed.getHeadPose().getY())<1e-5 &&
                      Math.abs(resumed.getHeadPose().getZ())<1e-5,
                      "explicit pending managed transition resumes");
                var untouched=find("pending_unmanaged",15,14);
                check(!untouched.hasArms() && poseMatches(untouched) && !untouched.getPersistentDataContainer().has(managed)
                      && untouched.getPersistentDataContainer().has(pending),"unmanaged pending marker never adopted");
                getLogger().info("LEGACY_PASS ALL_LEGACY_TESTS");
                finish(3);
            }catch(Throwable t){fail(t);}
        },20);
    }
}
