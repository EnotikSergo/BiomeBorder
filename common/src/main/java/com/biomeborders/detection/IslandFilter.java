package com.biomeborders.detection;

import net.minecraft.resources.ResourceKey;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;

final class IslandFilter {

    private IslandFilter() {}

    static void apply(ResourceKey<?>[] cells, int nx, int ny, int nz, int maxSize) {
        int n = cells.length;
        int[] mark = new int[n];
        Arrays.fill(mark, -1);
        int[] queue = new int[n];
        int[] nb = new int[6];
        Map<ResourceKey<?>, Integer> votes = new IdentityHashMap<>();
        int component = 0;
        for (int start = 0; start < n; start++) {
            ResourceKey<?> key = cells[start];
            if (key == null || mark[start] >= 0) continue;
            int head = 0, tail = 0;
            queue[tail++] = start;
            mark[start] = component;
            boolean open = false;
            votes.clear();
            while (head < tail) {
                int i = queue[head++];
                int count = neighbours(i, nx, ny, nz, nb);
                if (count < (ny == 1 ? 4 : 6)) open = true;
                for (int k = 0; k < count; k++) {
                    int j = nb[k];
                    ResourceKey<?> other = cells[j];
                    if (other == null) {
                        open = true;
                    } else if (other == key) {
                        if (mark[j] < 0) {
                            mark[j] = component;
                            queue[tail++] = j;
                        }
                    } else {
                        votes.merge(other, 1, Integer::sum);
                    }
                }
            }
            if (!open && tail <= maxSize && !votes.isEmpty()) {
                ResourceKey<?> best = null;
                int bestVotes = 0;
                for (Map.Entry<ResourceKey<?>, Integer> e : votes.entrySet()) {
                    if (e.getValue() > bestVotes) {
                        bestVotes = e.getValue();
                        best = e.getKey();
                    }
                }
                for (int q = 0; q < tail; q++) cells[queue[q]] = best;
            }
            component++;
        }
    }

    private static int neighbours(int i, int nx, int ny, int nz, int[] out) {
        int y = i % ny, t = i / ny, x = t % nx, z = t / nx;
        int c = 0;
        if (x > 0) out[c++] = i - ny;
        if (x + 1 < nx) out[c++] = i + ny;
        if (z > 0) out[c++] = i - nx * ny;
        if (z + 1 < nz) out[c++] = i + nx * ny;
        if (ny > 1) {
            if (y > 0) out[c++] = i - 1;
            if (y + 1 < ny) out[c++] = i + 1;
        }
        return c;
    }
}
