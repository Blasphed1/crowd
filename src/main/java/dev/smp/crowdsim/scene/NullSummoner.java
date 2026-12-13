package dev.smp.crowdsim.scene;

import dev.smp.crowdsim.kit.KitYamlStore;
import dev.smp.crowdsim.NpcRuntime;
import dev.smp.crowdsim.director.NpcTestCommand;
import java.io.File;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

public final class NullSummoner implements Listener {
    private record Arrival(long due, Location target, String profile, int count, double radius) { }

    private final Plugin plugin;
    private final NpcRuntime runtime;
    private final NamespacedKey rodKey;
    private final File file;
    private final NullReserve reserve;
    private final NullLedger ledger = new NullLedger();
    private final Set<UUID> allies = new HashSet<>();
    private final ArrayDeque<Arrival> arrivals = new ArrayDeque<>();
    private final Map<UUID, Long> readyAt = new HashMap<>();
    private boolean dirty;

    public NullSummoner(Plugin plugin, NpcRuntime runtime) {        this.plugin = plugin;
        this.runtime = runtime;
        rodKey = new NamespacedKey(plugin, "rod");
        file = new File(plugin.getDataFolder(), "summoning.yml");
        Map<String, Integer> stock = new HashMap<>();
        for (String name : runtime.profileNames()) stock.put(name, startingStock(name));
        reserve = new NullReserve(stock);
        if (file.exists()) {
            YamlConfiguration saved = YamlConfiguration.loadConfiguration(file);
            reserve.load(saved);
            ledger.load(saved);
            for (String id : saved.getStringList("allies")) {
                try { allies.add(UUID.fromString(id)); }
                catch (IllegalArgumentException ignored) { plugin.getLogger().warning("Bad ally id in summoning.yml: " + id); }
            }
        }
    }

    private int startingStock(String profile) {
        return plugin.getConfig().getInt("summoning.reserve." + profile, defaultStock(profile));
    }

    public void stockNewProfiles() {        for (String name : runtime.profileNames()) reserve.stockNew(name, startingStock(name));
    }

    private int defaultStock(String profile) {
        return switch (runtime.profileRank(profile)) {
            case SOLDIER -> 500;
            case COMMANDER -> profile.startsWith("commander_") ? 1 : 12;
            default -> 1;
        };
    }

    public NullReserve reserve() { return reserve; }    public NullLedger ledger() { return ledger; }
    public void stockChanged() { dirty = true; }
    public boolean isAlly(UUID player) { return allies.contains(player); }
    public void setAlly(UUID player, boolean ally) {        if (ally ? allies.add(player) : allies.remove(player)) dirty = true;
    }

    public ItemStack rod(String profile, int squad) {        ItemStack rod = new ItemStack(Material.FISHING_ROD);
        ItemMeta meta = rod.getItemMeta();
        meta.displayName(Component.text("Summoning Rod: " + profile + " x" + squad, NamedTextColor.DARK_PURPLE));
        meta.getPersistentDataContainer().set(rodKey, PersistentDataType.STRING, profile + ":" + squad);
        meta.setUnbreakable(true);
        rod.setItemMeta(meta);
        return rod;
    }

    @EventHandler
    public void onCast(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getItem() == null || !event.getItem().hasItemMeta()
                || event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        String spec = event.getItem().getItemMeta().getPersistentDataContainer().get(rodKey, PersistentDataType.STRING);
        if (spec == null) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (!player.hasPermission(NpcTestCommand.DIRECTOR_PERMISSION)) return;
        int colon = spec.lastIndexOf(':');
        cast(player, spec.substring(0, colon), Integer.parseInt(spec.substring(colon + 1)));
    }

