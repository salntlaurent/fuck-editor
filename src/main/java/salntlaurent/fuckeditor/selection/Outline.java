package salntlaurent.fuckeditor.selection;

import cn.nukkit.Player;
import cn.nukkit.Server;
import cn.nukkit.block.Block;
import cn.nukkit.block.BlockID;
import cn.nukkit.level.GlobalBlockPalette;
import cn.nukkit.math.Vector3;
import cn.nukkit.nbt.NBTIO;
import cn.nukkit.nbt.tag.CompoundTag;
import cn.nukkit.network.protocol.BlockEntityDataPacket;
import cn.nukkit.network.protocol.UpdateBlockPacket;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class Outline {

    private final Map<UUID, Vector3> activeOutlines = new ConcurrentHashMap<>();

    public void showOutline(Player player, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        if (player == null || !player.isOnline() || player.getLevel() == null) {
            return;
        }
        clearOutline(player);

        int fakeX = player.getFloorX();
        int fakeY = player.getLevel().getMinBlockY();
        int fakeZ = player.getFloorZ();

        try {
            UpdateBlockPacket updateBlock = new UpdateBlockPacket();
            updateBlock.x = fakeX;
            updateBlock.y = fakeY;
            updateBlock.z = fakeZ;
            updateBlock.blockRuntimeId = GlobalBlockPalette.getOrCreateRuntimeId(player.protocol, BlockID.STRUCTURE_BLOCK, 0);
            updateBlock.flags = UpdateBlockPacket.FLAG_ALL_PRIORITY;
            updateBlock.dataLayer = 0;
            player.dataPacket(updateBlock);

            CompoundTag nbt = new CompoundTag("")
                    .putString("id", "StructureBlock")
                    .putByte("showBoundingBox", (byte) 1)
                    .putInt("data", 5)
                    .putString("structureName", "FuckEditor")
                    .putInt("xStructureOffset", minX - fakeX)
                    .putInt("yStructureOffset", minY - fakeY)
                    .putInt("zStructureOffset", minZ - fakeZ)
                    .putInt("xStructureSize", maxX - minX + 1)
                    .putInt("yStructureSize", maxY - minY + 1)
                    .putInt("zStructureSize", maxZ - minZ + 1);

            BlockEntityDataPacket blockEntityData = new BlockEntityDataPacket();
            blockEntityData.x = fakeX;
            blockEntityData.y = fakeY;
            blockEntityData.z = fakeZ;
            blockEntityData.namedTag = NBTIO.writeNetwork(nbt);
            player.dataPacket(blockEntityData);

            activeOutlines.put(player.getUniqueId(), new Vector3(fakeX, fakeY, fakeZ));
        } catch (IOException ignored) {
        }
    }

    public void clearOutline(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        Vector3 pos = activeOutlines.remove(player.getUniqueId());
        if (pos != null && player.getLevel() != null && player.getLevel().getChunkIfLoaded(pos.getFloorX() >> 4, pos.getFloorZ() >> 4) != null) {
            player.getLevel().sendBlocks(new Player[]{player}, new Vector3[]{pos}, UpdateBlockPacket.FLAG_ALL_PRIORITY);
        }
    }

    public void removePlayer(UUID uuid) {
        activeOutlines.remove(uuid);
    }

    public void clearAll() {
        for (Map.Entry<UUID, Vector3> entry : activeOutlines.entrySet()) {
            Player player = Server.getInstance().getPlayer(entry.getKey()).orElse(null);
            if (player != null && player.isOnline()) {
                clearOutline(player);
            }
        }
        activeOutlines.clear();
    }
}
