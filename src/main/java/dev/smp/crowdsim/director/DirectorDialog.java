package dev.smp.crowdsim.director;

import dev.smp.crowdsim.NpcRuntime;
import dev.smp.crowdsim.combat.DamageKind;
import dev.smp.crowdsim.state.CrowdSpawner;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.action.DialogActionCallback;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

public final class DirectorDialog {
    private static final String[] TEAM_LABELS = {"Two teams", "Everyone Team A", "Everyone Team B", "Free for all"};
    private static final ClickCallback.Options CLICK_OPTIONS = ClickCallback.Options.builder()
            .uses(ClickCallback.UNLIMITED_USES)
            .lifetime(Duration.ofMinutes(15))
            .build();

    private DirectorDialog() {
    }

    public static void open(Player player, NpcRuntime runtime) {
        player.closeInventory();
        openSpawn(player, runtime);
    }

    public static void openSpawn(Player player, NpcRuntime runtime) {
        int sliderMax = Math.max(1, Math.min(1_000, runtime.capacity()));
        float initialCount = Math.max(1, Math.min(sliderMax, runtime.spawnCount()));
        float initialRadius = (float) Math.max(1.0, Math.min(128.0, Math.round(runtime.spawnRadius())));

        String currentMode = runtime.spawnNeutralMode() ? "neutral" : runtime.spawnPvp() ? "pvp" : "wander";
        List<SingleOptionDialogInput.OptionEntry> modeOptions = List.of(
                SingleOptionDialogInput.OptionEntry.create("wander", Component.text("Wander (stroll & socialise)"), currentMode.equals("wander")),
                SingleOptionDialogInput.OptionEntry.create("pvp", Component.text("PvP (attack on sight)"), currentMode.equals("pvp")),
                SingleOptionDialogInput.OptionEntry.create("neutral", Component.text("Neutral (fight back only)"), currentMode.equals("neutral"))
        );

        List<SingleOptionDialogInput.OptionEntry> teamOptions = new ArrayList<>();
        for (int i = 0; i < TEAM_LABELS.length; i++) {
            teamOptions.add(SingleOptionDialogInput.OptionEntry.create(
                    Integer.toString(i),
                    Component.text(TEAM_LABELS[i]),
                    runtime.teamMode() == i));
        }

        String chosenKit = runtime.chosenKit();
        List<SingleOptionDialogInput.OptionEntry> kitOptions = new ArrayList<>();
        kitOptions.add(SingleOptionDialogInput.OptionEntry.create("__auto__",
                Component.text("Auto (Team / Default)"), chosenKit == null));
        for (int i = 0; i < runtime.kitCount(); i++) {
            String kitName = runtime.kitNameAt(i);
            kitOptions.add(SingleOptionDialogInput.OptionEntry.create(kitName,
                    Component.text(kitName), kitName.equals(chosenKit)));
        }

        List<DialogInput> inputs = List.of(
                DialogInput.numberRange("count", Component.text("Spawn Count"), 1.0f, (float) sliderMax)
                        .width(260)
                        .step(1.0f)
                        .initial(initialCount)
                        .build(),
                DialogInput.numberRange("radius", Component.text("Spawn Radius"), 1.0f, 128.0f)
                        .width(260)
                        .step(1.0f)
                        .initial(initialRadius)
                        .build(),
                DialogInput.singleOption("mode", Component.text("Spawn Mode"), modeOptions)
                        .width(260)
                        .labelVisible(true)
                        .build(),
                DialogInput.singleOption("teams", Component.text("Team Setup"), teamOptions)
                        .width(260)
                        .labelVisible(true)
                        .build(),
                DialogInput.singleOption("kit", Component.text("Spawn Kit"), kitOptions)
                        .width(260)
                        .labelVisible(true)
                        .build(),
                DialogInput.bool("random_kit", Component.text("Random Kit Pool"))
                        .initial(runtime.randomKitPool())
                        .onTrue("ON")
                        .onFalse("OFF")
                        .build()
        );

        List<ActionButton> actions = List.of(
                button("SPAWN NPCs", "Spawn around your location with these settings", 150, (view, target) -> {
                    applySpawnInputs(view, runtime);
                    int spawned = runtime.spawnConfigured(target.getLocation());
                    target.sendMessage("Spawned " + spawned + " NPCs.");
                    openSpawn(target, runtime);
                }),
                button("Apply Settings", "Save sliders and options without spawning", 150, (view, target) -> {
                    applySpawnInputs(view, runtime);
                    target.sendMessage("Spawn settings updated.");
                    openSpawn(target, runtime);
                }),
                button("Combat & AI", "Mortality, drops, aggression, respawn delay", 150, (view, target) -> {
                    applySpawnInputs(view, runtime);
                    openCombat(target, runtime);
                }),
                button("Behaviour & View", "Speed, view cap, update rate & Debug Mode", 150, (view, target) -> {
                    applySpawnInputs(view, runtime);
                    openBehaviourView(target, runtime);
                }),
                button("Crowd Actions", "Gather, heal, change modes, remove", 150, (view, target) -> {
                    applySpawnInputs(view, runtime);
                    openCrowd(target, runtime);
                }),
                button("The NULL & Orders", "Formations, Spoke, cannons & profiles", 150, (view, target) -> {
                    applySpawnInputs(view, runtime);
                    openNull(target, runtime);
                }),
                button("Kit Editor (Chests)", "Create, edit and assign gear kits", 150, (view, target) -> {
                    applySpawnInputs(view, runtime);
                    target.closeDialog();
                    KitManagerMenu.open(target, runtime);
                }),
                button("Import My Inventory", "Save your current armor and inventory as a kit", 150, (view, target) -> {
                    DirectorMenu.importInventory(target, runtime);
                    openSpawn(target, runtime);
                })
        );

        show(player, "Crowd Director", List.of(DialogBody.plainMessage(statusLine(player, runtime), 320)),
                inputs, actions, 2, closeButton("Close"));
    }

