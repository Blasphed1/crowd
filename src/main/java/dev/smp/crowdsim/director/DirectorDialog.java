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
import org.bukkit.entity.Player;

public final class DirectorDialog {
    private static final String[] TEAM_LABELS = {"Dos Equipos", "Todos Equipo A", "Todos Equipo B", "Todos vs Todos"};
    private static final int INPUT_WIDTH = 220;
    private static final int BTN_WIDTH = 148;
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
                SingleOptionDialogInput.OptionEntry.create("wander", Component.text("Wander"), currentMode.equals("wander")),
                SingleOptionDialogInput.OptionEntry.create("pvp", Component.text("PvP"), currentMode.equals("pvp")),
                SingleOptionDialogInput.OptionEntry.create("neutral", Component.text("Neutral"), currentMode.equals("neutral"))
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
                Component.text("Auto (Equipo / Default)"), chosenKit == null));
        for (int i = 0; i < runtime.kitCount(); i++) {
            String kitName = runtime.kitNameAt(i);
            kitOptions.add(SingleOptionDialogInput.OptionEntry.create(kitName,
                    Component.text(kitName), kitName.equals(chosenKit)));
        }

        List<DialogInput> inputs = List.of(
                DialogInput.numberRange("count", Component.text("Cantidad"), 1.0f, (float) sliderMax)
                        .width(INPUT_WIDTH).step(1.0f).initial(initialCount).build(),
                DialogInput.numberRange("radius", Component.text("Radio"), 1.0f, 128.0f)
                        .width(INPUT_WIDTH).step(1.0f).initial(initialRadius).build(),
                DialogInput.singleOption("mode", Component.text("Modo"), modeOptions)
                        .width(INPUT_WIDTH).labelVisible(true).build(),
                DialogInput.singleOption("teams", Component.text("Equipos"), teamOptions)
                        .width(INPUT_WIDTH).labelVisible(true).build(),
                DialogInput.singleOption("kit", Component.text("Kit"), kitOptions)
                        .width(INPUT_WIDTH).labelVisible(true).build(),
                DialogInput.bool("random_kit", Component.text("Kits Aleatorios"))
                        .initial(runtime.randomKitPool()).build()
        );

        List<ActionButton> actions = List.of(
                button("Spawn NPCs", "Genera los NPCs alrededor tuyo", (view, target) -> {
                    applySpawnInputs(view, runtime);
                    int spawned = runtime.spawnConfigured(target.getLocation());
                    target.sendMessage("Spawned " + spawned + " NPCs.");
                    openSpawn(target, runtime);
                }),
                button("Guardar Ajustes", "Guarda la configuracion sin spawnear", (view, target) -> {
                    applySpawnInputs(view, runtime);
                    openSpawn(target, runtime);
                }),
                button("Combate", "Mortalidad, drops, aggro y respawn", (view, target) -> {
                    applySpawnInputs(view, runtime);
                    openCombat(target, runtime);
                }),
                button("Vista & Velocidad", "Velocidad, aim, limite visible y Debug", (view, target) -> {
                    applySpawnInputs(view, runtime);
                    openBehaviourView(target, runtime);
                }),
                button("Crowd", "Modos, curar, atraer y limpiar NPCs", (view, target) -> {
                    applySpawnInputs(view, runtime);
                    openCrowd(target, runtime);
                }),
                button("The NULL", "Ordenes, perfiles, Spoke y cañones", (view, target) -> {
                    applySpawnInputs(view, runtime);
                    openNull(target, runtime);
                }),
                button("Editor de Kits", "Abre el menu de inventario para kits", (view, target) -> {
                    applySpawnInputs(view, runtime);
                    target.closeDialog();
                    KitManagerMenu.open(target, runtime);
                }),
                button("Importar Mi Inv", "Guarda tu equipamiento actual como kit", (view, target) -> {
                    DirectorMenu.importInventory(target, runtime);
                    openSpawn(target, runtime);
                })
        );

        show(player, "Crowd Director", statusLine(player, runtime), inputs, actions, 2, closeButton("Cerrar"));
    }

    public static void openCombat(Player player, NpcRuntime runtime) {
        int respawnSec = runtime.respawnDelayTicks() < 0 ? -1 : Math.min(60, runtime.respawnDelayTicks() / 20);
        List<DialogInput> inputs = List.of(
                DialogInput.numberRange("max_attackers", Component.text("Max Atacantes / Jugador"), 0.0f, 20.0f)
                        .width(INPUT_WIDTH).step(1.0f).initial((float) Math.max(0, Math.min(20, runtime.maxAttackers()))).build(),
                DialogInput.numberRange("aggression", Component.text("Agresividad"), 0.25f, 3.0f)
                        .width(INPUT_WIDTH).step(0.05f).initial((float) clamp(runtime.aggression(), 0.25, 3.0)).build(),
                DialogInput.numberRange("respawn_sec", Component.text("Respawn (seg, -1 = off)"), -1.0f, 60.0f)
                        .width(INPUT_WIDTH).step(1.0f).initial((float) respawnSec).build(),
                DialogInput.bool("mortal", Component.text("Mortales")).initial(runtime.mortal()).build(),
                DialogInput.bool("drop_items", Component.text("Dropear Items al Morir")).initial(runtime.dropItems()).build(),
                DialogInput.bool("mobs_attack", Component.text("Mobs Hostiles Atacan NPCs")).initial(runtime.mobsAttack()).build(),
                DialogInput.bool("swarm", Component.text("Todos Contra Un Solo Jugador")).initial(runtime.swarmLonePlayer()).build()
        );

        List<ActionButton> actions = List.of(
                button("Aplicar", "Guarda cambios de combate", (view, target) -> {
                    applyCombatInputs(view, runtime);
                    openCombat(target, runtime);
                }),
                button("Guardar y Volver", "Guarda y regresa al menu principal", (view, target) -> {
                    applyCombatInputs(view, runtime);
                    openSpawn(target, runtime);
                })
        );

        show(player, "Director — Combate", statusLine(player, runtime), inputs, actions, 2, backButton(runtime));
    }

    public static void openBehaviourView(Player player, NpcRuntime runtime) {
        int capMax = Math.max(1, Math.min(500, runtime.capacity()));
        List<DialogInput> inputs = List.of(
                DialogInput.numberRange("speed", Component.text("Velocidad"), 0.25f, 3.0f)
                        .width(INPUT_WIDTH).step(0.05f).initial((float) clamp(runtime.movementSpeed(), 0.25, 3.0)).build(),
                DialogInput.numberRange("head_tracking", Component.text("Fluidez de Aim"), 0.25f, 3.0f)
                        .width(INPUT_WIDTH).step(0.05f).initial((float) clamp(runtime.headTracking(), 0.25, 3.0)).build(),
                DialogInput.numberRange("visible_cap", Component.text("Limite Visible"), 1.0f, (float) capMax)
                        .width(INPUT_WIDTH).step(1.0f).initial((float) Math.max(1, Math.min(capMax, runtime.visibleCap()))).build(),
                DialogInput.numberRange("bandwidth", Component.text("Frecuencia de Red"), 0.25f, 8.0f)
                        .width(INPUT_WIDTH).step(0.25f).initial((float) clamp(runtime.bandwidthMultiplier(), 0.25, 8.0)).build(),
                DialogInput.bool("paused", Component.text("Pausar Simulacion")).initial(runtime.paused()).build(),
                DialogInput.bool("nametags", Component.text("Mostrar Nametags")).initial(runtime.nametagsVisible()).build(),
                DialogInput.bool("null_soldiers", Component.text("Estilo NULL Soldiers")).initial(runtime.nullSoldiers()).build(),
                DialogInput.bool("debug_mode", Component.text("Modo Debug (HUD + Hitbox)")).initial(runtime.isDebugEnabled(player)).build(),
                DialogInput.bool("hit_debug", Component.text("Log de Hits")).initial(runtime.hitDebugEnabled()).build()
        );

        Component info = statusLine(player, runtime)
                .append(Component.newline())
                .append(Component.text(runtime.personalitySummary(), NamedTextColor.GRAY));

        List<ActionButton> actions = List.of(
                button("Aplicar", "Guarda ajustes de vista y debug", (view, target) -> {
                    applyBehaviourViewInputs(view, target, runtime);
                    openBehaviourView(target, runtime);
                }),
                button("Guardar y Volver", "Guarda y regresa al menu principal", (view, target) -> {
                    applyBehaviourViewInputs(view, target, runtime);
                    openSpawn(target, runtime);
                })
        );

        show(player, "Director — Vista & Debug", info, inputs, actions, 2, backButton(runtime));
    }

    public static void openCrowd(Player player, NpcRuntime runtime) {
        Component header = statusLine(player, runtime)
                .append(Component.newline())
                .append(Component.text("Kit actual: " + runtime.selectedKitName(), NamedTextColor.GRAY));

        List<ActionButton> actions = List.of(
                button("Todos: Wander", "Pone a los NPCs a caminar", (view, target) -> {
                    target.sendMessage("Wander: " + runtime.setAllModes(CrowdSpawner.WANDER_MODE));
                    openCrowd(target, runtime);
                }),
                button("Todos: PvP", "Pone a los NPCs a pelear", (view, target) -> {
                    target.sendMessage("PvP: " + runtime.setAllModes(CrowdSpawner.PVP_MODE));
                    openCrowd(target, runtime);
                }),
                button("Todos: Neutral", "Solo responden si los atacan", (view, target) -> {
                    target.sendMessage("Neutral: " + runtime.setAllModes(CrowdSpawner.NEUTRAL_MODE));
                    openCrowd(target, runtime);
                }),
                button("Llamarlos Aqui", "Caminan hacia tu posicion actual", (view, target) -> {
                    target.sendMessage("En camino: " + runtime.gather(target.getLocation()) + " NPCs.");
                    openCrowd(target, runtime);
                }),
                button("Curar a Todos", "Restaura toda su vida", (view, target) -> {
                    target.sendMessage("Curados: " + runtime.healAll());
                    openCrowd(target, runtime);
                }),
                button("Aplicar Kit a Todos", "Equipa " + runtime.selectedKitName() + " a todos", (view, target) -> {
                    runtime.applySelectedKitToAll();
                    openCrowd(target, runtime);
                }),
                button("Dañar Cercanos (16m)", "Aplica 4 de daño a NPCs en 16 bloques", (view, target) -> {
                    target.sendMessage("Dañados: " + runtime.damageActors(target.getLocation(), 16, 4.0f, DamageKind.MAGIC));
                    openCrowd(target, runtime);
                }),
                button("Matar Cercanos (16m)", "Elimina NPCs en 16 bloques", (view, target) -> {
                    target.sendMessage("Muertos: " + runtime.damageActors(target.getLocation(), 16, Float.MAX_VALUE, DamageKind.KILL));
                    openCrowd(target, runtime);
                }),
                button("Matar a Todos...", "Pide confirmacion", (view, target) ->
                        confirmAction(target, "Matar a Todos", "Matar a todos los NPCs vivos con drops?",
                                () -> {
                                    target.sendMessage("Muertos: " + runtime.damageActors(null, 0, Float.MAX_VALUE, DamageKind.KILL));
                                    openCrowd(target, runtime);
                                }, () -> openCrowd(target, runtime))),
                button("Borrar a Todos...", "Pide confirmacion", (view, target) ->
                        confirmAction(target, "Borrar a Todos", "Eliminar todos los NPCs inmediatamente?",
                                () -> {
                                    runtime.clear();
                                    openCrowd(target, runtime);
                                }, () -> openCrowd(target, runtime)))
        );

        show(player, "Director — Crowd", header, List.of(), actions, 2, backButton(runtime));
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
                        Component.text(profile + " (" + stock + ")"), i == 0));
            }
            inputs.add(DialogInput.singleOption("profile", Component.text("Perfil NULL"), entries)
                    .width(INPUT_WIDTH).labelVisible(true).build());
        }
        inputs.add(DialogInput.numberRange("profile_count", Component.text("Cantidad"), 1.0f, 50.0f)
                .width(INPUT_WIDTH).step(1.0f).initial(1.0f).build());
        inputs.add(DialogInput.bool("ally", Component.text("Eres Aliado"))
                .initial(runtime.summoner().isAlly(player.getUniqueId())).build());

        List<ActionButton> actions = new ArrayList<>();
        if (!profiles.isEmpty()) {
            actions.add(button("Spawn Perfil", "Spawnea el perfil seleccionado", (view, target) -> {
                applyAlly(view, target, runtime);
                String key = chosenProfile(view, profiles);
                int count = Math.max(1, Math.min(50, Math.round(orDefault(view.getFloat("profile_count"), 1.0f))));
                target.performCommand("npctest profile spawn " + key + " " + count);
                openNull(target, runtime);
            }));
            actions.add(button("Convertir Cercano", "Convierte el NPC mas cercano", (view, target) -> {
                applyAlly(view, target, runtime);
                target.performCommand("npctest profile convert " + chosenProfile(view, profiles) + " 1");
                openNull(target, runtime);
            }));
            actions.add(button("Dar Varita (5)", "Varita para invocar escuadron", (view, target) -> {
                applyAlly(view, target, runtime);
                target.performCommand("npctest rod " + chosenProfile(view, profiles) + " 5");
                openNull(target, runtime);
            }));
        }
        actions.add(button("Guardar Aliado", "Actualiza tu estado de aliado", (view, target) -> {
            applyAlly(view, target, runtime);
            openNull(target, runtime);
        }));
        actions.add(button("Orden: Free", "Actuan libremente", (view, target) -> {
            target.performCommand("npctest order free");
            openNull(target, runtime);
        }));
        actions.add(button("Orden: Hold", "Se detienen quietos", (view, target) -> {
            target.performCommand("npctest order hold");
            openNull(target, runtime);
        }));
        actions.add(button("Orden: Formar Aqui", "Forman filas detras tuyo", (view, target) -> {
            target.performCommand("npctest order form");
            openNull(target, runtime);
        }));
        actions.add(button("Orden: Seguir", "Marchan detras tuyo", (view, target) -> {
            target.performCommand("npctest order follow");
            openNull(target, runtime);
        }));
        actions.add(button("Orden: Marchar", "Caminan hacia donde miras", (view, target) -> {
            target.closeDialog();
            target.performCommand("npctest order march");
        }));
        actions.add(button("Orden: Arrodillar", "Se arrodillan hacia ti", (view, target) -> {
            target.performCommand("npctest order kneel " + target.getName());
            openNull(target, runtime);
        }));
        actions.add(button("Orden: Atacar Cercano", "Atacan al jugador enemigo cercano", (view, target) -> {
            Player victim = nearestOtherPlayer(target, runtime, true);
            if (victim == null) target.sendMessage("No hay otro jugador objetivo.");
            else target.performCommand("npctest order attack " + victim.getName());
            openNull(target, runtime);
        }));
        actions.add(button("Spoke, Cañones & Scripts", "Acciones especiales y cinematicas", (view, target) -> {
            applyAlly(view, target, runtime);
            openNullSpecial(target, runtime);
        }));

        show(player, "Director — The NULL", statusLine(player, runtime), inputs, actions, 2, backButton(runtime));
    }

    public static void openNullSpecial(Player player, NpcRuntime runtime) {
        List<ActionButton> actions = List.of(
                button("Spoke: Watch", "Vigila al jugador cercano", (view, target) -> {
                    target.performCommand("npctest spoke watch");
                    openNullSpecial(target, runtime);
                }),
                button("Spoke: Duel", "Duelo mientras los NULL hacen anillo", (view, target) -> {
                    Player victim = nearestOtherPlayer(target, runtime, false);
                    target.performCommand("npctest spoke duel " + (victim == null ? target.getName() : victim.getName()));
                    openNullSpecial(target, runtime);
                }),
                button("Spoke: Stand Down", "Libera a Spoke de su orden", (view, target) -> {
                    target.performCommand("npctest spoke free");
                    openNullSpecial(target, runtime);
                }),
                button("Wither Strike (Real)", "Ataque wither donde miras", (view, target) -> {
                    target.closeDialog();
                    target.performCommand("npctest cannon wither 40 gameplay");
                }),
                button("Wither Strike (Show)", "Solo visual donde miras", (view, target) -> {
                    target.closeDialog();
                    target.performCommand("npctest cannon wither 40 cinematic");
                }),
                button("Drop Wardens", "Lanza 3 wardens donde miras", (view, target) -> {
                    target.closeDialog();
                    target.performCommand("npctest cannon mob warden 3");
                }),
                button("Limpiar Cañones", "Detiene cañones activos", (view, target) -> {
                    target.performCommand("npctest cannon clear");
                    openNullSpecial(target, runtime);
                }),
                button("Script: Army", "Ejecuta script army", (view, target) -> {
                    target.closeDialog();
                    target.performCommand("npctest script run army");
                }),
                button("Script: Duel", "Ejecuta script duel", (view, target) -> {
                    target.closeDialog();
                    target.performCommand("npctest script run duel");
                }),
                button("Script: Entrance", "Ejecuta entrance.yml donde miras", (view, target) -> {
                    target.closeDialog();
                    target.performCommand("npctest script run entrance");
                })
        );

        ActionButton backNull = button("Atras", "Volver a The NULL", (view, target) -> openNull(target, runtime));
        show(player, "The NULL — Especiales", statusLine(player, runtime), List.of(), actions, 2, backNull);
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
                "NPCs %d/%d  •  Visibles %d  •  %.2f ms  •  %d KB/s",
                runtime.actorCount(), runtime.capacity(), runtime.visibleCount(player),
                runtime.lastTickNanos() / 1.0e6, runtime.bytesPerSecond(player) / 1024);
        String flags = (runtime.paused() ? "PAUSADO" : "ACTIVO")
                + "  •  Debug " + (runtime.isDebugEnabled(player) ? "ON" : "OFF");
        return Component.text(summary, NamedTextColor.AQUA)
                .append(Component.newline())
                .append(Component.text(flags, runtime.paused() ? NamedTextColor.YELLOW : NamedTextColor.GREEN));
    }

    private static void confirmAction(Player player, String title, String message, Runnable onYes, Runnable onNo) {
        ActionButton yes = button("Confirmar", null, (view, target) -> onYes.run());
        ActionButton no = button("Cancelar", null, (view, target) -> onNo.run());
        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text(title))
                        .pause(false)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(Component.text(message), 260)))
                        .build())
                .type(DialogType.confirmation(yes, no)));
        player.showDialog(dialog);
    }

    private static void show(Player player, String title, Component body, List<DialogInput> inputs,
                             List<ActionButton> actions, int columns, ActionButton exitButton) {
        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text(title))
                        .pause(false)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(body, 300)))
                        .inputs(inputs)
                        .build())
                .type(DialogType.multiAction(actions, exitButton, columns)));
        player.showDialog(dialog);
    }

    private static ActionButton backButton(NpcRuntime runtime) {
        return button("Volver", "Regresar al menu principal", (view, target) -> openSpawn(target, runtime));
    }

    private static ActionButton closeButton(String label) {
        return button(label, null, (view, target) -> target.closeDialog());
    }

    private interface PlayerAction {
        void run(DialogResponseView view, Player player);
    }

    private static ActionButton button(String label, String tooltip, PlayerAction handler) {
        DialogActionCallback callback = (view, audience) -> {
            if (audience instanceof Player target) handler.run(view, target);
        };
        ActionButton.Builder builder = ActionButton.builder(Component.text(label))
                .width(BTN_WIDTH)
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
