package salntlaurent.fuckeditor.engine;

import cn.nukkit.block.Block;
import cn.nukkit.block.BlockEntityHolder;
import cn.nukkit.block.BlockUnknown;
import cn.nukkit.level.Level;
import cn.nukkit.level.format.generic.BaseFullChunk;
import salntlaurent.fuckeditor.selection.Bounds;
import salntlaurent.fuckeditor.selection.Move;

import java.util.HashSet;
import java.util.Set;

final class MoveSnapshot {
    private final Move move;
    private final int[] original;
    private final int[] destination;
    private final Set<Integer> checked = new HashSet<>();
    private int cursor;

    MoveSnapshot(Move move) {
        this.move = move;
        Bounds from = move.from();
        original = new int[Math.toIntExact(from.width() * from.height() * from.depth())];
        destination = new int[original.length];
    }

    boolean ready() {
        return cursor == original.length;
    }

    EditJob.Status capture(Level level, int limit, long deadline) {
        Bounds from = move.from();
        Bounds to = move.to();
        int width = (int) from.width();
        int depth = (int) from.depth();
        while (!ready() && limit-- > 0 && System.nanoTime() < deadline) {
            int x = cursor % width;
            int z = cursor / width % depth;
            int y = cursor / width / depth;
            int a = read(level, from.minX() + x, from.minY() + y, from.minZ() + z);
            int b = read(level, to.minX() + x, to.minY() + y, to.minZ() + z);
            if (a == -1 || b == -1) return EditJob.Status.UNLOADED;
            if (a < 0 || b < 0) return EditJob.Status.PROTECTED;
            original[cursor] = a;
            destination[cursor++] = b;
        }
        return EditJob.Status.MORE;
    }

    private int read(Level level, int x, int y, int z) {
        BaseFullChunk chunk = level.getChunkIfLoaded(x >> 4, z >> 4);
        if (chunk == null) return -1;
        if (chunk.getTile(x & 15, y, z & 15) != null || chunk.getFullBlock(x & 15, y, z & 15, 1) != 0) return -2;
        int full = chunk.getFullBlock(x & 15, y, z & 15);
        if (checked.add(full)) {
            if (full < 0 || (full >>> Block.DATA_BITS) >= Block.LOWEST_CUSTOM_BLOCK_ID) return -2;
            Block block = Block.fromFullId(full);
            if (block == null || block instanceof BlockUnknown || block instanceof BlockEntityHolder<?>
                    || block.getFullId() != full) return -2;
        }
        return full;
    }

    int expected(int x, int y, int z) {
        return move.to().contains(x, y, z) ? destination[move.to().index(x, y, z)] : original[move.from().index(x, y, z)];
    }

    int target(int x, int y, int z) {
        return move.to().contains(x, y, z) ? original[move.to().index(x, y, z)] : 0;
    }
}
