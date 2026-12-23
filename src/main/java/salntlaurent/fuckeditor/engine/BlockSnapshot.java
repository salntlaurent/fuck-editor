package salntlaurent.fuckeditor.engine;

import cn.nukkit.block.Block;
import cn.nukkit.block.BlockEntityHolder;
import cn.nukkit.block.BlockID;
import cn.nukkit.block.BlockUnknown;
import cn.nukkit.level.Level;
import cn.nukkit.level.format.generic.BaseFullChunk;

import java.util.HashSet;
import java.util.Set;

abstract class BlockSnapshot {
    private final Set<Integer> checked = new HashSet<>();

    abstract boolean ready();
    abstract EditJob.Status capture(Level level, int limit, long deadline);
    abstract int expected(int x, int y, int z);
    abstract int target(int x, int y, int z);

    final int read(Level level, int x, int y, int z) {
        BaseFullChunk chunk = level.getChunkIfLoaded(x >> 4, z >> 4);
        if (chunk == null) return -1;
        if (chunk.getTile(x & 15, y, z & 15) != null || chunk.getFullBlock(x & 15, y, z & 15, 1) != 0) return -2;
        int full = chunk.getFullBlock(x & 15, y, z & 15);
        if (checked.add(full)) {
            int id = full >>> Block.DATA_BITS;
            if (id >= Block.LOWEST_CUSTOM_BLOCK_ID || id == BlockID.INFO_UPDATE || id == BlockID.INFO_UPDATE2) return -2;
            Block block = Block.fromFullId(full);
            if (block == null || block instanceof BlockUnknown || block instanceof BlockEntityHolder<?>
                    || block.getFullId() != full) return -2;
        }
        return full;
    }
}
