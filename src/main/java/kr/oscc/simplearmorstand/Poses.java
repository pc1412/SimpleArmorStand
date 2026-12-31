package kr.oscc.simplearmorstand;

import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.EulerAngle;

/** Independent Java-model presets. File values use degrees or radians in Bukkit's local part axes. */
final class Poses {
    static final int COUNT = 13;
    private static final String[] PARTS = {"head","body","left-arm","right-arm","left-leg","right-leg"};
    private final EulerAngle[][] presets;
    private Poses(EulerAngle[][] presets) { this.presets = presets; }

    static Poses load(JavaPlugin plugin) {
        File file = new File(plugin.getDataFolder(), "poses.yml");
        if (!file.exists()) plugin.saveResource("poses.yml", false);
        YamlConfiguration defaults;
        try (var reader = new InputStreamReader(Objects.requireNonNull(plugin.getResource("poses.yml")), StandardCharsets.UTF_8)) {
            defaults = YamlConfiguration.loadConfiguration(reader);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Could not read bundled poses", e);
        }
        var custom = new YamlConfiguration();
        try {
            custom.load(file);
        } catch (java.io.IOException | org.bukkit.configuration.InvalidConfigurationException e) {
            plugin.getLogger().warning("Cannot read poses.yml; using bundled presets: " + e.getMessage());
            custom = new YamlConfiguration();
        }
        EulerAngle[][] result = new EulerAngle[COUNT][];
        for (int i = 0; i < COUNT; i++) {
            EulerAngle[] fallback = read(defaults,i);
            if (fallback == null) throw new IllegalStateException("Invalid bundled pose " + i);
            EulerAngle[] selected = read(custom,i);
            if (selected == null && custom.contains("poses."+i))
                plugin.getLogger().warning("Invalid pose "+i+" in poses.yml; using bundled preset for that index.");
            result[i] = selected == null ? fallback : selected;
        }
        return new Poses(result);
    }

    /** Require all six finite triples, or fall back atomically for the entire preset. */
    static EulerAngle[] read(YamlConfiguration config, int index) {
        String prefix = "poses."+index+".";
        String unit = config.getString(prefix+"unit",config.getString("angle-unit","degrees"));
        boolean radians = "radians".equalsIgnoreCase(unit);
        if (!radians && !"degrees".equalsIgnoreCase(unit)) return null;
        // Allow rounded representations of one full revolution (6.28319).
        double limit = radians ? 2*Math.PI+1e-5 : 360;
        EulerAngle[] output = new EulerAngle[PARTS.length];
        for (int i = 0; i < PARTS.length; i++) {
            List<?> values = config.getList(prefix+PARTS[i]);
            if (values == null || values.size() != 3) return null;
            double[] r = new double[3];
            for (int j = 0; j < 3; j++) {
                if (!(values.get(j) instanceof Number n)) return null;
                double d = n.doubleValue();
                if (!Double.isFinite(d) || Math.abs(d) > limit) return null;
                r[j] = radians ? d : Math.toRadians(d);
            }
            output[i] = new EulerAngle(r[0],r[1],r[2]);
        }
        return output;
    }

    static int count() { return COUNT; }
    static int fromPower(int power) { return Math.clamp(power - 1, 0, COUNT-1); }
    static int next(int previous) { return Math.floorMod(previous + 1, COUNT); }
    EulerAngle[] target(int index) { return presets[index].clone(); }
    static EulerAngle[] capture(ArmorStand stand) {
        return new EulerAngle[]{stand.getHeadPose(),stand.getBodyPose(),stand.getLeftArmPose(),
            stand.getRightArmPose(),stand.getLeftLegPose(),stand.getRightLegPose()};
    }
    static void apply(ArmorStand stand, EulerAngle[] p) {
        stand.setHeadPose(p[0]);
        stand.setBodyPose(p[1]);
        stand.setLeftArmPose(p[2]);
        stand.setRightArmPose(p[3]);
        stand.setLeftLegPose(p[4]);
        stand.setRightLegPose(p[5]);
    }
}
