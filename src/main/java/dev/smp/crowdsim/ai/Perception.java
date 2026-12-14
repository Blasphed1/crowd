package dev.smp.crowdsim.ai;

import dev.smp.crowdsim.world.CollisionWorldCache;
import dev.smp.crowdsim.combat.CombatRules;
import dev.smp.crowdsim.state.CrowdState;
import dev.smp.crowdsim.state.GenomeTraits;
import dev.smp.crowdsim.state.Habits;
import dev.smp.crowdsim.combat.NpcDamage;
import dev.smp.crowdsim.state.NpcRoleRules;
import dev.smp.crowdsim.state.Profiles;
public final class Perception {
    private int designated = -1, spokeTarget = -1;

    public static final double COMMAND_RANGE = 24.0;    private static final int MAX_COMMANDERS = 64;
    private final int[] commanders = new int[MAX_COMMANDERS];
    private int commanderCount;
    public static final double SIGHT_RANGE = 16.0;    private static final double HEARING_RANGE = 5.0;
    private static final double ALARM_RANGE = 4.0;
    private static final double LOCAL_RANGE = 10.0;
    private static final float VIEW_HALF_ANGLE = 110.0f;
    private static final double EYE_HEIGHT = 1.62;
    private static final int SCAN_PERIOD = 2;

    private static final int MAX_ENEMIES = 64;
    private static final int MAX_VISITED = 384;

    private static final int SHORTLIST = 4;
    private static final int FORGET_TICKS = 60;
    private static final int RELENTLESS_TICKS = 600;
    private static final double ARRIVED = 1.5;

    private static final int[] RING = ringOrder();

    private final VisionGrid grid;

    private final int[] watchers;

    private final int[] candidates = new int[SHORTLIST];
    private final boolean[] candidatePlayer = new boolean[SHORTLIST];
    private final double[] candidateScore = new double[SHORTLIST];
    private int candidateCount;

    private int[] playerWatchers = new int[16];
    private int[] flierWatchers = new int[16];

    public int maxPerPlayer = 3;    private static final float LOW_HEALTH = 8.0f;

    public static final double SWARM_RANGE = 256.0;
    private static final double SWITCH_MARGIN = 6.0;
    public boolean swarmLonePlayer;
    public boolean smartTargeting = true;    private int rescueSlot, rescuePlayer;

    private final int[] leaders;

    public Perception(int capacity) {        grid = new VisionGrid(capacity);
        watchers = new int[capacity];
        leaders = new int[(capacity / 24 + 1) * 2];
    }

    private static int[] ringOrder() {
        int[] order = new int[25 * 2];
        int at = 0;
        for (int ring = 0; ring <= 2; ring++)
            for (int x = -ring; x <= ring; x++)
                for (int z = -ring; z <= ring; z++)
                    if (Math.max(Math.abs(x), Math.abs(z)) == ring) {
                        order[at++] = x;
                        order[at++] = z;
                    }
        return order;
    }

