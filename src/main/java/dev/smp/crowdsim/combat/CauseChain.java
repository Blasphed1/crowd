package dev.smp.crowdsim.combat;

import java.util.function.Function;
import java.util.function.Predicate;

public final class CauseChain {
    public static final int MAX_HOPS = 16;
    private CauseChain() {}

    public static <T> T root(T start, Function<T, T> next, Predicate<T> player, Predicate<T> living) {        T at = start;
        for (int hop = 0; hop < MAX_HOPS && at != null; hop++) {
            if (player.test(at)) return at;
            T up = next.apply(at);
            if (up == null) return living.test(at) ? at : null;
            at = up;
        }
        return at != null && (player.test(at) || living.test(at)) ? at : null;
    }
}
