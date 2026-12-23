package salntlaurent.fuckeditor.schematic;

import salntlaurent.fuckeditor.clipboard.Clipboard;
import salntlaurent.fuckeditor.clipboard.Point;
import salntlaurent.fuckeditor.selection.Bounds;
import salntlaurent.fuckeditor.world.BlockLayers;
import salntlaurent.fuckeditor.world.TileData;
import cn.nukkit.nbt.NBTIO;
import java.util.HashMap;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

final class SchematicCodec {
    static final class UnsupportedState extends IOException {}
    record Data(Clipboard copy, String author, Instant created, int count) {}

    private static final int SINGLE_LAYER = 0x46455301;
    private static final int LAYERED = 0x46455302;
    private static final int WITH_TILES = 0x46455303;
    private static final int MAX_TILE = 1 << 20;
    private static final int MAX_TOTAL = 32 << 20;
    private final Map<Integer, Integer> states;
    private final int maxVolume;

    SchematicCodec(Map<Integer, Integer> states, int maxVolume) {
        this.states = states;
        this.maxVolume = maxVolume;
    }

    private int size(Bounds area) throws IOException {
        if (area.width() <= 0 || area.height() <= 0 || area.depth() <= 0
                || !area.fits(maxVolume, Integer.MAX_VALUE)) throw new IOException();
        return Math.toIntExact(area.width() * area.height() * area.depth());
    }

    void write(Path file, Clipboard copy, String author) throws IOException {
        Bounds area = copy.relativeBounds();
        int volume = size(area);
        var palette = new LinkedHashMap<Long, Integer>();
        boolean layered = !copy.tiles().isEmpty();
        for (int i = 0; i < volume; i++) {
            long full = copy.block(i);
            if (full == BlockLayers.SKIP || BlockLayers.extra(full) != 0) layered = true;
            palette.putIfAbsent(full, palette.size());
        }
        try (var out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(file))))) {
            out.writeInt(!copy.tiles().isEmpty() ? WITH_TILES : layered ? LAYERED : SINGLE_LAYER);
            out.writeUTF(author);
            out.writeLong(System.currentTimeMillis());
            out.writeInt((int) area.width());
            out.writeInt((int) area.height());
            out.writeInt((int) area.depth());
            out.writeInt(-area.minX());
            out.writeInt(-area.minY());
            out.writeInt(-area.minZ());
            out.writeInt(palette.size());
            for (long full : palette.keySet()) {
                writeLayer(out, BlockLayers.base(full));
                if (layered) writeLayer(out, full == BlockLayers.SKIP ? 0 : BlockLayers.extra(full));
            }
            for (int i = 0; i < volume; i++) {
                int index = palette.get(copy.block(i));
                if (palette.size() <= 256) out.writeByte(index);
                else if (palette.size() <= 65536) out.writeShort(index);
                else out.writeInt(index);
            }
            if (!copy.tiles().isEmpty()) {
                out.writeInt(copy.tiles().size());
                int total = 0;
                for (var entry : copy.tiles().entrySet()) {
                    int length = entry.getValue().size();
                    if (length > MAX_TILE || (total += length) > MAX_TOTAL) throw new IOException();
                    out.writeInt(entry.getKey());
                    out.writeInt(length);
                    out.write(entry.getValue().bytes());
                }
            }
        }
    }

    private void writeLayer(DataOutputStream out, int full) throws IOException {
        Integer fingerprint = full == BlockLayers.SKIP ? Integer.valueOf(0) : states.get(full);
        if (fingerprint == null) throw new UnsupportedState();
        out.writeInt(full);
        out.writeInt(fingerprint);
    }

    private int readLayer(DataInputStream in, boolean allowSkip) throws IOException {
        int full = in.readInt();
        int fingerprint = in.readInt();
        if (allowSkip && full == BlockLayers.SKIP && fingerprint == 0) return full;
        if (!Integer.valueOf(fingerprint).equals(states.get(full))) throw new IOException();
        return full;
    }

    Data read(Path file) throws IOException {
        try (var stream = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS);
             var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(stream)))) {
            int version = in.readInt();
            if (version != SINGLE_LAYER && version != LAYERED && version != WITH_TILES) throw new IOException();
            String author = in.readUTF();
            long time = in.readLong();
            if (author.isBlank() || author.length() > 64 || author.chars().anyMatch(Character::isISOControl)
                    || author.contains("§") || time < 0) throw new IOException();
            int width = in.readInt();
            int height = in.readInt();
            int depth = in.readInt();
            if (width <= 0 || height <= 0 || depth <= 0) throw new IOException();
            Bounds area = new Bounds(0, 0, 0, width - 1, height - 1, depth - 1);
            int volume = size(area);
            Point anchor = new Point(in.readInt(), in.readInt(), in.readInt());
            if (!area.contains(anchor.x(), anchor.y(), anchor.z())) throw new IOException();
            int length = in.readInt();
            if (length < 1 || length > volume || length > 1_000_000) throw new IOException();
            long[] palette = new long[length];
            for (int i = 0; i < length; i++) {
                int base = readLayer(in, version != SINGLE_LAYER);
                int extra = version != SINGLE_LAYER ? readLayer(in, false) : 0;
                if (extra != 0 && base == BlockLayers.SKIP) throw new IOException();
                palette[i] = base == BlockLayers.SKIP ? BlockLayers.SKIP : BlockLayers.of(base, extra);
            }
            long[] blocks = new long[volume];
            int count = 0;
            for (int i = 0; i < volume; i++) {
                int index = length <= 256 ? in.readUnsignedByte() : length <= 65536 ? in.readUnsignedShort() : in.readInt();
                if (index < 0 || index >= length) throw new IOException();
                blocks[i] = palette[index];
                if (blocks[i] > 0) count++;
            }
            var tiles = new HashMap<Integer, TileData>();
            if (version == WITH_TILES) {
                int entries = in.readInt();
                if (entries < 0 || entries > volume) throw new IOException();
                int total = 0;
                for (int i = 0; i < entries; i++) {
                    int index = in.readInt();
                    int bytes = in.readInt();
                    if (index < 0 || index >= volume || blocks[index] <= 0 || tiles.containsKey(index)
                            || bytes < 1 || bytes > MAX_TILE || (total += bytes) > MAX_TOTAL) throw new IOException();
                    byte[] data = new byte[bytes];
                    in.readFully(data);
                    NbtFiles.read(data, false);
                    tiles.put(index, TileData.from(NBTIO.read(data)));
                }
            }
            if (in.read() != -1) throw new IOException();
            return new Data(new Clipboard(area, anchor, blocks, tiles), author, Instant.ofEpochMilli(time), count);
        }
    }
}
