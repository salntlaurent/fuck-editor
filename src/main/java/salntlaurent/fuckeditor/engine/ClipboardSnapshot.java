package salntlaurent.fuckeditor.engine;

import salntlaurent.fuckeditor.clipboard.BlockRotation;
import salntlaurent.fuckeditor.clipboard.Clipboard;
import salntlaurent.fuckeditor.clipboard.Transfer;
import salntlaurent.fuckeditor.selection.Bounds;
import salntlaurent.fuckeditor.world.BlockLayers;
import salntlaurent.fuckeditor.world.TileData;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

final class ClipboardSnapshot extends BlockSnapshot {
    private final Transfer transfer;
    private final Bounds area;
    private final Consumer<Clipboard> store;
    private final long[] original;
    private final Map<Long, Long> rotations = new HashMap<>();
    private final PlanCursor positions;
    private boolean hasBlocks;

    static Plan prepare(Transfer transfer, Consumer<Clipboard> store) {
        var area = transfer.area();
        var plan = transfer.kind() == Transfer.Kind.PASTE
                ? Plan.prepare(area, (left, right, y, z) -> pasteMask(transfer, left, right, y, z))
                : Plan.prepare(area, Plan.Shape.SET);
        return new Plan(plan.sections(), new ClipboardSnapshot(transfer, store, new PlanCursor(plan.sections())));
    }

    private static int pasteMask(Transfer transfer, int left, int right, int y, int z) {
        Bounds area = transfer.area();
        int mask = 0;
        for (int x = left; x <= right; x++) {
            long input = transfer.clipboard().block(x - area.minX(), y - area.minY(), z - area.minZ(), transfer.turns());
            if (input != BlockLayers.SKIP) mask |= 1 << (x & 15);
        }
        return mask;
    }

    private ClipboardSnapshot(Transfer transfer, Consumer<Clipboard> store, PlanCursor positions) {
        this.transfer = transfer;
        this.store = store;
        area = transfer.area();
        this.positions = positions;
        original = new long[Math.toIntExact(area.width() * area.height() * area.depth())];
    }

    @Override
    boolean ready() {
        return positions.done();
    }

    @Override
    EditJob.Status capture(EditChunks chunks, int limit, long deadline) {
        boolean paste = transfer.kind() == Transfer.Kind.PASTE;
        while (!ready() && limit-- > 0 && System.nanoTime() < deadline) {
            var section = positions.section();
            int local = positions.local();
            int x = (section.x() << 4) + (local & 15);
            int y = (section.y() << 4) + (local >> 8);
            int z = (section.z() << 4) + ((local >> 4) & 15);
            int cursor = area.index(x, y, z);
            long full = read(chunks, x, y, z, tiles, cursor);
            if (full == -1) return chunks.pending();
            if (full == BlockLayers.SKIP && !paste) skipped++;
            if (transfer.ignoreAir()) {
                if (full == 0) full = BlockLayers.SKIP;
                if (full != BlockLayers.SKIP) hasBlocks = true;
            }
            if (paste && transfer.turns() != 0) {
                long input = transfer.clipboard().block(x - area.minX(), y - area.minY(), z - area.minZ(), transfer.turns());
                if (rotations.computeIfAbsent(input, id -> BlockRotation.rotate(id, transfer.turns())) < 0) {
                    full = BlockLayers.SKIP;
                }
            }
            original[cursor] = full;
            positions.advance();
        }
        if (ready() && transfer.kind() != Transfer.Kind.PASTE) {
            if (transfer.ignoreAir() && !hasBlocks) return EditJob.Status.EMPTY;
            store.accept(new Clipboard(area, transfer.anchor(), original, tiles));
            if (transfer.kind() != Transfer.Kind.CUT) return EditJob.Status.DONE;
        }
        return EditJob.Status.MORE;
    }

    @Override
    TileData expectedTile(int x, int y, int z) {
        return tiles.isEmpty() ? null : tiles.get(area.index(x, y, z));
    }

    @Override
    TileData targetTile(int x, int y, int z) {
        if (transfer.kind() == Transfer.Kind.CUT) return null;
        return transfer.clipboard().tile(x - area.minX(), y - area.minY(), z - area.minZ(), transfer.turns());
    }

    @Override
    long expected(int x, int y, int z) {
        return original[area.index(x, y, z)];
    }

    @Override
    long target(int x, int y, int z) {
        if (transfer.kind() == Transfer.Kind.CUT) return 0;
        long full = transfer.clipboard().block(x - area.minX(), y - area.minY(), z - area.minZ(), transfer.turns());
        return full < 0 || transfer.turns() == 0 ? full : rotations.get(full);
    }
}
