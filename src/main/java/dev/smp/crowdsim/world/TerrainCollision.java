package dev.smp.crowdsim.world;

import dev.smp.crowdsim.state.CrowdState;
public final class TerrainCollision {
    private static final double HALF_WIDTH = 0.3;
    private static final double HEIGHT = 1.8;
    private static final double EPSILON = 1.0e-7;
    private static final double STEP_HEIGHT = 0.6;
    private static final double GRAVITY = 32.0;
    private static final double JUMP_SPEED = 8.4;
    private static final double CLIMB_SPEED = 6.0;
    private static final double TERMINAL_SPEED = 40.0;
    private static final double MAX_SUBSTEP = 0.15;

    private TerrainCollision() {
    }

    public static void move(CollisionWorldCache world, CrowdState in, CrowdState out, int actor,
                            float desiredVx, float desiredVz, float dt, boolean jumpRequested) {        move(world, in, out, actor, desiredVx, desiredVz, dt, jumpRequested, false);
    }

    public static void move(CollisionWorldCache world, CrowdState in, CrowdState out, int actor,
                            float desiredVx, float desiredVz, float dt, boolean jumpRequested, boolean climb) {        double x = in.x[actor];
        double y = in.y[actor];
        double z = in.z[actor];
        double frame = Double.isFinite(dt) ? Math.max(0.0, Math.min(0.1, dt)) : 0.0;

        double verticalVelocity = in.vy[actor] * 20.0;
        boolean inWater = world != null && (world.isFluid(floor(x), floor(y), floor(z))
                || world.isFluid(floor(x), floor(y + 0.8), floor(z)));

        double support = findSupport(world, x, y, z, y - 0.08, y + 0.02);
        boolean grounded = support != Double.NEGATIVE_INFINITY && verticalVelocity <= 0.0;
        if (world != null && collides(world, x, y, z)) {
            double[] fixed = dePenetrate(world, x, y, z);
            x = fixed[0];
            z = fixed[1];
        }
        boolean consumeJump = jumpRequested && grounded;
        if (grounded) {
            y = support;
            verticalVelocity = 0.0;
        }
        boolean inWeb = (in.flags[actor] & CrowdState.IN_COBWEB) != 0;
        double jumpSpeed = JUMP_SPEED + (in.jumpBoostTicks[actor] > 0 ? 2.0 * (in.jumpBoostAmplifier[actor] + 1) : 0.0);
        boolean jumped = false;
        if (jumpRequested && grounded && (world == null || !collides(world, x, y + 0.05, z))) {
            verticalVelocity = inWeb ? jumpSpeed * 0.05 : jumpSpeed;
            grounded = false;
            jumped = true;
        }
        if (inWeb) {
            desiredVx *= 0.25f;
            desiredVz *= 0.25f;
            verticalVelocity *= 0.05;
        }
        if (inWater) {
            verticalVelocity = Math.min(2.4, verticalVelocity + 5.0 * frame);
            grounded = false;
        }

        if (verticalVelocity > 0.0) {
            double nextY = y + verticalVelocity * frame;
            if (world != null && collides(world, x, nextY, z)) {
                double ceilingY = y;
                int ySteps = Math.max(1, (int) Math.ceil((nextY - y) / MAX_SUBSTEP));
                double stepY = (nextY - y) / ySteps;
                for (int step = 0; step < ySteps; step++) {
                    if (!collides(world, x, ceilingY + stepY, z)) ceilingY += stepY;
                    else break;
                }
                y = ceilingY;
                verticalVelocity = 0.0;
            } else {
                y = nextY;
            }
        }

        boolean sneaking = ((in.flags[actor] | out.flags[actor]) & CrowdState.CROUCHING) != 0;
        boolean supportedNow = sneaking && grounded && world != null
                && findSupport(world, x, y, z, y - 0.65, y + 0.02) != Double.NEGATIVE_INFINITY;
        boolean blockedX = false;
        boolean blockedZ = false;
        double totalDx = desiredVx * frame;
        double totalDz = desiredVz * frame;
        int substeps = Math.max(1, (int) Math.ceil(Math.max(Math.abs(totalDx), Math.abs(totalDz)) / MAX_SUBSTEP));
        double stepDx = totalDx / substeps;
        double stepDz = totalDz / substeps;
        for (int step = 0; step < substeps; step++) {
            if (!blockedX && stepDx != 0.0) {
                double candidateX = x + stepDx;
                if (world != null && collides(world, candidateX, y, z)) {
                    double steppedY = grounded ? findStepHeight(world, candidateX, y, z) : Double.NEGATIVE_INFINITY;
                    if (steppedY != Double.NEGATIVE_INFINITY && !collides(world, x, steppedY, z)) {
                        x = candidateX;
                        y = steppedY;
                        grounded = true;
                        verticalVelocity = 0.0;
                    } else {
                        blockedX = true;
                    }
                } else if (supportedNow
                        && findSupport(world, candidateX, y, z, y - 0.65, y + 0.02) == Double.NEGATIVE_INFINITY) {
                    blockedX = true;
                } else {
                    x = candidateX;
                }
            }
            if (!blockedZ && stepDz != 0.0) {
                double candidateZ = z + stepDz;
                if (world != null && collides(world, x, y, candidateZ)) {
                    double steppedY = grounded ? findStepHeight(world, x, y, candidateZ) : Double.NEGATIVE_INFINITY;
                    if (steppedY != Double.NEGATIVE_INFINITY && !collides(world, x, steppedY, z)) {
                        z = candidateZ;
                        y = steppedY;
                        grounded = true;
                        verticalVelocity = 0.0;
                    } else {
                        blockedZ = true;
                    }
                } else if (supportedNow
                        && findSupport(world, x, y, candidateZ, y - 0.65, y + 0.02) == Double.NEGATIVE_INFINITY) {
                    blockedZ = true;
                } else {
                    z = candidateZ;
                }
            }
        }

        if (climb && (blockedX || blockedZ)) {
            verticalVelocity = CLIMB_SPEED;
            grounded = false;
        }

        if (verticalVelocity < 0.0) {
            double nextY = y + verticalVelocity * frame;
            double landing = findSupport(world, x, y, z, nextY - 0.02, y + 0.02);
            if (landing != Double.NEGATIVE_INFINITY) {
                y = landing;
                verticalVelocity = 0.0;
                grounded = true;
            } else {
                y = nextY;
                grounded = false;
            }
        } else if (grounded && !jumped) {
            if (findSupport(world, x, y, z, y - 0.08, y + 0.02) == Double.NEGATIVE_INFINITY) {
                grounded = false;
            }
        }

        if (!grounded && !inWater) {
            double airDrag = Math.pow(0.98, frame * 20.0);
            if (inWeb) {
                verticalVelocity = Math.max(-0.5, (verticalVelocity - GRAVITY * frame) * 0.05);
            } else if (in.slowFallingTicks[actor] > 0 && verticalVelocity <= 0.0) {
                verticalVelocity = Math.max(-2.5, (verticalVelocity - (GRAVITY * 0.25) * frame) * airDrag);
            } else {
                verticalVelocity = Math.max(-TERMINAL_SPEED, (verticalVelocity - GRAVITY * frame) * airDrag);
            }
        }

        boolean climbingLedgeX = blockedX && !grounded && world != null && Math.abs(desiredVx) > 0.01f
                && !collides(world, x + Math.signum(desiredVx) * 0.25, floor(y) + 1.02, z);
        boolean climbingLedgeZ = blockedZ && !grounded && world != null && Math.abs(desiredVz) > 0.01f
                && !collides(world, x, floor(y) + 1.02, z + Math.signum(desiredVz) * 0.25);
        out.x[actor] = x;
        out.y[actor] = y;
        out.z[actor] = z;
        out.vx[actor] = (blockedX && !climbingLedgeX) ? 0.0f : inWater ? desiredVx * 0.72f : desiredVx;
        out.vy[actor] = (float) (verticalVelocity / 20.0);
        out.vz[actor] = (blockedZ && !climbingLedgeZ) ? 0.0f : inWater ? desiredVz * 0.72f : desiredVz;
        if (grounded) {
            out.flags[actor] |= CrowdState.GROUNDED;
        } else {
            out.flags[actor] &= ~CrowdState.GROUNDED;
        }
        if (consumeJump) {
            out.flags[actor] &= ~CrowdState.JUMP_REQUESTED;
        }
    }