    public static void openCombat(Player player, NpcRuntime runtime) {
        int respawnSec = runtime.respawnDelayTicks() < 0 ? -1 : Math.min(60, runtime.respawnDelayTicks() / 20);
        List<DialogInput> inputs = List.of(
                DialogInput.numberRange("max_attackers", Component.text("Attackers / Player (0 = no limit)"), 0.0f, 20.0f)
                        .width(260)
                        .step(1.0f)
                        .initial((float) Math.max(0, Math.min(20, runtime.maxAttackers())))
                        .build(),
                DialogInput.numberRange("aggression", Component.text("Aggression"), 0.25f, 3.0f)
                        .width(260)
                        .step(0.05f)
                        .initial((float) clamp(runtime.aggression(), 0.25, 3.0))
                        .build(),
                DialogInput.numberRange("respawn_sec", Component.text("Respawn Delay (sec, -1 = despawn)"), -1.0f, 60.0f)
                        .width(260)
                        .step(1.0f)
                        .initial((float) respawnSec)
                        .build(),
                DialogInput.bool("mortal", Component.text("Mortal (NPCs can die)"))
                        .initial(runtime.mortal())
                        .build(),
                DialogInput.bool("drop_items", Component.text("Drop Items on Death"))
                        .initial(runtime.dropItems())
                        .build(),
                DialogInput.bool("mobs_attack", Component.text("Hostile Mobs Hunt NPCs"))
                        .initial(runtime.mobsAttack())
                        .build(),
                DialogInput.bool("swarm", Component.text("All Go For Lone Player"))
                        .initial(runtime.swarmLonePlayer())
                        .build()
        );

        List<ActionButton> actions = List.of(
                button("Apply Combat Settings", "Save combat sliders and toggles", 150, (view, target) -> {
                    applyCombatInputs(view, runtime);
                    target.sendMessage("Combat settings updated.");
                    openCombat(target, runtime);
                }),
                button("Save & Back", "Apply changes and return to Crowd Director", 150, (view, target) -> {
                    applyCombatInputs(view, runtime);
                    openSpawn(target, runtime);
                })
        );

        show(player, "Crowd Director — Combat",
                List.of(DialogBody.plainMessage(statusLine(player, runtime), 320)),
                inputs, actions, 2, backButton(runtime));
    }

