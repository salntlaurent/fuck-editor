package salntlaurent.fuckeditor.schematic;

import com.google.gson.JsonPrimitive;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import salntlaurent.fuckeditor.world.TileData;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

final class JavaTiles {
    static NbtMap convert(String name, TileData tile) throws IOException {
        var source = NbtFiles.read(tile.bytes(), false);
        boolean sign = name.endsWith("_sign");
        if (!sign && !List.of("minecraft:chest","minecraft:trapped_chest","minecraft:barrel","minecraft:hopper",
                "minecraft:dispenser","minecraft:dropper","minecraft:furnace","minecraft:smoker","minecraft:blast_furnace").contains(name)) return null;
        var tag = NbtMap.builder().putString("id", sign ? "minecraft:sign" : name);
        if (source.containsKey("CustomName")) tag.putString("CustomName", json(source.getString("CustomName")));
        if (sign) {
            for (String key : List.of("FrontText","BackText")) {
                var side = source.getCompound(key);
                String[] lines = side.getString("Text", key.equals("FrontText") ? source.getString("Text") : "").split("\n", -1);
                var messages = new ArrayList<String>();
                for (int i = 0; i < 4; i++) messages.add(json(i < lines.length ? lines[i] : ""));
                tag.putCompound(key.equals("FrontText") ? "front_text" : "back_text", NbtMap.builder()
                        .putList("messages", NbtType.STRING, messages).putString("color", "black")
                        .putBoolean("has_glowing_text", side.getBoolean("IgnoreLighting")).build());
            }
        }
        if (source.get("Items") instanceof List<?> list) {
            var items = new ArrayList<NbtMap>();
            for (Object value : list) {
                var item = (NbtMap) value;
                if (item.getString("Name").isBlank() || item.getByte("Count") <= 0) continue;
                items.add(NbtMap.builder().putString("id", item.getString("Name")).putByte("Count", item.getByte("Count"))
                        .putByte("Slot", item.getByte("Slot")).build());
            }
            tag.putList("Items", NbtType.COMPOUND, items);
        }
        return tag.build();
    }

    private static String json(String text) {
        return new JsonPrimitive(text).toString();
    }
}
