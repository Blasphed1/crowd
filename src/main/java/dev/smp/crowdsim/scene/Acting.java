package dev.smp.crowdsim.scene;

import dev.smp.crowdsim.NpcRuntime;
import io.papermc.paper.event.player.PlayerArmSwingEvent;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;

public final class Acting implements Listener {

    private static final int LONGEST = 6_000;

    private static final class Recording {
        public String name;        public String world;        public final List<Take.Frame> frames = new ArrayList<>();        public boolean swung;    }

    private static final class Part {
        public int slot, actorId, at;        public List<Take.Frame> frames;        public String shown;
        public boolean letGo;
        public UUID mirrors;        public org.bukkit.World stage;        public double offsetX, offsetY, offsetZ;        public boolean swung;    }

    private final Plugin plugin;
    private final NpcRuntime runtime;
    private final Map<UUID, Recording> recordings = new HashMap<>();
    private final List<Part> parts = new ArrayList<>();

    public Acting(Plugin plugin, NpcRuntime runtime) {        this.plugin = plugin;
        this.runtime = runtime;
    }

    private File file(String name) { return new File(plugin.getDataFolder(), "takes/" + Scene.fileName(name)); }

    public void record(Player player, String name) {        Scene.fileName(name);
        Recording recording = new Recording();
        recording.name = name;
        recording.world = player.getWorld().getName();
        recordings.put(player.getUniqueId(), recording);
    }

    @EventHandler public void swing(PlayerArmSwingEvent event) {
        Recording recording = recordings.get(event.getPlayer().getUniqueId());
        if (recording != null) recording.swung = true;
        for (Part part : parts)
            if (event.getPlayer().getUniqueId().equals(part.mirrors)) part.swung = true;
    }

    public String stop(Player player) throws IOException {
        Recording recording = player == null ? null : recordings.remove(player.getUniqueId());
        if (recording != null) return save(recording);
        int performing = parts.size();
        for (Part part : parts) runtime.releasePerformer(part.slot, part.actorId);
        parts.clear();
        return "Stopped " + performing + " performances.";
    }