    public void prepare(CrowdState state, int activeCount, PlayerSnapshot players, int playerCount) {        int online = players == null ? 0 : Math.min(playerCount, players.count);
        if (playerWatchers.length < online) playerWatchers = new int[online * 2];
        if (flierWatchers.length < online) flierWatchers = new int[online * 2];
        java.util.Arrays.fill(playerWatchers, 0);
        java.util.Arrays.fill(flierWatchers, 0);
        for (int actor = 0; actor < activeCount && online > 0; actor++) {
            if (state.focusPlayerId[actor] < 0
                    || (state.flags[actor] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE) continue;
            int index = playerIndex(players, online, state.focusPlayerId[actor], state.worldIndex[actor], state.rank[actor]);
            if (index >= 0) {
                playerWatchers[index]++;
                if (state.huntsFliers[actor] != 0) flierWatchers[index]++;
            }
        }
        grid.build(state, activeCount);
        java.util.Arrays.fill(watchers, 0, activeCount, 0);
        java.util.Arrays.fill(leaders, -1);
        commanderCount = 0;
        for (int actor = 0; actor < activeCount; actor++) {
            if ((state.flags[actor] & (CrowdState.ACTIVE | CrowdState.PVP | CrowdState.DEAD))
                    != (CrowdState.ACTIVE | CrowdState.PVP)) continue;
            if (state.rank[actor] >= 2 && commanderCount < MAX_COMMANDERS) commanders[commanderCount++] = actor;
            int squad = squadOf(state, actor);
            if (leaders[squad] < 0 || authority(state, actor) > authority(state, leaders[squad])) {
                leaders[squad] = actor;
            }
        }
        for (int actor = 0; actor < activeCount; actor++) {
            int focus = state.focusSlot[actor];
            if (focus >= 0 && focus < activeCount
                    && (state.flags[actor] & (CrowdState.ACTIVE | CrowdState.DEAD)) == CrowdState.ACTIVE) {
                watchers[focus]++;
            }
        }
    }

    private static int squadOf(CrowdState state, int actor) {
        return actor / 24 * 2 + (state.team[actor] & 1);
    }

    private static int authority(CrowdState state, int actor) {
        return 2 * GenomeTraits.trait(state.personalityGenome[actor], GenomeTraits.SQUAD_DISCIPLINE)
                + GenomeTraits.trait(state.personalityGenome[actor], GenomeTraits.MORALE);
    }

    public int commander(CrowdState state, int actor) {        int rank = state.rank[actor], best = -1;
        if (rank == 0) return -1;
        double nearest = Double.MAX_VALUE;
        for (int i = 0; i < commanderCount; i++) {
            int other = commanders[i];
            if (state.rank[other] <= rank || state.team[other] != state.team[actor]
                    || state.worldIndex[other] != state.worldIndex[actor]) continue;
            double squared = square(state.x[other] - state.x[actor]) + square(state.z[other] - state.z[actor]);
            if (squared > COMMAND_RANGE * COMMAND_RANGE) continue;
            if (best < 0 || state.rank[other] > state.rank[best]
                    || state.rank[other] == state.rank[best] && squared < nearest) {
                best = other;
                nearest = squared;
            }
        }
        return best;
    }

    private boolean obey(CrowdState in, CrowdState out, int actor, int commander, int activeCount,
                         PlayerSnapshot players, int playerCount) {        int player = in.focusPlayerId[commander];
        int index = player < 0 || players == null ? -1
                : playerIndex(players, playerCount, player, in.worldIndex[actor], in.rank[actor]);
        if (index < 0 || passedOver(players, index, in.rank[actor])) return false;
        int previous = in.focusSlot[actor];
        if (previous >= 0 && previous < activeCount && watchers[previous] > 0) watchers[previous]--;
        boolean changed = in.focusPlayerId[actor] != player || previous >= 0;
        out.focusSlot[actor] = -1;
        out.focusPlayerId[actor] = player;
        out.noticeTicks[actor] = changed
                ? reactionDelay(in, actor, players, playerCount, -1, player)
                : Math.max(0, in.noticeTicks[actor] - 1);
        out.unseenTicks[actor] = 0;
        out.seenX[actor] = players.x[index];
        out.seenY[actor] = players.y[index];
        out.seenZ[actor] = players.z[index];
        out.enemiesNear[actor] = 1;
        return true;
    }

    public int leader(CrowdState state, int actor) {        int commander = commander(state, actor);
        if (commander >= 0) return commander;
        if (state.role[actor] != NpcRoleRules.FIGHTER) return -1;
        int leader = leaders[squadOf(state, actor)];
        return leader >= 0 && leader != actor && state.team[leader] == state.team[actor]
                && state.worldIndex[leader] == state.worldIndex[actor] ? leader : -1;
    }

    public VisionGrid grid() {        return grid;
    }

    public void update(CrowdState in, CrowdState out, int actor, int activeCount, CollisionWorldCache collision, PlayerSnapshot players, int playerCount, int leader, double aggression) {        int focus = in.focusSlot[actor];
        int focusPlayer = in.focusPlayerId[actor];
        if (focus >= 0 && (focus >= activeCount || !CombatRules.canAttack(in, actor, focus)
                || in.worldIndex[focus] != in.worldIndex[actor])) {
            focus = -1;
        }
        int playerIndex = focusPlayer < 0 ? -1 : playerIndex(players, playerCount, focusPlayer, in.worldIndex[actor], in.rank[actor]);

        boolean aloof = in.rank[actor] == Profiles.Rank.SPOKE.ordinal() + 1 && spokeTarget < 0;
        if (aloof && !(in.calmTicks[actor] > 0 && in.provokerPlayer[actor] == focusPlayer)) playerIndex = -1;
        if (playerIndex < 0) focusPlayer = -1;
        boolean justHit = in.hurtTicks[actor] >= 9;
        out.calmTicks[actor] = justHit && in.attackerSlot[actor] >= 0 ? CrowdState.CALM_TICKS
                : Math.max(0, in.calmTicks[actor] - 1);

        if ((in.flags[actor] & CrowdState.NEUTRAL) != 0 && out.calmTicks[actor] == 0 && in.calmTicks[actor] <= 1
                && !justHit) {
            focus = -1;
            focusPlayer = -1;
        }
        int commander = commander(in, actor);
        out.commandedBy[actor] = commander + 1;

        boolean ownChoice = swarmLonePlayer && designated < 0 && spokeTarget < 0;
        if (commander >= 0 && !ownChoice && (spokeTarget < 0 || in.rank[actor] != Profiles.Rank.SPOKE.ordinal() + 1)
                && (in.flags[actor] & CrowdState.NEUTRAL) == 0
                && obey(in, out, actor, commander, activeCount, players, playerCount)) return;
        if (swarmLonePlayer && players != null && !aloof && (in.flags[actor] & CrowdState.NEUTRAL) == 0
                && swarm(in, out, actor, activeCount, players, playerCount)) return;
        boolean lost = focus != in.focusSlot[actor] || focusPlayer != in.focusPlayerId[actor];

        out.scanCooldown[actor] = Math.max(0, in.scanCooldown[actor] - 1);
        out.noticeTicks[actor] = Math.max(0, in.noticeTicks[actor] - 1);
        boolean seen = (focus >= 0 || focusPlayer >= 0) && in.unseenTicks[actor] == 0;

        double range = in.huntsFliers[actor] != 0
                ? Math.max(SIGHT_RANGE * Math.min(1.0, aggression), 36.0)
                : SIGHT_RANGE * Math.min(1.0, aggression);
        if (seen) {
            double x = focus >= 0 ? in.x[focus] : players.x[playerIndex];
            double z = focus >= 0 ? in.z[focus] : players.z[playerIndex];
            double y = focus >= 0 ? in.y[focus] : players.y[playerIndex];
            seen = square(x - in.x[actor]) + square(z - in.z[actor]) <= range * range
                    && Math.abs(y - in.y[actor]) <= range;
        }

        if (lost || justHit || in.scanCooldown[actor] == 0) {

            out.scanCooldown[actor] = in.focusSlot[actor] < 0 && in.focusPlayerId[actor] < 0
                    ? 1 + Math.floorMod(in.entityId[actor], SCAN_PERIOD) : SCAN_PERIOD;
            scan(in, actor, activeCount, players, playerCount, leader, range, focus, focusPlayer, out);
            int chosen = -1;
            int chosenPlayer = -1;
            for (int rank = 0; rank < candidateCount; rank++) {
                int candidate = candidates[rank];
                if (!visible(in, actor, collision, players, candidate, candidatePlayer[rank])) continue;
                if (candidatePlayer[rank]) chosenPlayer = players.entityId[candidate];
                else chosen = candidate;
                break;
            }
            if (chosen >= 0 || chosenPlayer >= 0) {
                if (chosen != focus || chosenPlayer != focusPlayer) {

                    out.noticeTicks[actor] = seen ? 0
                            : reactionDelay(in, actor, players, playerCount, chosen, chosenPlayer);
                    out.strafeMemory[actor] = 0;
                    out.shieldHabit[actor] = 0;
                }
                focus = chosen;
                focusPlayer = chosenPlayer;
                playerIndex = focusPlayer < 0 ? -1
                        : playerIndex(players, playerCount, focusPlayer, in.worldIndex[actor], in.rank[actor]);
                seen = true;
            } else {
                seen = false;
            }
        }

        if (focus < 0 && focusPlayer < 0) {
            out.unseenTicks[actor] = 0;
        } else if (seen) {
            out.unseenTicks[actor] = 0;
            out.seenX[actor] = focus >= 0 ? in.x[focus] : players.x[playerIndex];
            out.seenY[actor] = focus >= 0 ? in.y[focus] : players.y[playerIndex];
            out.seenZ[actor] = focus >= 0 ? in.z[focus] : players.z[playerIndex];
        } else {
            out.unseenTicks[actor] = in.unseenTicks[actor] + 1;
            boolean arrived = square(in.seenX[actor] - in.x[actor]) + square(in.seenZ[actor] - in.z[actor])
                    < ARRIVED * ARRIVED;
            boolean relentless = (in.habits[actor] & Habits.RELENTLESS) != 0;
            if (relentless ? out.unseenTicks[actor] > RELENTLESS_TICKS
                    : out.unseenTicks[actor] > FORGET_TICKS || arrived) {
                focus = -1;
                focusPlayer = -1;
                out.unseenTicks[actor] = 0;
            }
        }
        if (focus != in.focusSlot[actor]) {
            int previous = in.focusSlot[actor];
            if (previous >= 0 && previous < activeCount && watchers[previous] > 0) watchers[previous]--;
            if (focus >= 0) watchers[focus]++;
        }
        if (focusPlayer != in.focusPlayerId[actor]) {
            int before = in.focusPlayerId[actor] < 0 ? -1
                    : playerIndex(players, playerCount, in.focusPlayerId[actor], in.worldIndex[actor], in.rank[actor]);
            if (before >= 0 && before < playerWatchers.length && playerWatchers[before] > 0) playerWatchers[before]--;
            int after = focusPlayer < 0 ? -1 : playerIndex(players, playerCount, focusPlayer, in.worldIndex[actor], in.rank[actor]);
            if (after >= 0 && after < playerWatchers.length) playerWatchers[after]++;
            if (in.huntsFliers[actor] != 0) {
                if (before >= 0 && before < flierWatchers.length && flierWatchers[before] > 0) flierWatchers[before]--;
                if (after >= 0 && after < flierWatchers.length) flierWatchers[after]++;
            }
        }
        out.focusSlot[actor] = focus;
        out.focusPlayerId[actor] = focusPlayer;
    }

    private boolean swarm(CrowdState in, CrowdState out, int actor, int activeCount, PlayerSnapshot players,
                          int playerCount) {
        int chosen = -1;
        double nearest = Double.MAX_VALUE;
        boolean hunter = in.huntsFliers[actor] != 0;
        boolean hasGround = hunter && hasGroundPlayer(in, actor, players, playerCount);
        boolean fliersOnly = hunter && (hasUnclaimedFlier(in, actor, players, playerCount)
                || (!hasGround && fliersAround(in, actor, players, playerCount)));
        for (int player = 0; player < Math.min(playerCount, players.count); player++) {
            if (!players.fair(player, in.rank[actor]) || players.worldIndex[player] != in.worldIndex[actor]) continue;
            if (passedOver(players, player, in.rank[actor])) continue;
            boolean hasWings = players.wearingElytra[player] || players.gliding[player] || players.elyMacer[player];
            if (fliersOnly && !hasWings) continue;
            double dx = players.x[player] - in.x[actor], dz = players.z[player] - in.z[actor];
            double squared = dx * dx + dz * dz;
            if (squared > SWARM_RANGE * SWARM_RANGE
                    || Math.abs(players.y[player] - in.y[actor]) > SWARM_RANGE) continue;
            double distance = TargetScore.cost(Math.sqrt(squared), players.y[player] - in.y[actor], players.health[player],
                    player < playerWatchers.length ? playerWatchers[player] : 0,
                    players.entityId[player] == in.focusPlayerId[actor], smartTargeting);
            if (hunter && hasWings) {
                int otherFliers = (player < flierWatchers.length ? flierWatchers[player] : 0)
                        - (players.entityId[player] == in.focusPlayerId[actor] ? 1 : 0);
                if (otherFliers == 0) distance -= players.gliding[player] ? 60.0 : 48.0;
                else if (hasGround) distance += 30.0 * otherFliers;
            }

            if (in.rank[actor] > 0 && out.calmTicks[actor] > 0 && players.entityId[player] == in.provokerPlayer[actor])
                distance -= SWARM_RANGE * 2.0;
            if (distance < nearest) {
                nearest = distance;
                chosen = player;
            }
        }
        if (chosen < 0) return false;
        int previous = in.focusSlot[actor];
        if (previous >= 0 && previous < activeCount && watchers[previous] > 0) watchers[previous]--;

        int before = in.focusPlayerId[actor] < 0 ? -1
                : playerIndex(players, playerCount, in.focusPlayerId[actor], in.worldIndex[actor], in.rank[actor]);
        if (before != chosen) {
            if (before >= 0 && before < playerWatchers.length && playerWatchers[before] > 0) playerWatchers[before]--;
            if (chosen < playerWatchers.length) playerWatchers[chosen]++;
            if (hunter) {
                if (before >= 0 && before < flierWatchers.length && flierWatchers[before] > 0) flierWatchers[before]--;
                if (chosen < flierWatchers.length) flierWatchers[chosen]++;
            }
        }
        out.focusSlot[actor] = -1;
        out.focusPlayerId[actor] = players.entityId[chosen];
        out.noticeTicks[actor] = before != chosen
                ? reactionDelay(in, actor, players, playerCount, -1, players.entityId[chosen])
                : Math.max(0, in.noticeTicks[actor] - 1);
        out.unseenTicks[actor] = 0;
        out.seenX[actor] = players.x[chosen];
        out.seenY[actor] = players.y[chosen];
        out.seenZ[actor] = players.z[chosen];
        out.enemiesNear[actor] = 1;
        return true;
    }

    private boolean fliersAround(CrowdState in, int actor, PlayerSnapshot players, int playerCount) {
        for (int player = 0; player < Math.min(playerCount, players.count); player++) {
            if (!(players.wearingElytra[player] || players.gliding[player] || players.elyMacer[player])
                    || !players.fair(player, in.rank[actor])
                    || players.worldIndex[player] != in.worldIndex[actor]
                    || passedOver(players, player, in.rank[actor])) continue;
            double dx = players.x[player] - in.x[actor], dz = players.z[player] - in.z[actor];
            if (dx * dx + dz * dz <= SWARM_RANGE * SWARM_RANGE && Math.abs(players.y[player] - in.y[actor]) <= SWARM_RANGE)
                return true;
        }
        return false;
    }

    private boolean hasUnclaimedFlier(CrowdState in, int actor, PlayerSnapshot players, int playerCount) {
        for (int player = 0; player < Math.min(playerCount, players.count); player++) {
            if (!(players.wearingElytra[player] || players.gliding[player] || players.elyMacer[player])
                    || !players.fair(player, in.rank[actor])
                    || players.worldIndex[player] != in.worldIndex[actor]
                    || passedOver(players, player, in.rank[actor])) continue;
            double dx = players.x[player] - in.x[actor], dz = players.z[player] - in.z[actor];
            if (dx * dx + dz * dz > SWARM_RANGE * SWARM_RANGE
                    || Math.abs(players.y[player] - in.y[actor]) > SWARM_RANGE) continue;
            int otherFliers = (player < flierWatchers.length ? flierWatchers[player] : 0)
                    - (players.entityId[player] == in.focusPlayerId[actor] ? 1 : 0);
            if (otherFliers == 0) return true;
        }
        return false;
    }

    private boolean hasGroundPlayer(CrowdState in, int actor, PlayerSnapshot players, int playerCount) {
        for (int player = 0; player < Math.min(playerCount, players.count); player++) {
            if (players.wearingElytra[player] || players.gliding[player] || players.elyMacer[player]
                    || !players.fair(player, in.rank[actor])
                    || players.worldIndex[player] != in.worldIndex[actor]
                    || passedOver(players, player, in.rank[actor])) continue;
            double dx = players.x[player] - in.x[actor], dz = players.z[player] - in.z[actor];
            if (dx * dx + dz * dz <= SWARM_RANGE * SWARM_RANGE && Math.abs(players.y[player] - in.y[actor]) <= SWARM_RANGE)
                return true;
        }
        return false;
    }

    public void setDesignated(int entityId) { designated = entityId; }    public void setSpokeTarget(int entityId) { spokeTarget = entityId; }
    private boolean passedOver(PlayerSnapshot players, int player, byte rank) {
        int only = rank == Profiles.Rank.SPOKE.ordinal() + 1 && spokeTarget >= 0 ? spokeTarget
                : rank > 0 ? designated : -1;
        return only >= 0 && players.entityId[player] != only;
    }

    public boolean swarming(PlayerSnapshot players, int entityId) {        if (!swarmLonePlayer) return false;
        for (int player = 0; player < players.count; player++) {
            if (players.entityId[player] == entityId) return players.targetable[player];
        }
        return false;
    }

    private void scan(CrowdState in, int actor, int activeCount, PlayerSnapshot players, int playerCount,
                      int leader, double range, int focus, int focusPlayer, CrowdState out) {        candidateCount = 0;
        rescueSlot = rescuePlayer = -1;
        boolean neutral = (in.flags[actor] & CrowdState.NEUTRAL) != 0;
        double x = in.x[actor], y = in.y[actor], z = in.z[actor];
        int world = in.worldIndex[actor];
        boolean hurt = in.hurtTicks[actor] > 0 || in.hurtInvulnTicks[actor] > 0;
        int hitBy = hurt && in.attackerSlot[actor] >= 0 && in.attackerSlot[actor] < activeCount
                && CombatRules.canAttack(in, actor, in.attackerSlot[actor])
                && in.worldIndex[in.attackerSlot[actor]] == world ? in.attackerSlot[actor] : -1;

        boolean hitFromOutside = hurt && in.attackerSlot[actor] == NpcDamage.EXTERNAL;
        int habits = in.habits[actor];
        int grudge = (habits & Habits.GRUDGE) != 0 && in.attackerSlot[actor] >= 0
                && in.attackerSlot[actor] < activeCount && CombatRules.canAttack(in, actor, in.attackerSlot[actor])
                && in.worldIndex[in.attackerSlot[actor]] == world ? in.attackerSlot[actor] : -1;
        if (grudge >= 0 && hitBy < 0) hitBy = grudge;
        boolean inMelee = focus >= 0 && square(in.x[focus] - x) + square(in.z[focus] - z)
                <= ALARM_RANGE * ALARM_RANGE;
        boolean guard = (habits & Habits.GUARD) != 0;
        int leaderFocus = leader >= 0
                && (guard || GenomeTraits.trait(in.personalityGenome[actor], GenomeTraits.SQUAD_DISCIPLINE) >= 64)
                && square(in.x[leader] - x) + square(in.z[leader] - z) <= 144.0 ? in.focusSlot[leader] : -1;

        if (focus >= 0) consider(in, actor, focus, range, focus, hitBy, leaderFocus, inMelee);
        if (hitBy >= 0 && hitBy != focus) consider(in, actor, hitBy, range, focus, hitBy, leaderFocus, inMelee);
        int allies = 0, enemies = 0, weighed = 0, visited = 0;
        int centerX = VisionGrid.cell(x), centerZ = VisionGrid.cell(z);
        search:
        for (int ring = 0; ring < RING.length; ring += 2) {
            for (int other = grid.first(centerX + RING[ring],
                    VisionGrid.worldKeyed(world, centerZ + RING[ring + 1])); other >= 0; other = grid.next(other)) {
                if (++visited > MAX_VISITED || weighed >= MAX_ENEMIES) break search;
                if (other == actor || other >= activeCount || in.worldIndex[other] != world
                        || (in.flags[other] & CrowdState.PVP) == 0) continue;
                double squared = square(in.x[other] - x) + square(in.z[other] - z);
                if (!CombatRules.canAttack(in, actor, other)) {
                    if (squared <= LOCAL_RANGE * LOCAL_RANGE) allies++;
                    noteTeammateInTrouble(in, actor, other, activeCount, squared, range);
                    continue;
                }
                if (squared <= LOCAL_RANGE * LOCAL_RANGE) enemies++;
                weighed++;
                if (other != focus && other != hitBy) {
                    consider(in, actor, other, range, focus, hitBy, leaderFocus, inMelee);
                }
            }
        }
        if (rescueSlot >= 0) {
            consider(in, actor, rescueSlot, range, focus, hitBy, leaderFocus, inMelee);
            if (candidateIs(rescueSlot)) out.calmTicks[actor] = Math.max(out.calmTicks[actor], CrowdState.CALM_TICKS / 2);
        }
        if (players != null) {
            boolean hasGroundInRange = false;
            if (in.huntsFliers[actor] != 0) {
                for (int p = 0; p < Math.min(playerCount, players.count); p++) {
                    if (players.wearingElytra[p] || players.gliding[p] || players.elyMacer[p]
                            || !players.fair(p, in.rank[actor]) || players.worldIndex[p] != world
                            || passedOver(players, p, in.rank[actor])) continue;
                    double dx = players.x[p] - x, dz = players.z[p] - z;
                    if (Math.sqrt(dx * dx + dz * dz) <= range && Math.abs(players.y[p] - y) <= range) {
                        hasGroundInRange = true;
                        break;
                    }
                }
            }
            for (int player = 0; player < Math.min(playerCount, players.count); player++) {
                if (!players.fair(player, in.rank[actor]) || players.worldIndex[player] != world) continue;
                if (passedOver(players, player, in.rank[actor])) continue;
                double dx = players.x[player] - x, dz = players.z[player] - z;
                double distance = Math.sqrt(dx * dx + dz * dz);
                if (distance > range || Math.abs(players.y[player] - y) > range) continue;
                boolean current = players.entityId[player] == focusPlayer;
                boolean provoker = out.calmTicks[actor] > 0 && players.entityId[player] == in.provokerPlayer[actor];
                boolean rescue = players.entityId[player] == rescuePlayer;
                boolean wanted = current || provoker || rescue;
                if (neutral && !wanted) continue;
                if (!provoker && spokeTarget < 0 && in.rank[actor] == Profiles.Rank.SPOKE.ordinal() + 1) continue;

                int others = player < playerWatchers.length ? playerWatchers[player] - (current ? 1 : 0) : 0;
                if (!current && !provoker && maxPerPlayer > 0 && others >= maxPerPlayer + (rescue ? 1 : 0)) continue;
                if (!wanted && !hitFromOutside && (habits & Habits.PROVOKED) != 0) continue;
                boolean hasWings = players.wearingElytra[player] || players.gliding[player] || players.elyMacer[player];
                if (!wanted && !hitFromOutside && !(in.huntsFliers[actor] != 0 && hasWings)
                        && distance > HEARING_RANGE && !inView(in.yaw[actor], dx, dz)) continue;
                double eager = (habits & Habits.HUNTER) != 0 ? 12.0 : 0.0;
                double prey = 0.0;
                if (in.huntsFliers[actor] != 0 && hasWings) {
                    int otherFliers = (player < flierWatchers.length ? flierWatchers[player] : 0) - (current ? 1 : 0);
                    if (otherFliers == 0) prey = players.gliding[player] ? 60.0 : 48.0;
                    else if (!hasGroundInRange) prey = 24.0 / (1 + otherFliers);
                    else prey = -16.0 * otherFliers;
                }
                offer(player, true, distance - 2.0 - eager - prey - (current ? 2.5 : 0.0) - (hitFromOutside ? 3.0 : 0.0)
                        - (provoker ? 6.0 : 0.0) - (rescue ? 8.0 : 0.0) + 3.0 * Math.max(0, others));
            }
        }
        out.alliesNear[actor] = (byte) Math.min(Byte.MAX_VALUE, allies);
        out.enemiesNear[actor] = (byte) Math.min(Byte.MAX_VALUE, enemies);
    }

    private void consider(CrowdState in, int actor, int other, double range, int focus, int hitBy,
                          int leaderFocus, boolean inMelee) {        double dx = in.x[other] - in.x[actor], dz = in.z[other] - in.z[actor];
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance > range || Math.abs(in.y[other] - in.y[actor]) > range) return;
        boolean current = other == focus;
        boolean attacker = other == hitBy;
        boolean rescue = other == rescueSlot;
        boolean wanted = current || attacker || rescue;
        int habits = in.habits[actor];

        if (!wanted && ((in.flags[actor] | in.flags[other]) & CrowdState.NEUTRAL) != 0) return;
        if (!wanted && (habits & Habits.PROVOKED) != 0) return;
        if (!wanted && distance > HEARING_RANGE && !inView(in.yaw[actor], dx, dz)) return;
        int others = watchers[other] - (current ? 1 : 0);
        double score = distance + 2.0 * Math.max(0, others - 1);

        if (current) score -= inMelee ? 3.5 : 2.5;
        if (attacker) score -= inMelee ? 3.0 : 6.0;
        if (attacker && (habits & Habits.GRUDGE) != 0) score -= 12.0;
        if (other == leaderFocus) score -= (habits & Habits.GUARD) != 0 ? 10.0 : 2.0;
        if (in.itemUseState[other] == 1) score -= 1.5;
        if (rescue) score -= 8.0;
        offer(other, false, score);
    }

