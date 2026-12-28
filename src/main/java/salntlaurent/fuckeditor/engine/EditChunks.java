package salntlaurent.fuckeditor.engine;

import cn.nukkit.level.Level;
import cn.nukkit.level.format.generic.BaseFullChunk;

final class EditChunks {
    private static final int MAX_ATTEMPTS = 600;
    private final Level level;
    private int x;
    private int z;
    private int attempts;

    EditChunks(Level level) {
        this.level = level;
    }

    BaseFullChunk get(int cx, int cz) {
        var chunk = level.getChunkIfLoaded(cx, cz);
        if (chunk != null && chunk.isPopulated()) {
            if (cx == x && cz == z) attempts = 0;
            return chunk;
        }
        if (cx != x || cz != z) {
            x = cx;
            z = cz;
            attempts = 0;
        }
        level.populateChunk(cx, cz, false);
        attempts++;
        return null;
    }

    EditJob.Status pending() {
        return attempts >= MAX_ATTEMPTS ? EditJob.Status.UNLOADED : EditJob.Status.LOADING;
    }
}
