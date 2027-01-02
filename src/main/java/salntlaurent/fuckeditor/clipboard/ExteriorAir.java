package salntlaurent.fuckeditor.clipboard;

import it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue;
import salntlaurent.fuckeditor.selection.Bounds;
import java.util.BitSet;

final class ExteriorAir {
    private final long[] blocks;
    private final int width;
    private final int layer;
    private final BitSet outside;
    private final IntArrayFIFOQueue queue = new IntArrayFIFOQueue();

    ExteriorAir(Bounds area, long[] blocks) {
        this.blocks = blocks;
        width = (int) area.width();
        layer = Math.toIntExact(area.width() * area.depth());
        outside = new BitSet(blocks.length);
    }

    BitSet find() {
        for (int i = 0; i < layer; i++) {
            fill(i);
            fill(blocks.length - layer + i);
        }
        for (int y = layer; y < blocks.length - layer; y += layer) {
            for (int x = 0; x < width; x++) {
                fill(y + x);
                fill(y + layer - width + x);
            }
            for (int row = y + width; row < y + layer - width; row += width) {
                fill(row);
                fill(row + width - 1);
            }
        }
        return outside;
    }

    private void visit(int i) {
        if (blocks[i] != 0 || outside.get(i)) return;
        outside.set(i);
        queue.enqueue(i);
    }

    private void fill(int start) {
        visit(start);
        while (!queue.isEmpty()) {
            int i = queue.dequeueInt();
            int x = i % width;
            int offset = i % layer;
            if (x > 0) visit(i - 1);
            if (x < width - 1) visit(i + 1);
            if (offset >= width) visit(i - width);
            if (offset < layer - width) visit(i + width);
            if (i >= layer) visit(i - layer);
            if (i < blocks.length - layer) visit(i + layer);
        }
    }
}
