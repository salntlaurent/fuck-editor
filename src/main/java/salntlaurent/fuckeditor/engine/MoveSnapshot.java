package salntlaurent.fuckeditor.engine;

import cn.nukkit.level.Level;
import salntlaurent.fuckeditor.selection.Bounds;
import salntlaurent.fuckeditor.selection.Move;
import salntlaurent.fuckeditor.world.BlockLayers;
import salntlaurent.fuckeditor.world.TileData;
import java.util.HashMap;
import java.util.Map;
import java.util.BitSet;

final class MoveSnapshot extends BlockSnapshot {
    private final Move move;
    private final Map<Integer, TileData> destinationTiles = new HashMap<>();
    private final long[] original;
    private final long[] destination;
    private final BitSet blocked = new BitSet();
    private final int stepX;
    private final int stepY;
    private final int stepZ;
    private int cursor;

    MoveSnapshot(Move move) {
        this.move = move;
        Bounds from = move.from();
        stepX = Math.abs(move.to().minX() - from.minX());
        stepY = Math.abs(move.to().minY() - from.minY());
        stepZ = Math.abs(move.to().minZ() - from.minZ());
        original = new long[Math.toIntExact(from.width() * from.height() * from.depth())];
        destination = new long[original.length];
    }

    boolean ready() {
        return cursor == original.length;
    }

    EditJob.Status capture(Level level, int limit, long deadline) {
        Bounds from = move.from();
        Bounds to = move.to();
        int width = (int) from.width();
        int depth = (int) from.depth();
        while (!ready() && limit-- > 0 && System.nanoTime() < deadline) {
            int x = cursor % width;
            int z = cursor / width % depth;
            int y = cursor / width / depth;
            long a = read(level, from.minX() + x, from.minY() + y, from.minZ() + z, tiles, cursor);
            long b = read(level, to.minX() + x, to.minY() + y, to.minZ() + z, destinationTiles, cursor);
            if (a == -1 || b == -1) return EditJob.Status.UNLOADED;
            if (a == BlockLayers.SKIP || b == BlockLayers.SKIP) {
                blocked.set(chain(to.minX() + x, to.minY() + y, to.minZ() + z));
            }
            original[cursor] = a;
            destination[cursor++] = b;
        }
        return EditJob.Status.MORE;
    }

    private int chain(int x, int y, int z) {
        Bounds from = move.from();
        if (stepX > 0) x = from.minX() + Math.floorMod(x - from.minX(), stepX);
        if (stepY > 0) y = from.minY() + Math.floorMod(y - from.minY(), stepY);
        if (stepZ > 0) z = from.minZ() + Math.floorMod(z - from.minZ(), stepZ);
        return from.index(x, y, z);
    }

    TileData expectedTile(int x, int y, int z) {
        if (tiles.isEmpty() && destinationTiles.isEmpty()) return null;
        return move.to().contains(x, y, z) ? destinationTiles.get(move.to().index(x, y, z)) : tiles.get(move.from().index(x, y, z));
    }

    TileData targetTile(int x, int y, int z) {
        return !tiles.isEmpty() && move.to().contains(x, y, z) ? tiles.get(move.to().index(x, y, z)) : null;
    }

    long expected(int x, int y, int z) {
        if (!blocked.isEmpty() && blocked.get(chain(x, y, z))) return BlockLayers.SKIP;
        return move.to().contains(x, y, z) ? destination[move.to().index(x, y, z)] : original[move.from().index(x, y, z)];
    }

    long target(int x, int y, int z) {
        return move.to().contains(x, y, z) ? original[move.to().index(x, y, z)] : 0;
    }
}
