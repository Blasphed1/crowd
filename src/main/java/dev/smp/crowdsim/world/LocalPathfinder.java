package dev.smp.crowdsim.world;

public final class LocalPathfinder {
    private static final int RADIUS = 22;
    private static final int SPAN = RADIUS * 2 + 1;
    private static final int Y_RADIUS = 16;
    private static final int Y_SPAN = Y_RADIUS * 2 + 1;
    private static final int MAX_NODES = 2048;
    private static final int MAX_EXPANSIONS = 1100;
    private static final int HASH_SIZE = 8192;
    private static final int HASH_MASK = HASH_SIZE - 1;

    private static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1};
    private static final int[] DZ = {0, 0, 1, -1, 1, -1, 1, -1};
    private static final float[] STEP_COST = {1.0f, 1.0f, 1.0f, 1.0f, 1.414f, 1.414f, 1.414f, 1.414f};
    private static final float HEURISTIC_WEIGHT = 1.15f;

    private static final ThreadLocal<Workspace> WORKSPACE = ThreadLocal.withInitial(Workspace::new);

    private LocalPathfinder() { }

    public static boolean findNextStep(CollisionWorldCache world,
                                       double startX, double startY, double startZ,
                                       double targetX, double targetY, double targetZ,
                                       boolean wade, int maxDrop, double[] outWaypoint) {
        if (world == null || outWaypoint == null || outWaypoint.length < 3) return false;
        int sx = floor(startX);
        int sy = floor(startY + 0.1);
        int sz = floor(startZ);
        if (world.isSolid(sx, sy, sz) && !world.isSolid(sx, sy + 1, sz)) {
            sy++;
        }
        int gx = floor(targetX);
        int gy = floor(targetY + 0.1);
        int gz = floor(targetZ);

        int baseX = sx - RADIUS;
        int baseY = sy - Y_RADIUS;
        int baseZ = sz - RADIUS;

        Workspace ws = WORKSPACE.get();
        int epoch = ws.nextEpoch();

        int startNode = ws.getOrAllocNode(RADIUS, Y_RADIUS, RADIUS, sx, sy, sz, epoch);
        ws.gCost[startNode] = 0.0f;
        float startH = heuristic(sx, sy, sz, targetX, targetY, targetZ);
        ws.fCost[startNode] = startH * HEURISTIC_WEIGHT;
        ws.parent[startNode] = -1;
        ws.jumpMove[startNode] = 0;
        ws.push(startNode, epoch);

        int bestNode = startNode;
        float bestH = startH;
        float bestScore = startH;
        int expansions = 0;

        while (ws.heapSize > 0 && expansions < MAX_EXPANSIONS) {
            int current = ws.pop();
            if (ws.closed[current] == epoch) continue;
            ws.closed[current] = epoch;
            expansions++;

            int curX = ws.nodeX[current];
            int curY = ws.nodeY[current];
            int curZ = ws.nodeZ[current];

            if (curX == gx && curZ == gz && Math.abs(curY - gy) <= 1) {
                bestNode = current;
                break;
            }

            float h = heuristic(curX, curY, curZ, targetX, targetY, targetZ);
            if (current != startNode) {
                float score = h + ws.gCost[current] * 0.10f;
                if (score < bestScore || (Math.abs(score - bestScore) < 0.15f && h < bestH)) {
                    bestScore = score;
                    bestH = h;
                    bestNode = current;
                }
            }

            // 1. Cardinal + diagonal walking / step-up / safe-fall neighbors.
            for (int dir = 0; dir < 8; dir++) {
                int stepX = DX[dir];
                int stepZ = DZ[dir];
                int nx = curX + stepX;
                int nz = curZ + stepZ;
                int rx = nx - baseX;
                int rz = nz - baseZ;
                if (rx < 0 || rx >= SPAN || rz < 0 || rz >= SPAN) continue;

                boolean diagonal = stepX != 0 && stepZ != 0;
                int ny = stepHeight(world, curX, curY, curZ, nx, nz, wade, maxDrop, true, !diagonal);
                if (ny == Integer.MIN_VALUE) continue;
                int ry = ny - baseY;
                if (ry < 0 || ry >= Y_SPAN) continue;

                if (diagonal && !clearDiagonal(world, curX, curY, curZ, nx, ny, nz, stepX, stepZ, wade, maxDrop)) {
                    continue;
                }

                float moveCost = STEP_COST[dir];
                if (ny > curY) moveCost += 0.35f;
                else if (ny < curY) {
                    int dropped = curY - ny;
                    moveCost += dropped * 0.18f + (dropped >= 3 ? 0.55f : 0.0f);
                }
                if (world.isFluid(nx, ny, nz)) moveCost += 1.6f;

                relax(ws, epoch, current, rx, ry, rz, nx, ny, nz, ws.gCost[current] + moveCost,
                        targetX, targetY, targetZ, (byte) 0);
            }

            // 2. Cardinal parkour gap jumps (2-3 blocks over pits/chasms/obstacles).
            if (!world.isFluid(curX, curY, curZ) && !world.isSolid(curX, curY + 2, curZ)) {
                for (int dir = 0; dir < 4; dir++) {
                    int stepX = DX[dir];
                    int stepZ = DZ[dir];
                    if (stepHeight(world, curX, curY, curZ, curX + stepX, curZ + stepZ, wade, 2, false, false) != Integer.MIN_VALUE) {
                        continue;
                    }
                    for (int gap = 2; gap <= 3; gap++) {
                        int nx = curX + stepX * gap;
                        int nz = curZ + stepZ * gap;
                        int rx = nx - baseX;
                        int rz = nz - baseZ;
                        if (rx < 0 || rx >= SPAN || rz < 0 || rz >= SPAN) break;
                        int maxUp = gap == 2 ? 1 : 0;
                        int ny = parkourLanding(world, curX, curY, curZ, stepX, stepZ, gap, maxUp, wade);
                        if (ny == Integer.MIN_VALUE) continue;
                        int ry = ny - baseY;
                        if (ry < 0 || ry >= Y_SPAN) continue;
                        float moveCost = gap * 1.15f + 0.95f + (ny > curY ? 0.35f : 0.0f);
                        relax(ws, epoch, current, rx, ry, rz, nx, ny, nz, ws.gCost[current] + moveCost,
                                targetX, targetY, targetZ, (byte) 1);
                        break;
                    }
                }
            }
        }

        if (bestNode == startNode) return false;
        int length = 0;
        int cursor = bestNode;
        while (cursor != -1 && cursor != startNode && length < MAX_NODES) {
            ws.trace[length++] = cursor;
            cursor = ws.parent[cursor];
        }
        if (length == 0) return false;

        int chosen = ws.trace[length - 1];
        boolean needsJump = ws.jumpMove[chosen] != 0;
        if (!needsJump && length >= 2) {
            // Baritone-style string-pulling across smooth multi-block segments without clipping corners.
            int limit = Math.min(length - 1, 8);
            for (int ahead = 1; ahead <= limit; ahead++) {
                int candidate = ws.trace[length - 1 - ahead];
                if (ws.jumpMove[candidate] != 0) break;
                int cy = ws.nodeY[candidate];
                if (Math.abs(cy - sy) > 1) break;
                int prev = ws.trace[length - ahead];
                if (Math.abs(cy - ws.nodeY[prev]) > 1) break;
                if (!clearDirectBox(world, sx, sy, sz, ws.nodeX[candidate], cy, ws.nodeZ[candidate], wade, maxDrop)) {
                    break;
                }
                chosen = candidate;
            }
        }

        outWaypoint[0] = ws.nodeX[chosen] + 0.5;
        outWaypoint[1] = ws.nodeY[chosen];
        outWaypoint[2] = ws.nodeZ[chosen] + 0.5;
        if (outWaypoint.length >= 4) outWaypoint[3] = needsJump ? 1.0 : 0.0;
        return true;
    }

    private static void relax(Workspace ws, int epoch, int current,
                              int rx, int ry, int rz, int nx, int ny, int nz,
                              float tentativeG, double tx, double ty, double tz, byte jumpFlag) {
        int nNode = ws.getOrAllocNode(rx, ry, rz, nx, ny, nz, epoch);
        if (nNode < 0 || ws.closed[nNode] == epoch) return;
        if (ws.open[nNode] != epoch || tentativeG < ws.gCost[nNode]) {
            ws.gCost[nNode] = tentativeG;
            ws.fCost[nNode] = tentativeG + heuristic(nx, ny, nz, tx, ty, tz) * HEURISTIC_WEIGHT;
            ws.parent[nNode] = (short) current;
            ws.jumpMove[nNode] = jumpFlag;
            if (ws.open[nNode] != epoch) {
                ws.push(nNode, epoch);
            } else {
                ws.siftUp(ws.heapPos[nNode]);
            }
        }
    }

    private static boolean clearDiagonal(CollisionWorldCache world, int curX, int curY, int curZ,
                                         int nx, int ny, int nz, int stepX, int stepZ,
                                         boolean wade, int maxDrop) {
        int highY = Math.max(curY, ny);
        if (world.isSolid(curX + stepX, highY + 1, curZ) || world.isSolid(curX, highY + 1, curZ + stepZ)) {
            return false;
        }
        if (ny <= curY) {
            if (world.isSolid(curX + stepX, curY, curZ) || world.isSolid(curX, curY, curZ + stepZ)) {
                return false;
            }
            int sideA = stepHeight(world, curX, curY, curZ, curX + stepX, curZ, wade, maxDrop, false, true);
            int sideB = stepHeight(world, curX, curY, curZ, curX, curZ + stepZ, wade, maxDrop, false, true);
            return sideA != Integer.MIN_VALUE && sideB != Integer.MIN_VALUE;
        }
        // Climbing diagonally (+1Y): require head room and at least one non-solid shoulder/foot side.
        if (world.isSolid(curX, curY + 2, curZ) || world.isSolid(nx, ny + 1, nz)
                || world.isSolid(curX + stepX, ny + 1, curZ) || world.isSolid(curX, ny + 1, curZ + stepZ)) {
            return false;
        }
        return !(world.isSolid(curX + stepX, curY, curZ) && world.isSolid(curX, curY, curZ + stepZ));
    }

    private static int parkourLanding(CollisionWorldCache world, int curX, int curY, int curZ,
                                      int stepX, int stepZ, int gap, int maxUp, boolean wade) {
        if (world.isSolid(curX, curY + 2, curZ)) return Integer.MIN_VALUE;
        for (int step = 1; step < gap; step++) {
            int mx = curX + stepX * step;
            int mz = curZ + stepZ * step;
            if (world.chunk(mx >> 4, mz >> 4) == null) return Integer.MIN_VALUE;
            if (world.isSolid(mx, curY + 1, mz) || world.isSolid(mx, curY + 2, mz)) return Integer.MIN_VALUE;
            if (step == 1 && maxUp > 0 && world.isSolid(mx, curY + 3, mz)) maxUp = 0;
        }
        int lx = curX + stepX * gap;
        int lz = curZ + stepZ * gap;
        if (world.chunk(lx >> 4, lz >> 4) == null) return Integer.MIN_VALUE;
        for (int dy = maxUp; dy >= -2; dy--) {
            int ly = curY + dy;
            if (world.getBlock(lx, ly, lz) == CollisionKind.HAZARD) continue;
            if (world.isSolid(lx, ly, lz) || world.isSolid(lx, ly + 1, lz)) continue;
            if (dy > 0 && world.isSolid(lx, ly + 2, lz)) continue;
            CollisionKind below = world.getBlock(lx, ly - 1, lz);
            if (below == CollisionKind.SOLID || (wade && below == CollisionKind.FLUID && world.getBlock(lx, ly - 2, lz) == CollisionKind.SOLID)) {
                return ly;
            }
        }
        return Integer.MIN_VALUE;
    }

    private static boolean clearDirectBox(CollisionWorldCache world, int x0, int y0, int z0,
                                          int x1, int y1, int z1, boolean wade, int maxDrop) {
        double dx = x1 - x0;
        double dz = z1 - z0;
        double len = Math.hypot(dx, dz);
        if (len < 1.0e-3) return true;
        double sideX = -dz / len * 0.28;
        double sideZ = dx / len * 0.28;
        int samples = Math.max(2, (int) Math.ceil(len * 2.5));
        int minY = Math.min(y0, y1);
        int maxY = Math.max(y0, y1);
        for (int i = 1; i <= samples; i++) {
            double t = (double) i / samples;
            double cx = x0 + 0.5 + dx * t;
            double cz = z0 + 0.5 + dz * t;
            for (int edge = -1; edge <= 1; edge++) {
                double px = cx + sideX * edge;
                double pz = cz + sideZ * edge;
                int bx = floor(px);
                int bz = floor(pz);
                if (world.chunk(bx >> 4, bz >> 4) == null) return false;
                if (Footing.dropsIntoVoid(world, bx, minY, bz)) return false;
                if (world.getBlock(bx, minY, bz) == CollisionKind.HAZARD
                        || world.getBlock(bx, maxY, bz) == CollisionKind.HAZARD) {
                    return false;
                }
                if (world.isSolid(bx, maxY + 1, bz)) return false;
                if (y1 == y0 && world.isSolid(bx, y0, bz)) return false;
                if (!Footing.safe(world, px, maxY, pz, 0.0, 0.0, 0.0, wade, maxDrop)) return false;
            }
        }
        return true;
    }

    private static int stepHeight(CollisionWorldCache world, int fromX, int fromY, int fromZ,
                                  int toX, int toZ, boolean wade, int maxDrop, boolean allowClimb, boolean allowHazardDrop) {
        if (world.chunk(toX >> 4, toZ >> 4) == null) return Integer.MIN_VALUE;
        CollisionKind footKind = world.getBlock(toX, fromY, toZ);
        if (footKind == CollisionKind.HAZARD) return Integer.MIN_VALUE;
        if (footKind == CollisionKind.SOLID) {
            if (!allowClimb) return Integer.MIN_VALUE;
            if (world.isSolid(fromX, fromY + 2, fromZ)
                    || world.isSolid(toX, fromY + 1, toZ)
                    || world.isSolid(toX, fromY + 2, toZ)) {
                return Integer.MIN_VALUE;
            }
            return fromY + 1;
        }
        if (world.isSolid(toX, fromY + 1, toZ)) return Integer.MIN_VALUE;
        if (footKind == CollisionKind.FLUID) {
            if ((wade || world.isFluid(fromX, fromY, fromZ))
                    && world.getBlock(toX, fromY - 1, toZ) == CollisionKind.SOLID) {
                return fromY;
            }
            return Integer.MIN_VALUE;
        }
        for (int drop = 1; drop <= maxDrop; drop++) {
            int checkY = fromY - drop;
            CollisionKind kind = world.getBlock(toX, checkY, toZ);
            if (kind == CollisionKind.HAZARD) return Integer.MIN_VALUE;
            if (kind == CollisionKind.SOLID) {
                if (!allowHazardDrop && drop > 2) return Integer.MIN_VALUE;
                return checkY + 1;
            }
            if (kind == CollisionKind.FLUID) {
                if (drop <= 2 && (wade || world.isFluid(fromX, fromY, fromZ))
                        && world.getBlock(toX, checkY - 1, toZ) == CollisionKind.SOLID) {
                    return checkY;
                }
                return Integer.MIN_VALUE;
            }
        }
        return Integer.MIN_VALUE;
    }

    private static float heuristic(double x, double y, double z, double tx, double ty, double tz) {
        double dx = Math.abs(tx - (x + 0.5));
        double dz = Math.abs(tz - (z + 0.5));
        double min = Math.min(dx, dz);
        double max = Math.max(dx, dz);
        return (float) (max + 0.414 * min + Math.abs(ty - y) * 1.15);
    }

    private static int floor(double value) {
        int i = (int) value;
        return value < i ? i - 1 : i;
    }

    private static final class Workspace {
        final int[] hashKey = new int[HASH_SIZE];
        final int[] hashNode = new int[HASH_SIZE];
        final int[] hashEpoch = new int[HASH_SIZE];

        final int[] nodeX = new int[MAX_NODES];
        final short[] nodeY = new short[MAX_NODES];
        final int[] nodeZ = new int[MAX_NODES];
        final float[] gCost = new float[MAX_NODES];
        final float[] fCost = new float[MAX_NODES];
        final short[] parent = new short[MAX_NODES];
        final byte[] jumpMove = new byte[MAX_NODES];
        final int[] closed = new int[MAX_NODES];
        final int[] open = new int[MAX_NODES];
        final int[] heap = new int[MAX_NODES];
        final int[] heapPos = new int[MAX_NODES];
        final int[] trace = new int[MAX_NODES];

        int epoch = 1;
        int nodeCount;
        int heapSize;

        int nextEpoch() {
            heapSize = 0;
            nodeCount = 0;
            if (++epoch == 0) {
                java.util.Arrays.fill(hashEpoch, 0);
                java.util.Arrays.fill(closed, 0);
                java.util.Arrays.fill(open, 0);
                epoch = 1;
            }
            return epoch;
        }

        int getOrAllocNode(int rx, int ry, int rz, int wx, int wy, int wz, int currentEpoch) {
            int key = (ry << 12) | (rz << 6) | rx;
            int slot = (key ^ (key >>> 9)) & HASH_MASK;
            while (hashEpoch[slot] == currentEpoch) {
                if (hashKey[slot] == key) return hashNode[slot];
                slot = (slot + 1) & HASH_MASK;
            }
            if (nodeCount >= MAX_NODES) return -1;
            int id = nodeCount++;
            hashEpoch[slot] = currentEpoch;
            hashKey[slot] = key;
            hashNode[slot] = id;
            nodeX[id] = wx;
            nodeY[id] = (short) wy;
            nodeZ[id] = wz;
            closed[id] = 0;
            open[id] = 0;
            return id;
        }

        void push(int node, int currentEpoch) {
            open[node] = currentEpoch;
            int idx = heapSize++;
            heap[idx] = node;
            heapPos[node] = idx;
            siftUp(idx);
        }

        int pop() {
            int top = heap[0];
            int last = heap[--heapSize];
            if (heapSize > 0) {
                heap[0] = last;
                heapPos[last] = 0;
                siftDown(0);
            }
            return top;
        }

        void siftUp(int idx) {
            int node = heap[idx];
            float f = fCost[node];
            while (idx > 0) {
                int pIdx = (idx - 1) >>> 1;
                int pNode = heap[pIdx];
                if (f >= fCost[pNode]) break;
                heap[idx] = pNode;
                heapPos[pNode] = idx;
                idx = pIdx;
            }
            heap[idx] = node;
            heapPos[node] = idx;
        }

        void siftDown(int idx) {
            int node = heap[idx];
            float f = fCost[node];
            int half = heapSize >>> 1;
            while (idx < half) {
                int child = (idx << 1) + 1;
                int right = child + 1;
                if (right < heapSize && fCost[heap[right]] < fCost[heap[child]]) {
                    child = right;
                }
                int cNode = heap[child];
                if (f <= fCost[cNode]) break;
                heap[idx] = cNode;
                heapPos[cNode] = idx;
                idx = child;
            }
            heap[idx] = node;
            heapPos[node] = idx;
        }
    }
}
