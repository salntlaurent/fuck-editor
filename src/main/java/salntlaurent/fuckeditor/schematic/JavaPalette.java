package salntlaurent.fuckeditor.schematic;

import org.cloudburstmc.nbt.NbtMap;
import salntlaurent.fuckeditor.world.BlockLayers;
import java.io.IOException;
import java.util.*;

final class JavaPalette {
    private final List<String> names = new ArrayList<>();
    private final Map<String, Integer> ids = new HashMap<>();
    final Map<Integer, NbtMap> tiles = new HashMap<>();
    int version = 3465;

    JavaPalette() {
        id("minecraft:air");
    }

    static boolean javaFile(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".schem") || lower.endsWith(".litematic");
    }

    static boolean direct(String from, String to) {
        return javaFile(from) && javaFile(to);
    }

    void version(int value) {
        if (value > 0) version = value;
    }

    long id(String state) {
        return ids.computeIfAbsent(state, key -> {
            names.add(key);
            return names.size() - 1;
        });
    }

    String state(long id) {
        return names.get((int) id);
    }

    void tile(int index, String type, NbtMap data) {
        var builder = data.toBuilder();
        for (String key : List.of("Id", "Pos", "x", "y", "z")) builder.remove(key);
        tiles.put(index, builder.putString("id", type).build());
    }

    static NbtMap entry(String state) throws IOException {
        int start = state.indexOf('[');
        if (start < 0) return NbtMap.builder().putString("Name", state).build();
        if (!state.endsWith("]")) throw new IOException();
        var props = NbtMap.builder();
        for (String pair : state.substring(start + 1, state.length() - 1).split(",")) {
            int split = pair.indexOf('=');
            if (split <= 0) throw new IOException();
            props.putString(pair.substring(0, split), pair.substring(split + 1));
        }
        return NbtMap.builder().putString("Name", state.substring(0, start)).putCompound("Properties", props.build()).build();
    }

    static String translate(ImportPalette palette, long full) throws IOException {
        var tag = palette.state(BlockLayers.base(full));
        String name = tag.getString("name").replace("minecraft:", "");
        var props = new TreeMap<String, String>();
        var states = tag.getCompound("states");
        name = switch (name) {
            case "grass" -> "grass_block";
            case "flowing_water" -> "water";
            case "flowing_lava" -> "lava";
            case "brick_block" -> "bricks";
            case "wooden_door" -> "oak_door";
            case "trapdoor" -> "oak_trapdoor";
            case "standing_sign" -> "oak_sign";
            case "wall_sign" -> "oak_wall_sign";
            case "stone_stairs" -> "cobblestone_stairs";
            case "normal_stone_stairs" -> "stone_stairs";
            case "grass_path" -> "dirt_path";
            case "snow_layer" -> "snow";
            case "snow" -> "snow_block";
            case "golden_rail" -> "powered_rail";
            case "slime" -> "slime_block";
            case "noteblock" -> "note_block";
            default -> name.replace("_standing_sign", "_sign");
        };
        if (name.contains("double_") && name.endsWith("_slab")) {
            name = name.replace("double_", "");
            props.put("type", "double");
        }
        for (var item : states.entrySet()) {
            String key = item.getKey().replace("minecraft:", "");
            String value = item.getValue().toString();
            boolean on = value.equals("1");
            switch (key) {
                case "pillar_axis" -> {
                    if (name.endsWith("_log") || name.endsWith("_wood") || name.endsWith("_stem")
                            || name.endsWith("_hyphae") || name.endsWith("_pillar") || name.endsWith("_froglight")
                            || name.equals("hay_block") || name.equals("bone_block") || name.equals("basalt")
                            || name.equals("polished_basalt") || name.endsWith("bamboo_block")) props.put("axis", value);
                }
                case "cardinal_direction" -> props.put("facing", value);
                case "facing_direction" -> props.put("facing", item.getValue() instanceof Number n ?
                        List.of("down","up","north","south","west","east").get(n.intValue()) : value);
                case "weirdo_direction" -> props.put("facing", List.of("east","west","south","north").get(Integer.parseInt(value)));
                case "direction" -> props.put("facing", List.of("south","west","north","east").get(Integer.parseInt(value)));
                case "upside_down_bit" -> props.put("half", on ? "top" : "bottom");
                case "upper_block_bit" -> props.put("half", on ? "upper" : "lower");
                case "door_hinge_bit" -> props.put("hinge", on ? "right" : "left");
                case "open_bit" -> props.put("open", Boolean.toString(on));
                case "vertical_half" -> props.putIfAbsent("type", value);
                case "ground_sign_direction" -> props.put("rotation", value);
                case "liquid_depth" -> props.put("level", value);
                case "redstone_signal" -> props.put("power", value);
                case "age" -> props.put("age", value);
            }
        }
        if (BlockLayers.extra(full) != 0 && palette.state(BlockLayers.extra(full)).getString("name").endsWith("water")) {
            props.put("waterlogged", "true");
        }
        var suffix = new StringJoiner(",", "[", "]").setEmptyValue("");
        props.forEach((key, value) -> suffix.add(key + "=" + value));
        return "minecraft:" + name + suffix;
    }
}
