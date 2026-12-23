package salntlaurent.fuckeditor.engine;

import cn.nukkit.Player;
import cn.nukkit.block.Block;
import cn.nukkit.level.Level;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

final class EditJob {
    final UUID owner;
    final int world;
    final int target;
    final CompletableFuture<Plan> future;
    final Consumer<Player> onSuccess;
    int changed;
    int skipped;
    private int checked;
    private int index;
    private int word;

    EditJob(UUID owner, int world, int target, CompletableFuture<Plan> future, Consumer<Player> onSuccess) {
        this.owner = owner;
        this.world = world;
        this.target = target;
        this.future = future;
        this.onSuccess = onSuccess;
    }

    enum Status { MORE, DONE, UNLOADED }

    Status apply(Level level, int limit, long deadline) {
        var sections = future.join().sections();
        while (checked < sections.size()) {
            var s = sections.get(checked++);
            if (level.getChunkIfLoaded(s.x(), s.z()) == null) return Status.UNLOADED;
            if (System.nanoTime() >= deadline) return Status.MORE;
        }
        while (index < sections.size()) {
            var s = sections.get(index);
            var chunk = level.getChunkIfLoaded(s.x(), s.z());
            if (chunk == null) return Status.UNLOADED;
            while (word < 64) {
                long bits = s.mask()[word];
                while (bits != 0) {
                    int local = (word << 6) + Long.numberOfTrailingZeros(bits);
                    int x = local & 15;
                    int z = (local >> 4) & 15;
                    int y = (s.y() << 4) + (local >> 8);
                    if (chunk.getTile(x, y, z) != null || chunk.getFullBlock(x, y, z, 1) != 0) {
                        skipped++;
                    } else if (chunk.getFullBlock(x, y, z) != target
                            && level.setBlock((s.x() << 4) + x, y, (s.z() << 4) + z, Block.fromFullId(target), false, true)) {
                        changed++;
                    }
                    bits &= bits - 1;
                    s.mask()[word] = bits;
                    if (--limit == 0 || System.nanoTime() >= deadline) return Status.MORE;
                }
                word++;
            }
            index++;
            word = 0;
        }
        return Status.DONE;
    }
}
