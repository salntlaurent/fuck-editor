package salntlaurent.fuckeditor.world;

import cn.nukkit.block.Block;
import cn.nukkit.block.BlockDoor;
import cn.nukkit.block.BlockEntityHolder;
import cn.nukkit.command.data.CommandEnum;
import cn.nukkit.level.GlobalBlockPalette;
import cn.nukkit.level.format.leveldb.BlockStateMapping;
import cn.nukkit.network.protocol.ProtocolInfo;
import java.util.List;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

public final class Blocks {
    private final Map<String, Integer> ids = new TreeMap<>();
    private final CommandEnum suggestions;
    private final Map<Integer, Integer> fingerprints = new HashMap<>();

    public Blocks(boolean legacyIds) {
        Set<String> choices = new TreeSet<>();
        var palette = GlobalBlockPalette.getPaletteByProtocol(ProtocolInfo.CURRENT_PROTOCOL);
        var mapping = BlockStateMapping.get();
        var states = palette.getLegacyToHashIdMap();
        for (int full : states.keySet().intStream().sorted().toArray()) {
            if (full < 0 || (full >>> Block.DATA_BITS) >= Block.LOWEST_CUSTOM_BLOCK_ID) continue;
            var state = mapping.getState(states.get(full));
            String name = state.getVanillaState().getString("name");
            if (!name.startsWith("minecraft:") || name.startsWith("minecraft:info_update")) continue;
            int canonical = state.getLegacyId() << Block.DATA_BITS | state.getLegacyData();
            if (canonical < 0 || canonical >>> Block.DATA_BITS >= Block.LOWEST_CUSTOM_BLOCK_ID
                    || !states.containsKey(canonical) || states.get(canonical) != states.get(full)) continue;
            Block block = Block.fromFullId(canonical);
            fingerprints.put(canonical, states.get(full));
            if (block instanceof BlockEntityHolder<?>) continue;
            if (block instanceof BlockDoor || !legacyIds && ids.containsKey(name)) continue;
            boolean first = ids.putIfAbsent(name, canonical) == null;
            if (first) {
                String shortName = name.substring(10);
                ids.put(shortName, canonical);
                choices.add(name);
                choices.add(shortName);
            }
            if (legacyIds) {
                int id = full >>> Block.DATA_BITS;
                int data = full & Block.DATA_MASK;
                String variant = id + ":" + data;
                ids.put(variant, canonical);
                if (data == 0) {
                    String numeric = Integer.toString(id);
                    ids.put(numeric, canonical);
                    choices.add(numeric);
                } else if (first) {
                    choices.add(variant);
                }
            }
        }
        ids.put("air", 0);
        ids.put("minecraft:air", 0);
        ids.put("0", 0);
        choices.addAll(List.of("air", "minecraft:air", "0"));
        suggestions = new CommandEnum("FuckEditorBlock", List.copyOf(choices), true);
    }

    public Map<Integer, Integer> fingerprints() {
        return Map.copyOf(fingerprints);
    }

    public Integer resolve(String name) {
        return ids.get(name.toLowerCase(Locale.ROOT));
    }

    public CommandEnum suggestions() {
        return suggestions;
    }
}
