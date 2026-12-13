package dev.smp.crowdsim;

import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

final class NullReserve {
    private final Map<String, Integer> left = new LinkedHashMap<>();

    NullReserve(Map<String, Integer> startingStock) { left.putAll(startingStock); }

    int left(String profile) { return left.getOrDefault(profile, 0); }

    int take(String profile, int wanted) {
        int taken = Math.max(0, Math.min(wanted, left(profile)));
        if (taken > 0) left.put(profile, left(profile) - taken);
        return taken;
    }

    void add(String profile, int count) { set(profile, left(profile) + count); }

    void set(String profile, int count) { left.put(profile, Math.max(0, count)); }

    void stockNew(String profile, int count) { left.putIfAbsent(profile, Math.max(0, count)); }

    Map<String, Integer> all() { return Map.copyOf(left); }

    void save(YamlConfiguration yaml) { left.forEach((profile, count) -> yaml.set("reserve." + profile, count)); }

    void load(YamlConfiguration yaml) {
        ConfigurationSection section = yaml.getConfigurationSection("reserve");
        if (section != null) for (String profile : section.getKeys(false)) set(profile, section.getInt(profile));
    }
}
