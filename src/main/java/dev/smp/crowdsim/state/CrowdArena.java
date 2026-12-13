package dev.smp.crowdsim.state;

public final class CrowdArena {
    private CrowdState current;
    private CrowdState next;

    public CrowdArena(int capacity) {
        current = new CrowdState(capacity);
        next = new CrowdState(capacity);
    }

    public CrowdState current() {
        return current;
    }

    public CrowdState next() {
        return next;
    }

    public void swap() {
        CrowdState oldCurrent = current;
        current = next;
        next = oldCurrent;
    }
}
