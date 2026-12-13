package dev.smp.crowdsim.state;

import java.util.ArrayList;
import java.util.List;

public final class Persona {

    private static final String[] TABLE = {

            "Hothead|AGR+110 DIS-60|", "Berserker|AGR+90 MOR+110 HEAL-90|", "Pacifist|AGR-110|PROVOKED",
            "Bully|AGR+80 MOR-40|HUNTER", "Calm|AGR-50 AIM+40 TRK+30|", "Grumpy|AGR+40 SOC-90|",
            "Cheerful|SOC+100 MOR+40|CROUCHSPAM", "Moody|AGR+30 MOR-30 FID+70|", "Vengeful|AGR+30|GRUDGE",
            "Patient|AGR-40 DIS+60 CRIT+40|", "Impulsive|AGR+60 DIS-80 FID+60|", "Stoic|MOR+90 FID-110|",

            "Fearless|MOR+127|", "Coward|MOR-120 HEAL+90|", "Cautious|MOR-60 HEAL+60 BAIT+60|",
            "Reckless|MOR+60 HEAL-110 DIS-40|HOP", "Jumpy|MOR-80 FID+100|SCAN", "Paranoid|MOR-50 TRK+50|SCAN",
            "Stubborn|MOR+80|RELENTLESS", "Survivor|HEAL+110 TOT+80|", "Daredevil|MOR+90 CRIT+60|HOP",
            "Nervous Wreck|MOR-100 TRK-60 FID+90|", "Last Stander|MOR+110 HEAL+40 BAIT+40|",
            "Faint Heart|MOR-90 SOC+50|",

            "Captain|DIS+127 MOR+60 SOC+40|", "Loyalist|DIS+90|GUARD", "Bodyguard|DIS+60 BAIT+70|GUARD",
            "Lone Wolf|DIS-120 SOC-100|", "Follower|DIS+70 MOR-40|", "Maverick|DIS-100 AGR+40|",
            "Team Player|DIS+80 SOC+80|", "Protector|MOR+40 BAIT+50 HEAL+30|GUARD",
            "Rebel|DIS-110 FID+50|TAUNT", "Tactician|DIS+100 AXE+60 TRK+40|", "Medic's Pet|HEAL+70 DIS+50|GUARD",
            "Drill Sergeant|DIS+110 AGR+50|SCAN",

            "Chatterbox|SOC+127 FID+50|", "Shy|SOC-110 MOR-30|", "Greeter|SOC+90|CROUCHSPAM STARE",
            "Show-off|CRIT+50 FID+90|CROUCHSPAM TAUNT", "Troll|SOC+40 AGR+30|CROUCHSPAM", "Mime|SOC+60|TAUNT STARE",
            "Gawker|SOC+30|STARE", "Fanboy|SOC+80 AGR-60|STARE PROVOKED", "Wallflower|SOC-80 AGR-30|SCAN",
            "Party Animal|SOC+110 FID+110|HOP", "Drama Queen|SOC+70 MOR-70|CROUCHSPAM",
            "Hermit|SOC-127 DIS-30|PROVOKED",

            "Hyper|FID+127 STR+60|HOP", "Lazy|FID-110 AGR-60|", "Bunny|STR+40|HOP", "Fidgeter|FID+110|",
            "Sleepyhead|FID-90 TRK-80 AIM-60|", "Restless|AGR+40 FID+80|SCAN", "Jittery|AIM-90 FID+90 STR+50|",
            "Zen|FID-120 AIM+80|", "Sprinter|AGR+70 STR-40|HOP", "Dancer|STR+127 FID+60|CROUCHSPAM",

            "Duelist|RCH+100 CRIT+90 TRK+60|", "Brawler|RCH-110 AGR+70|", "Spacer|RCH+127 STR+50|",
            "Strafer|STR+127|", "Rooted|STR-120 BAIT+50|", "Turtle|BAIT+110 AGR-40|TURTLE",
            "Shieldbearer|BAIT+80|TURTLE", "Axe Fiend|AXE+127|", "Crit Fisher|CRIT+127|",
            "Button Masher|CRIT-110 TRK-50 AGR+50|", "Sharpshooter|AIM+110 TRK+110|", "Wild Swinger|AIM-110 TRK-90|",
            "Veteran|TRK+70 AXE+70 HEAL+50|", "Rookie|TRK-70 AXE-90 CRIT-80|", "Counter Puncher|BAIT+60 TRK+40|PROVOKED",
            "Totem Hoarder|TOT+127 HEAL+30|", "Glass Cannon|CRIT+80 AGR+80 HEAL-70|", "Iron Wall|BAIT+90 MOR+70|TURTLE",

            "Hunter|TRK+60 AGR+40|HUNTER", "Assassin|AIM+60 CRIT+60|SNEAK HUNTER", "Stalker|TRK+50|SNEAK RELENTLESS",
            "Sneak|AGR-30|SNEAK", "Ambusher|DIS+40 BAIT+30|SNEAK", "Bloodhound|TRK+80|RELENTLESS",
            "Tryhard|AGR+60 TRK+90 CRIT+90|HUNTER", "Rival|MOR+50 AGR+50|HUNTER GRUDGE",
            "Nemesis|TRK+40|GRUDGE RELENTLESS", "Grudge Holder|MOR+30|GRUDGE", "Obsessed|DIS-50 FID+40|RELENTLESS STARE",

            "Clown|SOC+90 CRIT-60|HOP TAUNT", "Statue|FID-127 SOC-60|PROVOKED STARE", "Looter|GRD+127|",
            "Magpie|GRD+90 FID+60|SCAN", "Lookout|DIS+30 TRK+30|SCAN STARE", "Gentle Giant|MOR+70 AGR-80|PROVOKED",
            "Show Pony|AIM+30 SOC+50|TAUNT", "Peacock|SOC+60 MOR+20|CROUCHSPAM TAUNT HOP",
            "Creeper|SOC-40|SNEAK STARE",
            "Warlord|AGR+60 DIS+70 MOR+60|TAUNT", "Peacemaker|SOC+60 AGR-90|PROVOKED CROUCHSPAM",
            "Nosy Neighbour|SOC+50 FID+40|STARE SCAN", "Old Guard|DIS+80 TRK+40 AGR-30|GUARD"
    };

