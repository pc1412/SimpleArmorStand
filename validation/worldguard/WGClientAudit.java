package sas.worldguard;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;

public final class WGClientAudit implements ClientModInitializer {
    int ticks, joined, stage=-1, elapsed, sequence;
    boolean connected;
    public void onInitializeClient(){ClientTickEvents.END_CLIENT_TICK.register(this::tick);}
    void command(Minecraft c,int n){c.getConnection().sendCommand("wgcheck "+n);System.out.println("WG_CLIENT_COMMAND "+n);}
    void click(Minecraft c,boolean equip){
        ArmorStand nearest=null;double best=100;
        for(var e:c.level.entitiesForRendering())if(e instanceof ArmorStand a){
            double d=a.distanceToSqr(c.player); if(d<best){best=d;nearest=a;}
        }
        if(nearest==null)throw new AssertionError("test fixture not in range");
        c.getConnection().send(new ServerboundInteractPacket(nearest.getId(),
            InteractionHand.MAIN_HAND,new Vec3(equip?.14:0,1.0,.23),!equip));
    }
    void tick(Minecraft c){
        ticks++;c.options.pauseOnLostFocus=false;
        try{
            if(!connected && ticks==100 && !(c.gui.screen() instanceof TitleScreen))c.gui.setScreen(new TitleScreen());
            if(!connected && c.gui.screen() instanceof TitleScreen && ticks>35){
                connected=true;var address=ServerAddress.parseString("127.0.0.1:25593");
                ConnectScreen.startConnecting(c.gui.screen(),c,address,new ServerData("WG audit","127.0.0.1:25593",ServerData.Type.OTHER),false,null);
            }
            if(c.player==null||c.level==null||c.getConnection()==null)return;
            joined++;
            if(stage==-1&&joined>30){command(c,0);stage=0;elapsed=0;return;}
            elapsed++;
            if(stage>=0&&stage<14){
                // Allow the region query cache to expire after each region update.
                if(elapsed==50){
                    if(stage==10||stage==11)c.getConnection().send(new net.minecraft.network.protocol.game.ServerboundUseItemOnPacket(InteractionHand.MAIN_HAND,
                        new net.minecraft.world.phys.BlockHitResult(new Vec3(10.5,100,8.5),net.minecraft.core.Direction.UP,new net.minecraft.core.BlockPos(10,99,8),false),++sequence));
                    else click(c,stage==7||stage==8);
                }
                if(elapsed>=78){command(c,stage+1);stage++;elapsed=0;}
            }
        }catch(Throwable t){t.printStackTrace();System.out.println("WG_CLIENT_FAIL");c.stop();}
    }
}
