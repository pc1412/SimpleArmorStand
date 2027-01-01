package sas.audit;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;

public final class ClientAudit implements ClientModInitializer {
    int ticks=0, joined=0, stage=-1, elapsed=0, cycle=0, sequence=0;
    boolean connected=false;
    public void onInitializeClient(){ClientTickEvents.END_CLIENT_TICK.register(this::tick);}
    void command(Minecraft c,int n){c.getConnection().sendCommand("sascheck "+n);System.out.println("SAS_CLIENT_COMMAND "+n);}
    ArmorStand stand(Minecraft c){
        ArmorStand nearest=null;double best=100;
        for(var e:c.level.entitiesForRendering()) if(e instanceof ArmorStand a){
            double d=a.distanceToSqr(c.player);
            if(d<best){best=d;nearest=a;}
        }
        return nearest;
    }
    void click(Minecraft c,double x,boolean sneaking,boolean duplicate){
        ArmorStand a=stand(c);if(a==null)throw new AssertionError("no armor stand in range");
        c.getConnection().send(new ServerboundInteractPacket(a.getId(),InteractionHand.MAIN_HAND,new Vec3(x,1.0,0.23),sneaking));
        if(duplicate)c.getConnection().send(new ServerboundInteractPacket(a.getId(),InteractionHand.OFF_HAND,new Vec3(x,1.0,0.23),sneaking));
    }
    void place(Minecraft c){
        c.getConnection().send(new ServerboundUseItemOnPacket(InteractionHand.MAIN_HAND,
            new BlockHitResult(new Vec3(10.5,100,8.5),Direction.UP,new BlockPos(10,99,8),false),++sequence));
    }
    void tick(Minecraft c){
        ticks++;
        c.options.pauseOnLostFocus=false;
        try{
            if(!connected && ticks==100 && !(c.gui.screen() instanceof TitleScreen))c.gui.setScreen(new TitleScreen());
            if(!connected && c.gui.screen() instanceof TitleScreen && ticks>35){
                connected=true;var address=ServerAddress.parseString("127.0.0.1:25591");
                ConnectScreen.startConnecting(c.gui.screen(),c,address,new ServerData("SAS audit","127.0.0.1:25591",ServerData.Type.OTHER),false,null);
            }
            if(c.player==null||c.level==null||c.getConnection()==null)return;
            joined++;
            // The server completes the analogue sweep before client startup.
            if(stage==-1 && joined>30){command(c,0);stage=0;elapsed=0;return;}
            elapsed++;
            if(stage>=0 && stage<=5 && elapsed==16){
                switch(stage){
                    case 0,3,4 -> click(c,-.14,false,false);
                    case 1,2 -> click(c,.14,false,false);
                    case 5 -> click(c,0,true,true);
                }
            }
            if(stage>=0 && stage<=5 && elapsed==38){command(c,stage+1);stage++;elapsed=0;return;}
            if(stage==6){
                if(elapsed%5==0&&cycle<12){click(c,0,true,true);cycle++;}
                if(cycle==12&&elapsed>=68){command(c,7);stage++;elapsed=0;}
                return;
            }
            if(stage>=7&&stage<=10){
                if(elapsed==16){if(stage<=8)click(c,.14,false,false);else place(c);}
                if(elapsed==40){command(c,stage+1);stage++;elapsed=0;}
                return;
            }
            if(stage==11){
                if(elapsed==16||elapsed==19){
                    ArmorStand a=stand(c);if(a==null)throw new AssertionError("no mini to attack");
                    c.getConnection().send(new ServerboundAttackPacket(a.getId()));
                }
                if(elapsed==42){command(c,12);stage++;elapsed=0;}
            }
            if(stage==12&&elapsed==45)c.getConnection().send(new ServerboundUseItemOnPacket(InteractionHand.MAIN_HAND,
                new BlockHitResult(new Vec3(12.5,100,8.5),Direction.UP,new BlockPos(12,99,8),false),++sequence));
            if(stage==12&&elapsed==65){command(c,13);stage++;elapsed=0;}
            if(stage>=13&&stage<=20){
                if(elapsed==16){
                    switch(stage){
                        case 13,14 -> place(c);
                        case 15 -> click(c,-.28,false,false);
                        case 16 -> click(c,.28,false,false);
                        case 17 -> click(c,0,true,true);
                        case 20 -> {
                            ArmorStand a=stand(c);if(a==null)throw new AssertionError("no jumbo to attack");
                            c.getConnection().send(new ServerboundAttackPacket(a.getId()));
                        }
                    }
                }
                if(stage==20&&elapsed==19){
                    ArmorStand a=stand(c);if(a!=null)c.getConnection().send(new ServerboundAttackPacket(a.getId()));
                }
                if(elapsed==48){command(c,stage+1);stage++;elapsed=0;}
            }
            if(stage==21&&elapsed>=80){System.out.println("SAS_CLIENT_DONE");c.stop();}
        }catch(Throwable e){e.printStackTrace();System.out.println("SAS_CLIENT_FAIL");c.stop();}
    }
}
