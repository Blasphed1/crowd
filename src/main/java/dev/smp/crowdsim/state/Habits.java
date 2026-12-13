package dev.smp.crowdsim.state;

public final class Habits {
    public static final int CROUCH_SPAM = 1, HOP = 1 << 1, TAUNT = 1 << 2, SCAN = 1 << 3, STARE = 1 << 4,
            RELENTLESS = 1 << 5, GRUDGE = 1 << 6, HUNTER = 1 << 7, PROVOKED = 1 << 8, GUARD = 1 << 9,
            TURTLE = 1 << 10, SNEAK = 1 << 11;
    public static final int COUNT = 12;

    private Habits() { }
}
