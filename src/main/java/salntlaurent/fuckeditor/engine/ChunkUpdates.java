package salntlaurent.fuckeditor.engine;

import cn.nukkit.Player;
import cn.nukkit.level.Level;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

final class ChunkUpdates {
    private static final int TIMEOUT_TICKS = 200;
    private final Set<Long> pending = new HashSet<>();
    private final UUID owner;
    private int changes;
    private int x;
    private int z;
    private long lastWorldTick;
    private int started;
    private boolean waiting;

    ChunkUpdates(UUID owner) {
        this.owner = owner;
    }

    void requireResend() {
        changes = Level.MAX_BLOCK_CACHE + 1;
    }

    void changed(int chunkX, int chunkZ) {
        x = chunkX;
        z = chunkZ;
        changes++;
    }

    void flush(Level level) {
        int count = changes;
        changes = 0;
        if (count <= Level.MAX_BLOCK_CACHE || level == null) return;
        var chunk = level.getChunkIfLoaded(x, z);
        if (chunk == null) return;
        long key = Level.chunkHash(x, z);
        for (Player viewer : level.getChunkPlayers(x, z).values()) {
            if (!viewer.isOnline() || viewer.getLevel() != level) continue;
            viewer.onChunkChanged(chunk);
            if (owner.equals(viewer.getUniqueId())) pending.add(key);
        }
    }

    void finish(Level level, int tick) {
        waiting = true;
        started = tick;
        lastWorldTick = level.getCurrentTick();
    }

    boolean waiting() {
        return waiting;
    }

    boolean sent(Player player) {
        if (player.getLevel().getCurrentTick() == lastWorldTick) return false;
        int cx = (int) player.x >> 4;
        int cz = (int) player.z >> 4;
        int radius = player.getViewDistance();
        pending.removeIf(key -> Boolean.TRUE.equals(player.usedChunks.get(key))
                || outsideView(Level.getHashX(key) - cx, Level.getHashZ(key) - cz, radius));
        return pending.isEmpty();
    }

    private boolean outsideView(int dx, int dz, int radius) {
        long x = dx < 0 ? -dx - 1 : dx;
        long z = dz < 0 ? -dz - 1 : dz;
        return x * x + z * z > (long) radius * radius;
    }

    boolean timedOut(int tick) {
        return tick - started >= TIMEOUT_TICKS;
    }
}
