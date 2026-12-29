package salntlaurent.fuckeditor.engine;

import cn.nukkit.block.Block;
import cn.nukkit.level.Level;
import cn.nukkit.level.format.generic.BaseFullChunk;
import salntlaurent.fuckeditor.clipboard.Transfer;
import salntlaurent.fuckeditor.history.ChangeSet;
import salntlaurent.fuckeditor.history.History;
import salntlaurent.fuckeditor.selection.Move;
import salntlaurent.fuckeditor.world.BlockLayers;
import salntlaurent.fuckeditor.world.TileData;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

final class EditJob {
    final UUID owner;
    final int world;
    final History.Action action;
    private final BlockReader reader = new BlockReader();
    private final ChangeSet source;
    private final ChangeSet applied;
    final CompletableFuture<Plan> future;
    final ChunkUpdates updates;
    final Transfer.Kind kind;
    int changed;
    int skipped;
    private EditChunks chunks;
    private int index;
    private int word;
    private boolean complete;
    private boolean ignoreAir;
    private java.util.function.IntPredicate destroy;

    EditJob(UUID owner, int world, CompletableFuture<Plan> future, java.util.function.IntPredicate filter) {
        this(owner, world, future);
        destroy = filter;
    }

    EditJob(UUID owner, int world, int target, CompletableFuture<Plan> future, boolean ignoreAir) {
        this(owner, world, History.Action.EDIT, null, new ChangeSet(target, null), future, null);
        this.ignoreAir = ignoreAir;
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

    enum Status { MORE, WAITING, LOADING, DONE, EMPTY, UNLOADED, CONFLICT }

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
        int wx = (section.x() << 4) + x;
        int wz = (section.z() << 4) + z;
        long expected = snapshot == null ? 0 : snapshot.expected(wx, y, wz);
        if (kind == Transfer.Kind.CUT && expected == BlockLayers.SKIP) return true;
        if (destroy != null && !destroy.test(chunk.getFullBlock(x, y, z))) return true;
        long current = reader.state(chunk, x, y, z, destroy != null || source != null || snapshot instanceof ClipboardSnapshot || snapshot instanceof MoveSnapshot);
        if (ignoreAir && current == 0) return true;
        if (expected == BlockLayers.SKIP || current == BlockLayers.SKIP) {
            skipped++;
            return expected == BlockLayers.SKIP || snapshot == null || kind == Transfer.Kind.PASTE;
        }
        var tile = chunk.getTile(x, y, z);
        TileData currentData = TileData.capture(tile);
        if (snapshot != null && (expected != current || !Objects.equals(currentData, snapshot.expectedTile(wx, y, wz)))) {
            if (kind != Transfer.Kind.PASTE) return false;
            skipped++;
            return true;
        }
        long original = source == null ? current : source.previous();
        long target;
        if (destroy != null) target = BlockLayers.extra(current);
        else if (snapshot != null) target = snapshot.target(wx, y, wz);
        else if (source != null) target = source.target();
        else target = applied.target();
        if (target == BlockLayers.SKIP) {
            skipped++;
            return true;
        }
        TileData before = source == null ? currentData : source.previousTile();
        TileData after = source != null ? source.targetTile() : snapshot == null ? null : snapshot.targetTile(wx, y, wz);
        boolean undo = action == History.Action.UNDO;
        if (source != null && (current != (undo ? target : original) || !Objects.equals(currentData, undo ? after : before))) {
            skipped++;
            return true;
        }
        long next = undo ? original : target;
        TileData nextData = undo ? before : after;
        if (current == next && Objects.equals(currentData, nextData)) return true;
        boolean create = reader.holder(BlockLayers.base(next));
        if (tile != null) tile.close();
        boolean deferred = applied.variable() || BlockLayers.extra(current) != 0 || BlockLayers.extra(next) != 0;
        if (!replace(level, chunk, wx, y, wz, current, next, deferred)) {
            if (tile != null) TileData.place(chunk, wx, y, wz, current, currentData);
            skipped++;
            return snapshot == null;
        }
        if (create && !TileData.place(chunk, wx, y, wz, next, nextData)) {
            var failed = chunk.getTile(x, y, z);
            if (failed != null) failed.close();
            replace(level, chunk, wx, y, wz, next, current, true);
            if (tile != null) TileData.place(chunk, wx, y, wz, current, currentData);
            return false;
        }
        if (tile != null || create || nextData != null) {
            updates.requireResend();
            var installed = TileData.capture(chunk.getTile(x, y, z));
            if (undo) before = installed;
            else after = installed;
        }
        applied.record(section, local, original, target, before, after);
        changed++;
        updates.changed(section.x(), section.z());
        if (deferred) level.addLightUpdate(wx, y, wz);
        return true;
    }

    private boolean replace(Level level, BaseFullChunk chunk, int x, int y, int z, long current, long next, boolean deferred) {
        int base = BlockLayers.base(next);
        int extra = BlockLayers.extra(next);
        boolean changeBase = base != BlockLayers.base(current);
        boolean changeExtra = extra != BlockLayers.extra(current);
        if (changeExtra && !setLayer(level, chunk, x, y, z, 1, BlockLayers.extra(current), extra, false)) return false;
        if (changeBase && !setLayer(level, chunk, x, y, z, 0, BlockLayers.base(current), base, !deferred)) {
            if (changeExtra) setLayer(level, chunk, x, y, z, 1, extra, BlockLayers.extra(current), false);
            return false;
        }
        return true;
    }

    private boolean setLayer(Level level, BaseFullChunk chunk, int x, int y, int z, int layer, int previous, int full, boolean update) {
        Block block = Block.fromFullId(full);
        if (BlockLayers.exact(block, full) && BlockLayers.exact(Block.fromFullId(previous), previous)) {
            return level.setBlock(x, y, z, layer, block, false, update);
        }
        if (!chunk.setFullBlockId(x & 15, y, z & 15, layer, full)) return false;
        updates.requireResend();
        if (update) level.addLightUpdate(x, y, z);
        return true;
    }

    void releaseChunks() {
        if (chunks != null) chunks.close();
    }

    Status apply(Level level, int limit, long deadline) {
        Plan plan = future.join();
        var sections = plan.sections();
        if (chunks == null) chunks = new EditChunks(level);
        if (!chunks.resume()) return chunks.pending();
        var snapshot = plan.snapshot();
        if (snapshot != null && !snapshot.ready()) {
            Status result = snapshot.capture(chunks, limit, deadline);
            if (result == Status.DONE || kind == Transfer.Kind.CUT) skipped = snapshot.skipped;
            return result;
        }
        while (index < sections.size()) {
            var s = sections.get(index);
            var chunk = chunks.get(s.x(), s.z());
            if (chunk == null) return chunks.pending();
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
