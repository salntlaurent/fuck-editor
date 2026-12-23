package salntlaurent.fuckeditor.engine;

import cn.nukkit.block.Block;
import cn.nukkit.level.Level;
import cn.nukkit.level.format.generic.BaseFullChunk;
import salntlaurent.fuckeditor.history.ChangeSet;
import salntlaurent.fuckeditor.history.History;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

final class EditJob {
    final UUID owner;
    final int world;
    final History.Action action;
    private final ChangeSet source;
    private final ChangeSet applied;
    final CompletableFuture<Plan> future;
    final ChunkUpdates updates;
    int changed;
    int skipped;
    private int checked;
    private int index;
    private int word;

    EditJob(UUID owner, int world, int target, CompletableFuture<Plan> future) {
        this(owner, world, History.Action.EDIT, null, target, future);
    }

    EditJob(UUID owner, int world, History.Action action, ChangeSet source) {
        this(owner, world, action, source, source.target(), CompletableFuture.completedFuture(source.plan()));
    }

    private EditJob(UUID owner, int world, History.Action action, ChangeSet source, int target, CompletableFuture<Plan> future) {
        this.owner = owner;
        this.world = world;
        this.action = action;
        this.source = source;
        this.applied = new ChangeSet(target);
        this.future = future;
        this.updates = new ChunkUpdates(owner);
    }

    enum Status { MORE, DONE, UNLOADED }

    boolean save(History history) {
        return history.finish(owner, world, action, source, applied);
    }

    private void write(Level level, BaseFullChunk chunk, Plan.Section section, int local) {
        int x = local & 15;
        int z = (local >> 4) & 15;
        int y = (section.y() << 4) + (local >> 8);
        if (chunk.getTile(x, y, z) != null || chunk.getFullBlock(x, y, z, 1) != 0) {
            skipped++;
            return;
        }
        int current = chunk.getFullBlock(x, y, z);
        int original = source == null ? current : source.previous();
        int target = applied.target();
        if (source != null && current != (action == History.Action.UNDO ? target : original)) {
            skipped++;
            return;
        }
        int next = action == History.Action.UNDO ? original : target;
        if (current == next) return;
        Block block = Block.fromFullId(next);
        if (block == null || block.getFullId() != next) {
            skipped++;
            return;
        }
        if (level.setBlock((section.x() << 4) + x, y, (section.z() << 4) + z, block, false, true)) {
            applied.record(section, local, original);
            changed++;
            updates.changed(section.x(), section.z());
        }
    }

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
                    write(level, chunk, s, local);
                    if (source != null) source.advance();
                    bits &= bits - 1;
                    s.mask()[word] = bits;
                    if (--limit == 0 || System.nanoTime() >= deadline) return Status.MORE;
                }
                word++;
            }
            index++;
            if (source != null) source.finishSection();
            word = 0;
            if (index == sections.size() || sections.get(index).x() != s.x() || sections.get(index).z() != s.z()) {
                updates.flush(level);
            }
        }
        return Status.DONE;
    }
}
