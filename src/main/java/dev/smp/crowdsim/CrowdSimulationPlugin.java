package dev.smp.crowdsim;

import dev.smp.crowdsim.world.ChunkCollisionListener;
import dev.smp.crowdsim.director.DirectorMenuListener;
import dev.smp.crowdsim.kit.KitMigration;
import dev.smp.crowdsim.kit.KitYamlStore;
import dev.smp.crowdsim.director.NpcTestCommand;
import dev.smp.crowdsim.net.PlayerNpcAttackListener;
import dev.smp.crowdsim.state.RuntimeCapacity;
import dev.smp.crowdsim.scene.Script;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

public final class CrowdSimulationPlugin extends JavaPlugin {
    private NpcRuntime runtime;
    @Override
    public void onEnable() {
        if (Bukkit.getPluginManager().getPermission(NpcTestCommand.DIRECTOR_PERMISSION) == null) {
            Bukkit.getPluginManager().addPermission(new org.bukkit.permissions.Permission(
                    NpcTestCommand.DIRECTOR_PERMISSION, org.bukkit.permissions.PermissionDefault.OP));
        }
        saveDefaultConfig();
        RuntimeCapacity.parse(getConfig().get("max-npcs"), RuntimeCapacity.DEFAULT);
        for (String name : Script.SHIPPED)
            if (!new java.io.File(getDataFolder(), "scripts/" + name + ".yml").exists())
                saveResource("scripts/" + name + ".yml", false);

        for (String file : new String[] {"kits.yml", "profiles.yml", "names.yml"})
            if (!new java.io.File(getDataFolder(), file).exists()) saveResource(file, false);
        upgradeFiles();
        ChunkCollisionListener listener = new ChunkCollisionListener();
        Bukkit.getPluginManager().registerEvents(listener, this);
        listener.seedLoadedChunks();
        runtime = new NpcRuntime(this, listener);
        Bukkit.getPluginManager().registerEvents(new PlayerNpcAttackListener(runtime), this);
        runtime.start();
        Bukkit.getPluginManager().registerEvents(new DirectorMenuListener(), this);
        NpcTestCommand.register(this, runtime);
    }

    private void upgradeFiles() {
        java.io.File profilesFile = new java.io.File(getDataFolder(), "profiles.yml");
        java.io.File kitsFile = new java.io.File(getDataFolder(), "kits.yml");
        var profiles = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(profilesFile);
        var kits = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(kitsFile);

        if (profiles.getKeys(false).isEmpty() || kits.getKeys(false).isEmpty()) return;
        try {
            if (KitMigration.profiles(profiles, bundled("profiles.yml"))) keepAndSave(profilesFile, profiles);
            var section = profiles.getConfigurationSection("profiles");
            java.util.List<String> worn = section == null ? java.util.List.of() : section.getKeys(false).stream()
                    .map(name -> section.getString(name + ".kit", "")).toList();
            if (KitMigration.kits(kits, bundled("kits.yml"), worn)) {
                keepAndSave(kitsFile, kits);
                getLogger().info("Upgraded kits.yml: crystals, anchors and crossbows are out of every kit. "
                        + "The old file is kits.yml.old.");
            }
        } catch (java.io.IOException failure) {
            getLogger().warning("Could not upgrade the kit files: " + failure.getMessage());
        }
    }

    private org.bukkit.configuration.file.YamlConfiguration bundled(String name) {
        return org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(
                new java.io.InputStreamReader(getResource(name), java.nio.charset.StandardCharsets.UTF_8));
    }

    private static void keepAndSave(java.io.File file, org.bukkit.configuration.file.YamlConfiguration yaml)
            throws java.io.IOException {
        java.nio.file.Files.copy(file.toPath(), file.toPath().resolveSibling(file.getName() + ".old"),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        KitYamlStore.saveAtomically(file, yaml);
    }

    @Override public void onDisable() {
        DirectorMenuListener.closeEditors();
        if (runtime != null) runtime.stop();
    }
}