    public static void openBehaviourView(Player player, NpcRuntime runtime) {
        int capMax = Math.max(1, Math.min(500, runtime.capacity()));
        List<DialogInput> inputs = List.of(
                DialogInput.numberRange("speed", Component.text("Walking Speed"), 0.25f, 3.0f)
                        .width(260)
                        .step(0.05f)
                        .initial((float) clamp(runtime.movementSpeed(), 0.25, 3.0))
                        .build(),
                DialogInput.numberRange("head_tracking", Component.text("Head Tracking Speed"), 0.25f, 3.0f)
                        .width(260)
                        .step(0.05f)
                        .initial((float) clamp(runtime.headTracking(), 0.25, 3.0))
                        .build(),
                DialogInput.numberRange("visible_cap", Component.text("Visible NPC Cap"), 1.0f, (float) capMax)
                        .width(260)
                        .step(1.0f)
                        .initial((float) Math.max(1, Math.min(capMax, runtime.visibleCap())))
                        .build(),
                DialogInput.numberRange("bandwidth", Component.text("Update Rate Multiplier"), 0.25f, 8.0f)
                        .width(260)
                        .step(0.25f)
                        .initial((float) clamp(runtime.bandwidthMultiplier(), 0.25, 8.0))
                        .build(),
                DialogInput.bool("paused", Component.text("Pause All Movement"))
                        .initial(runtime.paused())
                        .build(),
                DialogInput.bool("nametags", Component.text("Show Name Tags"))
                        .initial(runtime.nametagsVisible())
                        .build(),
                DialogInput.bool("null_soldiers", Component.text("NULL Soldiers Style"))
                        .initial(runtime.nullSoldiers())
                        .build(),
                DialogInput.bool("debug_mode", Component.text("Debug Mode (HUD + Markers)"))
                        .initial(runtime.isDebugEnabled(player))
                        .build(),
                DialogInput.bool("hit_debug", Component.text("Hit Diagnostics (Log)"))
                        .initial(runtime.hitDebugEnabled())
                        .build()
        );

        Component info = statusLine(player, runtime)
                .append(Component.newline())
                .append(Component.text(runtime.personalitySummary(), NamedTextColor.GRAY));

        List<ActionButton> actions = List.of(
                button("Apply Behaviour & View", "Save speeds, caps, and debug toggles", 150, (view, target) -> {
                    applyBehaviourViewInputs(view, target, runtime);
                    target.sendMessage("Behaviour & View updated.");
                    openBehaviourView(target, runtime);
                }),
                button("Save & Back", "Apply changes and return to Crowd Director", 150, (view, target) -> {
                    applyBehaviourViewInputs(view, target, runtime);
                    openSpawn(target, runtime);
                })
        );

        show(player, "Crowd Director — Behaviour & View",
                List.of(DialogBody.plainMessage(info, 320)),
                inputs, actions, 2, backButton(runtime));
    }

