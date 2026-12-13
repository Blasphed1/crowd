package dev.smp.crowdsim.scene;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

public final class NullLedger {
    private final Map<UUID, Integer> kills = new LinkedHashMap<>();

    public int record(UUID player) { return kills.merge(player, 1, Integer::sum); }
    public int kills(UUID player) { return kills.getOrDefault(player, 0); }
    public Map<UUID, Integer> all() { return Map.copyOf(kills); }
    public void forget() { kills.clear(); }
    public void save(YamlConfiguration yaml) { kills.forEach((player, count) -> yaml.set("kills." + player, count)); }
    public void load(YamlConfiguration yaml) {        ConfigurationSection section = yaml.getConfigurationSection("kills");
        if (section == null) return;
        for (String key : section.getKeys(false)) {
            try { kills.put(UUID.fromString(key), Math.max(0, section.getInt(key))); }
            catch (IllegalArgumentException notAnId) {  }
        }
    }
}
