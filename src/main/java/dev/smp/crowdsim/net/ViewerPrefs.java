package dev.smp.crowdsim.net;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.configuration.file.YamlConfiguration;

public final class ViewerPrefs {
    public static final int MIN_CAP = 1;    public static final double MIN_RADIUS = 16.0;
    private final Map<UUID, int[]> caps = new HashMap<>();
    private final Map<UUID, Double> radii = new HashMap<>();

    public synchronized int cap(UUID player, int serverCap) {        int[] own = caps.get(player);
        return own == null ? serverCap : Math.min(serverCap, own[0]);
    }

    public synchronized double radius(UUID player, double serverRadius) {        Double own = radii.get(player);
        return own == null ? serverRadius : Math.min(serverRadius, own);
    }

    public synchronized boolean hasCap(UUID player) { return caps.containsKey(player); }    public synchronized boolean hasRadius(UUID player) { return radii.containsKey(player); }
    public synchronized void setCap(UUID player, int cap) {        if (cap < MIN_CAP) throw new IllegalArgumentException("Choose at least " + MIN_CAP + ".");
        caps.put(player, new int[] {cap});
    }

    public synchronized void setRadius(UUID player, double radius) {        if (!(radius >= MIN_RADIUS)) throw new IllegalArgumentException("Choose at least " + (int) MIN_RADIUS + " blocks.");
        radii.put(player, radius);
    }

    public synchronized void reset(UUID player) {        caps.remove(player);
        radii.remove(player);
    }

    public static int preset(String name, int serverCap) {        return switch (name.toLowerCase(java.util.Locale.ROOT)) {
            case "low" -> Math.min(50, serverCap);
            case "medium" -> Math.min(150, serverCap);
            case "high" -> Math.min(400, serverCap);
            case "max" -> serverCap;
            default -> -1;
        };
    }

    public synchronized void save(File file) throws IOException {        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, int[]> entry : caps.entrySet()) yaml.set("players." + entry.getKey() + ".cap", entry.getValue()[0]);
        for (Map.Entry<UUID, Double> entry : radii.entrySet()) yaml.set("players." + entry.getKey() + ".radius", entry.getValue());
        yaml.save(file);
    }

    public static ViewerPrefs load(File file) {        ViewerPrefs prefs = new ViewerPrefs();
        if (!file.isFile()) return prefs;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        var section = yaml.getConfigurationSection("players");
        if (section == null) return prefs;
        for (String key : section.getKeys(false)) {
            try {
                UUID id = UUID.fromString(key);
                if (section.contains(key + ".cap")) prefs.caps.put(id, new int[] {Math.max(MIN_CAP, section.getInt(key + ".cap"))});
                if (section.contains(key + ".radius")) prefs.radii.put(id, Math.max(MIN_RADIUS, section.getDouble(key + ".radius")));
            } catch (IllegalArgumentException skipped) {  }
        }
        return prefs;
    }
}