    private String save(Recording recording) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("world", recording.world);
        yaml.set("frames", Take.write(recording.frames));
        yaml.save(file(recording.name));
        return "Saved take " + recording.name + ", " + recording.frames.size() / 20.0 + " seconds.";
    }

    public String play(String name, String profile) throws Exception {        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(file(name));
        List<Take.Frame> frames = Take.read(yaml.getStringList("frames"));
        org.bukkit.World world = Bukkit.getWorld(yaml.getString("world", ""));
        if (world == null || frames.isEmpty()) return "That take is empty or its world is not loaded.";
        Take.Frame first = frames.getFirst();
        Location start = new Location(world, first.x(), first.y(), first.z(), first.yaw(), first.pitch());
        int slot = runtime.castPerformer(start, profile);
        if (slot < 0) return "There is nobody free to play it.";
        Part part = new Part();
        part.slot = slot;
        part.actorId = runtime.state().entityId[slot];
        part.frames = frames;
        parts.add(part);
        return "Playing " + name + ".";
    }

    public String puppet(Player player, String profile, Location spot) {        Location from = player.getLocation();
        int slot = runtime.castPerformer(spot, profile);
        if (slot < 0) return "No room for another.";
        Part part = new Part();
        part.slot = slot;
        part.actorId = runtime.state().entityId[slot];
        part.mirrors = player.getUniqueId();
        part.stage = spot.getWorld();
        part.offsetX = spot.getX() - from.getX();
        part.offsetY = spot.getY() - from.getY();
        part.offsetZ = spot.getZ() - from.getZ();
        parts.add(part);
        return "That " + profile + " now moves as you do. /npctest act stop to let it go.";
    }

    private static Take.Frame capture(Player player, double dx, double dy, double dz, boolean swung) {
        Location at = player.getLocation();
        return new Take.Frame(at.getX() + dx, at.getY() + dy, at.getZ() + dz, at.getYaw(), at.getPitch(),
                player.isSneaking(), player.isSprinting(), swung,
                player.getInventory().getItemInMainHand().getType().getKey().getKey(), player.isGliding());
    }

    private static final int MOST_AT_ONCE = 100_000;

    public String fly(String profile, int count, Location target) {        if (!runtime.canFly(profile)) return "The " + profile + " kit has no elytra.";
        count = Math.max(1, Math.min(MOST_AT_ONCE, count));
        double from = java.util.concurrent.ThreadLocalRandom.current().nextDouble(Math.PI * 2.0);
        int flying = 0;
        for (int i = 0; i < count; i++) {

            double angle = i * 2.399963229728653, radius = count == 1 ? 0.0 : 1.6 * Math.sqrt(i);
            Location spot = runtime.groundAt(target.getWorld(), target.getX() + Math.cos(angle) * radius,
                    target.getY(), target.getZ() + Math.sin(angle) * radius);
            Location start = spot.clone().add(Math.cos(from) * 45.0 + Math.cos(angle) * radius * 3.0,
                    38.0 + (i % 7) * 1.5, Math.sin(from) * 45.0 + Math.sin(angle) * radius * 3.0);
            int slot = runtime.castPerformer(start, profile);
            if (slot < 0) break;
            Part part = new Part();
            part.slot = slot;
            part.actorId = runtime.state().entityId[slot];
            part.frames = Glide.path(start.getX(), start.getY(), start.getZ(), spot.getX(), spot.getY(), spot.getZ());
            part.letGo = true;
            parts.add(part);
            runtime.pose(slot, part.frames.getFirst(), true);
            flying++;
        }
        return flying + " " + profile + " coming in.";
    }

    private List<Script.Step> script = List.of();
    private org.bukkit.command.CommandSender director;
    private int scriptAt, scriptTick;

    public String run(org.bukkit.command.CommandSender sender, String name) throws IOException {        File file = new File(new File(plugin.getDataFolder(), "scripts"), Scene.fileName(name));
        if (!file.isFile()) return "No script called " + name + " in " + file.getParent() + ".";
        script = Script.parse(YamlConfiguration.loadConfiguration(file).getStringList("steps"));
        director = sender;
        scriptAt = scriptTick = 0;
        return "Running " + name + ": " + script.size() + " steps.";
    }

    public String cut() {        int left = script.size() - scriptAt;
        script = List.of();
        scriptAt = 0;
        return "Script stopped with " + left + " steps to go.";
    }

    private void direct() {
        while (scriptAt < script.size() && script.get(scriptAt).tick() <= scriptTick)
            Bukkit.dispatchCommand(director, Script.commandLine(script.get(scriptAt++).command(), director.getName()));
        scriptTick++;
    }

    public void dismiss() { parts.clear(); }
    public void tick() {        direct();
        for (var it = recordings.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            Recording recording = entry.getValue();
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null || !player.getWorld().getName().equals(recording.world)
                    || recording.frames.size() >= LONGEST) {
                try {
                    String done = save(recording);
                    if (player != null) player.sendMessage(done);
                } catch (IOException failure) {
                    plugin.getLogger().warning("Could not save take " + recording.name + ": " + failure.getMessage());
                }
                it.remove();
                continue;
            }
            recording.frames.add(capture(player, 0.0, 0.0, 0.0, recording.swung));
            recording.swung = false;
        }
        Set<Integer> finished = new HashSet<>();
        for (Part part : parts) {
            if (!runtime.stillPerforming(part.slot, part.actorId)) {
                runtime.forgetWings(part.slot);
                finished.add(part.slot);
                continue;
            }
            Take.Frame frame;
            if (part.mirrors != null) {
                Player player = Bukkit.getPlayer(part.mirrors);
                if (player == null) {
                    runtime.releasePerformer(part.slot, part.actorId);
                    finished.add(part.slot);
                    continue;
                }

                if (!player.getWorld().equals(part.stage)) continue;
                frame = capture(player, part.offsetX, part.offsetY, part.offsetZ, part.swung);
                part.swung = false;
            } else frame = part.frames.get(part.at);
            boolean changed = !frame.held().equals(part.shown);
            runtime.pose(part.slot, frame, changed);
            part.shown = frame.held();

            if (part.mirrors != null) continue;
            if (part.at < part.frames.size() - 1) part.at++;
            else if (part.letGo) {
                runtime.releasePerformer(part.slot, part.actorId);
                finished.add(part.slot);
            }
        }
        parts.removeIf(part -> finished.contains(part.slot));
    }
}
