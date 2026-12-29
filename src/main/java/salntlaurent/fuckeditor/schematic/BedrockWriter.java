package salntlaurent.fuckeditor.schematic;

import cn.nukkit.block.Block;
import cn.nukkit.block.BlockEntityHolder;
import org.cloudburstmc.nbt.*;
import salntlaurent.fuckeditor.clipboard.Clipboard;
import salntlaurent.fuckeditor.world.BlockLayers;
import java.io.*;
import java.nio.file.*;
import java.util.*;

final class BedrockWriter {
    private final ImportPalette palette;
    private final Map<Integer, Integer> ids = new HashMap<>();
    private final List<NbtMap> entries = new ArrayList<>();

    BedrockWriter(ImportPalette palette) {
        this.palette = palette;
    }

    private int id(int full) throws IOException {
        Integer existing = ids.get(full);
        if (existing != null) return existing;
        int index = entries.size();
        entries.add(palette.state(full));
        ids.put(full, index);
        return index;
    }

    void write(Path file, Clipboard copy) throws IOException {
        var area = copy.relativeBounds();
        int w = (int) area.width(), h = (int) area.height(), d = (int) area.depth();
        int volume = w * h * d;
        var positions = NbtMap.builder();
        var layers = new ArrayList<NbtList<Integer>>();
        for (int layer = 0; layer < 2; layer++) {
            var indices = new ArrayList<Integer>(volume);
            for (int x = 0; x < w; x++) {
                for (int y = 0; y < h; y++) {
                    for (int z = 0; z < d; z++) {
                        int index = (y * d + z) * w + x;
                        long state = copy.block(index);
                        int full = layer == 0 ? BlockLayers.base(state) : BlockLayers.extra(state);
                        if (layer == 0 && !copy.tiles().isEmpty() && copy.tiles().containsKey(index)) {
                            if (!(Block.fromFullId(full) instanceof BlockEntityHolder<?> holder)) throw new SchematicCodec.UnsupportedState();
                            var data = NbtFiles.read(copy.tiles().get(index).bytes(), false).toBuilder()
                                    .putString("id", holder.getBlockEntityType()).putInt("x", x).putInt("y", y).putInt("z", z).build();
                            positions.putCompound(Integer.toString(indices.size()), NbtMap.builder().putCompound("block_entity_data", data).build());
                        }
                        indices.add(state == BlockLayers.SKIP || layer == 1 && full == 0 ? -1 : id(full));
                    }
                }
            }
            layers.add(new NbtList<>(NbtType.INT, indices));
        }
        var blocks = NbtMap.builder().putList("block_palette", NbtType.COMPOUND, entries)
                .putCompound("block_position_data", positions.build()).build();
        var structure = NbtMap.builder().putList("block_indices", NbtType.LIST, layers.get(0), layers.get(1))
                .putList("entities", NbtType.COMPOUND).putCompound("palette", NbtMap.builder().putCompound("default", blocks).build()).build();
        var root = NbtMap.builder().putInt("format_version", 1).putList("size", NbtType.INT, w, h, d)
                .putList("structure_world_origin", NbtType.INT, 0, 0, 0).putCompound("structure", structure).build();
        try (var writer = NbtUtils.createWriterLE(new BufferedOutputStream(Files.newOutputStream(file)))) {
            writer.writeTag(root);
        }
    }
}
