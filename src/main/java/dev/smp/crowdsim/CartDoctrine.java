package dev.smp.crowdsim;

final class CartDoctrine {
    static final float FINISH_HP = 8.0f, EXCHANGE_HP = 18.0f, GAP_WORTH = 4.0f;
    static final double TOO_CLOSE = 3.6;

    private CartDoctrine() {}

    static boolean worthIt(float mine, float theirs, double apart) {
        if (theirs <= FINISH_HP) return true;
        if (mine < EXCHANGE_HP && mine <= theirs) return false;
        return !(apart <= TOO_CLOSE && mine - theirs < GAP_WORTH);
    }
}
