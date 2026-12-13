package dev.smp.crowdsim.director;

import dev.smp.crowdsim.combat.DamageKind;
import dev.smp.crowdsim.NpcRuntime;
import dev.smp.crowdsim.scene.NullLedger;
import dev.smp.crowdsim.ai.NullOrder;
import dev.smp.crowdsim.combat.OrbitalCannon;
import dev.smp.crowdsim.ai.SpokeOrder;
import dev.smp.crowdsim.net.ViewerPrefs;
import java.io.IOException;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

public final class NpcTestCommand {
    public static final String DIRECTOR_PERMISSION = "purpurcrowdsim.director";
    private NpcTestCommand() { }

    public static void register(Plugin plugin, NpcRuntime runtime) {
        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            event.registrar().register(Commands.literal("npctest").requires(source -> source.getSender().hasPermission(DIRECTOR_PERMISSION))
                    .executes(context -> {
                        if (context.getSource().getSender() instanceof Player player) DirectorMenu.open(player, runtime);
                        else context.getSource().getSender().sendMessage("Only players can open the director GUI.");
                        return 1;
                    })
                    .then(Commands.literal("gui").executes(context -> {
                        if (context.getSource().getSender() instanceof Player player) {
                            DirectorMenu.open(player, runtime);
                            return 1;
                        }
                        context.getSource().getSender().sendMessage("Only players can open the director GUI.");
                        return 0;
                    }))
                    .then(Commands.literal("spawn").then(Commands.argument("count", IntegerArgumentType.integer(1, runtime.capacity()))
                            .then(Commands.literal("wander").executes(context -> spawn(context.getSource(), runtime, IntegerArgumentType.getInteger(context, "count"), false, null))
                                    .then(Commands.argument("kit", StringArgumentType.word()).executes(context -> spawn(context.getSource(), runtime, IntegerArgumentType.getInteger(context, "count"), false, StringArgumentType.getString(context, "kit")))))
                            .then(Commands.literal("neutral").executes(context -> spawnNeutral(context.getSource(), runtime, IntegerArgumentType.getInteger(context, "count"), null))
                                    .then(Commands.argument("kit", StringArgumentType.word()).executes(context -> spawnNeutral(context.getSource(), runtime, IntegerArgumentType.getInteger(context, "count"), StringArgumentType.getString(context, "kit")))))
                            .then(Commands.literal("pvp").executes(context -> spawn(context.getSource(), runtime, IntegerArgumentType.getInteger(context, "count"), true, null))
                                    .then(Commands.argument("kit", StringArgumentType.word()).executes(context -> spawn(context.getSource(), runtime, IntegerArgumentType.getInteger(context, "count"), true, StringArgumentType.getString(context, "kit")))))
                            .executes(context -> spawn(context.getSource(), runtime, IntegerArgumentType.getInteger(context, "count"), false, null))))
                    .then(Commands.literal("order")
                            .then(Commands.literal("free").executes(context -> order(context.getSource(), runtime, "free", null)))
                            .then(Commands.literal("hold").executes(context -> order(context.getSource(), runtime, "hold", null)))
                            .then(Commands.literal("form").executes(context -> order(context.getSource(), runtime, "form", null)))
                            .then(Commands.literal("follow").executes(context -> order(context.getSource(), runtime, "follow", null)))
                            .then(Commands.literal("march").executes(context -> order(context.getSource(), runtime, "march", null)))
                            .then(Commands.literal("ring").then(onlinePlayer()
                                    .executes(context -> order(context.getSource(), runtime, "ring", StringArgumentType.getString(context, "player")))))
                            .then(Commands.literal("kneel").then(onlinePlayer()
                                    .executes(context -> order(context.getSource(), runtime, "kneel", StringArgumentType.getString(context, "player")))))
                            .then(Commands.literal("attack").then(onlinePlayer()
                                    .executes(context -> order(context.getSource(), runtime, "attack", StringArgumentType.getString(context, "player"))))))
                    .then(Commands.literal("spoke")
                            .then(Commands.literal("free").executes(context -> spoke(context.getSource(), runtime, SpokeOrder.Kind.FREE, null)))
                            .then(Commands.literal("watch").executes(context -> spoke(context.getSource(), runtime, SpokeOrder.Kind.WATCH, null)))
                            .then(Commands.literal("guard").executes(context -> {
                                        context.getSource().getSender().sendMessage("Spoke has " + runtime.spokeGuards() + " guards.");
                                        return 1;
                                    })
                                    .then(Commands.argument("count", IntegerArgumentType.integer(0, 32)).executes(context -> {
                                        runtime.setSpokeGuards(IntegerArgumentType.getInteger(context, "count"));
                                        context.getSource().getSender().sendMessage(runtime.spokeGuards() == 0
                                                ? "Spoke has no guards." : runtime.spokeGuards() + " NULL stand guard round each Spoke.");
                                        return 1;
                                    })))
                            .then(Commands.literal("hunt").then(onlinePlayer()
                                    .executes(context -> spoke(context.getSource(), runtime, SpokeOrder.Kind.HUNT, StringArgumentType.getString(context, "player")))))
                            .then(Commands.literal("duel").then(onlinePlayer()
                                    .executes(context -> spoke(context.getSource(), runtime, SpokeOrder.Kind.DUEL, StringArgumentType.getString(context, "player"))))))
                    .then(Commands.literal("regear")
                            .executes(context -> { context.getSource().getSender().sendMessage(runtime.regearStatus()); return 1; })
                            .then(Commands.literal("here").executes(context -> {
                                var sender = context.getSource().getSender();
                                if (!(sender instanceof Player player)) { sender.sendMessage("Stand where the station should be."); return 0; }
                                runtime.setRegear(player.getLocation());
                                sender.sendMessage(runtime.regearStatus());
                                return 1;
                            }))
                            .then(Commands.literal("clear").executes(context -> {
                                runtime.clearRegear();
                                context.getSource().getSender().sendMessage(runtime.regearStatus());
                                return 1;
                            })))
                    .then(Commands.literal("memory")
                            .executes(context -> memory(context.getSource().getSender(), runtime, false))
                            .then(Commands.literal("forget")
                                    .executes(context -> memory(context.getSource().getSender(), runtime, true))))
                    .then(Commands.literal("where").executes(context -> {
                        runtime.positionsNear(context.getSource().getLocation()).forEach(context.getSource().getSender()::sendMessage);
                        return 1;
                    }))
                    .then(Commands.literal("why").executes(context -> {
                        var sender = context.getSource().getSender();
                        var lines = runtime.explainNearest(context.getSource().getLocation());
                        if (lines == null) sender.sendMessage("No NPC within 32 blocks.");
                        else lines.forEach(sender::sendMessage);
                        return lines == null ? 0 : 1;
                    }))
                    .then(Commands.literal("scene")
                            .then(Commands.literal("save").then(Commands.argument("name", StringArgumentType.word())
                                    .executes(context -> scene(context.getSource(), runtime, true, StringArgumentType.getString(context, "name")))))
                            .then(Commands.literal("load").then(Commands.argument("name", StringArgumentType.word())
                                    .executes(context -> scene(context.getSource(), runtime, false, StringArgumentType.getString(context, "name")))))
                            .then(Commands.literal("action").executes(context -> {
                                runtime.setPaused(false);
                                context.getSource().getSender().sendMessage("Action.");
                                return 1;
                            })))
                    .then(Commands.literal("act")
                            .then(Commands.literal("record").then(Commands.argument("name", StringArgumentType.word())
                                    .executes(context -> act(context.getSource(), runtime, "record", StringArgumentType.getString(context, "name"), null))))
                            .then(Commands.literal("play").then(Commands.argument("name", StringArgumentType.word())
                                    .executes(context -> act(context.getSource(), runtime, "play", StringArgumentType.getString(context, "name"), null))
                                    .then(Commands.argument("profile", StringArgumentType.word())
                                            .suggests((context, builder) -> {
                                                runtime.profileNames().forEach(builder::suggest);
                                                return builder.buildFuture();
                                            })
                                            .executes(context -> act(context.getSource(), runtime, "play", StringArgumentType.getString(context, "name"),
                                                    StringArgumentType.getString(context, "profile"))))))
                            .then(Commands.literal("puppet").then(Commands.argument("profile", StringArgumentType.word())
                                    .suggests((context, builder) -> {
                                        runtime.profileNames().forEach(builder::suggest);
                                        return builder.buildFuture();
                                    })
                                    .executes(context -> act(context.getSource(), runtime, "puppet", null,
                                            StringArgumentType.getString(context, "profile")))))
                            .then(Commands.literal("stop")
                                    .executes(context -> act(context.getSource(), runtime, "stop", null, null))))
                    .then(Commands.literal("fly").then(Commands.argument("profile", StringArgumentType.word())
                            .suggests((context, builder) -> {
                                runtime.profileNames().forEach(builder::suggest);
                                return builder.buildFuture();
                            })
                            .executes(context -> fly(context.getSource(), runtime, StringArgumentType.getString(context, "profile"), 1))
                            .then(Commands.argument("count", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 64))
                                    .executes(context -> fly(context.getSource(), runtime, StringArgumentType.getString(context, "profile"),
                                            com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "count"))))))
                    .then(Commands.literal("script")
                            .then(Commands.literal("run").then(Commands.argument("name", StringArgumentType.word())
                                    .executes(context -> script(context.getSource(), runtime,
                                            StringArgumentType.getString(context, "name")))))
                            .then(Commands.literal("stop")
                                    .executes(context -> script(context.getSource(), runtime, null))))
                    .then(Commands.literal("cannon")
                            .then(Commands.literal("wither")
                                    .executes(context -> cannon(context.getSource(), runtime, null, 25, "gameplay"))
                                    .then(Commands.argument("shots", IntegerArgumentType.integer(1, OrbitalCannon.MAX_SHOTS))
                                            .executes(context -> cannon(context.getSource(), runtime, null, IntegerArgumentType.getInteger(context, "shots"), "gameplay"))
                                            .then(Commands.argument("mode", StringArgumentType.word())
                                                    .executes(context -> cannon(context.getSource(), runtime, null, IntegerArgumentType.getInteger(context, "shots"), StringArgumentType.getString(context, "mode"))))))
                            .then(Commands.literal("mob").then(Commands.argument("type", StringArgumentType.word())
                                    .executes(context -> cannon(context.getSource(), runtime, StringArgumentType.getString(context, "type"), 3, "gameplay"))
                                    .then(Commands.argument("count", IntegerArgumentType.integer(1, OrbitalCannon.MAX_MOBS))
                                            .executes(context -> cannon(context.getSource(), runtime, StringArgumentType.getString(context, "type"), IntegerArgumentType.getInteger(context, "count"), "gameplay"))
                                            .then(Commands.argument("mode", StringArgumentType.word())
                                                    .executes(context -> cannon(context.getSource(), runtime, StringArgumentType.getString(context, "type"), IntegerArgumentType.getInteger(context, "count"), StringArgumentType.getString(context, "mode")))))))
                            .then(Commands.literal("clear").executes(context -> { runtime.cannon().clear(); context.getSource().getSender().sendMessage("Cannons stood down."); return 1; })))
                    .then(Commands.literal("rod")
                            .executes(context -> rod(context.getSource(), runtime, "null_soldier", 5))
                            .then(Commands.argument("name", StringArgumentType.word())
                                    .executes(context -> rod(context.getSource(), runtime, StringArgumentType.getString(context, "name"), 5))
                                    .then(Commands.argument("squad", IntegerArgumentType.integer(1, 100_000))
                                            .executes(context -> rod(context.getSource(), runtime, StringArgumentType.getString(context, "name"), IntegerArgumentType.getInteger(context, "squad"))))))
                    .then(Commands.literal("ally")
                            .then(Commands.literal("on").executes(context -> ally(context.getSource(), runtime, true)))
                            .then(Commands.literal("off").executes(context -> ally(context.getSource(), runtime, false))))
                    .then(Commands.literal("reserve")
                            .executes(context -> {
                                context.getSource().getSender().sendMessage("Reserve: " + new java.util.TreeMap<>(runtime.summoner().reserve().all()));
                                return 1;
                            })
                            .then(Commands.argument("name", StringArgumentType.word())
                                    .then(Commands.argument("count", IntegerArgumentType.integer(0, 1_000_000)).executes(context -> {
                                        String name = StringArgumentType.getString(context, "name");
                                        if (!runtime.profileNames().contains(name)) {
                                            context.getSource().getSender().sendMessage("No profile " + name + ".");
                                            return 0;
                                        }
                                        runtime.summoner().reserve().set(name, IntegerArgumentType.getInteger(context, "count"));
                                        runtime.summoner().stockChanged();
                                        context.getSource().getSender().sendMessage("Reserve of " + name + " is now " + runtime.summoner().reserve().left(name) + ".");
                                        return 1;
                                    }))))
                    .then(Commands.literal("ring").then(Commands.argument("name", StringArgumentType.word())
                            .then(Commands.argument("count", IntegerArgumentType.integer(1, runtime.capacity()))
                                    .executes(context -> ring(context.getSource(), runtime, StringArgumentType.getString(context, "name"),
                                            IntegerArgumentType.getInteger(context, "count"), Double.NaN, Double.NaN, Double.NaN))
                                    .then(Commands.argument("radius", DoubleArgumentType.doubleArg(10.0, 2000.0))
                                            .executes(context -> ring(context.getSource(), runtime, StringArgumentType.getString(context, "name"),
                                                    IntegerArgumentType.getInteger(context, "count"), DoubleArgumentType.getDouble(context, "radius"), Double.NaN, Double.NaN))
                                            .then(Commands.argument("x", DoubleArgumentType.doubleArg())
                                                    .then(Commands.argument("z", DoubleArgumentType.doubleArg())
                                                            .executes(context -> ring(context.getSource(), runtime, StringArgumentType.getString(context, "name"),
                                                                    IntegerArgumentType.getInteger(context, "count"), DoubleArgumentType.getDouble(context, "radius"),
                                                                    DoubleArgumentType.getDouble(context, "x"), DoubleArgumentType.getDouble(context, "z")))))))))
                    .then(Commands.literal("profile")
                            .executes(context -> { context.getSource().getSender().sendMessage("Profiles: " + String.join(", ", runtime.profileNames())); return 1; })
                            .then(Commands.literal("spawn").then(Commands.argument("name", StringArgumentType.word())
                                    .executes(context -> profile(context.getSource(), runtime, StringArgumentType.getString(context, "name"), 1, false))
                                    .then(Commands.argument("count", IntegerArgumentType.integer(1, runtime.capacity()))
                                            .executes(context -> profile(context.getSource(), runtime, StringArgumentType.getString(context, "name"), IntegerArgumentType.getInteger(context, "count"), false)))))
                            .then(Commands.literal("convert").then(Commands.argument("name", StringArgumentType.word())
                                    .executes(context -> profile(context.getSource(), runtime, StringArgumentType.getString(context, "name"), 1, true))
                                    .then(Commands.argument("count", IntegerArgumentType.integer(1, runtime.capacity()))
                                            .executes(context -> profile(context.getSource(), runtime, StringArgumentType.getString(context, "name"), IntegerArgumentType.getInteger(context, "count"), true))))))
                    .then(Commands.literal("kit").then(Commands.argument("name", StringArgumentType.word()).executes(context -> {
                        String name = StringArgumentType.getString(context, "name");
                        try { runtime.chooseKit(name); context.getSource().getSender().sendMessage("Default NPC kit set to " + runtime.selectedKitName() + "."); return 1; }
                        catch (IllegalArgumentException exception) { context.getSource().getSender().sendMessage(exception.getMessage()); return 0; }
                    }).then(Commands.literal("edit").executes(context -> {
                        String name = StringArgumentType.getString(context, "name");
                        if (!(context.getSource().getSender() instanceof Player player) || !runtime.hasKit(name)) {
                            context.getSource().getSender().sendMessage("No kit called " + name + ", or no inventory to open it in.");
                            return 0;
                        }
                        KitEditorMenu.open(player, runtime, runtime.kit(name).name());
                        return 1;
                    }))))
                    .then(Commands.literal("import").executes(context -> {
                        if (!(context.getSource().getSender() instanceof Player player)) {
                            context.getSource().getSender().sendMessage("Only players have an inventory to import.");
                            return 0;
                        }
                        return DirectorMenu.importInventory(player, runtime) ? 1 : 0;
                    }))
                    .then(Commands.literal("kits").then(Commands.literal("reload").executes(context -> {
                        try { runtime.reloadKits(); context.getSource().getSender().sendMessage("Reloaded kits.yml."); return 1; }
                        catch (RuntimeException exception) { context.getSource().getSender().sendMessage("Kit reload failed; previous kits remain active: " + exception.getMessage()); return 0; }
                    })))
                    .then(Commands.literal("nametags").then(Commands.literal("show").executes(context -> { runtime.setNametagsVisible(true); context.getSource().getSender().sendMessage("NPC nametags shown."); return 1; })
                            .then(Commands.literal("hide").executes(context -> { runtime.setNametagsVisible(false); context.getSource().getSender().sendMessage("NPC nametags hidden."); return 1; }))))
                    .then(Commands.literal("null").then(Commands.literal("on").executes(context -> { runtime.setNullSoldiers(true); context.getSource().getSender().sendMessage("NPCs spawned from now on are NULL soldiers."); return 1; }))
                            .then(Commands.literal("off").executes(context -> { runtime.setNullSoldiers(false); context.getSource().getSender().sendMessage("NPCs spawned from now on are ordinary."); return 1; })))
                    .then(Commands.literal("tier")
                            .executes(context -> { context.getSource().getSender().sendMessage(runtime.tierSummary()); return 1; })
                            .then(Commands.argument("mix", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                                    .executes(context -> {
                                        String text = com.mojang.brigadier.arguments.StringArgumentType.getString(context, "mix");
                                        try {
                                            runtime.setTiers("default".equalsIgnoreCase(text) ? "" : text);
                                            context.getSource().getSender().sendMessage("New NPCs will be: " + text);
                                            return 1;
                                        } catch (IllegalArgumentException bad) {
                                            context.getSource().getSender().sendMessage(bad.getMessage());
                                            return 0;
                                        }
                                    })))
                    .then(Commands.literal("clear").executes(context -> { runtime.clear(); context.getSource().getSender().sendMessage("Cleared crowd actors."); return 1; }))
                    .then(Commands.literal("cap").then(Commands.argument("count", IntegerArgumentType.integer(1, runtime.capacity()))
                            .executes(context -> {
                                int cap = IntegerArgumentType.getInteger(context, "count");
                                runtime.setVisibleCap(cap);
                                context.getSource().getSender().sendMessage("Visible NPC cap set to " + cap + ".");
                                return cap;
                            })))
                    .then(Commands.literal("radius").then(Commands.argument("blocks", IntegerArgumentType.integer(1, 128))
                            .executes(context -> {
                                int radius = IntegerArgumentType.getInteger(context, "blocks");
                                runtime.setSpawnRadius(radius);
                                context.getSource().getSender().sendMessage("NPC spawn radius set to " + radius + " blocks.");
                                return radius;
                            })))
                    .then(Commands.literal("mortality").then(Commands.literal("mortal").executes(context -> {
                        runtime.setMortal(true);
                        context.getSource().getSender().sendMessage("NPCs are mortal.");
                        return 1;
                    })).then(Commands.literal("immortal").executes(context -> {
                        runtime.setMortal(false);
                        context.getSource().getSender().sendMessage("NPCs are immortal.");
                        return 1;
                    })))
                    .then(Commands.literal("respawn-delay").then(Commands.argument("ticks", IntegerArgumentType.integer(-1, 72_000))
                            .executes(context -> {
                                int ticks = IntegerArgumentType.getInteger(context, "ticks");
                                runtime.setRespawnDelayTicks(ticks);
                                context.getSource().getSender().sendMessage(ticks < 0
                                        ? "Dead NPCs despawn after the death animation."
                                        : "Dead NPCs respawn after " + ticks + " extra ticks.");
                                return 1;
                            })))
                    .then(Commands.literal("damage").then(Commands.argument("amount", IntegerArgumentType.integer(1, 1000))
                            .executes(context -> damage(context.getSource(), runtime, 16, IntegerArgumentType.getInteger(context, "amount"), DamageKind.MAGIC))
                            .then(Commands.argument("radius", IntegerArgumentType.integer(1, 512))
                                    .executes(context -> damage(context.getSource(), runtime, IntegerArgumentType.getInteger(context, "radius"), IntegerArgumentType.getInteger(context, "amount"), DamageKind.MAGIC)))))
                    .then(Commands.literal("kill")
                            .executes(context -> damage(context.getSource(), runtime, 16, Float.MAX_VALUE, DamageKind.KILL))
                            .then(Commands.argument("radius", IntegerArgumentType.integer(1, 512))
                                    .executes(context -> damage(context.getSource(), runtime, IntegerArgumentType.getInteger(context, "radius"), Float.MAX_VALUE, DamageKind.KILL))))
                    .then(Commands.literal("stats").executes(context -> stats(context.getSource(), runtime)))
                    .then(Commands.literal("debug")
                            .executes(context -> toggleDebug(context.getSource(), runtime, null))
                            .then(Commands.literal("on").executes(context -> toggleDebug(context.getSource(), runtime, true)))
                            .then(Commands.literal("off").executes(context -> toggleDebug(context.getSource(), runtime, false)))
                            .then(Commands.literal("hits").executes(context -> toggleHitDebug(context.getSource(), runtime))))
                    .build(), "Crowd simulation live test");
            event.registrar().register(Commands.literal("leaderboard")
                    .executes(context -> { runtime.leaderboard().show(context.getSource().getSender()); return 1; })
                    .then(Commands.literal("reset").requires(source -> source.getSender().hasPermission(DIRECTOR_PERMISSION))
                            .executes(context -> {
                                runtime.leaderboard().reset();
                                context.getSource().getSender().sendMessage("The leaderboard is empty again.");
                                return 1;
                            }))
                    .build(), "Who has killed the most NPCs", java.util.List.of("lb"));
            event.registrar().register(Commands.literal("npcsee")
                    .executes(context -> see(context.getSource(), runtime, null, null))
                    .then(Commands.literal("reset").executes(context -> see(context.getSource(), runtime, "reset", null)))
                    .then(Commands.literal("distance").then(Commands.argument("blocks", DoubleArgumentType.doubleArg(16.0, 2000.0))
                            .executes(context -> see(context.getSource(), runtime, "distance", DoubleArgumentType.getDouble(context, "blocks")))))
                    .then(Commands.argument("amount", StringArgumentType.word())
                            .suggests((context, builder) -> { for (String name : new String[] {"low", "medium", "high", "max", "reset"}) builder.suggest(name); return builder.buildFuture(); })
                            .executes(context -> see(context.getSource(), runtime, StringArgumentType.getString(context, "amount"), null)))
                    .build());
            event.registrar().register(Commands.literal("npc")
                    .requires(source -> source.getSender().hasPermission(DIRECTOR_PERMISSION))
                    .executes(context -> {
                        if (context.getSource().getSender() instanceof Player player) {
                            DirectorDialog.open(player, runtime);
                            return 1;
                        }
                        context.getSource().getSender().sendMessage("Only players can open the director GUI.");
                        return 0;
                    })
                    .then(Commands.literal("debug")
                            .executes(context -> toggleDebug(context.getSource(), runtime, null))
                            .then(Commands.literal("on").executes(context -> toggleDebug(context.getSource(), runtime, true)))
                            .then(Commands.literal("off").executes(context -> toggleDebug(context.getSource(), runtime, false)))
                            .then(Commands.literal("hits").executes(context -> toggleHitDebug(context.getSource(), runtime))))
                    .build(), "Open the crowd director or toggle debug mode");
        });
    }

    private static int toggleDebug(CommandSourceStack source, NpcRuntime runtime, Boolean forced) {
        if (!(source.getSender() instanceof Player player)) {
            source.getSender().sendMessage("Only players can use NPC debug HUD mode.");
            return 0;
        }
        boolean enabled;
        if (forced == null) enabled = runtime.toggleDebug(player);
        else {
            runtime.setDebug(player, forced);
            enabled = forced;
        }
        player.sendMessage("NPC debug mode " + (enabled ? "ON (ActionBar + server position markers)" : "OFF") + ".");
        return enabled ? 1 : 0;
    }

    private static int toggleHitDebug(CommandSourceStack source, NpcRuntime runtime) {
        boolean enabled = runtime.toggleHitDebug();
        String message = "NPC hit diagnostics " + (enabled ? "enabled" : "disabled") + ".";
        if (source.getSender() instanceof Player player) {
            player.sendActionBar(net.kyori.adventure.text.Component.text(message));
        } else source.getSender().sendMessage(message);
        runtime.plugin().getLogger().info(message);
        return enabled ? 1 : 0;
    }

    private static int spawn(CommandSourceStack source, NpcRuntime runtime, int count, boolean pvp, String kit) {
        CommandSender sender = source.getSender();
        Location center = sender instanceof Player player ? player.getLocation() : Bukkit.getWorlds().getFirst().getSpawnLocation();
        int spawned = runtime.spawn(center, count, pvp, kit);
        sender.sendMessage("Spawned " + spawned + " NPCs (" + (pvp ? "team PvP" : "wander")
                + (kit == null ? ", " + runtime.selectedKitName() + " kit" : ", " + kit + " kit") + ").");
        return spawned;
    }

    private static int spawnNeutral(CommandSourceStack source, NpcRuntime runtime, int count, String kit) {
        CommandSender sender = source.getSender();
        Location center = sender instanceof Player player ? player.getLocation() : Bukkit.getWorlds().getFirst().getSpawnLocation();
        int spawned = runtime.spawnNeutral(center, count, kit);
        sender.sendMessage("Spawned " + spawned + " neutral NPCs ("
                + (kit == null ? runtime.selectedKitName() : kit) + " kit).");
        return spawned;
    }

    private static int damage(CommandSourceStack source, NpcRuntime runtime, int radius, float amount, DamageKind kind) {
        Location center = source.getSender() instanceof Player player ? player.getLocation() : null;
        int hit = runtime.damageActors(center, radius, amount, kind);
        source.getSender().sendMessage((kind == DamageKind.KILL ? "Killed " : "Damaged ") + hit + " NPCs.");
        return hit;
    }

    private static int stats(CommandSourceStack source, NpcRuntime runtime) {
        CommandSender sender = source.getSender();
        sender.sendMessage("Crowd tick: " + runtime.lastTickNanos() + " ns; visible cap: " + runtime.visibleCap()
                + "; spawn radius: " + runtime.spawnRadius() + " blocks");
        if (sender instanceof Player player) sender.sendMessage("Visible NPCs: " + runtime.visibleCount(player) + "/" + runtime.visibleCap()
                + "; estimated outbound: " + (runtime.bytesPerSecond(player) / 1024.0) + " KiB/s");
        else sender.sendMessage("Visible NPC counts and outbound estimates are per player viewer.");
        String personalities = runtime.personalitySummary();
        if (!personalities.isEmpty()) sender.sendMessage("Personalities: " + personalities);
        return 1;
    }

    private static int see(io.papermc.paper.command.brigadier.CommandSourceStack source, NpcRuntime runtime,
                           String what, Double blocks) {        org.bukkit.command.CommandSender sender = source.getSender();
        if (!(sender instanceof Player player)) { sender.sendMessage("Only players choose what they see."); return 0; }
        ViewerPrefs prefs = runtime.viewerPrefs();
        java.util.UUID id = player.getUniqueId();
        int serverCap = runtime.visibleCap();
        try {
            if (what == null) {
                sender.sendMessage("You see up to " + prefs.cap(id, serverCap) + " NPCs (the server allows " + serverCap + ") within "
                        + (int) prefs.radius(id, runtime.serverViewRadius(player)) + " blocks.");
                sender.sendMessage("Fewer NPCs means more fps: /npcsee low | medium | high | max | <number>, /npcsee distance <blocks>, /npcsee reset");
                return 1;
            }
            if (what.equals("reset")) {
                prefs.reset(id);
                sender.sendMessage("You see what the server shows: up to " + serverCap + " NPCs.");
            } else if (what.equals("distance")) {
                prefs.setRadius(id, blocks);
                sender.sendMessage("You see NPCs within " + blocks.intValue() + " blocks.");
            } else {
                int amount = ViewerPrefs.preset(what, serverCap);
                if (amount < 0) {
                    try { amount = Integer.parseInt(what); }
                    catch (NumberFormatException notANumber) { sender.sendMessage("Use low, medium, high, max, reset or a number."); return 0; }
                }
                prefs.setCap(id, amount);
                sender.sendMessage("You see up to " + Math.min(amount, serverCap) + " NPCs"
                        + (amount > serverCap ? " (that is all the server allows)." : "."));
            }
            runtime.saveViewerPrefs();
            return 1;
        } catch (IllegalArgumentException bad) {
            sender.sendMessage(bad.getMessage());
            return 0;
        }
    }

    private static int ring(io.papermc.paper.command.brigadier.CommandSourceStack source, NpcRuntime runtime,
                            String name, int count, double radius, double x, double z) {        org.bukkit.command.CommandSender sender = source.getSender();
        org.bukkit.configuration.file.FileConfiguration config = runtime.plugin().getConfig();
        double r = Double.isNaN(radius) ? config.getDouble("event.ring-radius", 180.0) : radius;
        double cx = Double.isNaN(x) ? config.getDouble("event.center-x", source.getLocation().getX()) : x;
        double cz = Double.isNaN(z) ? config.getDouble("event.center-z", source.getLocation().getZ()) : z;
        try {
            int spawned = runtime.spawnRing(source.getLocation().getWorld(), cx, cz, r, count, name);
            sender.sendMessage("Spawned " + spawned + " " + name + " in a circle of " + (int) r + " blocks round " + (int) cx + ", " + (int) cz + ".");
            return spawned;
        } catch (IllegalArgumentException bad) {
            sender.sendMessage(bad.getMessage());
            return 0;
        }
    }

    private static int profile(io.papermc.paper.command.brigadier.CommandSourceStack source, NpcRuntime runtime,
                               String name, int count, boolean convert) {        org.bukkit.command.CommandSender sender = source.getSender();
        try {
            if (!convert) {
                int spawned = runtime.spawnProfile(source.getLocation(), count, name);
                sender.sendMessage("Spawned " + spawned + " " + name + ".");
                return spawned;
            }
            int made = runtime.convert(source.getLocation(), count, name);
            sender.sendMessage(made == 0 ? "Nobody near enough to turn into " + name + "."
                    : "Turned " + made + " into " + name + ".");
            return made;
        } catch (IllegalArgumentException bad) {
            sender.sendMessage(bad.getMessage());
            return 0;
        }
    }

    private static int rod(io.papermc.paper.command.brigadier.CommandSourceStack source, NpcRuntime runtime,
                           String name, int squad) {        if (!(source.getSender() instanceof Player player)) {
            source.getSender().sendMessage("Only players can hold a rod.");
            return 0;
        }
        if (!runtime.profileNames().contains(name)) {
            player.sendMessage("No profile " + name + "; there are " + String.join(", ", runtime.profileNames()));
            return 0;
        }
        player.getInventory().addItem(runtime.summoner().rod(name, squad));

        runtime.summoner().setAlly(player.getUniqueId(), true);
        player.sendMessage("Right-click while aiming to call in " + squad + " " + name
                + ". The NULL will leave you alone (/npctest ally off to change that).");
        return 1;
    }

    private static int ally(io.papermc.paper.command.brigadier.CommandSourceStack source, NpcRuntime runtime, boolean on) {
        if (!(source.getSender() instanceof Player player)) {
            source.getSender().sendMessage("Only players can be allies.");
            return 0;
        }
        runtime.summoner().setAlly(player.getUniqueId(), on);
        player.sendMessage(on ? "The NULL now leave you alone." : "The NULL treat you like anyone else.");
        return 1;
    }

    private static int cannon(io.papermc.paper.command.brigadier.CommandSourceStack source, NpcRuntime runtime,
                              String payload, int count, String modeName) {        org.bukkit.command.CommandSender sender = source.getSender();
        OrbitalCannon.Mode mode;
        try { mode = OrbitalCannon.Mode.valueOf(modeName.toUpperCase(java.util.Locale.ROOT)); }
        catch (IllegalArgumentException unknown) {
            sender.sendMessage("Modes: cinematic, gameplay, destructive.");
            return 0;
        }
        org.bukkit.Location aim = source.getLocation();
        if (source.getExecutor() instanceof Player player) {
            var hit = player.rayTraceBlocks(200.0, org.bukkit.FluidCollisionMode.ALWAYS);
            if (hit == null) {
                sender.sendMessage("Aim at the ground within 200 blocks.");
                return 0;
            }
            aim = hit.getHitPosition().toLocation(player.getWorld());
        }
        if (payload == null) {
            runtime.cannon().fireSkulls(aim, count, mode);
            sender.sendMessage("Orbital strike on " + aim.getBlockX() + " " + aim.getBlockY() + " " + aim.getBlockZ()
                    + " (" + count + " skulls, " + modeName.toLowerCase(java.util.Locale.ROOT) + ").");
            return count;
        }
        org.bukkit.entity.EntityType type = OrbitalCannon.payload(payload);
        if (type == null) {
            sender.sendMessage("The mob cannon carries: " + String.join(", ", OrbitalCannon.payloadNames()));
            return 0;
        }
        int fired = runtime.cannon().fireMobs(aim, type, count, mode);
        sender.sendMessage("Mob strike: " + fired + " " + payload + " inbound.");
        return fired;
    }

    public static int order(io.papermc.paper.command.brigadier.CommandSourceStack source, NpcRuntime runtime, String order, String target) {        org.bukkit.command.CommandSender sender = source.getSender();
        Player player = source.getExecutor() instanceof Player executing ? executing : null;
        switch (order) {
            case "free" -> { runtime.orderNull(NullOrder.Kind.FREE); sender.sendMessage("The NULL are free to act."); }
            case "hold" -> { runtime.orderNull(NullOrder.Kind.HOLD); sender.sendMessage("The NULL hold where they are."); }
            case "form" -> sender.sendMessage(runtime.orderFormation(source.getLocation()) + " NULL falling in here.");
            case "ring" -> {
                Player victim = org.bukkit.Bukkit.getPlayerExact(target);
                if (victim == null) {
                    sender.sendMessage("No player " + target + " online.");
                    return 0;
                }
                sender.sendMessage(runtime.orderRing(victim) + " NULL closing a ring round " + victim.getName() + ".");
            }
            case "kneel" -> {
                Player honoured = org.bukkit.Bukkit.getPlayerExact(target);
                if (honoured == null) {
                    sender.sendMessage("No player " + target + " online.");
                    return 0;
                }
                runtime.orderKneel(honoured);
                sender.sendMessage("The NULL kneel to " + honoured.getName() + ".");
            }
            case "attack" -> {
                Player victim = org.bukkit.Bukkit.getPlayerExact(target);
                if (victim == null) {
                    sender.sendMessage("No player " + target + " online.");
                    return 0;
                }
                runtime.orderAttack(victim);
                sender.sendMessage("The NULL are going for " + victim.getName() + ".");
            }
            default -> {
                if (player == null) {
                    sender.sendMessage("Only a player can lead them.");
                    return 0;
                }

                runtime.summoner().setAlly(player.getUniqueId(), true);
                if (order.equals("follow")) {
                    sender.sendMessage(runtime.orderFollow(player) + " NULL following you.");
                    return 1;
                }
                var hit = player.rayTraceBlocks(200.0);
                if (hit == null) {
                    sender.sendMessage("Look at where they should march.");
                    return 0;
                }
                org.bukkit.Location to = hit.getHitPosition().toLocation(player.getWorld());
                to.setYaw(player.getLocation().getYaw());
                sender.sendMessage(runtime.orderFormation(to) + " NULL marching there.");
            }
        }
        return 1;
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<io.papermc.paper.command.brigadier.CommandSourceStack, String> onlinePlayer() {
        return Commands.argument("player", StringArgumentType.word()).suggests((context, builder) -> {
            for (Player online : org.bukkit.Bukkit.getOnlinePlayers()) builder.suggest(online.getName());
            return builder.buildFuture();
        });
    }

    public static int spoke(io.papermc.paper.command.brigadier.CommandSourceStack source, NpcRuntime runtime, SpokeOrder.Kind kind, String target) {        org.bukkit.command.CommandSender sender = source.getSender();
        Player victim = target == null ? null : org.bukkit.Bukkit.getPlayerExact(target);
        if (target != null && victim == null) {
            sender.sendMessage("No player " + target + " online.");
            return 0;
        }
        runtime.orderSpoke(kind, victim);
        sender.sendMessage(switch (kind) {
            case FREE -> "Spoke is free to act.";
            case WATCH -> "Spoke is watching.";
            case HUNT -> "Spoke is hunting " + target + ".";
            case DUEL -> "Spoke takes on " + target + "; the NULL close the ring.";
        });
        return 1;
    }

    public static int scene(io.papermc.paper.command.brigadier.CommandSourceStack source, NpcRuntime runtime, boolean save, String name) {        org.bukkit.command.CommandSender sender = source.getSender();
        try {
            if (save) {
                sender.sendMessage("Saved " + runtime.saveScene(source.getLocation().getWorld(), name)
                        + " NPCs as scene " + name + ".");
            } else {
                sender.sendMessage("Scene " + name + " set: " + runtime.loadScene(name)
                        + " NPCs, holding still. /npctest scene action to start.");
            }
            return 1;
        } catch (java.io.FileNotFoundException missing) {
            sender.sendMessage("There is no scene called " + name + ".");
        } catch (IllegalArgumentException | java.io.IOException
                 | org.bukkit.configuration.InvalidConfigurationException failure) {
            sender.sendMessage("Scene " + name + ": " + failure.getMessage());
        }
        return 0;
    }

    public static int act(io.papermc.paper.command.brigadier.CommandSourceStack source, NpcRuntime runtime, String what, String name, String profile) {        org.bukkit.command.CommandSender sender = source.getSender();
        Player player = source.getExecutor() instanceof Player executing ? executing : null;
        try {
            switch (what) {
                case "record" -> {
                    if (player == null) {
                        sender.sendMessage("Only a player can be recorded.");
                        return 0;
                    }
                    runtime.acting().record(player, name);
                    sender.sendMessage("Recording " + name + ". /npctest act stop when you are done.");
                }
                case "play" -> sender.sendMessage(runtime.acting().play(name, profile));
                case "puppet" -> {
                    var hit = player == null ? null : player.rayTraceBlocks(64.0);
                    if (hit == null) {
                        sender.sendMessage("Look at the spot the puppet should stand.");
                        return 0;
                    }
                    sender.sendMessage(runtime.acting().puppet(player, profile,
                            hit.getHitPosition().toLocation(player.getWorld())));
                }
                default -> sender.sendMessage(runtime.acting().stop(player));
            }
            return 1;
        } catch (java.io.FileNotFoundException missing) {
            sender.sendMessage("There is no take called " + name + ".");
        } catch (Exception failure) {
            sender.sendMessage("Could not do that: " + failure.getMessage());
        }
        return 0;
    }

    public static int fly(io.papermc.paper.command.brigadier.CommandSourceStack source, NpcRuntime runtime, String profile, int count) {        org.bukkit.command.CommandSender sender = source.getSender();
        org.bukkit.Location target = source.getLocation();
        if (source.getExecutor() instanceof Player player) {
            var hit = player.rayTraceBlocks(160.0);
            if (hit != null) target = hit.getHitPosition().toLocation(player.getWorld());
        }
        try {
            sender.sendMessage(runtime.acting().fly(profile, count, target));
            return 1;
        } catch (IllegalArgumentException failure) {
            sender.sendMessage(failure.getMessage());
            return 0;
        }
    }

    public static int script(io.papermc.paper.command.brigadier.CommandSourceStack source, NpcRuntime runtime, String name) {        org.bukkit.command.CommandSender sender =
                source.getExecutor() instanceof Player player ? player : source.getSender();
        try {
            sender.sendMessage(name == null ? runtime.acting().cut() : runtime.acting().run(sender, name));
            return 1;
        } catch (IOException | IllegalArgumentException failure) {
            sender.sendMessage(failure.getMessage());
            return 0;
        }
    }

    public static int memory(org.bukkit.command.CommandSender sender, NpcRuntime runtime, boolean forget) {        NullLedger ledger = runtime.summoner().ledger();
        if (forget) {
            ledger.forget();
            runtime.summoner().stockChanged();
            sender.sendMessage("The NULL have forgotten.");
        } else if (ledger.all().isEmpty()) {
            sender.sendMessage("The NULL remember nobody.");
        } else {
            ledger.all().forEach((id, kills) -> {
                String name = org.bukkit.Bukkit.getOfflinePlayer(id).getName();
                sender.sendMessage((name == null ? id.toString() : name) + " has killed " + kills + " of the NULL.");
            });
        }
        return 1;
    }
}
