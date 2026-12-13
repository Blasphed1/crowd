package dev.smp.crowdsim.state;

import dev.smp.crowdsim.ai.TacticRules;
import java.util.ArrayList;
import java.util.List;

public final class Explain {
    private Explain() { }

    public static List<String> of(CrowdState state, int slot, String name, String target) {        List<String> lines = new ArrayList<>();
        int rank = state.rank[slot];
        SkillTier tier = SkillTier.of(state, slot);
        lines.add(name + " - " + (rank == 0 ? "no NULL rank" : Profiles.Rank.values()[rank - 1].name().toLowerCase())
                + (tier == null ? "" : ", " + tier.name()) + ", health " + Math.round(state.health[slot]));
        String doing = (state.flags[slot] & CrowdState.DEAD) != 0 ? "dead"
                : state.crystalTimer[slot] > 0 ? state.blastKind[slot] == 1 ? "anchoring" : "crystalling"
                : state.windTimer[slot] > 0 ? "diving with the mace"
                : state.cartTimer[slot] > 0 ? "setting a cart"
                : state.bowTimer[slot] > 0 ? "drawing a bow"
                : state.potTimer[slot] > 0 ? "potting"
                : state.pearlTimer[slot] > 0 ? "pearling"
                : state.pillarTimer[slot] > 0 ? "building up"
                : state.shakenTicks[slot] > 0 ? "shaken, falling back"
                : state.tactic[slot] == TacticRules.RETREAT && target != null ? "retreating"
                : state.tactic[slot] == TacticRules.PRESS && target != null ? "pressing"
                : state.noticeTicks[slot] > 0 ? "just noticed someone"
                : state.unseenTicks[slot] > 0 && target != null ? "looking where they last were"
                : target != null ? "fighting" : "idle";
        lines.add("Doing: " + doing + (target == null ? "" : " - target " + target));
        int over = state.commandedBy[slot] - 1;
        if (over >= 0) lines.add("Following the commander in slot " + over);
        lines.add("Left: pots " + left(state.potsCarried[slot], state.potsUsed[slot])
                + ", pearls " + left(state.pearlsCarried[slot], state.pearlsUsed[slot])
                + ", webs " + left(state.websCarried[slot], state.websUsed[slot])
                + ", carts " + left(state.cartsCarried[slot], state.cartsUsed[slot])
                + ", crystals " + left(state.crystalsCarried[slot], state.crystalsUsed[slot])
                + ", anchors " + left(state.anchorsCarried[slot], state.anchorsUsed[slot])
                + ", wind charges " + left(state.windCarried[slot], state.windUsed[slot])
                + ", blocks " + left(state.blocksCarried[slot], state.blocksUsed[slot]));
        return lines;
    }

    private static int left(int carried, int used) { return Math.max(0, carried - used); }
}
