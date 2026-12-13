package dev.smp.crowdsim.director;

import dev.smp.crowdsim.kit.KitYamlStore;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

public final class Leaderboard {
    private static final int SAVE_EVERY_TICKS = 20 * 60 * 5;
    private static final int TAB_EVERY_TICKS = 20;

    private final Plugin plugin;
    private final KillBoard board = new KillBoard();
    private final File file;
    private final Map<UUID, String> shown = new HashMap<>();
    private BukkitTask task;
    private boolean dirty;
    private long ticks;

    public Leaderboard(Plugin plugin) {        this.plugin = plugin;
        file = new File(plugin.getDataFolder(), "kills.yml");
        if (file.exists()) board.load(YamlConfiguration.loadConfiguration(file));
    }

    public KillBoard board() { return board; }
    public void start() {        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, TAB_EVERY_TICKS, TAB_EVERY_TICKS);
    }

    public void stop() {        if (task != null) task.cancel();
        task = null;
        save();
        if (tabEnabled()) for (Player player : Bukkit.getOnlinePlayers()) clearTab(player);
        shown.clear();
    }

    public boolean credit(Component killer) {        if (killer == null) return false;
        String wanted = PlainTextComponentSerializer.plainText().serialize(killer);
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!player.getName().equals(wanted)
                    && !PlainTextComponentSerializer.plainText().serialize(player.displayName()).equals(wanted)) continue;
            board.record(player.getUniqueId());
            dirty = true;
            return true;
        }
        return false;
    }

    public void reset() {        board.reset();
        dirty = true;
        shown.clear();
    }

    public void save() {        if (!dirty) return;
        YamlConfiguration yaml = new YamlConfiguration();
        board.save(yaml);
        try {
            KitYamlStore.saveAtomically(file, yaml);
            dirty = false;
        } catch (IOException failed) {
            plugin.getLogger().warning("Could not save kills.yml: " + failed.getMessage());
        }
    }

    private boolean tabEnabled() { return plugin.getConfig().getBoolean("leaderboard.tab", true); }

    private void tick() {
        ticks += TAB_EVERY_TICKS;
        if (ticks % SAVE_EVERY_TICKS == 0) save();
        if (!tabEnabled()) return;
        for (Player player : Bukkit.getOnlinePlayers()) {

            int kills = board.kills(player.getUniqueId());
            String signature = Integer.toString(kills);
            if (signature.equals(shown.get(player.getUniqueId()))) continue;
            shown.put(player.getUniqueId(), signature);
            player.sendPlayerListHeaderAndFooter(Component.empty(), Component.empty());
            player.playerListName(Component.text(player.getName()).append(Component.text(" " + kills, NamedTextColor.GOLD)));
        }
        shown.keySet().removeIf(id -> Bukkit.getPlayer(id) == null);
    }

    private void clearTab(Player player) {
        player.sendPlayerListHeaderAndFooter(Component.empty(), Component.empty());
        player.playerListName(null);
    }

    public Component line(int place, KillBoard.Entry entry, Player viewer) {        String name = Bukkit.getOfflinePlayer(entry.player()).getName();
        boolean you = viewer != null && viewer.getUniqueId().equals(entry.player());
        return Component.text(place + ". ", NamedTextColor.GRAY)
                .append(Component.text(name == null ? entry.player().toString().substring(0, 8) : name,
                        you ? NamedTextColor.YELLOW : NamedTextColor.WHITE))
                .append(Component.text(" - " + entry.kills(), NamedTextColor.GOLD));
    }

    public void show(org.bukkit.command.CommandSender sender) {        List<KillBoard.Entry> top = board.top(15);
        sender.sendMessage(Component.text("NULL slain", NamedTextColor.GOLD));
        if (top.isEmpty()) {
            sender.sendMessage(Component.text("Nobody has killed one yet.", NamedTextColor.GRAY));
            return;
        }
        Player viewer = sender instanceof Player player ? player : null;
        int place = 1;
        for (KillBoard.Entry entry : top) sender.sendMessage(line(place++, entry, viewer));
        if (viewer != null) {
            int own = board.kills(viewer.getUniqueId());
            int rank = board.rank(viewer.getUniqueId());
            if (own > 0 && rank > top.size())
                sender.sendMessage(Component.text("You: " + own + " (#" + rank + ")", NamedTextColor.YELLOW));
            else if (own == 0) sender.sendMessage(Component.text("You have not killed one yet.", NamedTextColor.GRAY));
        }
    }
}
