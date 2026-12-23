package salntlaurent.fuckeditor.world;

import cn.nukkit.block.Block;
import cn.nukkit.block.BlockDoor;
import cn.nukkit.block.BlockEntityHolder;
import cn.nukkit.block.BlockUnknown;
import cn.nukkit.command.data.CommandEnum;
import cn.nukkit.level.GlobalBlockPalette;
import cn.nukkit.level.format.leveldb.BlockStateMapping;
import cn.nukkit.network.protocol.ProtocolInfo;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

public final class Blocks {
    private final Map<String, Integer> ids = new TreeMap<>();
    private final CommandEnum suggestions;

    public Blocks() {
        var palette = GlobalBlockPalette.getPaletteByProtocol(ProtocolInfo.CURRENT_PROTOCOL);
        var mapping = BlockStateMapping.get();
        var states = palette.getLegacyToHashIdMap();
        for (int full : states.keySet().intStream().sorted().toArray()) {
            if (full < 0 || (full >>> Block.DATA_BITS) >= Block.LOWEST_CUSTOM_BLOCK_ID) continue;
            var state = mapping.getState(states.get(full));
            String name = state.getVanillaState().getString("name");
            if (!name.startsWith("minecraft:") || name.startsWith("minecraft:info_update") || ids.containsKey(name)) continue;
            Block block = Block.fromFullId(full);
            if (block == null || block instanceof BlockUnknown || block instanceof BlockEntityHolder<?>
                    || block instanceof BlockDoor || block.getFullId() != full) continue;
            ids.put(name, full);
            ids.put(name.substring(10), full);
        }
        ids.put("air", 0);
        ids.put("minecraft:air", 0);
        ids.put("0", 0);
        suggestions = new CommandEnum("FuckEditorBlock", List.copyOf(ids.keySet()), true);
    }

    public Integer resolve(String name) {
        return ids.get(name.toLowerCase(Locale.ROOT));
    }

    public CommandEnum suggestions() {
        return suggestions;
    }
}
