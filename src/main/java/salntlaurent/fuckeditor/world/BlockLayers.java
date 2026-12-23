package salntlaurent.fuckeditor.world;

import cn.nukkit.block.Block;
import cn.nukkit.block.BlockID;
import cn.nukkit.block.BlockEntityHolder;
import cn.nukkit.block.BlockUnknown;
import cn.nukkit.level.GlobalBlockPalette;
import cn.nukkit.network.protocol.ProtocolInfo;

public final class BlockLayers {
    public static final long SKIP = -2;

    private BlockLayers() {}

    public static long of(int base, int extra) {
        return Integer.toUnsignedLong(base) | ((long) extra << 32);
    }

    public static int base(long state) {
        return (int) state;
    }

    public static int extra(long state) {
        return (int) (state >>> 32);
    }

    public static boolean supported(int full) {
        int id = full >>> Block.DATA_BITS;
        if (id >= Block.LOWEST_CUSTOM_BLOCK_ID || id == BlockID.INFO_UPDATE || id == BlockID.INFO_UPDATE2) return false;
        Block block = Block.fromFullId(full);
        if (block instanceof BlockEntityHolder<?>) return false;
        if (exact(block, full)) return true;
        return GlobalBlockPalette.getPaletteByProtocol(ProtocolInfo.CURRENT_PROTOCOL).getLegacyToHashIdMap().containsKey(full);
    }

    public static boolean exact(Block block, int full) {
        return block != null && !(block instanceof BlockUnknown) && block.getFullId() == full;
    }

    public static boolean liquid(int full) {
        int id = full >>> Block.DATA_BITS;
        return id == BlockID.WATER || id == BlockID.STILL_WATER || id == BlockID.LAVA || id == BlockID.STILL_LAVA;
    }
}
