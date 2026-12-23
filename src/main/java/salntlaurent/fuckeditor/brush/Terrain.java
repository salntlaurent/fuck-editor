package salntlaurent.fuckeditor.brush;

import salntlaurent.fuckeditor.selection.Bounds;

public record Terrain(Bounds area, int strength) {
    public static final int MAX_STRENGTH = 10;

    public int[] transform(int[] blocks) {
        int width = (int) area.width();
        int depth = (int) area.depth();
        int layer = width * depth;
        if (strength == 0) return gravity(blocks, layer);

        int[] result = blocks.clone();
        int[] tops = new int[layer];
        int[] surfaces = new int[layer];
        double[] heights = new double[layer];
        for (int i = 0; i < blocks.length; i++) {
            if (blocks[i] == 0) continue;
            tops[i % layer] = i / layer + 1;
            surfaces[i % layer] = blocks[i];
        }
        for (int i = 0; i < layer; i++) heights[i] = tops[i];
        for (int pass = 0; pass < strength; pass++) {
            double[] next = new double[layer];
            int[] materials = surfaces.clone();
            for (int i = 0; i < layer; i++) {
                int x = i % width;
                int z = i / width;
                double sum = 0;
                int count = 0;
                for (int row = Math.max(0, z - 1); row <= Math.min(depth - 1, z + 1); row++) {
                    for (int col = Math.max(0, x - 1); col <= Math.min(width - 1, x + 1); col++) {
                        int neighbor = row * width + col;
                        sum += heights[neighbor];
                        if (materials[i] == 0) materials[i] = surfaces[neighbor];
                        count++;
                    }
                }
                next[i] = sum / count;
            }
            heights = next;
            surfaces = materials;
        }
        for (int i = 0; i < layer; i++) {
            int top = tops[i];
            int target = (int) Math.round(heights[i]);
            if (target == top) continue;
            int surface = surfaces[i];
            for (int y = target; y < top; y++) result[y * layer + i] = 0;
            for (int y = top; y < target; y++) result[y * layer + i] = surface;
            if (target > 0 && target < top) result[(target - 1) * layer + i] = surface;
        }
        return result;
    }

    private static int[] gravity(int[] blocks, int layer) {
        int[] result = new int[blocks.length];
        for (int i = 0; i < layer; i++) {
            int bottom = i;
            for (int j = i; j < blocks.length; j += layer) {
                if (blocks[j] == 0) continue;
                result[bottom] = blocks[j];
                bottom += layer;
            }
        }
        return result;
    }
}
