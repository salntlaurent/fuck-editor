package salntlaurent.fuckeditor.engine;

import cn.nukkit.level.format.generic.BaseFullChunk;
import salntlaurent.fuckeditor.world.BlockLayers;
import java.util.HashMap;
import java.util.Map;

final class BlockReader {
    private final Map<Integer, Boolean> checked = new HashMap<>();

    long state(BaseFullChunk chunk, int x, int y, int z) {
        if (chunk.getTile(x, y, z) != null) return BlockLayers.SKIP;
        int full = chunk.getFullBlock(x, y, z);
        int extra = chunk.getFullBlock(x, y, z, 1);
        if (!checked.computeIfAbsent(full, BlockLayers::supported)) return BlockLayers.SKIP;
        if (extra != 0 && !checked.computeIfAbsent(extra, BlockLayers::supported)) return BlockLayers.SKIP;
        return BlockLayers.of(full, extra);
    }
}