    public static void openCrowd(Player player, NpcRuntime runtime) {
        Component header = statusLine(player, runtime)
                .append(Component.newline())
                .append(Component.text("Selected kit: " + runtime.selectedKitName(), NamedTextColor.GRAY));

        List<ActionButton> actions = List.of(
                button("Make All Wander", "Switch all living NPCs to Wander mode", 150, (view, target) -> {
                    target.sendMessage("NPCs now wandering: " + runtime.setAllModes(CrowdSpawner.WANDER_MODE));
                    openCrowd(target, runtime);
                }),
                button("Make All PvP", "Switch all living NPCs to PvP mode", 150, (view, target) -> {
                    target.sendMessage("NPCs now fighting: " + runtime.setAllModes(CrowdSpawner.PVP_MODE));
                    openCrowd(target, runtime);
                }),
                button("Make All Neutral", "Switch all living NPCs to Neutral mode", 150, (view, target) -> {
                    target.sendMessage("NPCs now neutral: " + runtime.setAllModes(CrowdSpawner.NEUTRAL_MODE));
                    openCrowd(target, runtime);
                }),
                button("Bring Them To Me", "Gather living NPCs across spawn radius", 150, (view, target) -> {
                    target.sendMessage("Moved " + runtime.gather(target.getLocation()) + " NPCs.");
                    openCrowd(target, runtime);
                }),
                button("Heal All", "Restore HP and clear negative effects", 150, (view, target) -> {
                    target.sendMessage("NPCs healed: " + runtime.healAll());
                    openCrowd(target, runtime);
                }),
                button("Apply Selected Kit", "Equip all living NPCs with " + runtime.selectedKitName(), 150, (view, target) -> {
                    runtime.applySelectedKitToAll();
                    target.sendMessage("Applied kit " + runtime.selectedKitName() + " to all NPCs.");
                    openCrowd(target, runtime);
                }),
                button("Damage Nearby (16m)", "Deal 2 hearts to NPCs within 16 blocks", 150, (view, target) -> {
                    target.sendMessage("Damaged " + runtime.damageActors(target.getLocation(), 16, 4.0f, DamageKind.MAGIC) + " NPCs.");
                    openCrowd(target, runtime);
                }),
                button("Kill Nearby (16m)", "Kill NPCs within 16 blocks", 150, (view, target) -> {
                    target.sendMessage("Killed " + runtime.damageActors(target.getLocation(), 16, Float.MAX_VALUE, DamageKind.KILL) + " NPCs.");
                    openCrowd(target, runtime);
                }),
                button("Kill Everyone...", "Confirm killing every living NPC", 150, (view, target) ->
                        confirmAction(target, "Kill Every NPC?", "Kill all living NPCs with death animations and drops?",
                                () -> {
                                    target.sendMessage("Killed " + runtime.damageActors(null, 0, Float.MAX_VALUE, DamageKind.KILL) + " NPCs.");
                                    openCrowd(target, runtime);
                                }, () -> openCrowd(target, runtime))),
                button("Remove Everyone...", "Confirm clearing all NPCs immediately", 150, (view, target) ->
                        confirmAction(target, "Remove All NPCs?", "Remove all NPCs immediately without deaths or drops?",
                                () -> {
                                    runtime.clear();
                                    target.sendMessage("Cleared all NPCs.");
                                    openCrowd(target, runtime);
                                }, () -> openCrowd(target, runtime)))
        );

        show(player, "Crowd Director — Crowd",
                List.of(DialogBody.plainMessage(header, 320)),
                List.of(), actions, 2, backButton(runtime));
    }

