package salntlaurent.fuckeditor.engine;

import cn.nukkit.level.Level;
import salntlaurent.fuckeditor.clipboard.BlockRotation;
import salntlaurent.fuckeditor.clipboard.Clipboard;
import salntlaurent.fuckeditor.clipboard.Transfer;
import salntlaurent.fuckeditor.selection.Bounds;
import salntlaurent.fuckeditor.world.BlockLayers;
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
            long full = read(level, area.minX() + x, area.minY() + y, area.minZ() + z);
            if (full == -1) return EditJob.Status.UNLOADED;
            if (full < 0 && transfer.kind() == Transfer.Kind.COPY) skipped++;
            if (transfer.kind() == Transfer.Kind.PASTE && transfer.turns() != 0) {
                long input = transfer.clipboard().block(x, y, z, transfer.turns());
                if (input >= 0 && rotations.computeIfAbsent(input, id -> BlockRotation.rotate(id, transfer.turns())) < 0) {
                    full = BlockLayers.SKIP;
                }
            }
            original[cursor++] = full;
        }
        if (ready() && transfer.kind() != Transfer.Kind.PASTE) {
            store.accept(new Clipboard(area, transfer.anchor(), original));
            if (transfer.kind() == Transfer.Kind.COPY) return EditJob.Status.DONE;
        }
        return EditJob.Status.MORE;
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
