package sas.jumbo;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Barrel;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.ArmorStand;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class JumboRestartAudit extends JavaPlugin {
    final NamespacedKey jumbo=new NamespacedKey("simplearmorstand","jumbo");
    final NamespacedKey managed=new NamespacedKey("simplearmorstand","managed");
    final NamespacedKey power=new NamespacedKey("simplearmorstand","last_power");
    final NamespacedKey pose=new NamespacedKey("simplearmorstand","pose");
    World world; ArmorStand stand;
    void check(boolean result,String msg){
        if(!result)throw new AssertionError(msg);
        getLogger().info("JUMBO_PASS "+msg);
    }
    void fail(Throwable e){getLogger().severe("JUMBO_FAIL "+e);e.printStackTrace();Bukkit.shutdown();}
    void later(Runnable action){Bukkit.getScheduler().runTaskLater(this,()->{try{action.run();}catch(Throwable e){fail(e);}},12);}
    void checkPower(int expected){
        int actual=stand.getPersistentDataContainer().getOrDefault(power,PersistentDataType.INTEGER,-1);
        check(actual==expected && stand.getPersistentDataContainer().getOrDefault(pose,PersistentDataType.INTEGER,-1)==Math.clamp(expected-1,0,12),
            "jumbo signal "+expected+" precise pose (actual "+actual+")");
    }
    @Override public void onEnable(){later(()->{
        world=Bukkit.getWorlds().getFirst();world.setChunkForceLoaded(0,0,true);
        stand=java.util.Arrays.stream(world.getChunkAt(0,0).getEntities()).filter(ArmorStand.class::isInstance).map(ArmorStand.class::cast)
            .filter(a->a.getPersistentDataContainer().has(jumbo,PersistentDataType.BYTE)).findFirst().orElseThrow();
        check(stand.getAttribute(Attribute.SCALE).getValue()==2 && stand.hasArms() && !stand.isSmall() &&
            stand.getPersistentDataContainer().has(managed,PersistentDataType.BYTE) &&
            Math.abs(stand.getLocation().getX()-11)<.01 && Math.abs(stand.getLocation().getZ()-9)<.01 &&
            stand.getPersistentDataContainer().getOrDefault(pose,PersistentDataType.INTEGER,-1)==1,
            "native jumbo persists size marker placement and previously selected pose after restart");
        corner(0);
    });}
    void corner(int n){
        if(n==4){setupComparator();return;}
        int x=10+(n/2),z=8+n%2;
        world.getBlockAt(x,99,z).setType(Material.REDSTONE_BLOCK);
        later(()->{checkPower(15);check(true,"foot corner "+x+","+z);
            world.getBlockAt(x,99,z).setType(Material.STONE);
            later(()->{checkPower(0);corner(n+1);});
        });
    }
    void setupComparator(){
        world.getBlockAt(12,99,8).setType(Material.STONE);
        world.getBlockAt(13,99,8).setType(Material.STONE);
        var b=world.getBlockAt(13,100,8);b.setType(Material.BARREL);
        var comp=world.getBlockAt(12,100,8);comp.setType(Material.COMPARATOR);
        var d=(Directional)comp.getBlockData();d.setFacing(BlockFace.EAST);comp.setBlockData(d,true);
        later(()->sweep(0,b));
    }
    void sweep(int n,org.bukkit.block.Block b){
        var inv=((Barrel)b.getState()).getInventory();inv.clear();
        int total=n==0?0:n==15?27*64:(int)Math.floor((n-1)*27*64/14.0)+1;
        for(int slot=0;total>0;slot++){int amount=Math.min(total,64);inv.setItem(slot,ItemStack.of(Material.STONE,amount));total-=amount;}
        later(()->{
            checkPower(n);
            if(n==8){
                world.getBlockAt(10,99,9).setType(Material.REDSTONE_BLOCK);
                later(()->{checkPower(15);world.getBlockAt(10,99,9).setType(Material.STONE);
                    later(()->{checkPower(8);check(true,"strongest signal wins across two inputs");sweep(9,b);});
                });
            }else if(n<15)sweep(n+1,b);
            else {inv.clear();later(()->{checkPower(0);check(true,"ALL_JUMBO_RESTART_TESTS");Bukkit.shutdown();});}
        });
    }
}
