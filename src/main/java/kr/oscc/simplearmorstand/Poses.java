package kr.oscc.simplearmorstand;

import org.bukkit.entity.ArmorStand;
import org.bukkit.util.EulerAngle;

/** Original stationary pose presets, in degrees. Six body parts, each XYZ. */
final class Poses {
    private Poses() {}
    private record Pose(String name, double[][] angles) {}
    private static Pose pose(String name, double[] head, double[] body,
                             double[] leftArm, double[] rightArm, double[] leftLeg, double[] rightLeg) {
        return new Pose(name, new double[][] {head, body, leftArm, rightArm, leftLeg, rightLeg});
    }
    private static double[] a(double x, double y, double z) { return new double[]{x,y,z}; }
    private static double[] z() { return a(0,0,0); }
    private static final Pose[] PRESETS = {
        pose("Relaxed", z(), z(), a(-12,0,-9), a(-15,0,11), a(-2,0,-1), a(2,0,1)),
        pose("Neutral", z(), z(), z(), z(), z(), z()),
        pose("At attention", a(5,0,0), z(), a(8,0,-3), a(8,0,3), z(), z()),
        pose("Guard", a(0,-12,0), a(0,-8,0), a(-65,-15,-18), a(-25,12,14), a(-12,0,-5), a(13,0,6)),
        pose("Raised weapon", a(-8,10,0), a(0,8,0), a(-20,0,-16), a(-140,12,30), a(3,0,-7), a(-4,0,7)),
        pose("Honor", a(10,0,0), z(), a(-44,20,-18), a(-44,-20,18), z(), z()),
        pose("Welcome", a(-6,0,0), z(), a(-35,-10,-64), a(-35,10,64), a(0,0,-8), a(0,0,8)),
        pose("Salute", a(-5,7,0), z(), a(4,0,-7), a(-112,-22,22), z(), z()),
        pose("Lunge", a(5,-9,0), a(12,-10,0), a(-29,7,-28), a(-82,12,17), a(-25,0,-8), a(30,0,5)),
        pose("Reaching", a(0,0,4), a(3,0,0), a(-86,0,-8), a(-92,0,8), a(-5,0,-2), a(5,0,2)),
        pose("High step left", a(-7,8,-5), a(-8,0,0), a(-28,0,-45), a(10,0,34), a(-75,0,-6), a(8,0,4)),
        pose("High step right", a(-7,-8,5), a(-8,0,0), a(10,0,-34), a(-28,0,45), a(8,0,-4), a(-75,0,6)),
        pose("Victory", a(-10,0,0), a(-5,0,0), a(-150,0,-37), a(-150,0,37), a(0,0,-12), a(0,0,12))
    };
    static int count() { return PRESETS.length; }
    static int fromPower(int power) { return Math.clamp(power - 1, 0, count()-1); }
    static int next(int previous) { return Math.floorMod(previous + 1, count()); }
    static String name(int index) { return PRESETS[index].name(); }
    static void apply(ArmorStand stand, int index) {
        double[][] p = PRESETS[index].angles();
        stand.setHeadPose(angle(p[0]));
        stand.setBodyPose(angle(p[1]));
        stand.setLeftArmPose(angle(p[2]));
        stand.setRightArmPose(angle(p[3]));
        stand.setLeftLegPose(angle(p[4]));
        stand.setRightLegPose(angle(p[5]));
    }
    private static EulerAngle angle(double[] degrees) {
        return new EulerAngle(Math.toRadians(degrees[0]), Math.toRadians(degrees[1]), Math.toRadians(degrees[2]));
    }
}
