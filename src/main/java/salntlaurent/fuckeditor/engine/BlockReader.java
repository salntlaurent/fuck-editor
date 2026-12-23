package salntlaurent.fuckeditor.engine;

import cn.nukkit.block.Block;
import cn.nukkit.block.BlockEntityHolder;
import cn.nukkit.level.format.generic.BaseFullChunk;
import salntlaurent.fuckeditor.world.BlockLayers;
import java.util.HashMap;
import java.util.Map;

final class BlockReader {
    private final Map<Integer, Boolean> checked = new HashMap<>();
    private final Map<Integer, Boolean> holders = new HashMap<>();

    boolean holder(int full) {
        return holders.computeIfAbsent(full, id -> Block.fromFullId(id) instanceof BlockEntityHolder<?>);
    }

    long state(BaseFullChunk chunk, int x, int y, int z, boolean tiles) {
        var tile = chunk.getTile(x, y, z);
        if (tile != null && !tiles) return BlockLayers.SKIP;
        int full = chunk.getFullBlock(x, y, z);
        int extra = chunk.getFullBlock(x, y, z, 1);
        if (!checked.computeIfAbsent(full, BlockLayers::supported)) return BlockLayers.SKIP;
        if (holder(full) != (tile != null)) return BlockLayers.SKIP;
        if (extra != 0 && (!checked.computeIfAbsent(extra, BlockLayers::supported) || holder(extra))) return BlockLayers.SKIP;
        return BlockLayers.of(full, extra);
    }
}
