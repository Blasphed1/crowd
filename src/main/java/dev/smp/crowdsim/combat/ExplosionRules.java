package dev.smp.crowdsim.combat;

public final class ExplosionRules {
    private static final double HALF_WIDTH = 0.3;
    private static final double HEIGHT = 1.8;

    private ExplosionRules() { }

    public static float damage(float radius, double distance, double exposure) {
        double diameter = radius * 2.0;
        double normalized = distance / diameter;
        if (!(normalized <= 1.0)) return 0.0f;
        double impact = (1.0 - normalized) * exposure;
        return (float) ((impact * impact + impact) / 2.0 * 7.0 * diameter + 1.0);
    }

    public static double knockback(float radius, double distance, double exposure, double resistance) {
        double normalized = distance / (radius * 2.0);
        if (!(normalized <= 1.0)) return 0.0;
        return (1.0 - normalized) * exposure * Math.max(0.0, 1.0 - resistance);
    }

    public static float difficultyScaled(float amount, DamageKind kind, boolean attackerIsMob, int difficulty) {
        if (kind.scaling() != DamageKind.Scaling.ALWAYS && !attackerIsMob) return amount;
        return switch (difficulty) {
            case 0 -> 0.0f;
            case 1 -> Math.min(amount / 2.0f + 1.0f, amount);
            case 3 -> amount * 1.5f;
            default -> amount;
        };
    }

    public static float arrowDamage(double speed, double baseDamage, int powerLevel) {
        double base = baseDamage + (powerLevel > 0 ? 0.5 * powerLevel + 0.5 : 0.0);
        return (float) Math.ceil(Math.max(0.0, speed * base));
    }

    public static double segmentHit(double x0, double y0, double z0, double x1, double y1, double z1,
                                    double npcX, double npcY, double npcZ, double margin) {        double half = HALF_WIDTH + margin;
        double enter = 0.0, exit = 1.0;
        for (int axis = 0; axis < 3; axis++) {
            double start = axis == 0 ? x0 : axis == 1 ? y0 : z0;
            double delta = (axis == 0 ? x1 : axis == 1 ? y1 : z1) - start;
            double min = axis == 0 ? npcX - half : axis == 1 ? npcY - margin : npcZ - half;
            double max = axis == 0 ? npcX + half : axis == 1 ? npcY + HEIGHT + margin : npcZ + half;
            if (Math.abs(delta) < 1.0e-9) {
                if (start < min || start > max) return -1.0;
                continue;
            }
            double first = (min - start) / delta, second = (max - start) / delta;
            enter = Math.max(enter, Math.min(first, second));
            exit = Math.min(exit, Math.max(first, second));
            if (enter > exit) return -1.0;
        }
        return enter;
    }
}
