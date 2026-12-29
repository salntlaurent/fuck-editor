package salntlaurent.fuckeditor.engine;

import cn.nukkit.level.Level;
import cn.nukkit.level.format.generic.BaseFullChunk;

final class EditChunks {
    private static final int MAX_ATTEMPTS = 600;
    private final Level level;
    private final GenerationWindow window;
    private int x;
    private int z;
    private int attempts;

    EditChunks(Level level) {
        this.level = level;
        window = new GenerationWindow(level);
    }

    BaseFullChunk get(int cx, int cz) {
        var chunk = level.getChunkIfLoaded(cx, cz);
        if (chunk != null && chunk.getProvider() != null && chunk.isPopulated()) return chunk;
        x = cx;
        z = cz;
        window.hold(cx, cz);
        request();
        return null;
    }

    boolean resume() {
        return attempts == 0 || request();
    }

    private boolean request() {
        attempts++;
        if (!level.populateChunk(x, z, false)) return false;
        var chunk = level.getChunkIfLoaded(x, z);
        if (chunk == null || chunk.getProvider() == null || !chunk.isPopulated()) return false;
        window.close();
        attempts = 0;
        return true;
    }

    void close() {
        window.close();
    }

    EditJob.Status pending() {
        return attempts >= MAX_ATTEMPTS ? EditJob.Status.UNLOADED : EditJob.Status.LOADING;
    }
}
