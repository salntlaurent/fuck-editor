package salntlaurent.fuckeditor.clipboard;

import salntlaurent.fuckeditor.selection.Bounds;
import salntlaurent.fuckeditor.world.BlockLayers;
import salntlaurent.fuckeditor.world.TileData;
import java.util.BitSet;
import java.util.Map;

public final class Clipboard {
    private final Bounds source;
    private final Point anchor;
    private final long[] blocks;
    private final AirMode airMode;
    private final BitSet exterior;

    private final Map<Integer, TileData> tiles;

    public Clipboard(Bounds source, Point anchor, long[] blocks) {
        this(source, anchor, blocks, Map.of());
    }

    public Clipboard(Bounds source, Point anchor, long[] blocks, Map<Integer, TileData> tiles) {
        this(source, anchor, blocks, tiles, AirMode.KEEP);
    }

    private Clipboard(Bounds source, Point anchor, long[] blocks, Map<Integer, TileData> tiles, AirMode mode) {
        airMode = mode;
        exterior = mode == AirMode.SMART ? new ExteriorAir(source, blocks).find() : null;
        this.tiles = Map.copyOf(tiles);
        this.source = source;
        this.anchor = anchor;
        this.blocks = blocks;
    }

    public Clipboard withAirMode(AirMode mode) {
        return airMode == mode ? this : new Clipboard(source, anchor, blocks, tiles, mode);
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
        int i = index(x, y, z, turns);
        if (blocks[i] == 0 && (airMode == AirMode.IGNORE || exterior != null && exterior.get(i))) return BlockLayers.SKIP;
        return blocks[i];
    }

    public Map<Integer, TileData> tiles() {
        return tiles;
    }

    public TileData tile(int x, int y, int z, int turns) {
        return tiles.isEmpty() ? null : tiles.get(index(x, y, z, turns));
    }

    private int index(int x, int y, int z, int turns) {
        int w = (int) source.width();
        int d = (int) source.depth();
        int index = switch (turns) {
            case 0 -> z * w + x;
            case 1 -> (d - 1 - x) * w + z;
            case 2 -> (d - 1 - z) * w + w - 1 - x;
            case 3 -> x * w + w - 1 - z;
            default -> throw new IllegalArgumentException();
        };
        return y * w * d + index;
    }
}
