package salntlaurent.fuckeditor.engine;

import cn.nukkit.block.Block;
import cn.nukkit.level.Level;
import cn.nukkit.level.format.generic.BaseFullChunk;
import salntlaurent.fuckeditor.clipboard.Transfer;
import salntlaurent.fuckeditor.history.ChangeSet;
import salntlaurent.fuckeditor.history.History;
import salntlaurent.fuckeditor.selection.Move;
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
    final Transfer.Kind kind;
    int changed;
    int skipped;
    private int checked;
    private int index;
    private int word;
    private boolean complete;

    EditJob(UUID owner, int world, int target, CompletableFuture<Plan> future) {
        this(owner, world, History.Action.EDIT, null, new ChangeSet(target, null), future, null);
    }

    EditJob(UUID owner, int world, Move move, CompletableFuture<Plan> future) {
        this(owner, world, History.Action.EDIT, null, new ChangeSet(0, move), future, null);
    }

    EditJob(UUID owner, int world, CompletableFuture<Plan> future) {
        this(owner, world, History.Action.EDIT, null, new ChangeSet(0, null, true), future, null);
    }

    EditJob(UUID owner, int world, Transfer.Kind kind, CompletableFuture<Plan> future) {
        this(owner, world, History.Action.EDIT, null, new ChangeSet(0, null, true), future, kind);
    }

    EditJob(UUID owner, int world, History.Action action, ChangeSet source) {
        this(owner, world, action, source, source.replay(), CompletableFuture.completedFuture(source.plan()), null);
        if (source.selectionMove() == null) applied.keepSelection();
    }

    private EditJob(UUID owner, int world, History.Action action, ChangeSet source, ChangeSet applied,
                    CompletableFuture<Plan> future, Transfer.Kind kind) {
        this.kind = kind;
        this.owner = owner;
        this.world = world;
        this.action = action;
        this.source = source;
        this.applied = applied;
        this.future = future;
        this.updates = new ChunkUpdates(owner);
    }

    enum Status { MORE, WAITING, DONE, UNLOADED, PROTECTED, CONFLICT, ROTATION }

    Move selectionMove() {
        Move move = applied.selectionMove();
        return move != null && action == History.Action.UNDO ? move.reverse() : move;
    }

    boolean save(History history) {
        if (skipped > 0 || !complete) {
            applied.keepSelection();
            if (source != null && changed > 0) source.keepSelection();
        }
        return history.finish(owner, world, action, source, applied);
    }

    private boolean write(Level level, BaseFullChunk chunk, Plan.Section section, int local, BlockSnapshot snapshot) {
        int x = local & 15;
        int z = (local >> 4) & 15;
        int y = (section.y() << 4) + (local >> 8);
        if (chunk.getTile(x, y, z) != null || chunk.getFullBlock(x, y, z, 1) != 0) {
            skipped++;
            return snapshot == null;
        }
        int wx = (section.x() << 4) + x;
        int wz = (section.z() << 4) + z;
        int current = chunk.getFullBlock(x, y, z);
        if (snapshot != null && snapshot.expected(wx, y, wz) != current) return false;
        int original = source == null ? current : source.previous();
        int target;
        if (snapshot != null) target = snapshot.target(wx, y, wz);
        else if (source != null) target = source.target();
        else target = applied.target();
        if (source != null && current != (action == History.Action.UNDO ? target : original)) {
            skipped++;
            return true;
        }
        int next = action == History.Action.UNDO ? original : target;
        if (current == next) return true;
        Block block = Block.fromFullId(next);
        if (block == null || block.getFullId() != next) {
            skipped++;
            return snapshot == null;
        }
        boolean moving = applied.variable();
        if (level.setBlock(wx, y, wz, block, false, !moving)) {
            applied.record(section, local, original, target);
            changed++;
            updates.changed(section.x(), section.z());
            if (moving) level.addLightUpdate(wx, y, wz);
        } else if (snapshot != null) {
            return false;
        }
        return true;
    }

    Status apply(Level level, int limit, long deadline) {
        Plan plan = future.join();
        var sections = plan.sections();
        while (checked < sections.size()) {
            var s = sections.get(checked++);
            if (level.getChunkIfLoaded(s.x(), s.z()) == null) return Status.UNLOADED;
            if (System.nanoTime() >= deadline) return Status.MORE;
        }
        var snapshot = plan.snapshot();
        if (snapshot != null && !snapshot.ready()) return snapshot.capture(level, limit, deadline);
        while (index < sections.size()) {
            var s = sections.get(index);
            var chunk = level.getChunkIfLoaded(s.x(), s.z());
            if (chunk == null) return Status.UNLOADED;
            while (word < 64) {
                long bits = s.mask()[word];
                while (bits != 0) {
                    int local = (word << 6) + Long.numberOfTrailingZeros(bits);
                    if (!write(level, chunk, s, local, snapshot)) return Status.CONFLICT;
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
        complete = true;
        return Status.DONE;
    }
}
