package salntlaurent.fuckeditor.schematic;

import org.cloudburstmc.nbt.NbtMap;
import salntlaurent.fuckeditor.clipboard.Clipboard;
import salntlaurent.fuckeditor.clipboard.Point;
import salntlaurent.fuckeditor.selection.Bounds;
import salntlaurent.fuckeditor.world.BlockLayers;
import salntlaurent.fuckeditor.world.TileData;

import java.io.IOException;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

final class LitematicImport {
    private final ImportPalette palette;
    private final int limit;
    private final Map<Integer, TileData> tiles = new HashMap<>();
    private final BitSet skipped = new BitSet();
    private Bounds area;
    private long[] blocks;

    private final JavaPalette direct;

    LitematicImport(ImportPalette palette, int limit, JavaPalette direct) {
        this.direct = direct;
        this.palette = palette;
        this.limit = limit;
    }

    StructureImport.Result read(NbtMap root) throws IOException {
        if (direct != null) direct.version(root.getInt("MinecraftDataVersion"));
        var regions = root.getCompound("Regions");
        if (root.getInt("Version") < 2 || regions.isEmpty() || regions.size() > 4096) throw new IOException();
        long work = 0;
        for (String name : regions.keySet()) {
            Bounds region = bounds(regions.getCompound(name));
            if (!region.fits(limit, Integer.MAX_VALUE)) throw new IOException();
            work += region.width() * region.depth() * region.height();
            area = area == null ? region : union(area, region);
            if (work > 4L * limit || !area.fits(limit, Integer.MAX_VALUE)) throw new IOException();
        }
        blocks = new long[Math.toIntExact(area.width() * area.depth() * area.height())];
        Arrays.fill(blocks, BlockLayers.SKIP);
        for (String name : regions.keySet()) {
            var region = regions.getCompound(name);
            decode(region, bounds(region));
        }
        int count = 0;
        for (long block : blocks) if (block > 0) count++;
        if (count == 0) throw new IOException();
        var copy = new Clipboard(area, Point.base(area), blocks, tiles);
        return new StructureImport.Result(copy, skipped.cardinality(), count);
    }

    private static Bounds union(Bounds a, Bounds b) {
        return new Bounds(Math.min(a.minX(), b.minX()), Math.min(a.minY(), b.minY()), Math.min(a.minZ(), b.minZ()),
                Math.max(a.maxX(), b.maxX()), Math.max(a.maxY(), b.maxY()), Math.max(a.maxZ(), b.maxZ()));
    }

    private static Bounds bounds(NbtMap region) throws IOException {
        var pos = region.getCompound("Position");
        var size = region.getCompound("Size");
        int x = pos.getInt("x"), y = pos.getInt("y"), z = pos.getInt("z");
        int x2 = end(x, size.getInt("x"));
        int y2 = end(y, size.getInt("y"));
        int z2 = end(z, size.getInt("z"));
        return new Bounds(Math.min(x, x2), Math.min(y, y2), Math.min(z, z2),
                Math.max(x, x2), Math.max(y, y2), Math.max(z, z2));
    }

    private static int end(int pos, int size) throws IOException {
        if (size == 0) throw new IOException();
        return Math.addExact(pos, size - Integer.signum(size));
    }

    private long[] palette(NbtMap region) throws IOException {
        var entries = (List<?>) region.get("BlockStatePalette");
        if (entries.isEmpty() || entries.size() > 65536) throw new IOException();
        long[] states = new long[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            var entry = (NbtMap) entries.get(i);
            String name = entry.getString("Name");
            var props = entry.getCompound("Properties");
            if (!props.isEmpty()) {
                var suffix = new StringJoiner(",", "[", "]");
                props.forEach((key, value) -> suffix.add(key + "=" + value));
                name += suffix;
            }
            states[i] = direct == null ? palette.javaBlock(name) : direct.id(name);
        }
        return states;
    }

    private void decode(NbtMap region, Bounds box) throws IOException {
        int width = (int) box.width();
        int depth = (int) box.depth();
        int volume = width * depth * (int) box.height();
        long[] states = palette(region);
        long[] packed = region.getLongArray("BlockStates");
        int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(states.length - 1));
        BitSet placed = new BitSet(volume);
        if (packed.length != ((long) volume * bits + 63) / 64) throw new IOException();
        for (int i = 0; i < volume; i++) {
            long bit = (long) i * bits;
            int word = (int) (bit >>> 6);
            int shift = (int) (bit & 63);
            long value = packed[word] >>> shift;
            if (shift + bits > 64) value |= packed[word + 1] << (64 - shift);
            int id = (int) (value & ((1L << bits) - 1));
            if (id >= states.length) throw new IOException();
            int index = area.index(box.minX() + i % width, box.minY() + i / width / depth, box.minZ() + i / width % depth);
            if (states[id] == BlockLayers.SKIP || states[id] == 0 && blocks[index] > 0) {
                if (blocks[index] == BlockLayers.SKIP) skipped.set(index);
                continue;
            }
            skipped.clear(index);
            blocks[index] = states[id];
            if (states[id] > 0) placed.set(i);
            tiles.remove(index);
            if (direct != null) direct.tiles.remove(index);
        }
        if (region.get("TileEntities") instanceof List<?> entities) {
            for (Object value : entities) {
                var tag = (NbtMap) value;
                int x = tag.getInt("x"), y = tag.getInt("y"), z = tag.getInt("z");
                if (x < 0 || x >= width || y < 0 || y >= box.height() || z < 0 || z >= depth) throw new IOException();
                int index = area.index(box.minX() + x, box.minY() + y, box.minZ() + z);
                if (!placed.get((y * depth + z) * width + x)) continue;
                if (direct != null) direct.tile(index, tag.getString("id"), tag);
                else tiles.put(index, ImportedTiles.convert(tag, true));
            }
        }
    }
}