    public static void fly(CollisionWorldCache world, CrowdState in, CrowdState out, int actor,
                           double moveX, double moveZ, double moveY) {        double x = in.x[actor];
        double y = in.y[actor];
        double z = in.z[actor];

        int steps = Math.max(1, (int) Math.ceil(Math.max(Math.abs(moveX), Math.abs(moveZ)) / MAX_SUBSTEP));
        for (int step = 0; step < steps; step++) {
            double nextX = x + moveX / steps;
            if (!collides(world, nextX, y, z)) x = nextX;
            double nextZ = z + moveZ / steps;
            if (!collides(world, x, y, nextZ)) z = nextZ;
        }
        boolean grounded = false;
        if (moveY > 0.0) {
            int ySteps = Math.max(1, (int) Math.ceil(moveY / MAX_SUBSTEP));
            double dy = moveY / ySteps;
            for (int step = 0; step < ySteps; step++) {
                if (!collides(world, x, y + dy, z)) y += dy;
                else break;
            }
        } else {
            double nextY = y + moveY;
            double support = findSupport(world, x, y + 0.05, z, nextY - 0.02, y + 0.05);
            if (support != Double.NEGATIVE_INFINITY) {
                y = support;
                grounded = true;
            } else if (world != null && collides(world, x, nextY, z)) {
                double rescue = findSupport(world, x, y + 1.0, z, nextY - 0.02, y + 1.0);
                if (rescue != Double.NEGATIVE_INFINITY) {
                    y = rescue;
                    grounded = true;
                }
            } else {
                y = nextY;
            }
        }
        out.x[actor] = x;
        out.y[actor] = y;
        out.z[actor] = z;
        if (grounded) out.flags[actor] |= CrowdState.GROUNDED;
        else out.flags[actor] &= ~CrowdState.GROUNDED;
    }

