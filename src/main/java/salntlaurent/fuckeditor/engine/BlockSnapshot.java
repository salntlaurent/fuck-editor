package salntlaurent.fuckeditor.engine;

import cn.nukkit.level.Level;
import cn.nukkit.level.format.generic.BaseFullChunk;
import salntlaurent.fuckeditor.world.TileData;
import java.util.Map;
import java.util.HashMap;

abstract class BlockSnapshot {
    private final BlockReader reader = new BlockReader();
    final Map<Integer, TileData> tiles = new HashMap<>();
    int skipped;

    TileData expectedTile(int x, int y, int z) { return null; }
    TileData targetTile(int x, int y, int z) { return null; }

    abstract boolean ready();
    abstract EditJob.Status capture(Level level, int limit, long deadline);
    abstract long expected(int x, int y, int z);
    abstract long target(int x, int y, int z);

    final long read(Level level, int x, int y, int z) {
        return read(level, x, y, z, null, 0);
    }

    final long read(Level level, int x, int y, int z, Map<Integer, TileData> data, int index) {
        BaseFullChunk chunk = level.getChunkIfLoaded(x >> 4, z >> 4);
        if (chunk == null) return -1;
        long state = reader.state(chunk, x & 15, y, z & 15, data != null);
        if (data != null && state >= 0) {
            var tile = TileData.capture(chunk.getTile(x & 15, y, z & 15));
            if (tile != null) data.put(index, tile);
        }
        return state;
    }
}
