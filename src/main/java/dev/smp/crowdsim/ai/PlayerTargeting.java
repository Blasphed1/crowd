package dev.smp.crowdsim.ai;

import org.bukkit.GameMode;

public final class PlayerTargeting {
    private PlayerTargeting() { }

    public static boolean isTargetable(GameMode gameMode, boolean online, boolean dead,
                                       boolean invulnerable, double health) {        return online && !dead && !invulnerable && health > 0.0
                && gameMode != GameMode.CREATIVE && gameMode != GameMode.SPECTATOR;
    }
}