    private void noteTeammateInTrouble(CrowdState in, int actor, int ally, int activeCount, double squared,
                                       double range) {
        if (in.team[ally] != in.team[actor] || (in.flags[ally] & CrowdState.DEAD) != 0
                || in.health[ally] > LOW_HEALTH || in.calmTicks[ally] == 0 || squared > range * range) return;
        int foe = in.attackerSlot[ally];
        if (foe >= 0 && foe < activeCount && CombatRules.canAttack(in, actor, foe)
                && in.worldIndex[foe] == in.worldIndex[actor]) rescueSlot = foe;
        else if (foe == NpcDamage.EXTERNAL) rescuePlayer = in.provokerPlayer[ally];
    }

    private boolean candidateIs(int slot) {
        for (int i = 0; i < candidateCount; i++) if (!candidatePlayer[i] && candidates[i] == slot) return true;
        return false;
    }

    private void offer(int index, boolean player, double score) {
        int at = candidateCount;
        while (at > 0 && score < candidateScore[at - 1]) at--;
        if (at == SHORTLIST) return;
        for (int move = Math.min(candidateCount, SHORTLIST - 1); move > at; move--) {
            candidates[move] = candidates[move - 1];
            candidatePlayer[move] = candidatePlayer[move - 1];
            candidateScore[move] = candidateScore[move - 1];
        }
        candidates[at] = index;
        candidatePlayer[at] = player;
        candidateScore[at] = score;
        if (candidateCount < SHORTLIST) candidateCount++;
    }

