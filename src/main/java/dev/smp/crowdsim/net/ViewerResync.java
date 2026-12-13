package dev.smp.crowdsim.net;

public final class ViewerResync {
    private ViewerResync() {}

    public static boolean due(long tick, long lastExactTick, int period) {        return period > 0 && tick - lastExactTick >= period;
    }
}