    public static boolean collidesBox(CollisionWorldCache world, double x, double y, double z) {
        return collides(world, x, y, z);
    }

    public static boolean hasSupport(CollisionWorldCache world, double x, double y, double z) {
        return findSupport(world, x, y, z, y - 0.08, y + 0.02) != Double.NEGATIVE_INFINITY;
    }

    private static double findStepHeight(CollisionWorldCache world, double x, double y, double z) {
        double top = findSupport(world, x, y + STEP_HEIGHT, z, y + 0.01, y + STEP_HEIGHT + 0.01);
        if (top == Double.NEGATIVE_INFINITY || top - y > STEP_HEIGHT + EPSILON
                || collides(world, x, top, z)) {
            return Double.NEGATIVE_INFINITY;
        }
        return top;
    }

    private static double findSupport(CollisionWorldCache world, double x, double upperY, double z,
                                      double lowerTop, double upperTop) {        if (world == null) {
            return Double.NEGATIVE_INFINITY;
        }
        int minX = floor(x - HALF_WIDTH + EPSILON);
        int maxX = floor(x + HALF_WIDTH - EPSILON);
        int minZ = floor(z - HALF_WIDTH + EPSILON);
        int maxZ = floor(z + HALF_WIDTH - EPSILON);
        int maxBlockY = floor(Math.min(upperY, upperTop) - 1.0 + EPSILON);
        int minBlockY = floor(lowerTop - 1.0 - EPSILON);
        double highest = Double.NEGATIVE_INFINITY;
        for (int blockX = minX; blockX <= maxX; blockX++) {
            for (int blockZ = minZ; blockZ <= maxZ; blockZ++) {
                for (int blockY = maxBlockY; blockY >= minBlockY; blockY--) {
                    double blockTop = blockY + 1.0;
                    if (blockTop >= lowerTop - EPSILON && blockTop <= upperTop + EPSILON
                            && world.isSolid(blockX, blockY, blockZ)
                            && !world.isSolid(blockX, blockY + 1, blockZ)
                            && blockTop > highest) {
                        highest = blockTop;
                    }
                }
            }
        }
        return highest;
    }

    private static final double[] DEPEN_DIRS = {1, 0, -1, 0, 0, 1, 0, -1, 1, 1, 1, -1, -1, 1, -1, -1};

    private static double[] dePenetrate(CollisionWorldCache world, double x, double y, double z) {
        for (double dist = 0.06; dist <= 0.36; dist += 0.06) {
            for (int i = 0; i < DEPEN_DIRS.length; i += 2) {
                double nx = x + DEPEN_DIRS[i] * dist;
                double nz = z + DEPEN_DIRS[i + 1] * dist;
                if (!collides(world, nx, y, nz)) {
                    return new double[] {nx, nz};
                }
            }
        }
        return new double[] {x, z};
    }

    private static boolean collides(CollisionWorldCache world, double x, double y, double z) {
        if (world == null) {
            return false;
        }
        int minX = floor(x - HALF_WIDTH + EPSILON);
        int maxX = floor(x + HALF_WIDTH - EPSILON);
        int minY = floor(y + EPSILON);
        int maxY = floor(y + HEIGHT - EPSILON);
        int minZ = floor(z - HALF_WIDTH + EPSILON);
        int maxZ = floor(z + HALF_WIDTH - EPSILON);
        for (int blockX = minX; blockX <= maxX; blockX++) {
            for (int blockZ = minZ; blockZ <= maxZ; blockZ++) {
                if (world.chunk(blockX >> 4, blockZ >> 4) == null) {
                    return true;
                }
                for (int blockY = minY; blockY <= maxY; blockY++) {
                    if (world.isSolid(blockX, blockY, blockZ)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static int floor(double value) {
        return (int) Math.floor(value);
    }
}
