package salntlaurent.fuckeditor.schematic;

import cn.nukkit.level.format.leveldb.BlockStateMapping;
import org.cloudburstmc.nbt.NbtMap;
import salntlaurent.fuckeditor.world.BlockLayers;
import java.util.*;

final class ImportPalette {
    private record State(int id, NbtMap properties) {}
    private final Map<String, List<State>> variants = new HashMap<>();
    private static final List<String> FACES = List.of("down", "up", "north", "south", "west", "east");
    private static final List<String> RAILS = List.of("north_south", "east_west", "ascending_east", "ascending_west",
            "ascending_north", "ascending_south", "south_east", "south_west", "north_west", "north_east");
    private static final Map<String, String> ALIASES = Map.ofEntries(
            Map.entry("oak_sign", "standing_sign"), Map.entry("oak_wall_sign", "wall_sign"),
            Map.entry("oak_door", "wooden_door"), Map.entry("oak_trapdoor", "trapdoor"),
            Map.entry("oak_fence_gate", "fence_gate"), Map.entry("oak_button", "wooden_button"),
            Map.entry("oak_pressure_plate", "wooden_pressure_plate"), Map.entry("grass", "grass_block"),
            Map.entry("cave_air", "air"), Map.entry("void_air", "air"), Map.entry("bricks", "brick_block"),
            Map.entry("cobblestone_stairs", "stone_stairs"), Map.entry("stone_stairs", "normal_stone_stairs"),
            Map.entry("snow", "snow_layer"), Map.entry("snow_block", "snow"), Map.entry("dirt_path", "grass_path"));

    private final Map<Integer, NbtMap> vanilla = new HashMap<>();

    NbtMap state(int full) throws SchematicCodec.UnsupportedState {
        var state = vanilla.get(full);
        if (state == null) throw new SchematicCodec.UnsupportedState();
        return state;
    }

    ImportPalette(Map<Integer, Integer> ids) {
        var mapping = BlockStateMapping.get();
        ids.forEach((full, hash) -> {
            var state = mapping.getState(hash).getVanillaState();
            vanilla.put(full, state);
            variants.computeIfAbsent(state.getString("name"), k -> new ArrayList<>())
                    .add(new State(full, state.getCompound("states")));
        });
        variants.values().forEach(list -> list.sort(Comparator.comparingInt(State::id)));
    }

    private List<State> find(String name) {
        if (!name.contains(":")) name = "minecraft:" + name;
        if (name.endsWith("command_block") || name.endsWith(":structure_block") || name.endsWith(":structure_void")
                || name.endsWith(":jigsaw") || name.endsWith(":moving_block")) return List.of();
        return variants.getOrDefault(name, List.of());
    }

    int bedrock(NbtMap tag) {
        String name = tag.getString("name");
        var props = tag.getCompound("states");
        for (var state : find(name)) {
            if (state.properties().entrySet().containsAll(props.entrySet())) return state.id();
        }
        return -1;
    }

    long javaBlock(String input) {
        int start = input.indexOf('[');
        String name = (start < 0 ? input : input.substring(0, start)).replaceFirst("^minecraft:", "");
        Map<String, String> props = new HashMap<>();
        if (start >= 0) {
            if (!input.endsWith("]")) return BlockLayers.SKIP;
            for (String pair : input.substring(start + 1, input.length() - 1).split(",")) {
                int eq = pair.indexOf('=');
                if (eq > 0) props.put(pair.substring(0, eq), pair.substring(eq + 1));
            }
        }
        boolean powered = "true".equals(props.get("powered"));
        String translated = switch (name) {
            case "powered_rail" -> "golden_rail";
            case "slime_block" -> "slime";
            case "note_block" -> "noteblock";
            case "light" -> "light_block_" + props.getOrDefault("level", "15");
            case "repeater", "comparator" -> (powered ? "powered_" : "unpowered_") + name;
            case "redstone_wall_torch", "redstone_torch" -> "false".equals(props.get("lit")) ? "unlit_redstone_torch" : "redstone_torch";
            case "piston_head" -> "sticky".equals(props.get("type")) ? "sticky_piston_arm_collision" : "piston_arm_collision";
            case "wall_torch" -> "torch";
            default -> ALIASES.getOrDefault(name, name);
        };
        if (name.endsWith("_sign") && !name.contains("wall") && !name.contains("hanging") && !name.equals("oak_sign")) {
            translated = name.replace("_sign", "_standing_sign");
        }
        if (name.endsWith("_slab") && "double".equals(props.get("type"))) translated = name.replace("_slab", "_double_slab");
        if ("true".equals(props.get("lit")) && !find("lit_" + name).isEmpty()) translated = "lit_" + name;
        var choices = find(translated);
        if (choices.isEmpty()) choices = find(name);
        int score = -1;
        int best = -1;
        for (var state : choices) {
            int matches = 0;
            for (var entry : state.properties().entrySet()) {
                String key = entry.getKey().replace("minecraft:", "");
                String expected = key.equals("facing_direction") && entry.getValue() instanceof String
                        ? props.get("facing") : property(key, props);
                if (expected == null) continue;
                if (!expected.equals(String.valueOf(entry.getValue()))) {
                    matches = -1;
                    break;
                }
                matches++;
            }
            if (matches > score) {
                best = state.id();
                score = matches;
            }
        }
        if (best < 0) return BlockLayers.SKIP;
        if (!"true".equals(props.get("waterlogged"))) return best;
        var water = find("water");
        return water.isEmpty() ? BlockLayers.SKIP : BlockLayers.of(best, water.getFirst().id());
    }

    private String property(String key, Map<String, String> props) {
        String facing = props.get("facing");
        String value = switch (key) {
            case "cardinal_direction" -> facing;
            case "rail_direction" -> props.containsKey("shape") ? Integer.toString(RAILS.indexOf(props.get("shape"))) : null;
            case "rail_data_bit", "output_lit_bit" -> props.get("powered");
            case "output_subtract_bit" -> "subtract".equals(props.get("mode")) ? "1" : "0";
            case "repeater_delay" -> Integer.toString(Integer.parseInt(props.getOrDefault("delay", "1")) - 1);
            case "toggle_bit" -> "false".equals(props.get("enabled")) ? "1" : "0";
            case "redstone_signal" -> props.get("power");
            case "torch_facing_direction" -> facing == null ? "top" : switch (facing) {
                case "east" -> "west";
                case "west" -> "east";
                case "north" -> "south";
                default -> "north";
            };
            case "facing_direction" -> facing == null ? null : Integer.toString(FACES.indexOf(facing));
            case "weirdo_direction" -> facing == null ? null : Integer.toString(List.of("east","west","south","north").indexOf(facing));
            case "direction" -> facing == null ? null : Integer.toString(List.of("south","west","north","east").indexOf(facing));
            case "pillar_axis" -> props.get("axis");
            case "ground_sign_direction" -> props.get("rotation");
            case "liquid_depth" -> props.get("level");
            case "vertical_half" -> "double".equals(props.get("type")) ? null : props.get("type");
            case "upside_down_bit" -> "top".equals(props.get("half")) ? "1" : "0";
            case "upper_block_bit" -> "upper".equals(props.get("half")) ? "1" : "0";
            case "door_hinge_bit" -> "right".equals(props.get("hinge")) ? "1" : "0";
            case "corner" -> "straight".equals(props.get("shape")) ? "none" : props.get("shape");
            default -> props.get(key.replaceFirst("^connection_", "").replaceFirst("_bit$", ""));
        };
        if ("true".equals(value)) return "1";
        if ("false".equals(value)) return "0";
        return value;
    }
}
