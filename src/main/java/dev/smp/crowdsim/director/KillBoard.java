package dev.smp.crowdsim.director;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

public final class KillBoard {
    public record Entry(UUID player, int kills) {}
    private static final class Score {
        public int kills;        public long since;    }

    private final Map<UUID, Score> scores = new HashMap<>();
    private long clock;

    public synchronized int record(UUID player) {        Score score = scores.computeIfAbsent(player, id -> new Score());
        score.kills++;
        score.since = ++clock;
        return score.kills;
    }

    public synchronized int kills(UUID player) {        Score score = scores.get(player);
        return score == null ? 0 : score.kills;
    }

    public synchronized List<Entry> top(int count) {        List<Map.Entry<UUID, Score>> ranked = new ArrayList<>(scores.entrySet());
        ranked.sort(Comparator.<Map.Entry<UUID, Score>>comparingInt(e -> -e.getValue().kills)
                .thenComparingLong(e -> e.getValue().since));
        List<Entry> out = new ArrayList<>();
        for (Map.Entry<UUID, Score> e : ranked) {
            if (out.size() >= count) break;
            out.add(new Entry(e.getKey(), e.getValue().kills));
        }
        return out;
    }

    public synchronized int rank(UUID player) {        if (kills(player) == 0) return 0;
        List<Entry> all = top(scores.size());
        for (int i = 0; i < all.size(); i++) if (all.get(i).player().equals(player)) return i + 1;
        return 0;
    }

    public synchronized void reset() {        scores.clear();
        clock = 0;
    }

    public synchronized void save(YamlConfiguration yaml) {
        for (Entry entry : top(scores.size())) yaml.set("kills." + entry.player(), entry.kills());
    }

    public synchronized void load(YamlConfiguration yaml) {        ConfigurationSection section = yaml.getConfigurationSection("kills");
        if (section == null) return;

        long position = 0;
        for (String key : section.getKeys(false)) {
            try {
                int count = section.getInt(key);
                if (count <= 0) continue;
                Score score = new Score();
                score.kills = count;
                score.since = clock + ++position;
                scores.put(UUID.fromString(key), score);
            } catch (IllegalArgumentException notAnId) {  }
        }
        clock += position;
    }
}
