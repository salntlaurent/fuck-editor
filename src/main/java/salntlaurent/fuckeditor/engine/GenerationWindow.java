package salntlaurent.fuckeditor.engine;

import cn.nukkit.level.ChunkLoader;
import cn.nukkit.level.Level;
import cn.nukkit.level.Position;
import cn.nukkit.level.format.FullChunk;
import cn.nukkit.math.Vector3;

final class GenerationWindow implements ChunkLoader, AutoCloseable {
    private final Level level;
    private final int id = Level.generateChunkLoaderId(this);
    private int x;
    private int z;
    private int registered;

    GenerationWindow(Level level) {
        this.level = level;
    }

    void hold(int cx, int cz) {
        if (registered != 0 && x == cx && z == cz) return;
        close();
        x = cx;
        z = cz;
        while (registered < 9) {
            int column = x + registered % 3 - 1;
            int row = z + registered / 3 - 1;
            level.registerChunkLoader(this, column, row, false);
            registered++;
            level.cancelUnloadChunkRequest(column, row);
        }
    }

    @Override
    public void close() {
        while (registered > 0) {
            registered--;
            level.unregisterChunkLoader(this, x + registered % 3 - 1, z + registered / 3 - 1);
        }
    }

    @Override public int getLoaderId() { return id; }
    @Override public boolean isLoaderActive() { return registered > 0; }
    @Override public Level getLevel() { return level; }
    @Override public double getX() { return x * 16.0 + 8; }
    @Override public double getZ() { return z * 16.0 + 8; }
    @Override public Position getPosition() { return new Position(getX(), 0, getZ(), level); }
    @Override public void onChunkChanged(FullChunk chunk) {}
    @Override public void onChunkLoaded(FullChunk chunk) {}
    @Override public void onChunkUnloaded(FullChunk chunk) {}
    @Override public void onChunkPopulated(FullChunk chunk) {}
    @Override public void onBlockChanged(Vector3 block) {}
}