    public static void openNull(Player player, NpcRuntime runtime) {
        List<String> profiles = runtime.profileNames();
        List<DialogInput> inputs = new ArrayList<>();
        if (!profiles.isEmpty()) {
            List<SingleOptionDialogInput.OptionEntry> entries = new ArrayList<>();
            for (int i = 0; i < profiles.size(); i++) {
                String profile = profiles.get(i);
                int stock = runtime.summoner().reserve().left(profile);
                entries.add(SingleOptionDialogInput.OptionEntry.create(profile,
                        Component.text(profile + " (reserve: " + stock + ")"), i == 0));
            }
            inputs.add(DialogInput.singleOption("profile", Component.text("NULL Profile"), entries)
                    .width(260)
                    .labelVisible(true)
                    .build());
        }
        inputs.add(DialogInput.numberRange("profile_count", Component.text("Profile Spawn Count"), 1.0f, 50.0f)
                .width(260)
                .step(1.0f)
                .initial(1.0f)
                .build());
        inputs.add(DialogInput.bool("ally", Component.text("You Are NULL Ally"))
                .initial(runtime.summoner().isAlly(player.getUniqueId()))
                .build());

        List<ActionButton> actions = new ArrayList<>();
        if (!profiles.isEmpty()) {
            actions.add(button("Spawn Profile", "Spawn the chosen profile count here", 150, (view, target) -> {
                applyAlly(view, target, runtime);
                String key = chosenProfile(view, profiles);
                int count = Math.max(1, Math.min(50, Math.round(orDefault(view.getFloat("profile_count"), 1.0f))));
                target.performCommand("npctest profile spawn " + key + " " + count);
                openNull(target, runtime);
            }));
            actions.add(button("Convert Nearest", "Turn the nearest NPC into this profile", 150, (view, target) -> {
                applyAlly(view, target, runtime);
                String key = chosenProfile(view, profiles);
                target.performCommand("npctest profile convert " + key + " 1");
                openNull(target, runtime);
            }));
            actions.add(button("Give Summoning Rod", "Give a summoning rod for this profile (squad of 5)", 150, (view, target) -> {
                applyAlly(view, target, runtime);
                String key = chosenProfile(view, profiles);
                target.performCommand("npctest rod " + key + " 5");
                openNull(target, runtime);
            }));
        }
        actions.add(button("Apply Ally Toggle", "Save ally status for yourself", 150, (view, target) -> {
            applyAlly(view, target, runtime);
            openNull(target, runtime);
        }));
        actions.add(button("Order: Free", "NULL act freely", 150, (view, target) -> {
            target.performCommand("npctest order free");
            openNull(target, runtime);
        }));
        actions.add(button("Order: Hold", "Stand still and watch", 150, (view, target) -> {
            target.performCommand("npctest order hold");
            openNull(target, runtime);
        }));
        actions.add(button("Order: Fall In Here", "Form ranks behind you", 150, (view, target) -> {
            target.performCommand("npctest order form");
            openNull(target, runtime);
        }));
        actions.add(button("Order: Follow Me", "Follow in formation behind you", 150, (view, target) -> {
            target.performCommand("npctest order follow");
            openNull(target, runtime);
        }));
        actions.add(button("Order: March (Aim)", "March to the block you are looking at", 150, (view, target) -> {
            target.closeDialog();
            target.performCommand("npctest order march");
        }));
        actions.add(button("Order: Kneel to Me", "Ranked NULL bow, nearest first", 150, (view, target) -> {
            target.performCommand("npctest order kneel " + target.getName());
            openNull(target, runtime);
        }));
        actions.add(button("Order: Attack Nearest", "Send all NULL at the nearest non-ally player", 150, (view, target) -> {
            Player victim = nearestOtherPlayer(target, runtime, true);
            if (victim == null) target.sendMessage("There is nobody else to set them on.");
            else target.performCommand("npctest order attack " + victim.getName());
            openNull(target, runtime);
        }));
        actions.add(button("Spoke: Watch", "Spoke stalks nearest player peacefully", 150, (view, target) -> {
            target.performCommand("npctest spoke watch");
            openNull(target, runtime);
        }));
        actions.add(button("Spoke: Duel Nearest", "Spoke duels while the NULL form a ring", 150, (view, target) -> {
            Player victim = nearestOtherPlayer(target, runtime, false);
            target.performCommand("npctest spoke duel " + (victim == null ? target.getName() : victim.getName()));
            openNull(target, runtime);
        }));
        actions.add(button("Spoke: Stand Down", "Release Spoke from special order", 150, (view, target) -> {
            target.performCommand("npctest spoke free");
            openNull(target, runtime);
        }));
        actions.add(button("Cannon: Wither (Real)", "Fire wither cannon where you look", 150, (view, target) -> {
            target.closeDialog();
            target.performCommand("npctest cannon wither 40 gameplay");
        }));
        actions.add(button("Cannon: Wither (Show)", "Cinematic wither strike where you look", 150, (view, target) -> {
            target.closeDialog();
            target.performCommand("npctest cannon wither 40 cinematic");
        }));
        actions.add(button("Cannon: Drop Wardens", "Drop 3 wardens where you look", 150, (view, target) -> {
            target.closeDialog();
            target.performCommand("npctest cannon mob warden 3");
        }));
        actions.add(button("Cannon: Clear", "Stand down all active cannons", 150, (view, target) -> {
            target.performCommand("npctest cannon clear");
            openNull(target, runtime);
        }));
        actions.add(button("Script: Army", "Run army entrance script", 150, (view, target) -> {
            target.closeDialog();
            target.performCommand("npctest script run army");
        }));
        actions.add(button("Script: Duel", "Run duel scene script", 150, (view, target) -> {
            target.closeDialog();
            target.performCommand("npctest script run duel");
        }));
        actions.add(button("Script: Entrance", "Run scripts/entrance.yml where you look", 150, (view, target) -> {
            target.closeDialog();
            target.performCommand("npctest script run entrance");
        }));

        show(player, "Crowd Director — The NULL",
                List.of(DialogBody.plainMessage(statusLine(player, runtime), 320)),
                inputs, actions, 2, backButton(runtime));
    }

