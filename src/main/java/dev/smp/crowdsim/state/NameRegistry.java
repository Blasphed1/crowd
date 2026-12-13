package dev.smp.crowdsim.state;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

public final class NameRegistry {
    private final String[] names;
    private final int configuredCount;
    private final boolean[] reserved;
    private final int[] slotName;
    private final String[] unreadable;
    private final String[] fixed;
    private final Set<String> fixedInUse = new HashSet<>();
    private boolean scrambling;
    private int cursor;
    private char lastPrefix0, lastPrefix1, lastPrefix2;
    private boolean hasLastPrefix;

    public NameRegistry(List<String> configuredNames, int actorCapacity) {
        if (actorCapacity <= 0) throw new IllegalArgumentException("actor capacity must be positive");
        Set<String> seen = new HashSet<>();
        for (String name : configuredNames) {
            if (name == null || !name.matches("[A-Za-z0-9_]{3,16}")) {
                throw new IllegalArgumentException("NPC names must be 3..16 letters, digits, or underscores");
            }
            if (!seen.add(name.toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException("duplicate NPC name '" + name + "'");
            }
        }
        configuredCount = configuredNames.size();
        String[] all = new String[configuredCount + actorCapacity];
        int index = 0;
        for (String name : configuredNames) all[index++] = name;
        String[] generated = generatePool(actorCapacity);
        for (String candidate : generated) {
            if (seen.add(candidate.toLowerCase(Locale.ROOT))) all[index++] = candidate;
        }

        names = index == all.length ? all : Arrays.copyOf(all, index);
        reserved = new boolean[names.length];
        slotName = new int[actorCapacity];
        unreadable = new String[actorCapacity];
        fixed = new String[actorCapacity];
        Arrays.fill(slotName, -1);
    }

    public void setScrambled(boolean scrambled) { scrambling = scrambled; }
    public boolean isScrambled(int actorSlot) { return unreadable[actorSlot] != null; }
    private static final String SYMBOLS = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";

    private static String scramble(int slot, int entropy) {
        Random random = new Random(entropy * 0x9E3779B97F4A7C15L ^ slot);
        int length = 13 + random.nextInt(4);
        char[] name = new char[length];

        long code = (slot * 15_485_867L + 7_654_321L) % 60_466_176L;
        for (int i = 0; i < 5; i++, code /= 36) name[i] = SYMBOLS.charAt((int) (code % 36));
        for (int i = 5; i < length; i++) name[i] = SYMBOLS.charAt(random.nextInt(SYMBOLS.length()));

        name[5] = SYMBOLS.charAt(random.nextInt(10));
        name[6] = SYMBOLS.charAt(10 + random.nextInt(52));
        return new String(name);
    }

    public String reserve(int actorSlot, int entropy) {
        checkSlot(actorSlot);
        if (fixed[actorSlot] != null) return fixed[actorSlot];
        if (unreadable[actorSlot] != null) return unreadable[actorSlot];
        int assigned = slotName[actorSlot];
        if (assigned >= 0) return names[assigned];
        if (scrambling) return unreadable[actorSlot] = scramble(actorSlot, entropy);
        int configuredStart = configuredCount == 0 ? 0 : Math.floorMod(entropy, configuredCount);
        for (int offset = 0; offset < configuredCount; offset++) {
            int candidate = (configuredStart + offset) % configuredCount;
            if (!reserved[candidate] && !sameLastPrefix(candidate)) return reserveIndex(actorSlot, candidate);
        }
        int fallbackCount = names.length - configuredCount;

        int fallbackStart = configuredCount + Math.floorMod(cursor, fallbackCount);
        for (int offset = 0; offset < fallbackCount; offset++) {
            int candidate = configuredCount + ((fallbackStart - configuredCount + offset) % fallbackCount);
            if (!reserved[candidate] && !sameLastPrefix(candidate)) {
                cursor = candidate - configuredCount + 1;
                return reserveIndex(actorSlot, candidate);
            }
        }
        for (int candidate = 0; candidate < names.length; candidate++) {
            if (!reserved[candidate]) return reserveIndex(actorSlot, candidate);
        }
        throw new IllegalStateException("name pool exhausted");
    }

    private String reserveIndex(int actorSlot, int candidate) {
        reserved[candidate] = true;
        slotName[actorSlot] = candidate;
        String name = names[candidate];
        lastPrefix0 = Character.toLowerCase(name.charAt(0));
        lastPrefix1 = Character.toLowerCase(name.charAt(1));
        lastPrefix2 = Character.toLowerCase(name.charAt(2));
        hasLastPrefix = true;
        return names[candidate];
    }

    public String reserveFixed(int actorSlot, String wanted) {        release(actorSlot);
        String name = wanted;
        for (int copy = 2; fixedInUse.contains(name.toLowerCase(Locale.ROOT)); copy++) {
            String suffix = Integer.toString(copy);
            name = wanted.substring(0, Math.min(wanted.length(), 16 - suffix.length())) + suffix;
        }
        fixedInUse.add(name.toLowerCase(Locale.ROOT));
        return fixed[actorSlot] = name;
    }

    public String reserveScrambled(int actorSlot, int entropy) {        release(actorSlot);
        return unreadable[actorSlot] = scramble(actorSlot, entropy);
    }

    public String nameFor(int actorSlot) {
        checkSlot(actorSlot);
        if (fixed[actorSlot] != null) return fixed[actorSlot];
        if (unreadable[actorSlot] != null) return unreadable[actorSlot];
        int assigned = slotName[actorSlot];
        return assigned < 0 ? null : names[assigned];
    }

    public void release(int actorSlot) {
        checkSlot(actorSlot);
        unreadable[actorSlot] = null;
        if (fixed[actorSlot] != null) {
            fixedInUse.remove(fixed[actorSlot].toLowerCase(Locale.ROOT));
            fixed[actorSlot] = null;
        }
        int assigned = slotName[actorSlot];
        if (assigned >= 0) {
            reserved[assigned] = false;
            slotName[actorSlot] = -1;
        }
    }

    public void clear() {
        Arrays.fill(reserved, false);
        cursor = 0;
        Arrays.fill(slotName, -1);
        Arrays.fill(unreadable, null);
        Arrays.fill(fixed, null);
        fixedInUse.clear();
    }

    private void checkSlot(int actorSlot) {
        if (actorSlot < 0 || actorSlot >= slotName.length) throw new IndexOutOfBoundsException("actor slot " + actorSlot);
    }

    private static String[] generatePool(int count) {
        String[] pool = new String[count];

        final String onsets = "bcdfghjklmnprstvzwyq";
        final String vowels = "aeiou";
        int combinations = onsets.length() * vowels.length();
        int cursor = 0;
        for (int encoded = 0; cursor < count; encoded++) {
            int value = encoded;
            char[] chars = new char[6];

            for (int syllable = 0; syllable < 3; syllable++) {
                int token = value % combinations;
                value /= combinations;
                chars[syllable * 2] = onsets.charAt(token / vowels.length());
                chars[syllable * 2 + 1] = vowels.charAt(token % vowels.length());
            }
            pool[cursor++] = new String(chars);
        }
        Random random = new Random(0x43524f574453494dL ^ count);
        for (int i = pool.length - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            String name = pool[i]; pool[i] = pool[j]; pool[j] = name;
        }
        return pool;
    }

    private boolean sameLastPrefix(int candidate) {
        if (!hasLastPrefix) return false;
        String name = names[candidate];
        return Character.toLowerCase(name.charAt(0)) == lastPrefix0
                && Character.toLowerCase(name.charAt(1)) == lastPrefix1
                && Character.toLowerCase(name.charAt(2)) == lastPrefix2;
    }
}
