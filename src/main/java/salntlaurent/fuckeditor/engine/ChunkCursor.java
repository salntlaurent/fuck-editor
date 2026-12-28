package salntlaurent.fuckeditor.engine;

import salntlaurent.fuckeditor.selection.Bounds;

final class ChunkCursor {
    private final Bounds area;
    private int left;
    private int front;
    private int x;
    private int y;
    private int z;

    ChunkCursor(Bounds area) {
        this.area = area;
        x = left = area.minX();
        z = front = area.minZ();
        y = area.minY();
    }

    boolean done() {
        return left > area.maxX();
    }

    int index() {
        return area.index(x, y, z);
    }

    void advance() {
        if (++x <= area.maxX() && (x & 15) != 0) return;
        x = left;
        if (++z <= area.maxZ() && (z & 15) != 0) return;
        z = front;
        if (++y <= area.maxY()) return;
        y = area.minY();
        z = front = (front | 15) + 1;
        if (front <= area.maxZ()) return;
        z = front = area.minZ();
        x = left = (left | 15) + 1;
    }
}