    public static final int COUNT = 100;

    private static final String[] CODES = {"AGR", "AIM", "STR", "SOC", "FID", "GRD", "MOR", "DIS",
            "RCH", "AXE", "BAIT", "HEAL", "TOT", "CRIT", "TRK", "UTIL"};
    private static final String[] HABIT_NAMES = {"CROUCHSPAM", "HOP", "TAUNT", "SCAN", "STARE", "RELENTLESS",
            "GRUDGE", "HUNTER", "PROVOKED", "GUARD", "TURTLE", "SNEAK"};

    private static final int OPPOSED = 50;

    private static final String[] NAMES = new String[COUNT];
    private static final String[] EFFECTS = new String[COUNT];
    private static final int[][] SHIFTS = new int[COUNT][16];
    private static final int[] HABITS = new int[COUNT];

    static {
        if (TABLE.length != COUNT) throw new IllegalStateException("expected " + COUNT + ": " + TABLE.length);
        for (int id = 0; id < COUNT; id++) {
            String[] parts = TABLE[id].split("\\|", -1);
            NAMES[id] = parts[0];
            EFFECTS[id] = (parts[1] + " " + parts[2]).trim();
            for (String shift : parts[1].split(" ")) {
                if (shift.isEmpty()) continue;
                int sign = Math.max(shift.indexOf('+'), shift.indexOf('-'));
                SHIFTS[id][indexOf(CODES, shift.substring(0, sign))] = Integer.parseInt(shift.substring(sign));
            }
            for (String habit : parts[2].split(" ")) {
                if (!habit.isEmpty()) HABITS[id] |= 1 << indexOf(HABIT_NAMES, habit);
            }
        }
    }

