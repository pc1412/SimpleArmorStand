package kr.oscc.simplearmorstand;

import org.bukkit.entity.ArmorStand;
import org.bukkit.util.EulerAngle;

/** Server-tick interpolation, using the shortest wrapped delta on each Euler axis. */
final class PoseTransition {
    final ArmorStand stand;
    private final EulerAngle[] start, target;
    private final int duration;
    private int elapsed;

    PoseTransition(ArmorStand stand, EulerAngle[] target, int duration) {
        this.stand = stand;
        this.start = Poses.capture(stand);
        this.target = target.clone();
        this.duration = Math.max(1,duration);
    }

    // Returns true only after committing the exact target angles.
    boolean tick() {
        if (++elapsed >= duration) {
            Poses.apply(stand,target);
            return true;
        }
        EulerAngle[] frame = new EulerAngle[start.length];
        for (int i = 0; i < frame.length; i++)
            frame[i] = blend(start[i],target[i],(double)elapsed/duration);
        Poses.apply(stand,frame);
        return false;
    }

    static EulerAngle blend(EulerAngle a, EulerAngle b, double t) {
        if (t <= 0) return a;
        if (t >= 1) return b;
        return new EulerAngle(axis(a.getX(),b.getX(),t),axis(a.getY(),b.getY(),t),axis(a.getZ(),b.getZ(),t));
    }

    static double axis(double a, double b, double t) {
        return a + Math.IEEEremainder(b-a,2*Math.PI)*t;
    }
}
