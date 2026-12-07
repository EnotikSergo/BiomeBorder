package com.biomeborders.detection;

import com.biomeborders.BiomeBordersMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class BiomeBorderDetector {

    public enum Mode { SURFACE, CAVE, FULL_3D }

    public record Result(Mode mode, int radius, List<BorderSegment> segments, List<BiomeFace> faces) {
        static final Result EMPTY = new Result(Mode.SURFACE, BiomeBorderDetector.SURFACE_RADIUS, List.of(), List.of());
    }

    public static final int SURFACE_RADIUS = 128;
    public static final int MIN_SURFACE_RADIUS = 64;
    public static final int MAX_SURFACE_RADIUS = 256;
    public static final int CAVE_RADIUS = 48;
    public static final int QUART_RADIUS = 16;
    public static final int QUART_VERTICAL = 4;

    private static final int CAVE_DOWN = 12;
    private static final int CAVE_UP = 8;
    private static final int CAVE_MAX_STEP = 1;
    private static final int CAVE_JOIN = 2;
    private static final int SURFACE_JOIN = 3;
    private static final int ISLAND_2D = 3;

    private static final int LEAF_DEPTH = 48;
    private static final int ENTER_UNDERGROUND = 6;
    private static final int LEAVE_UNDERGROUND = 3;
    private static final int NO_FLOOR = Integer.MIN_VALUE;

    private static final long REFRESH_MS = 5_000;
    private static final int  MOVE_THRESHOLD = 8;
    private static final int  CAVE_MOVE_THRESHOLD = 4;
    private static final int  FULL_MOVE_THRESHOLD = 8;
    private static final int  Y_THRESHOLD = 3;
    private static final int  FULL_Y_THRESHOLD = 4;
    private static final long FRAME_BUDGET_NS = 2_000_000;

    private static Result result = Result.EMPTY;
    private static ScanJob job;
    private static ClientLevel lastLevel;
    private static Mode mode = Mode.SURFACE;
    private static boolean underground;
    private static int  lastX, lastY, lastZ;
    private static long lastFullMs;
    private static int  lastRadius;
    private static ColumnJob lastColumns;

    private BiomeBorderDetector() {}

    public static void reset() {
        result = Result.EMPTY;
        job = null;
        lastLevel = null;
        mode = Mode.SURFACE;
        underground = false;
        lastFullMs = 0;
        lastRadius = 0;
        lastColumns = null;
    }

    public static int surfaceRadius() {
        Minecraft mc = Minecraft.getInstance();
        int chunks = Math.min(mc.options.simulationDistance().get(), mc.options.getEffectiveRenderDistance());
        return Math.clamp(chunks * 16L, MIN_SURFACE_RADIUS, MAX_SURFACE_RADIUS);
    }

    public static Result update(ClientLevel level, BlockPos feet) {
        if (level != lastLevel) {
            reset();
            lastLevel = level;
        }

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int px = feet.getX(), py = feet.getY(), pz = feet.getZ();
        if (!level.hasChunk(px >> 4, pz >> 4)) return result;

        int surface = surfaceFeet(level, px, pz, cursor);
        underground = surface != NO_FLOOR && (underground
                ? py < surface - LEAVE_UNDERGROUND
                : py < surface - ENTER_UNDERGROUND);
        Mode wanted = BiomeBordersMod.full3d ? Mode.FULL_3D : underground ? Mode.CAVE : Mode.SURFACE;

        int radius = surfaceRadius();
        long now = System.currentTimeMillis();
        if (wanted != mode) {
            mode = wanted;
            result = Result.EMPTY;
            lastColumns = null;
            startJob(px, py, pz, radius, now, true);
        } else if (job == null) {
            long dx = px - lastX, dz = pz - lastZ;
            int move = mode == Mode.SURFACE ? MOVE_THRESHOLD : mode == Mode.CAVE ? CAVE_MOVE_THRESHOLD : FULL_MOVE_THRESHOLD;
            int moveY = mode == Mode.FULL_3D ? FULL_Y_THRESHOLD : Y_THRESHOLD;
            boolean moved = dx * dx + dz * dz >= (long) move * move
                    || (mode != Mode.SURFACE && Math.abs(py - lastY) >= moveY);
            boolean full = now - lastFullMs > REFRESH_MS || (mode == Mode.SURFACE && radius != lastRadius);
            if (moved || full) {
                startJob(px, py, pz, radius, now, full);
            }
        }

        if (job != null) {
            try {
                if (job.step(level, cursor, System.nanoTime() + FRAME_BUDGET_NS)) {
                    result = job.build();
                    if (job instanceof ColumnJob columns) lastColumns = columns;
                    job = null;
                }
            } catch (Exception e) {
                BiomeBordersMod.LOGGER.error("[BiomeBorders] Scan failed", e);
                job = null;
            }
        }
        return result;
    }

    private static void startJob(int px, int py, int pz, int radius, long now, boolean full) {
        lastX = px; lastY = py; lastZ = pz;
        if (full) lastFullMs = now;
        lastRadius = radius;
        ColumnJob previous = full ? null : lastColumns;
        job = switch (mode) {
            case SURFACE -> new ColumnJob(Mode.SURFACE, px, pz, py, radius, radius - MOVE_THRESHOLD - 4, previous);
            case CAVE -> new ColumnJob(Mode.CAVE, px, pz, py, CAVE_RADIUS, CAVE_RADIUS - CAVE_MOVE_THRESHOLD - 4, previous);
            case FULL_3D -> new QuartJob(px >> 2, py >> 2, pz >> 2);
        };
    }

    private interface ScanJob {
        boolean step(ClientLevel level, BlockPos.MutableBlockPos cursor, long deadline);
        Result build();
    }

    private static final class ColumnJob implements ScanJob {
        final Mode mode;
        final int cx, cz, refY, r, size, visible;
        final int[][] floors;
        final ResourceKey<?>[][] biomes;
        final boolean[] scanned;
        final int[] tmp = new int[CAVE_DOWN + CAVE_UP + 2];
        final ColumnJob previous;
        int index;

        ColumnJob(Mode mode, int cx, int cz, int refY, int r, int visible, ColumnJob previous) {
            this.mode = mode;
            this.cx = cx; this.cz = cz; this.refY = refY; this.r = r; this.visible = visible;
            this.size = 2 * r + 1;
            this.floors = new int[size * size][];
            this.biomes = new ResourceKey<?>[size * size][];
            this.scanned = new boolean[size * size];
            this.previous = previous != null && previous.mode == mode
                    && (mode == Mode.SURFACE || previous.refY == refY) ? previous : null;
        }

        @Override
        public boolean step(ClientLevel level, BlockPos.MutableBlockPos cursor, long deadline) {
            int total = size * size;
            long rSq = (long) r * r;
            int work = 0;
            while (index < total) {
                int i = index++;
                int dx = i % size - r, dz = i / size - r;
                int x = cx + dx, z = cz + dz;
                if ((long) dx * dx + (long) dz * dz > rSq) continue;
                if (copy(i, x, z)) continue;
                scanned[i] = true;
                if (level.hasChunk(x >> 4, z >> 4)) {
                    int count;
                    if (mode == Mode.SURFACE) {
                        int f = surfaceFeet(level, x, z, cursor);
                        count = 0;
                        if (f != NO_FLOOR) tmp[count++] = f;
                    } else {
                        count = caveFloors(level, x, z, refY, cursor, tmp);
                    }
                    if (count > 0) {
                        int[] ys = Arrays.copyOf(tmp, count);
                        ResourceKey<?>[] keys = new ResourceKey<?>[count];
                        for (int k = 0; k < count; k++) {
                            keys[k] = level.getBiome(cursor.set(x, ys[k], z)).unwrapKey().orElse(null);
                        }
                        floors[i] = ys;
                        biomes[i] = keys;
                    }
                }
                if ((++work & 31) == 0 && System.nanoTime() > deadline) return false;
            }
            return true;
        }

        private boolean copy(int i, int x, int z) {
            if (previous == null) return false;
            int gx = x - previous.cx + previous.r, gz = z - previous.cz + previous.r;
            if (gx < 0 || gz < 0 || gx >= previous.size || gz >= previous.size) return false;
            int j = gz * previous.size + gx;
            if (!previous.scanned[j] || previous.floors[j] == null) return false;
            scanned[i] = true;
            floors[i] = previous.floors[j];
            biomes[i] = previous.biomes[j];
            return true;
        }

        @Override
        public Result build() {
            int maxStep = mode == Mode.SURFACE ? Integer.MAX_VALUE : CAVE_MAX_STEP;
            int join = mode == Mode.SURFACE ? SURFACE_JOIN : CAVE_JOIN;
            ResourceKey<?>[] surfaceKeys = mode == Mode.SURFACE ? filteredSurfaceKeys() : null;
            EdgeList edges = new EdgeList();
            int x0 = cx - r, z0 = cz - r;
            for (int gz = 0; gz < size; gz++) {
                for (int gx = 0; gx < size; gx++) {
                    int i = gz * size + gx;
                    if (floors[i] == null) continue;
                    int x = x0 + gx, z = z0 + gz;
                    if (gx + 1 < size) link(edges, surfaceKeys, i, i + 1, maxStep, x + 1, z, x + 1, z + 1);
                    if (gz + 1 < size) link(edges, surfaceKeys, i, i + size, maxStep, x, z + 1, x + 1, z + 1);
                }
            }
            return new Result(mode, visible, edges.toSegments(join), List.of());
        }

        private ResourceKey<?>[] filteredSurfaceKeys() {
            ResourceKey<?>[] flat = new ResourceKey<?>[size * size];
            for (int i = 0; i < flat.length; i++) {
                if (biomes[i] != null) flat[i] = biomes[i][0];
            }
            IslandFilter.apply(flat, size, 1, size, ISLAND_2D);
            return flat;
        }

        private void link(EdgeList edges, ResourceKey<?>[] surfaceKeys, int i, int j, int maxStep,
                          int x1, int z1, int x2, int z2) {
            int[] fa = floors[i], fb = floors[j];
            if (fb == null) return;
            long used = 0;
            for (int a = 0; a < fa.length; a++) {
                int best = -1, bestDist = Integer.MAX_VALUE;
                for (int b = 0; b < fb.length; b++) {
                    int d = Math.abs(fa[a] - fb[b]);
                    if (d < bestDist) { bestDist = d; best = b; }
                }
                if (best < 0 || bestDist > maxStep || (used & (1L << best)) != 0) continue;
                used |= 1L << best;
                ResourceKey<?> ka = surfaceKeys != null ? surfaceKeys[i] : biomes[i][a];
                ResourceKey<?> kb = surfaceKeys != null ? surfaceKeys[j] : biomes[j][best];
                if (ka == null || kb == null || ka == kb) continue;
                edges.add(x1, z1, x2, z2, Math.max(fa[a], fb[best]));
            }
        }
    }

    private static final class EdgeList {
        int[] data = new int[5 * 256];
        int count;

        void add(int x1, int z1, int x2, int z2, int base) {
            if ((count + 1) * 5 > data.length) data = Arrays.copyOf(data, data.length * 2);
            int o = count * 5;
            data[o] = x1; data[o + 1] = z1; data[o + 2] = x2; data[o + 3] = z2; data[o + 4] = base;
            count++;
        }

        List<BorderSegment> toSegments(int join) {
            Map<Long, int[]> corners = new HashMap<>(count * 2);
            for (int e = 0; e < count; e++) {
                int o = e * 5;
                addCorner(corners, data[o], data[o + 1], data[o + 4]);
                addCorner(corners, data[o + 2], data[o + 3], data[o + 4]);
            }
            List<BorderSegment> out = new ArrayList<>(count);
            for (int e = 0; e < count; e++) {
                int o = e * 5;
                int base = data[o + 4];
                int rise1 = cornerHeight(corners, data[o], data[o + 1], base, join) - base;
                int rise2 = cornerHeight(corners, data[o + 2], data[o + 3], base, join) - base;
                out.add(new BorderSegment(data[o], data[o + 1], data[o + 2], data[o + 3], base, rise1, rise2));
            }
            return out;
        }

        private static void addCorner(Map<Long, int[]> corners, int x, int z, int base) {
            long key = ((long) x << 32) | (z & 0xFFFFFFFFL);
            int[] list = corners.get(key);
            if (list == null) {
                list = new int[5];
                corners.put(key, list);
            } else if (list[0] + 1 >= list.length) {
                list = Arrays.copyOf(list, list.length * 2);
                corners.put(key, list);
            }
            list[++list[0]] = base;
        }

        private static int cornerHeight(Map<Long, int[]> corners, int x, int z, int base, int join) {
            int[] list = corners.get(((long) x << 32) | (z & 0xFFFFFFFFL));
            int h = base;
            for (int k = 1; k <= list[0]; k++) {
                int v = list[k];
                if (v > h && v - base <= join) h = v;
            }
            return h;
        }
    }

    private static final class QuartJob implements ScanJob {
        final int qx0, qy0, qz0, nx, ny;
        final ResourceKey<?>[] biome;
        final boolean[] air;
        int cell;

        QuartJob(int qx0, int qy0, int qz0) {
            this.qx0 = qx0; this.qy0 = qy0; this.qz0 = qz0;
            this.nx = 2 * QUART_RADIUS + 1;
            this.ny = 2 * QUART_VERTICAL + 1;
            this.biome = new ResourceKey<?>[nx * nx * ny];
            this.air = new boolean[nx * nx * ny];
        }

        @Override
        public boolean step(ClientLevel level, BlockPos.MutableBlockPos cursor, long deadline) {
            int total = nx * nx * ny;
            int minQ = level.getMinY() >> 2, maxQ = level.getMaxY() >> 2;
            while (cell < total) {
                int i = cell++;
                int gy = i % ny, t = i / ny, gx = t % nx, gz = t / nx;
                int qx = qx0 - QUART_RADIUS + gx, qy = qy0 - QUART_VERTICAL + gy, qz = qz0 - QUART_RADIUS + gz;
                if (qy < minQ || qy > maxQ || !level.hasChunk(qx >> 2, qz >> 2)) continue;
                biome[i] = level.getNoiseBiome(qx, qy, qz).unwrapKey().orElse(null);
                air[i] = hasAir(level, cursor, qx << 2, qy << 2, qz << 2);
                if ((cell & 7) == 0 && System.nanoTime() > deadline) return false;
            }
            return true;
        }

        private static boolean hasAir(ClientLevel level, BlockPos.MutableBlockPos cursor, int x0, int y0, int z0) {
            for (int y = y0 + 3; y >= y0; y--) {
                for (int z = z0; z < z0 + 4; z++) {
                    for (int x = x0; x < x0 + 4; x++) {
                        if (isPassable(level.getBlockState(cursor.set(x, y, z)))) return true;
                    }
                }
            }
            return false;
        }

        @Override
        public Result build() {
            int total = nx * nx * ny;
            byte[] flags = new byte[total];
            int strideX = ny, strideZ = nx * ny;
            for (int gz = 0; gz < nx; gz++) {
                for (int gx = 0; gx < nx; gx++) {
                    int base = (gz * nx + gx) * ny;
                    for (int gy = 0; gy < ny; gy++) {
                        int i = base + gy;
                        if (biome[i] == null) continue;
                        if (gx + 1 < nx && differs(i, i + strideX)) flags[i] |= 1 << BiomeFace.AXIS_X;
                        if (gy + 1 < ny && differs(i, i + 1)) flags[i] |= 1 << BiomeFace.AXIS_Y;
                        if (gz + 1 < nx && differs(i, i + strideZ)) flags[i] |= 1 << BiomeFace.AXIS_Z;
                    }
                }
            }
            List<BiomeFace> faces = new ArrayList<>();
            for (int gz = 0; gz < nx; gz++) {
                for (int gx = 0; gx < nx; gx++) {
                    int base = (gz * nx + gx) * ny;
                    for (int gy = 0; gy < ny; gy++) {
                        int i = base + gy;
                        int f = flags[i];
                        if (f == 0) continue;
                        int x = (qx0 - QUART_RADIUS + gx) << 2;
                        int y = (qy0 - QUART_VERTICAL + gy) << 2;
                        int z = (qz0 - QUART_RADIUS + gz) << 2;
                        if ((f & (1 << BiomeFace.AXIS_X)) != 0) {
                            int edges = edges(flags, BiomeFace.AXIS_X,
                                    gz > 0 ? i - strideZ : -1, gz + 1 < nx ? i + strideZ : -1,
                                    gy > 0 ? i - 1 : -1, gy + 1 < ny ? i + 1 : -1);
                            faces.add(new BiomeFace(x, y, z, BiomeFace.AXIS_X, edges, 4));
                        }
                        if ((f & (1 << BiomeFace.AXIS_Z)) != 0) {
                            int edges = edges(flags, BiomeFace.AXIS_Z,
                                    gx > 0 ? i - strideX : -1, gx + 1 < nx ? i + strideX : -1,
                                    gy > 0 ? i - 1 : -1, gy + 1 < ny ? i + 1 : -1);
                            faces.add(new BiomeFace(x, y, z, BiomeFace.AXIS_Z, edges, 4));
                        }
                        if ((f & (1 << BiomeFace.AXIS_Y)) != 0) {
                            int edges = edges(flags, BiomeFace.AXIS_Y,
                                    gx > 0 ? i - strideX : -1, gx + 1 < nx ? i + strideX : -1,
                                    gz > 0 ? i - strideZ : -1, gz + 1 < nx ? i + strideZ : -1);
                            faces.add(new BiomeFace(x, y, z, BiomeFace.AXIS_Y, edges, 4));
                        }
                    }
                }
            }
            return new Result(Mode.FULL_3D, (QUART_RADIUS << 2) - FULL_MOVE_THRESHOLD - 4, List.of(), faces);
        }

        private boolean differs(int i, int j) {
            return biome[j] != null && biome[i] != biome[j] && (air[i] || air[j]);
        }

        private static int edges(byte[] flags, int axis, int uMin, int uMax, int vMin, int vMax) {
            int bit = 1 << axis, edges = 0;
            if (uMin < 0 || (flags[uMin] & bit) == 0) edges |= BiomeFace.EDGE_U_MIN;
            if (uMax < 0 || (flags[uMax] & bit) == 0) edges |= BiomeFace.EDGE_U_MAX;
            if (vMin < 0 || (flags[vMin] & bit) == 0) edges |= BiomeFace.EDGE_V_MIN;
            if (vMax < 0 || (flags[vMax] & bit) == 0) edges |= BiomeFace.EDGE_V_MAX;
            return edges;
        }
    }

    private static int surfaceFeet(ClientLevel level, int x, int z, BlockPos.MutableBlockPos cursor) {
        int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
        int minY = level.getMinY();
        if (top <= minY) return NO_FLOOR;
        int bottom = Math.max(minY, top - LEAF_DEPTH);
        for (int y = top - 1; y >= bottom; y--) {
            BlockState state = level.getBlockState(cursor.set(x, y, z));
            if (isPassable(state)) continue;
            if (state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS)
                    || state.is(BlockTags.BAMBOO_BLOCKS) || state.is(BlockTags.CLIMBABLE)) continue;
            return y + 1;
        }
        return top;
    }

    private static int caveFloors(ClientLevel level, int x, int z, int refY,
                                  BlockPos.MutableBlockPos cursor, int[] out) {
        int low = Math.max(level.getMinY() + 1, refY - CAVE_DOWN);
        int high = Math.min(level.getMaxY(), refY + CAVE_UP);
        int count = 0;
        boolean belowPassable = isPassable(level.getBlockState(cursor.set(x, low - 1, z)));
        for (int y = low; y <= high; y++) {
            boolean passable = isPassable(level.getBlockState(cursor.set(x, y, z)));
            if (passable && !belowPassable) out[count++] = y;
            belowPassable = passable;
        }
        return count;
    }

    private static boolean isPassable(BlockState state) {
        return state.isAir() || (state.canBeReplaced() && state.getFluidState().isEmpty());
    }
}