    private Persona() { }

    private static int indexOf(String[] values, String value) {
        for (int index = 0; index < values.length; index++) if (values[index].equals(value)) return index;
        throw new IllegalStateException("unknown code " + value);
    }

    public static String name(int id) { return NAMES[id]; }

    public static String effect(int id) { return EFFECTS[id]; }

    public static int habits(int id) { return HABITS[id]; }

    public static int byName(String name) { return indexOf(NAMES, name); }

    public static int pack(int a, int b, int c) { return a | b << 8 | c << 16; }

    public static int id(int packed, int index) { return packed >>> (index * 8) & 0xff; }

    public static boolean compatible(int a, int b) {
        int both = HABITS[a] | HABITS[b];
        if ((both & Habits.PROVOKED) != 0 && (both & Habits.HUNTER) != 0) return false;
        if ((both & Habits.SNEAK) != 0 && (both & Habits.HOP) != 0) return false;
        for (int trait = 0; trait < 16; trait++) {
            int first = SHIFTS[a][trait], second = SHIFTS[b][trait];
            if (first >= OPPOSED && second <= -OPPOSED || first <= -OPPOSED && second >= OPPOSED) return false;
        }
        return true;
    }

    public static int pick(long seed) {
        int a = draw(seed, 0), b = -1, c = -1;
        for (int attempt = 1; c < 0 && attempt < 256; attempt++) {
            int next = draw(seed, attempt);
            if (next == a || next == b || !compatible(a, next) || b >= 0 && !compatible(b, next)) continue;
            if (b < 0) b = next;
            else c = next;
        }

        for (int next = 0; c < 0 && next < COUNT; next++) {
            if (next == a || next == b || !compatible(a, next) || b >= 0 && !compatible(b, next)) continue;
            if (b < 0) b = next;
            else c = next;
        }
        return pack(a, b, c);
    }

    private static int draw(long seed, int attempt) {
        long value = seed + (attempt + 1) * 0x9E3779B97F4A7C15L;
        value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
        value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
        return (int) Math.floorMod(value ^ (value >>> 31), (long) COUNT);
    }

    public static void apply(CrowdState state, int slot, int packed) {
        state.personas[slot] = packed;
        state.habits[slot] = habits(id(packed, 0)) | habits(id(packed, 1)) | habits(id(packed, 2));
        for (int trait = 0; trait < 16; trait++) {
            int shift = SHIFTS[id(packed, 0)][trait] + SHIFTS[id(packed, 1)][trait] + SHIFTS[id(packed, 2)][trait];
            if (shift == 0) continue;
            long[] genomes = trait < 8 ? state.personalityGenome : state.combatSkillGenome;
            int value = Math.max(0, Math.min(255, GenomeTraits.trait(genomes[slot], trait & 7) + shift));
            genomes[slot] = GenomeTraits.withTrait(genomes[slot], trait & 7, value);
        }
    }

    public static String summary(CrowdState state, int activeCount) {
        int[] counts = new int[COUNT];
        for (int slot = 0; slot < Math.min(activeCount, state.capacity); slot++) {
            if ((state.flags[slot] & CrowdState.ACTIVE) == 0) continue;
            for (int index = 0; index < 3; index++) counts[id(state.personas[slot], index)]++;
        }
        List<Integer> present = new ArrayList<>();
        for (int id = 0; id < COUNT; id++) if (counts[id] > 0) present.add(id);
        present.sort((a, b) -> counts[a] != counts[b] ? counts[b] - counts[a] : NAMES[a].compareTo(NAMES[b]));
        StringBuilder text = new StringBuilder();
        for (int id : present) {
            if (!text.isEmpty()) text.append(", ");
            text.append(NAMES[id]).append(" x").append(counts[id]);
        }
        return text.toString();
    }
}