    private static void applySpawnInputs(DialogResponseView view, NpcRuntime runtime) {
        Float count = view.getFloat("count");
        if (count != null) runtime.setSpawnCount(Math.round(count));

        Float radius = view.getFloat("radius");
        if (radius != null) runtime.setSpawnRadius(Math.max(1, Math.min(128, Math.round(radius))));

        String mode = view.getText("mode");
        if (mode != null) {
            runtime.setSpawnPvp(mode.equals("pvp"));
            runtime.setSpawnNeutralMode(mode.equals("neutral"));
        }

        String teams = view.getText("teams");
        if (teams != null) {
            try {
                runtime.setTeamMode(Integer.parseInt(teams));
            } catch (NumberFormatException ignored) {
            }
        }

        String kit = view.getText("kit");
        if (kit != null) {
            if (kit.equals("__auto__")) runtime.unchooseKit();
            else runtime.chooseKit(kit);
        }

        Boolean randomKit = view.getBoolean("random_kit");
        if (randomKit != null) runtime.setRandomKitPool(randomKit);
    }

    private static void applyCombatInputs(DialogResponseView view, NpcRuntime runtime) {
        Float maxAttackers = view.getFloat("max_attackers");
        if (maxAttackers != null) runtime.setMaxAttackers(Math.round(maxAttackers));

        Float aggression = view.getFloat("aggression");
        if (aggression != null) runtime.setAggression(round2(clamp(aggression, 0.25, 3.0)));

        Float respawnSec = view.getFloat("respawn_sec");
        if (respawnSec != null) {
            int sec = Math.round(respawnSec);
            runtime.setRespawnDelayTicks(sec < 0 ? -1 : sec * 20);
        }

        Boolean mortal = view.getBoolean("mortal");
        if (mortal != null) runtime.setMortal(mortal);

        Boolean dropItems = view.getBoolean("drop_items");
        if (dropItems != null) runtime.setDropItems(dropItems);

        Boolean mobsAttack = view.getBoolean("mobs_attack");
        if (mobsAttack != null) runtime.setMobsAttack(mobsAttack);

        Boolean swarm = view.getBoolean("swarm");
        if (swarm != null) runtime.setSwarmLonePlayer(swarm);
    }

    private static void applyBehaviourViewInputs(DialogResponseView view, Player player, NpcRuntime runtime) {
        Float speed = view.getFloat("speed");
        if (speed != null) runtime.setMovementSpeed(round2(clamp(speed, 0.25, 3.0)));

        Float headTracking = view.getFloat("head_tracking");
        if (headTracking != null) runtime.setHeadTracking(round2(clamp(headTracking, 0.25, 3.0)));

        Float visibleCap = view.getFloat("visible_cap");
        if (visibleCap != null) runtime.setVisibleCap(Math.max(1, Math.min(runtime.capacity(), Math.round(visibleCap))));

        Float bandwidth = view.getFloat("bandwidth");
        if (bandwidth != null) runtime.setBandwidthMultiplier(round2(clamp(bandwidth, 0.25, 8.0)));

        Boolean paused = view.getBoolean("paused");
        if (paused != null) runtime.setPaused(paused);

        Boolean nametags = view.getBoolean("nametags");
        if (nametags != null) runtime.setNametagsVisible(nametags);

        Boolean nullSoldiers = view.getBoolean("null_soldiers");
        if (nullSoldiers != null) runtime.setNullSoldiers(nullSoldiers);

        Boolean debugMode = view.getBoolean("debug_mode");
        if (debugMode != null) runtime.setDebug(player, debugMode);

        Boolean hitDebug = view.getBoolean("hit_debug");
        if (hitDebug != null) runtime.setHitDebug(hitDebug);
    }

