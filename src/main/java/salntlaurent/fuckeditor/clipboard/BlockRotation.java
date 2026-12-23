package salntlaurent.fuckeditor.clipboard;

import cn.nukkit.block.Block;
import cn.nukkit.level.format.leveldb.BlockStateMapping;
import org.cloudburstmc.nbt.NbtMap;
import java.util.Map;
import salntlaurent.fuckeditor.world.BlockLayers;

public final class BlockRotation {
    private static final Map<String, String> CARDINAL = Map.of(
            "north", "east", "east", "south", "south", "west", "west", "north");
    private static final int[] FACING = {0, 1, 5, 4, 2, 3};
    private static final int[] STAIRS = {2, 3, 1, 0};
    private static final int[] RAIL = {1, 0, 5, 4, 2, 3, 7, 8, 9, 6};

    private BlockRotation() {}

    public static long rotate(long state, int turns) {
        int base = rotateBase(BlockLayers.base(state), turns);
        int extra = rotateBase(BlockLayers.extra(state), turns);
        return base < 0 || extra < 0 ? -1 : BlockLayers.of(base, extra);
    }

    private static int rotateBase(int full, int turns) {
        if (turns == 0 || full == 0) return full;
        var mapping = BlockStateMapping.get();
        var original = mapping.getBlockStateFromFullId(full).getVanillaState();
        var states = original.getCompound("states");
        var rotated = states;
        for (int i = 0; i < turns; i++) rotated = clockwise(rotated);
        if (states.equals(rotated)) return full;
        var result = mapping.getStateUnsafe(original.toBuilder().putCompound("states", rotated).build());
        if (result == null) return -1;
        int id = mapping.getLegacyMapper().hashIdToFullId(result.getHashId());
        if (id < 0 || (id >>> Block.DATA_BITS) >= Block.LOWEST_CUSTOM_BLOCK_ID) return -1;
        return BlockLayers.supported(id) ? id : -1;
    }

    private static NbtMap clockwise(NbtMap states) {
        var builder = states.toBuilder();
        for (var entry : states.entrySet()) {
            String key = entry.getKey();
            String property = key.startsWith("minecraft:") ? key.substring(10) : key;
            Object value = entry.getValue();
            if (value instanceof Integer n) {
                int next = switch (property) {
                    case "direction", "coral_direction" -> (n + 1) & 3;
                    case "ground_sign_direction" -> (n + 4) & 15;
                    case "facing_direction" -> mapped(FACING, n);
                    case "weirdo_direction" -> mapped(STAIRS, n);
                    case "rail_direction" -> mapped(RAIL, n);
                    case "vine_direction_bits" -> ((n << 1) | (n >> 3)) & 15;
                    default -> n;
                };
                if (next != n) builder.putInt(key, next);
            } else if (value instanceof String text) {
                String next = CARDINAL.getOrDefault(text, text);
                if (property.equals("pillar_axis") || property.equals("portal_axis")) {
                    if (text.equals("x")) next = "z";
                    if (text.equals("z")) next = "x";
                }
                if (!next.equals(text)) builder.putString(key, next);
            }
            if (property.startsWith("wall_connection_type_")) {
                String side = property.substring("wall_connection_type_".length());
                if (CARDINAL.containsKey(side)) builder.put(key.replace(side, CARDINAL.get(side)), value);
            }
        }
        return builder.build();
    }

    private static int mapped(int[] values, int n) {
        return n >= 0 && n < values.length ? values[n] : n;
    }
}
