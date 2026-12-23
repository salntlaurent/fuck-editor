package salntlaurent.fuckeditor.brush;

import salntlaurent.fuckeditor.selection.Bounds;
import salntlaurent.fuckeditor.world.BlockLayers;

public record Terrain(Bounds area, int strength) {
    public static final int MAX_STRENGTH = 10;

    public long[] transform(long[] blocks) {
        int width = (int) area.width();
        int depth = (int) area.depth();
        int layer = width * depth;
        if (strength == 0) return gravity(blocks, layer);

        long[] result = blocks.clone();
        int[] tops = new int[layer];
        long[] surfaces = new long[layer];
        boolean[] protectedColumns = new boolean[layer];
        double[] heights = new double[layer];
        for (int i = 0; i < blocks.length; i++) {
            if (blocks[i] == BlockLayers.SKIP) protectedColumns[i % layer] = true;
            if (blocks[i] <= 0 || liquid(blocks[i])) continue;
            tops[i % layer] = i / layer + 1;
            surfaces[i % layer] = blocks[i];
        }
        for (int i = 0; i < layer; i++) heights[i] = tops[i];
        for (int pass = 0; pass < strength; pass++) {
            double[] next = new double[layer];
            long[] materials = surfaces.clone();
            for (int i = 0; i < layer; i++) {
                int x = i % width;
                int z = i / width;
                double sum = 0;
                int count = 0;
                for (int row = Math.max(0, z - 1); row <= Math.min(depth - 1, z + 1); row++) {
                    for (int col = Math.max(0, x - 1); col <= Math.min(width - 1, x + 1); col++) {
                        int neighbor = row * width + col;
                        if (protectedColumns[neighbor]) continue;
                        sum += heights[neighbor];
                        if (materials[i] == 0) materials[i] = surfaces[neighbor];
                        count++;
                    }
                }
                next[i] = count == 0 ? heights[i] : sum / count;
            }
            heights = next;
            surfaces = materials;
        }
        for (int i = 0; i < layer; i++) {
            int top = tops[i];
            int target = (int) Math.round(heights[i]);
            if (protectedColumns[i] || target == top) continue;
            long surface = surfaces[i];
            long fill = top < area.height() ? blocks[top * layer + i] : 0;
            if (!liquid(fill)) fill = 0;
            for (int y = target; y < top; y++) result[y * layer + i] = fill;
            for (int y = top; y < target; y++) result[y * layer + i] = surface;
            if (target > 0 && target < top) result[(target - 1) * layer + i] = surface;
        }
        return result;
    }

    private static boolean liquid(long state) {
        return BlockLayers.liquid(BlockLayers.base(state));
    }

    private static long[] gravity(long[] blocks, int layer) {
        long[] result = new long[blocks.length];
        for (int i = 0; i < layer; i++) {
            int start = i;
            while (start < blocks.length) {
                int bottom = start;
                int end = start;
                while (end < blocks.length && blocks[end] != BlockLayers.SKIP) {
                    if (blocks[end] != 0 && !liquid(blocks[end])) {
                        result[bottom] = blocks[end];
                        bottom += layer;
                    }
                    end += layer;
                }
                for (int j = start; j < end; j += layer) {
                    if (!liquid(blocks[j])) continue;
                    result[bottom] = blocks[j];
                    bottom += layer;
                }
                if (end < blocks.length) result[end] = BlockLayers.SKIP;
                start = end + layer;
            }
        }
        return result;
    }
}
