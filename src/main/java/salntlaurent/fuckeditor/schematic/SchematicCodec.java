package salntlaurent.fuckeditor.schematic;

import salntlaurent.fuckeditor.clipboard.Clipboard;
import salntlaurent.fuckeditor.clipboard.Point;
import salntlaurent.fuckeditor.selection.Bounds;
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

    private static final int MAGIC = 0x46455301;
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
        var palette = new LinkedHashMap<Integer, Integer>();
        for (int i = 0; i < volume; i++) {
            int full = copy.block(i);
            if (!states.containsKey(full)) throw new UnsupportedState();
            palette.putIfAbsent(full, palette.size());
        }
        try (var out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(file))))) {
            out.writeInt(MAGIC);
            out.writeUTF(author);
            out.writeLong(System.currentTimeMillis());
            out.writeInt((int) area.width());
            out.writeInt((int) area.height());
            out.writeInt((int) area.depth());
            out.writeInt(-area.minX());
            out.writeInt(-area.minY());
            out.writeInt(-area.minZ());
            out.writeInt(palette.size());
            for (int full : palette.keySet()) {
                out.writeInt(full);
                out.writeInt(states.get(full));
            }
            for (int i = 0; i < volume; i++) {
                int index = palette.get(copy.block(i));
                if (palette.size() <= 256) out.writeByte(index);
                else if (palette.size() <= 65536) out.writeShort(index);
                else out.writeInt(index);
            }
        }
    }

    Data read(Path file) throws IOException {
        try (var stream = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS);
             var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(stream)))) {
            if (in.readInt() != MAGIC) throw new IOException();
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
            if (length < 1 || length > volume || length > states.size()) throw new IOException();
            int[] palette = new int[length];
            for (int i = 0; i < length; i++) {
                int full = in.readInt();
                int fingerprint = in.readInt();
                if (!Integer.valueOf(fingerprint).equals(states.get(full))) throw new IOException();
                palette[i] = full;
            }
            int[] blocks = new int[volume];
            int count = 0;
            for (int i = 0; i < volume; i++) {
                int index = length <= 256 ? in.readUnsignedByte() : length <= 65536 ? in.readUnsignedShort() : in.readInt();
                if (index < 0 || index >= length) throw new IOException();
                blocks[i] = palette[index];
                if (blocks[i] != 0) count++;
            }
            if (in.read() != -1) throw new IOException();
            return new Data(new Clipboard(area, anchor, blocks), author, Instant.ofEpochMilli(time), count);
        }
    }
}
