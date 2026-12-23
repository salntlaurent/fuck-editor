package salntlaurent.fuckeditor.world;

import cn.nukkit.block.Block;
import cn.nukkit.block.BlockEntityHolder;
import cn.nukkit.blockentity.BlockEntity;
import cn.nukkit.level.format.generic.BaseFullChunk;
import cn.nukkit.nbt.NBTIO;
import cn.nukkit.nbt.tag.CompoundTag;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;

public final class TileData {
    private final byte[] bytes;

    private TileData(CompoundTag tag) {
        try {
            bytes = NBTIO.write(tag);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    public static TileData from(CompoundTag input) {
        var tag = input.copy();
        tag.setName("");
        tag.remove("id").remove("x").remove("y").remove("z").remove("pairx").remove("pairz").remove("pairlead");
        return new TileData(tag);
    }

    public static TileData capture(BlockEntity tile) {
        if (tile == null) return null;
        tile.saveNBT();
        return from(tile.namedTag);
    }

    public byte[] bytes() {
        return bytes.clone();
    }

    public int size() {
        return bytes.length;
    }

    public static boolean place(BaseFullChunk chunk, int x, int y, int z, long state, TileData data) {
        if (!(Block.fromFullId(BlockLayers.base(state)) instanceof BlockEntityHolder<?> holder)) return data == null;
        try {
            CompoundTag tag = data == null ? new CompoundTag() : NBTIO.read(data.bytes);
            String type = holder.getBlockEntityType();
            tag.putString("id", type).putInt("x", x).putInt("y", y).putInt("z", z);
            var tile = BlockEntity.createBlockEntity(type, chunk, tag);
            if (tile == null) return false;
            tile.setDirty();
            return true;
        } catch (IOException | RuntimeException error) {
            return false;
        }
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof TileData data && Arrays.equals(bytes, data.bytes);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(bytes);
    }
}
