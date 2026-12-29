package salntlaurent.fuckeditor.schematic;

import org.cloudburstmc.nbt.NbtMap;
import salntlaurent.fuckeditor.clipboard.Clipboard;
import salntlaurent.fuckeditor.clipboard.Point;
import salntlaurent.fuckeditor.selection.Bounds;
import salntlaurent.fuckeditor.world.BlockLayers;
import salntlaurent.fuckeditor.world.TileData;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPInputStream;

final class StructureImport {
    record Result(Clipboard copy, int skipped, int count) {}
    private final ImportPalette palette;
    private final int limit;
    private Bounds area;
    private long[] blocks;
    private final Map<Integer, TileData> tiles = new HashMap<>();

    private final JavaPalette direct;

    StructureImport(ImportPalette palette, int limit) {
        this(palette, limit, null);
    }

    StructureImport(ImportPalette palette, int limit, JavaPalette direct) {
        this.direct = direct;
        this.palette = palette;
        this.limit = limit;
    }

    Result read(Path file, long maxBytes) throws IOException {
        boolean bedrock = file.toString().toLowerCase(Locale.ROOT).endsWith(".mcstructure");
        try (var stream = new BufferedInputStream(Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS))) {
            stream.mark(2);
            boolean gzip = stream.read() == 31 && stream.read() == 139;
            stream.reset();
            try (InputStream decoded = gzip ? new GZIPInputStream(stream) : stream) {
                byte[] bytes = readBytes(decoded, gzip, Files.size(file), maxBytes);
                var root = NbtFiles.read(bytes, bedrock);
                if (file.toString().toLowerCase(Locale.ROOT).endsWith(".litematic")) {
                    return new LitematicImport(palette, limit, direct).read(root);
                }
                if (bedrock) bedrock(root);
                else sponge(root.containsKey("Schematic") ? root.getCompound("Schematic") : root);
            }
        }
        int skipped = 0;
        int count = 0;
        for (long block : blocks) {
            if (block == BlockLayers.SKIP) skipped++;
            else if (block != 0) count++;
        }
        if (count == 0) throw new IOException();
        return new Result(new Clipboard(area, Point.base(area), blocks, tiles), skipped, count);
    }

    private static byte[] readBytes(InputStream input, boolean gzip, long size, long maxBytes) throws IOException {
        if (size > maxBytes) throw new IOException();
        int capacity = Integer.MAX_VALUE - 8;
        if (gzip) {
            int limit = (int) Math.min(capacity, Math.max(64L << 20, maxBytes));
            byte[] data = input.readNBytes(limit);
            if (input.read() != -1) throw new IOException();
            return data;
        }
        if (size > capacity) throw new IOException();
        byte[] data = new byte[(int) size];
        if (input.readNBytes(data, 0, data.length) != data.length || input.read() != -1) throw new IOException();
        return data;
    }

    private void allocate(int w, int h, int d) throws IOException {
        if (w <= 0 || h <= 0 || d <= 0 || w > limit / h / d) throw new IOException();
        area = new Bounds(0, 0, 0, w - 1, h - 1, d - 1);
        blocks = new long[w * h * d];
    }

    private void sponge(NbtMap root) throws IOException {
        if (direct != null) direct.version(root.getInt("DataVersion"));
        int version = root.getInt("Version");
        if (version < 1 || version > 3) throw new IOException();
        NbtMap section = version == 3 ? root.getCompound("Blocks") : root;
        byte[] encoded = section.getByteArray(version == 3 ? "Data" : "BlockData");
        int width = Short.toUnsignedInt(root.getShort("Width"));
        int height = Short.toUnsignedInt(root.getShort("Height"));
        int depth = Short.toUnsignedInt(root.getShort("Length"));
        if ((long) width * height * depth > encoded.length) throw new IOException();
        allocate(width, height, depth);
        var ids = new HashMap<Integer, Long>();
        var entries = section.getCompound("Palette");
        if (entries.isEmpty() || entries.size() > 65536) throw new IOException();
        for (String name : entries.keySet()) {
            int id = entries.getInt(name);
            if (id < 0 || ids.put(id, direct == null ? palette.javaBlock(name) : direct.id(name)) != null) throw new IOException();
        }
        var input = new ByteArrayInputStream(encoded);
        for (int i = 0; i < blocks.length; i++) {
            Long state = ids.get(varint(input));
            if (state == null) throw new IOException();
            blocks[i] = state;
        }
        if (input.available() != 0) throw new IOException();
        if (section.get(version == 1 ? "TileEntities" : "BlockEntities") instanceof List<?> entities) {
            for (var value : entities) {
                var tag = (NbtMap) value;
                int[] pos = tag.getIntArray("Pos");
                if (pos.length != 3 || !area.contains(pos[0], pos[1], pos[2])) throw new IOException();
                int index = area.index(pos[0], pos[1], pos[2]);
                var data = version == 3 ? tag.getCompound("Data") : tag;
                if (direct != null) direct.tile(index, tag.getString("Id", tag.getString("id")), data);
                else tile(index, data, true);
            }
        }
    }

    private static int varint(InputStream in) throws IOException {
        int id = 0;
        for (int shift = 0; shift <= 28; shift += 7) {
            int b = in.read();
            if (b < 0 || shift == 28 && b > 7) throw new IOException();
            id |= (b & 127) << shift;
            if (b < 128) return id;
        }
        throw new IOException();
    }

    private void bedrock(NbtMap root) throws IOException {
        if (root.getInt("format_version") != 1) throw new IOException();
        var size = (List<?>) root.get("size");
        if (size.size() != 3) throw new IOException();
        var structure = root.getCompound("structure");
        var data = structure.getCompound("palette").getCompound("default");
        var entries = (List<?>) data.get("block_palette");
        if (entries.size() > 65536) throw new IOException();
        int[] ids = new int[entries.size()];
        for (int i = 0; i < ids.length; i++) ids[i] = palette.bedrock((NbtMap) entries.get(i));
        var layers = (List<?>) structure.get("block_indices");
        if (layers.size() < 1 || layers.size() > 2) throw new IOException();
        var first = (List<?>) layers.getFirst();
        var second = layers.size() == 2 ? (List<?>) layers.get(1) : List.of();
        if (first.isEmpty() || !second.isEmpty() && second.size() != first.size()) throw new IOException();
        int width = (int) size.get(0), height = (int) size.get(1), depth = (int) size.get(2);
        if (width <= 0 || height <= 0 || depth <= 0 || width > first.size() / height / depth
                || width * height * depth != first.size()) throw new IOException();
        allocate(width, height, depth);
        for (int i = 0; i < blocks.length; i++) {
            int base = (int) first.get(i);
            int extra = second.isEmpty() ? -1 : (int) second.get(i);
            if (base < -1 || base >= ids.length || extra < -1 || extra >= ids.length) throw new IOException();
            blocks[index(i)] = base < 0 || ids[base] < 0 || extra >= 0 && ids[extra] < 0
                    ? BlockLayers.SKIP : BlockLayers.of(ids[base], extra < 0 ? 0 : ids[extra]);
        }
        var positions = data.getCompound("block_position_data");
        for (String key : positions.keySet()) {
            int i = Integer.parseInt(key);
            if (i < 0 || i >= blocks.length) throw new IOException();
            var pos = positions.getCompound(key);
            if (pos.containsKey("block_entity_data")) tile(index(i), pos.getCompound("block_entity_data"), false);
        }
    }

    private int index(int i) {
        int depth = (int) area.depth();
        int height = (int) area.height();
        return area.index(i / depth / height, i / depth % height, i % depth);
    }

    private void tile(int i, NbtMap tag, boolean java) throws IOException {
        if (blocks[i] > 0 && tiles.put(i, ImportedTiles.convert(tag, java)) != null) throw new IOException();
    }
}
