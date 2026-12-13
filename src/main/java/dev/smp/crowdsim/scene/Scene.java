package dev.smp.crowdsim.scene;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;

public final class Scene {
    private Scene() { }

    public record Actor(String profile, String kit, double x, double y, double z, float yaw, int seed, float health, boolean scrambled, int mode, int team) { }
    public static String fileName(String name) {        if (!name.matches("[A-Za-z0-9_-]{1,32}"))
            throw new IllegalArgumentException("a scene name is 1..32 letters, digits, _ or -");
        return name + ".yml";
    }

    public static YamlConfiguration write(String world, List<Actor> cast) {        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("world", world);
        List<Map<String, Object>> entries = new ArrayList<>(cast.size());
        for (Actor actor : cast) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("profile", actor.profile());
            entry.put("kit", actor.kit());
            entry.put("x", actor.x());
            entry.put("y", actor.y());
            entry.put("z", actor.z());
            entry.put("yaw", (double) actor.yaw());
            entry.put("seed", actor.seed());
            entry.put("health", (double) actor.health());
            entry.put("scrambled", actor.scrambled());
            entry.put("mode", actor.mode());
            entry.put("team", actor.team());
            entries.add(entry);
        }
        yaml.set("cast", entries);
        return yaml;
    }

    public static String world(YamlConfiguration yaml) { return yaml.getString("world", ""); }
    public static List<Actor> read(YamlConfiguration yaml) {        List<Actor> cast = new ArrayList<>();
        for (Map<?, ?> entry : yaml.getMapList("cast")) {
            cast.add(new Actor(String.valueOf(entry.get("profile")), String.valueOf(entry.get("kit")),
                    number(entry, "x").doubleValue(), number(entry, "y").doubleValue(),
                    number(entry, "z").doubleValue(), number(entry, "yaw").floatValue(),
                    number(entry, "seed").intValue(), number(entry, "health").floatValue(),
                    Boolean.TRUE.equals(entry.get("scrambled")), number(entry, "mode").intValue(),
                    number(entry, "team").intValue()));
        }
        return cast;
    }

    private static Number number(Map<?, ?> entry, String key) {
        if (entry.get(key) instanceof Number number) return number;
        throw new IllegalArgumentException("the scene file has a cast member without " + key);
    }
}
