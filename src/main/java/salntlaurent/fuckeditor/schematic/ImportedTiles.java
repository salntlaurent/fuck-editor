package salntlaurent.fuckeditor.schematic;

import cn.nukkit.nbt.tag.CompoundTag;
import cn.nukkit.nbt.tag.ListTag;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.cloudburstmc.nbt.NbtMap;
import salntlaurent.fuckeditor.world.TileData;
import java.io.IOException;
import java.util.List;

final class ImportedTiles {
    static TileData convert(NbtMap data, boolean java) throws IOException {
        CompoundTag tag = NbtFiles.convert(data);
        tag.remove("Command").remove("LastOutput").remove("auto").remove("LootTable").remove("LootTableSeed");
        if (java) {
            tag.remove("Pos").remove("Id");
            if (tag.contains("CustomName")) tag.putString("CustomName", text(tag.getString("CustomName")));
            if (tag.contains("front_text") || tag.contains("Text1")) {
                side(tag, data, "front_text", "FrontText");
                side(tag, data, "back_text", "BackText");
                for (int i = 1; i <= 4; i++) tag.remove("Text" + i);
            }
            if (data.get("Items") instanceof List<?> items) {
                var converted = new ListTag<CompoundTag>("Items");
                for (Object value : items) {
                    var item = (NbtMap) value;
                    String name = item.getString("id");
                    int count = ((Number) item.getOrDefault("count", item.getOrDefault("Count", 1))).intValue();
                    if (name.isBlank() || count <= 0 || count > 127) throw new IOException();
                    var stack = new CompoundTag().putString("Name", name).putByte("Slot", item.getByte("Slot"))
                            .putByte("Count", count).putShort("Damage", item.getShort("Damage"));
                    if (item.containsKey("tag")) stack.putCompound("tag", NbtFiles.convert(item.getCompound("tag")));
                    converted.add(stack);
                }
                tag.putList(converted);
            }
        }
        return TileData.from(tag);
    }

    private static void side(CompoundTag tag, NbtMap data, String source, String target) {
        var side = data.getCompound(source);
        var lines = side.get("messages") instanceof List<?> list ? list : List.of();
        String[] result = new String[4];
        for (int i = 0; i < 4; i++) {
            Object line = i < lines.size() ? lines.get(i) : target.equals("FrontText") ? data.getString("Text" + (i + 1)) : "";
            result[i] = line instanceof NbtMap map ? map.getString("text") : text(line.toString());
        }
        tag.remove(source).putCompound(target, new CompoundTag().putString("Text", String.join("\n", result))
                .putBoolean("IgnoreLighting", side.getBoolean("has_glowing_text")));
    }

    private static String text(String input) {
        if (!input.startsWith("{") && !input.startsWith("[") && !input.startsWith("\"")) return input;
        try {
            return flatten(JsonParser.parseString(input), 0);
        } catch (RuntimeException error) {
            return input;
        }
    }

    private static String flatten(JsonElement element, int depth) {
        if (element == null || element.isJsonNull() || depth > 32) return "";
        if (element.isJsonPrimitive()) return element.getAsString();
        if (element.isJsonArray()) {
            var result = new StringBuilder();
            for (var child : element.getAsJsonArray()) result.append(flatten(child, depth + 1));
            return result.toString();
        }
        var obj = element.getAsJsonObject();
        return flatten(obj.get("text"), depth + 1) + flatten(obj.get("extra"), depth + 1);
    }
}
