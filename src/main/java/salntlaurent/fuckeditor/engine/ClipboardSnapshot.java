package salntlaurent.fuckeditor.engine;

import cn.nukkit.level.Level;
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
    private int cursor;
    private boolean hasBlocks;

    static Plan prepare(Transfer transfer, Consumer<Clipboard> store) {
        var snapshot = new ClipboardSnapshot(transfer, store);
        var plan = transfer.kind() == Transfer.Kind.PASTE
                ? Plan.prepare(transfer.area(), snapshot::pasteMask)
                : Plan.prepare(transfer.area(), Plan.Shape.SET);
        return new Plan(plan.sections(), snapshot);
    }

    private int pasteMask(int left, int right, int y, int z) {
        int mask = 0;
        for (int x = left; x <= right; x++) {
            long input = transfer.clipboard().block(x - area.minX(), y - area.minY(), z - area.minZ(), transfer.turns());
            if (input != BlockLayers.SKIP) mask |= 1 << (x & 15);
        }
        return mask;
    }

    ClipboardSnapshot(Transfer transfer, Consumer<Clipboard> store) {
        this.transfer = transfer;
        this.store = store;
        area = transfer.area();
        original = new long[Math.toIntExact(area.width() * area.height() * area.depth())];
    }

    @Override
    boolean ready() {
        return cursor == original.length;
    }

    @Override
    EditJob.Status capture(Level level, int limit, long deadline) {
        int width = (int) area.width();
        int depth = (int) area.depth();
        while (!ready() && limit-- > 0 && System.nanoTime() < deadline) {
            int x = cursor % width;
            int y = cursor / width / depth;
            int z = cursor / width % depth;
            boolean paste = transfer.kind() == Transfer.Kind.PASTE;
            long input = paste ? transfer.clipboard().block(x, y, z, transfer.turns()) : 0;
            if (input == BlockLayers.SKIP) {
                cursor++;
                continue;
            }
            long full = read(level, area.minX() + x, area.minY() + y, area.minZ() + z, tiles, cursor);
            if (full == -1) return EditJob.Status.UNLOADED;
            if (full == BlockLayers.SKIP && !paste) skipped++;
            if (transfer.kind() == Transfer.Kind.COMPRESS) {
                if (full == 0) full = BlockLayers.SKIP;
                if (full != BlockLayers.SKIP) hasBlocks = true;
            }
            if (paste && transfer.turns() != 0) {
                if (rotations.computeIfAbsent(input, id -> BlockRotation.rotate(id, transfer.turns())) < 0) {
                    full = BlockLayers.SKIP;
                }
            }
            original[cursor++] = full;
        }
        if (ready() && transfer.kind() != Transfer.Kind.PASTE) {
            if (transfer.kind() == Transfer.Kind.COMPRESS && !hasBlocks) return EditJob.Status.EMPTY;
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
