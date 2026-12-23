package salntlaurent.fuckeditor.engine;

import cn.nukkit.level.Level;
import cn.nukkit.level.format.generic.BaseFullChunk;

abstract class BlockSnapshot {
    private final BlockReader reader = new BlockReader();
    int skipped;

    abstract boolean ready();
    abstract EditJob.Status capture(Level level, int limit, long deadline);
    abstract long expected(int x, int y, int z);
    abstract long target(int x, int y, int z);

    final long read(Level level, int x, int y, int z) {
        BaseFullChunk chunk = level.getChunkIfLoaded(x >> 4, z >> 4);
        if (chunk == null) return -1;
        return reader.state(chunk, x & 15, y, z & 15);
    }
}