    private void cast(Player player, String profile, int squad) {
        long now = runtime.currentTick();
        if (now < readyAt.getOrDefault(player.getUniqueId(), 0L)) return;
        double range = plugin.getConfig().getDouble("summoning.range", 80.0);
        RayTraceResult hit = player.rayTraceBlocks(range, FluidCollisionMode.ALWAYS);
        if (hit == null || hit.getHitBlockFace() == null) {
            player.sendActionBar(Component.text("Aim at the ground.", NamedTextColor.GRAY));
            return;
        }

        Vector at = hit.getHitPosition().add(hit.getHitBlockFace().getDirection().multiply(0.5));
        Location target = new Location(player.getWorld(), at.getX(), at.getY(), at.getZ());
        if (!runtime.profileNames().contains(profile)) {
            player.sendActionBar(Component.text("No profile " + profile + " any more.", NamedTextColor.RED));
            return;
        }
        int count = reserve.take(profile, squad);
        if (count == 0) {
            player.sendActionBar(Component.text("The reserve of " + profile + " is empty.", NamedTextColor.RED));
            return;
        }
        dirty = true;
        readyAt.put(player.getUniqueId(), now + plugin.getConfig().getInt("summoning.cooldown-ticks", 40));
        send(target, profile, count, player.getEyeLocation());
        player.sendActionBar(Component.text(count + " " + profile + " inbound, " + reserve.left(profile) + " left.",
                NamedTextColor.LIGHT_PURPLE));
    }

    public void send(Location target, String profile, int count, Location origin) {        double radius = count <= 1 ? 0.0 : Math.min(32.0, 0.9 * Math.sqrt(count) + 0.6);
        int ticks = Summoning.flightTicks(origin.distance(target));
        Vector back = origin.getDirection().multiply(-1.5);
        double fromX = origin.getX() + back.getX(), fromY = origin.getY() + 1.0, fromZ = origin.getZ() + back.getZ();

        double[][] spots = Summoning.spots(target.getX(), target.getZ(), count, radius);
        for (int i = 0; i < Math.min(count, 24); i++) {
            double[] velocity = Summoning.launch(fromX, fromY, fromZ, spots[i][0], target.getY(), spots[i][1], ticks);
            runtime.flyPearl(origin.getWorld(), fromX, fromY, fromZ, velocity, ticks);
        }
        arrivals.add(new Arrival(runtime.currentTick() + ticks, target, profile, count, radius));
    }

    public void tick(long now) {
        for (var it = arrivals.iterator(); it.hasNext(); ) {
            Arrival arrival = it.next();
            if (arrival.due > now) continue;
            it.remove();
            arrive(arrival);
        }
        if (dirty && now % 100 == 0) save();
    }

    private void arrive(Arrival arrival) {
        Location target = arrival.target;
        int landed = 0;
        if (target.getWorld() != null && target.getChunk().isLoaded() && runtime.profileNames().contains(arrival.profile))
            landed = runtime.spawnProfile(target, arrival.count, arrival.profile, arrival.radius);
        if (landed < arrival.count) {
            reserve.add(arrival.profile, arrival.count - landed);
            dirty = true;
        }
        if (landed == 0) return;
        for (double[] spot : Summoning.spots(target.getX(), target.getZ(), Math.min(landed, 24), arrival.radius)) {
            Location at = new Location(target.getWorld(), spot[0], target.getY(), spot[1]);
            target.getWorld().spawnParticle(Particle.PORTAL, at.clone().add(0, 1, 0), 24, 0.3, 0.8, 0.3, 0.4);
            runtime.pearlSound(at);
        }
    }

    public void cancel() {        for (Arrival arrival : arrivals) reserve.add(arrival.profile, arrival.count);
        dirty |= !arrivals.isEmpty();
        arrivals.clear();
    }

    public void save() {        YamlConfiguration yaml = new YamlConfiguration();
        reserve.save(yaml);
        ledger.save(yaml);
        yaml.set("allies", allies.stream().map(UUID::toString).toList());
        try {
            KitYamlStore.saveAtomically(file, yaml);
            dirty = false;
        } catch (IOException failed) {
            plugin.getLogger().warning("Could not save summoning.yml: " + failed.getMessage());
        }
    }
}
