package dev.smp.crowdsim.world;

public final class LocalPathfinder {
    private static final int RADIUS = 12;
    private static final int SPAN = RADIUS * 2 + 1;
    private static final int CELLS = SPAN * SPAN;
    private static final int MAX_EXPANSIONS = 420;
    private static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1};
    private static final int[] DZ = {0, 0, 1, -1, 1, -1, 1, -1};
    private static final float[] STEP_COST = {1.0f, 1.0f, 1.0f, 1.0f, 1.414f, 1.414f, 1.414f, 1.414f};

    private static final ThreadLocal<Workspace> WORKSPACE = ThreadLocal.withInitial(Workspace::new);

    private LocalPathfinder() { }

    public static boolean findNextStep(CollisionWorldCache world,
                                       double startX, double startY, double startZ,
                                       double targetX, double targetY, double targetZ,
                                       boolean wade, int maxDrop, double[] outWaypoint) {
        if (world == null) return false;
        int sx = floor(startX);
        int sy = floor(startY + 0.1);
        int sz = floor(startZ);
        if (world.isSolid(sx, sy, sz) && !world.isSolid(sx, sy + 1, sz)) {
            sy++;
        }
        int gx = floor(targetX);
        int gy = floor(targetY + 0.1);
        int gz = floor(targetZ);

        Workspace ws = WORKSPACE.get();
        int epoch = ws.nextEpoch();
        int startIdx = index(RADIUS, RADIUS);
        ws.nodeY[startIdx] = (short) sy;
        ws.gCost[startIdx] = 0.0f;
        float startH = heuristic(sx, sy, sz, targetX, targetY, targetZ);
        ws.fCost[startIdx] = startH;
        ws.parent[startIdx] = -1;
        ws.push(startIdx, epoch);

        int bestIdx = startIdx;
        float bestScore = startH;
        int expansions = 0;

        while (ws.heapSize > 0 && expansions < MAX_EXPANSIONS) {
            int current = ws.pop();
            if (ws.closedEpoch[current] == epoch) continue;
            ws.closedEpoch[current] = epoch;
            expansions++;

            int curGx = current % SPAN;
            int curGz = current / SPAN;
            int curX = sx + curGx - RADIUS;
            int curZ = sz + curGz - RADIUS;
            int curY = ws.nodeY[current];

            if (curX == gx && curZ == gz && Math.abs(curY - gy) <= 1) {
                bestIdx = current;
                break;
            }

            float h = heuristic(curX, curY, curZ, targetX, targetY, targetZ);
            if (current != startIdx) {
                float score = h + ws.gCost[current] * 0.08f;
                if (score < bestScore) {
                    bestScore = score;
                    bestIdx = current;
                }
            }

            for (int dir = 0; dir < 8; dir++) {
                int stepX = DX[dir];
                int stepZ = DZ[dir];
                int ngX = curGx + stepX;
                int ngZ = curGz + stepZ;
                if (ngX < 0 || ngX >= SPAN || ngZ < 0 || ngZ >= SPAN) continue;

                int nIdx = index(ngX, ngZ);
                if (ws.closedEpoch[nIdx] == epoch) continue;

                int nx = curX + stepX;
                int nz = curZ + stepZ;
                boolean diagonal = stepX != 0 && stepZ != 0;
                int ny = stepHeight(world, curX, curY, curZ, nx, nz, wade, maxDrop, true);
                if (ny == Integer.MIN_VALUE) continue;

                if (diagonal) {
                    int clearY = Math.max(curY, ny);
                    if (world.isSolid(curX + stepX, clearY, curZ) || world.isSolid(curX + stepX, clearY + 1, curZ)
                            || world.isSolid(curX, clearY, curZ + stepZ) || world.isSolid(curX, clearY + 1, curZ + stepZ)) {
                        continue;
                    }
                    int sideA = stepHeight(world, curX, curY, curZ, curX + stepX, curZ, wade, maxDrop, true);
                    int sideB = stepHeight(world, curX, curY, curZ, curX, curZ + stepZ, wade, maxDrop, true);
                    if (sideA == Integer.MIN_VALUE || sideB == Integer.MIN_VALUE) {
                        continue;
                    }
                }

                float moveCost = STEP_COST[dir];
                if (ny > curY) moveCost += 0.18f;
                else if (ny < curY) moveCost += (curY - ny) * 0.12f;
                if (world.isFluid(nx, ny, nz)) moveCost += 1.6f;

                float tentativeG = ws.gCost[current] + moveCost;
                if (ws.openEpoch[nIdx] != epoch || tentativeG < ws.gCost[nIdx]) {
                    ws.nodeY[nIdx] = (short) ny;
                    ws.gCost[nIdx] = tentativeG;
                    ws.fCost[nIdx] = tentativeG + heuristic(nx, ny, nz, targetX, targetY, targetZ);
                    ws.parent[nIdx] = (short) current;
                    if (ws.openEpoch[nIdx] != epoch) {
                        ws.push(nIdx, epoch);
                    } else {
                        ws.siftUp(ws.heapPos[nIdx]);
                    }
                }
            }
        }

        if (bestIdx == startIdx) return false;
        int length = 0;
        int cursor = bestIdx;
        while (cursor != -1 && cursor != startIdx && length < CELLS) {
            ws.trace[length++] = cursor;
            cursor = ws.parent[cursor];
        }
        if (length == 0) return false;

        int chosen = ws.trace[length - 1];
        if (length >= 2) {
            int second = ws.trace[length - 2];
            int sX = sx + (second % SPAN) - RADIUS;
            int sZ = sz + (second / SPAN) - RADIUS;
            int sY = ws.nodeY[second];
            if (sY == sy && clearDirect(world, sx, sy, sz, sX, sY, sZ, wade, maxDrop)) {
                chosen = second;
            }
        }

        int wX = sx + (chosen % SPAN) - RADIUS;
        int wZ = sz + (chosen / SPAN) - RADIUS;
        outWaypoint[0] = wX + 0.5;
        outWaypoint[1] = ws.nodeY[chosen];
        outWaypoint[2] = wZ + 0.5;
        return true;
    }

    private static boolean clearDirect(CollisionWorldCache world, int x0, int y0, int z0,
                                       int x1, int y1, int z1, boolean wade, int maxDrop) {
        double dx = x1 - x0;
        double dz = z1 - z0;
        double len = Math.hypot(dx, dz);
        if (len < 1.0e-3) return true;
        int samples = Math.max(2, (int) Math.ceil(len * 2.0));
        for (int i = 1; i <= samples; i++) {
            double t = (double) i / samples;
            double px = x0 + 0.5 + dx * t;
            double pz = z0 + 0.5 + dz * t;
            int bx = floor(px);
            int bz = floor(pz);
            if (!Footing.safe(world, px, Math.max(y0, y1), pz, 0.0, 0.0, 0.0, wade, maxDrop)) return false;
            if (world.isSolid(bx, y0 + 1, bz) || world.isSolid(bx, y1 + 1, bz)) return false;
        }
        return true;
    }

    private static int stepHeight(CollisionWorldCache world, int fromX, int fromY, int fromZ,
                                  int toX, int toZ, boolean wade, int maxDrop, boolean allowClimb) {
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
            if (kind == CollisionKind.SOLID) return checkY + 1;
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
        return (float) (max + 0.414 * min + Math.abs(ty - y) * 1.25);
    }

    private static int index(int gx, int gz) { return gz * SPAN + gx; }

    private static int floor(double value) {
        int i = (int) value;
        return value < i ? i - 1 : i;
    }

    private static final class Workspace {
        final short[] nodeY = new short[CELLS];
        final float[] gCost = new float[CELLS];
        final float[] fCost = new float[CELLS];
        final short[] parent = new short[CELLS];
        final int[] closedEpoch = new int[CELLS];
        final int[] openEpoch = new int[CELLS];
        final int[] heap = new int[CELLS];
        final int[] heapPos = new int[CELLS];
        final int[] trace = new int[CELLS];
        int epoch = 1;
        int heapSize;

        int nextEpoch() {
            heapSize = 0;
            if (++epoch == 0) {
                java.util.Arrays.fill(closedEpoch, 0);
                java.util.Arrays.fill(openEpoch, 0);
                epoch = 1;
            }
            return epoch;
        }

        void push(int node, int currentEpoch) {
            openEpoch[node] = currentEpoch;
            int idx = heapSize++;
            heap[idx] = node;
            heapPos[node] = idx;
            siftUp(idx);
        }

        int pop() {
            int root = heap[0];
            int last = heap[--heapSize];
            if (heapSize > 0) {
                heap[0] = last;
                heapPos[last] = 0;
                siftDown(0);
            }
            return root;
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
