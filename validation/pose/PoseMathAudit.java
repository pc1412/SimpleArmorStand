package kr.oscc.simplearmorstand;

import java.io.File;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.util.EulerAngle;

public final class PoseMathAudit {
    static void check(boolean ok,String s) {
        if (!ok) throw new AssertionError(s);
        System.out.println("POSE_PASS "+s);
    }
    static boolean near(double a,double b){return Math.abs(a-b)<1e-10;}
    public static void main(String[] args) {
        var cfg=YamlConfiguration.loadConfiguration(new File(args[0]));
        for(int i=0;i<Poses.count();i++){
            var p=Poses.read(cfg,i);
            check(p!=null&&p.length==6,"preset "+i+" complete");
        }
        for(int i=0;i<16;i++) check(Poses.fromPower(i)==Math.clamp(i-1,0,12),"power "+i);
        check(Poses.next(12)==0,"cyclic wrap");
        check(near(PoseTransition.axis(Math.toRadians(179),Math.toRadians(-179),.5),Math.PI),"wrap +179 to -179 shortest path");
        check(near(PoseTransition.axis(Math.toRadians(-179),Math.toRadians(179),.5),-Math.PI),"reverse wrap shortest path");
        var a=new EulerAngle(.3,.2,.1);var b=new EulerAngle(1,2,3);
        check(PoseTransition.blend(a,b,0).equals(a)&&PoseTransition.blend(a,b,1).equals(b),"exact endpoints");
        var half=PoseTransition.blend(EulerAngle.ZERO,new EulerAngle(.4,.8,1.2),.5);
        check(near(half.getX(),.2)&&near(half.getY(),.4)&&near(half.getZ(),.6),"all three axes interpolated");
        cfg.set("poses.0.head",java.util.List.of(Double.NaN,0,0));
        check(Poses.read(cfg,0)==null,"non-finite rejected");
        cfg.set("poses.0.head",java.util.List.of(361,0,0));
        check(Poses.read(cfg,0)==null,"out of range rejected");
        cfg.set("poses.0.head",java.util.List.of("0",0,0));
        check(Poses.read(cfg,0)==null,"non-numeric rejected");
        cfg.set("poses.0.head",java.util.List.of(5,0,0));
        check(near(Poses.read(cfg,0)[0].getX(),Math.toRadians(5)),"custom degrees accepted");
        cfg.set("poses.0.unit","radians");
        cfg.set("poses.0.head",java.util.List.of(0.75,0,6.28319));
        // Use a full self-authored radian preset.
        for (String part : new String[]{"body","left-arm","right-arm","left-leg","right-leg"})
            cfg.set("poses.0."+part,java.util.List.of(0,0,0));
        check(near(Poses.read(cfg,0)[0].getX(),0.75),"per-pose radians accepted");
        cfg.set("poses.0.unit","invalid");
        check(Poses.read(cfg,0)==null,"invalid unit rejected");
        cfg.set("poses.0.unit",null);
        cfg.set("angle-unit","radians");
        check(near(Poses.read(cfg,0)[0].getX(),0.75),"global radians accepted");
        cfg.set("poses.0.head",java.util.List.of(7,0,0));
        check(Poses.read(cfg,0)==null,"out of range radians rejected");
    }
}
