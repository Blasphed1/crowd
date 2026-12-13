package dev.smp.crowdsim;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

final class NullLedger {
    private final Map<UUID, Integer> kills = new LinkedHashMap<>();

    int record(UUID player) { return kills.merge(player, 1, Integer::sum); }

    int kills(UUID player) { return kills.getOrDefault(player, 0); }

    Map<UUID, Integer> all() { return Map.copyOf(kills); }

    void forget() { kills.clear(); }

    void save(YamlConfiguration yaml) { kills.forEach((player, count) -> yaml.set("kills." + player, count)); }

    void load(YamlConfiguration yaml) {
        ConfigurationSection section = yaml.getConfigurationSection("kills");
        if (section == null) return;
        for (String key : section.getKeys(false)) {
            try { kills.put(UUID.fromString(key), Math.max(0, section.getInt(key))); }
            catch (IllegalArgumentException notAnId) {  }
        }
    }
}
