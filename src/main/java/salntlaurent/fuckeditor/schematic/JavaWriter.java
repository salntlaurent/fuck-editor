package salntlaurent.fuckeditor.schematic;

import org.cloudburstmc.nbt.*;
import salntlaurent.fuckeditor.clipboard.Clipboard;
import salntlaurent.fuckeditor.world.BlockLayers;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPOutputStream;

final class JavaWriter {
    private final JavaPalette direct;
    private final ImportPalette palette;
    private final Map<Long, Integer> ids = new HashMap<>();
    private final Map<String, Integer> names = new LinkedHashMap<>();
    private final List<NbtMap> tiles = new ArrayList<>();
    private int w, h, d, volume, count;
    private final int version;

    JavaWriter(JavaPalette direct, ImportPalette palette) {
        this.direct = direct;
        this.palette = palette;
        version = direct == null ? 3465 : direct.version;
        names.put("minecraft:air", 0);
        ids.put(0L, 0);
        ids.put(BlockLayers.SKIP, 0);
    }

    void write(Path path, Clipboard copy, String target, String author) throws IOException {
        boolean sponge = target.endsWith(".schem");
        var area = copy.relativeBounds();
        w = (int) area.width();
        h = (int) area.height();
        d = (int) area.depth();
        volume = w * h * d;
        for (int i = 0; i < volume; i++) {
            long full = copy.block(i);
            if (full <= 0) continue;
            count++;
            if (ids.containsKey(full)) continue;
            String name = direct == null ? JavaPalette.translate(palette, full) : direct.state(full);
            ids.put(full, names.computeIfAbsent(name, key -> names.size()));
        }
        if (names.size() > 65536) throw new SchematicCodec.UnsupportedState();
        if (direct != null) {
            direct.tiles.forEach((index, data) -> tile(index, data, sponge));
        } else {
            for (var entry : copy.tiles().entrySet()) {
                int index = entry.getKey();
                String state = JavaPalette.translate(palette, copy.block(index));
                var data = JavaTiles.convert(state.split("\\[", 2)[0], entry.getValue());
                if (data != null) tile(index, data, sponge);
            }
        }
        var root = sponge ? sponge(copy) : litematic(copy, author, target);
        try (var writer = NbtUtils.createWriter(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(path))))) {
            writer.writeTag(root);
        }
    }

    private void tile(int index, NbtMap data, boolean sponge) {
        int x = index % w, y = index / w / d, z = index / w % d;
        var tag = data.toBuilder();
        if (sponge) {
            tag.remove("id");
            tiles.add(NbtMap.builder().putString("Id", data.getString("id"))
                    .putIntArray("Pos", new int[]{x,y,z}).putCompound("Data", tag.build()).build());
        } else {
            tiles.add(tag.putInt("x", x).putInt("y", y).putInt("z", z).build());
        }
    }

    private NbtMap sponge(Clipboard copy) throws IOException {
        if (Math.max(w, Math.max(h, d)) > 65535) throw new SchematicCodec.UnsupportedState();
        var entries = NbtMap.builder();
        names.forEach(entries::putInt);
        var bytes = new ByteArrayOutputStream(volume);
        for (int i = 0; i < volume; i++) {
            int id = ids.get(copy.block(i));
            while (id >= 128) {
                bytes.write((id & 127) | 128);
                id >>>= 7;
            }
            bytes.write(id);
        }
        var blocks = NbtMap.builder().putCompound("Palette", entries.build()).putByteArray("Data", bytes.toByteArray())
                .putList("BlockEntities", NbtType.COMPOUND, tiles).build();
        var area = copy.relativeBounds();
        var schematic = NbtMap.builder().putInt("Version", 3).putInt("DataVersion", version)
                .putShort("Width", (short) w).putShort("Height", (short) h).putShort("Length", (short) d)
                .putIntArray("Offset", new int[]{area.minX(), area.minY(), area.minZ()}).putCompound("Blocks", blocks).build();
        return NbtMap.builder().putCompound("Schematic", schematic).build();
    }

    private static NbtMap vector(int x, int y, int z) {
        return NbtMap.builder().putInt("x", x).putInt("y", y).putInt("z", z).build();
    }

    private NbtMap litematic(Clipboard copy, String author, String target) throws IOException {
        int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(names.size() - 1));
        long[] packed = new long[Math.toIntExact(((long) volume * bits + 63) / 64)];
        for (int i = 0; i < volume; i++) {
            long value = ids.get(copy.block(i));
            long bit = (long) i * bits;
            int word = (int) (bit >>> 6), shift = (int) (bit & 63);
            packed[word] |= value << shift;
            if (shift + bits > 64) packed[word + 1] |= value >>> (64 - shift);
        }
        var entries = new ArrayList<NbtMap>();
        for (String state : names.keySet()) entries.add(JavaPalette.entry(state));
        var size = vector(w,h,d);
        var area = copy.relativeBounds();
        var region = NbtMap.builder().putCompound("Size", size).putCompound("Position", vector(area.minX(), area.minY(), area.minZ()))
                .putList("BlockStatePalette", NbtType.COMPOUND, entries).putLongArray("BlockStates", packed)
                .putList("TileEntities", NbtType.COMPOUND, tiles).putList("Entities", NbtType.COMPOUND)
                .putList("PendingBlockTicks", NbtType.COMPOUND).putList("PendingFluidTicks", NbtType.COMPOUND).build();
        long now = System.currentTimeMillis();
        var meta = NbtMap.builder().putString("Name", target.substring(0, target.lastIndexOf('.'))).putString("Author", author)
                .putString("Description", "").putInt("RegionCount", 1).putInt("TotalVolume", volume).putInt("TotalBlocks", count)
                .putCompound("EnclosingSize", size).putLong("TimeCreated", now).putLong("TimeModified", now).build();
        return NbtMap.builder().putInt("Version", 6).putInt("SubVersion", 1).putInt("MinecraftDataVersion", version)
                .putCompound("Metadata", meta).putCompound("Regions", NbtMap.builder().putCompound("main", region).build()).build();
    }
}
