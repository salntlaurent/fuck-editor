package salntlaurent.fuckeditor.engine;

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
    private final ChunkCursor positions;

    MoveSnapshot(Move move) {
        this.move = move;
        Bounds from = move.from();
        positions = new ChunkCursor(from);
        stepX = Math.abs(move.to().minX() - from.minX());
        stepY = Math.abs(move.to().minY() - from.minY());
        stepZ = Math.abs(move.to().minZ() - from.minZ());
        original = new long[Math.toIntExact(from.width() * from.height() * from.depth())];
        destination = new long[original.length];
    }

    boolean ready() {
        return positions.done();
    }

    EditJob.Status capture(EditChunks chunks, int limit, long deadline) {
        Bounds from = move.from();
        Bounds to = move.to();
        int width = (int) from.width();
        int depth = (int) from.depth();
        while (!ready() && limit-- > 0 && System.nanoTime() < deadline) {
            int cursor = positions.index();
            int x = cursor % width;
            int z = cursor / width % depth;
            int y = cursor / width / depth;
            long a = read(chunks, from.minX() + x, from.minY() + y, from.minZ() + z, tiles, cursor);
            if (a == -1) return chunks.pending();
            long b = read(chunks, to.minX() + x, to.minY() + y, to.minZ() + z, destinationTiles, cursor);
            if (b == -1) return chunks.pending();
            if (a == BlockLayers.SKIP || b == BlockLayers.SKIP) {
                blocked.set(chain(to.minX() + x, to.minY() + y, to.minZ() + z));
            }
            original[cursor] = a;
            destination[cursor] = b;
            positions.advance();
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
