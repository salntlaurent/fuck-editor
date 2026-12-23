package salntlaurent.fuckeditor.engine;

import cn.nukkit.level.Level;
import salntlaurent.fuckeditor.brush.Terrain;
import salntlaurent.fuckeditor.selection.Bounds;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

final class TerrainSnapshot extends BlockSnapshot {
    private final Terrain terrain;
    private final Bounds area;
    private final Executor worker;
    private final long[] original;
    private CompletableFuture<long[]> calculation;
    private long[] result;
    private int cursor;

    TerrainSnapshot(Terrain terrain, Executor worker) {
        this.terrain = terrain;
        this.worker = worker;
        area = terrain.area();
        original = new long[Math.toIntExact(area.width() * area.height() * area.depth())];
    }

    @Override
    boolean ready() {
        return result != null;
    }

    @Override
    EditJob.Status capture(Level level, int limit, long deadline) {
        if (calculation != null) {
            if (!calculation.isDone()) return EditJob.Status.WAITING;
            result = calculation.join();
            return EditJob.Status.MORE;
        }
        int width = (int) area.width();
        int depth = (int) area.depth();
        while (cursor < original.length && limit-- > 0 && System.nanoTime() < deadline) {
            long full = read(level, area.minX() + cursor % width, area.minY() + cursor / width / depth,
                    area.minZ() + cursor / width % depth);
            if (full == -1) return EditJob.Status.UNLOADED;
            original[cursor++] = full;
        }
        if (cursor == original.length) calculation = CompletableFuture.supplyAsync(() -> terrain.transform(original), worker);
        return EditJob.Status.MORE;
    }

    @Override
    long expected(int x, int y, int z) {
        return original[area.index(x, y, z)];
    }

    @Override
    long target(int x, int y, int z) {
        return result[area.index(x, y, z)];
    }
}