    private static boolean visible(CrowdState in, int actor, CollisionWorldCache collision,
                                   PlayerSnapshot players, int index, boolean player) {        double x = player ? players.x[index] : in.x[index];
        double y = player ? players.y[index] : in.y[index];
        double z = player ? players.z[index] : in.z[index];
        return canSee(collision, in.x[actor], in.y[actor], in.z[actor], x, y, z);
    }

    public static boolean canSee(CollisionWorldCache collision, double x, double y, double z, double targetX, double targetY, double targetZ) {        return collision == null
                || collision.clearLine(x, y + EYE_HEIGHT, z, targetX, targetY + EYE_HEIGHT, targetZ);
    }

    private static int reactionDelay(CrowdState in, int actor, PlayerSnapshot players, int playerCount,
                                     int target, int targetPlayer) {        int index = targetPlayer < 0 ? -1 : playerIndex(players, playerCount, targetPlayer, in.worldIndex[actor], in.rank[actor]);
        double dx = (target >= 0 ? in.x[target] : players.x[index]) - in.x[actor];
        double dz = (target >= 0 ? in.z[target] : players.z[index]) - in.z[actor];

        if (dx * dx + dz * dz <= ALARM_RANGE * ALARM_RANGE && inView(in.yaw[actor], dx, dz)) return 2;
        if (target >= 0 && target == in.attackerSlot[actor] && in.hurtTicks[actor] > 0) return 2;
        int tracking = GenomeTraits.trait(in.combatSkillGenome[actor], GenomeTraits.TARGET_TRACKING);
        return 2 + (255 - tracking) * 2 / 255;
    }

    private static boolean inView(float yaw, double dx, double dz) {
        float bearing = (float) Math.toDegrees(Math.atan2(-dx, dz));
        return Math.abs(CrowdState.wrapDegrees(bearing - yaw)) <= VIEW_HALF_ANGLE;
    }

    public static int playerIndex(PlayerSnapshot players, int playerCount, int entityId, int world, byte rank) {        if (players == null) return -1;
        for (int player = 0; player < Math.min(playerCount, players.count); player++) {
            if (players.entityId[player] == entityId)
                return players.fair(player, rank) && players.worldIndex[player] == world ? player : -1;
        }
        return -1;
    }

    private static double square(double value) {
        return value * value;
    }
}