    private static void applyAlly(DialogResponseView view, Player player, NpcRuntime runtime) {
        Boolean ally = view.getBoolean("ally");
        if (ally != null) runtime.summoner().setAlly(player.getUniqueId(), ally);
    }

    private static String chosenProfile(DialogResponseView view, List<String> profiles) {
        String picked = view.getText("profile");
        if (picked != null && profiles.contains(picked)) return picked;
        return profiles.getFirst();
    }

    private static Player nearestOtherPlayer(Player origin, NpcRuntime runtime, boolean excludeAllies) {
        Player best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (Player other : origin.getWorld().getPlayers()) {
            if (other.equals(origin)) continue;
            if (excludeAllies && runtime.summoner().isAlly(other.getUniqueId())) continue;
            double distSq = other.getLocation().distanceSquared(origin.getLocation());
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                best = other;
            }
        }
        return best;
    }

    private static Component statusLine(Player player, NpcRuntime runtime) {
        String summary = String.format(Locale.ROOT,
                "NPCs: %d / %d  |  Visible: %d  |  Tick: %.2f ms  |  Net: %d KB/s",
                runtime.actorCount(), runtime.capacity(), runtime.visibleCount(player),
                runtime.lastTickNanos() / 1.0e6, runtime.bytesPerSecond(player) / 1024);
        String flags = (runtime.paused() ? "PAUSED" : "RUNNING")
                + "  |  Debug: " + (runtime.isDebugEnabled(player) ? "ON" : "OFF")
                + "  |  Hits: " + (runtime.hitDebugEnabled() ? "ON" : "OFF");
        return Component.text(summary, NamedTextColor.AQUA)
                .append(Component.newline())
                .append(Component.text(flags, runtime.paused() ? NamedTextColor.YELLOW : NamedTextColor.GREEN));
    }

    private static void confirmAction(Player player, String title, String message, Runnable onYes, Runnable onNo) {
        ActionButton yes = button("Confirm", null, 120, (view, target) -> onYes.run());
        ActionButton no = button("Cancel", null, 120, (view, target) -> onNo.run());
        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text(title))
                        .pause(false)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(Component.text(message), 280)))
                        .build())
                .type(DialogType.confirmation(yes, no)));
        player.showDialog(dialog);
    }

    private static void show(Player player, String title, List<DialogBody> body, List<DialogInput> inputs,
                             List<ActionButton> actions, int columns, ActionButton exitButton) {
        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text(title))
                        .pause(false)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(body)
                        .inputs(inputs)
                        .build())
                .type(DialogType.multiAction(actions, exitButton, columns)));
        player.showDialog(dialog);
    }

    private static ActionButton backButton(NpcRuntime runtime) {
        return button("Back", "Return to Crowd Director", 150, (view, target) -> openSpawn(target, runtime));
    }

    private static ActionButton closeButton(String label) {
        return button(label, null, 150, (view, target) -> target.closeDialog());
    }

    private interface PlayerAction {
        void run(DialogResponseView view, Player player);
    }

    private static ActionButton button(String label, String tooltip, int width, PlayerAction handler) {
        DialogActionCallback callback = (view, audience) -> {
            if (audience instanceof Player target) handler.run(view, target);
        };
        ActionButton.Builder builder = ActionButton.builder(Component.text(label))
                .width(width)
                .action(DialogAction.customClick(callback, CLICK_OPTIONS));
        if (tooltip != null && !tooltip.isEmpty()) builder.tooltip(Component.text(tooltip));
        return builder.build();
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private static float orDefault(Float value, float fallback) {
        return value != null ? value : fallback;
    }
}
