package dev.smp.crowdsim;

final class ViewerResync {
    private ViewerResync() {}

    static boolean due(long tick, int slot, int period) {
        return period > 0 && Math.floorMod(tick + slot * 7L, period) == 0;
    }
}
