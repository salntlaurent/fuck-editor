package salntlaurent.fuckeditor.clipboard;

import salntlaurent.fuckeditor.selection.Bounds;

public final class Clipboard {
    private final Bounds source;
    private final Point anchor;
    private final long[] blocks;

    public Clipboard(Bounds source, Point anchor, long[] blocks) {
        this.source = source;
        this.anchor = anchor;
        this.blocks = blocks;
    }

    public Bounds relativeBounds() {
        return bounds(new Point(0, 0, 0), 0);
    }

    public long block(int index) {
        return blocks[index];
    }

    public Bounds bounds(Point at, int turns) {
        int x = anchor.x() - source.minX();
        int z = anchor.z() - source.minZ();
        int w = (int) source.width();
        int d = (int) source.depth();
        for (int i = 0; i < turns; i++) {
            int oldX = x;
            x = d - 1 - z;
            z = oldX;
            int oldWidth = w;
            w = d;
            d = oldWidth;
        }
        int left = at.x() - x;
        int bottom = at.y() - (anchor.y() - source.minY());
        int front = at.z() - z;
        return new Bounds(left, bottom, front, left + w - 1, bottom + (int) source.height() - 1, front + d - 1);
    }

    public long block(int x, int y, int z, int turns) {
        int w = (int) source.width();
        int d = (int) source.depth();
        int index = switch (turns) {
            case 0 -> z * w + x;
            case 1 -> (d - 1 - x) * w + z;
            case 2 -> (d - 1 - z) * w + w - 1 - x;
            case 3 -> x * w + w - 1 - z;
            default -> throw new IllegalArgumentException();
        };
        return blocks[y * w * d + index];
    }
}
