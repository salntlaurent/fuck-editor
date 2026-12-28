package salntlaurent.fuckeditor.schematic;

import cn.nukkit.nbt.NBTIO;
import cn.nukkit.nbt.tag.CompoundTag;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtUtils;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

final class NbtFiles {
    private final ByteBuffer input;
    private int tags;

    private NbtFiles(byte[] data, boolean little) {
        input = ByteBuffer.wrap(data).order(little ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
    }

    static NbtMap read(byte[] data, boolean little) throws IOException {
        try {
            var check = new NbtFiles(data, little);
            if (check.input.get() != 10) throw new IOException();
            check.string();
            check.value(10, 0);
            if (check.input.hasRemaining()) throw new IOException();
            var stream = new ByteArrayInputStream(data);
            long budget = data.length * 4L + 1024;
            try (var reader = little ? NbtUtils.createReaderLE(stream, budget)
                    : NbtUtils.createReader(stream, budget)) {
                return (NbtMap) reader.readTag(64);
            }
        } catch (RuntimeException error) {
            throw new IOException(error);
        }
    }

    static CompoundTag convert(NbtMap map) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var out = NbtUtils.createWriter(bytes)) {
            out.writeTag(map);
        }
        return NBTIO.read(bytes.toByteArray());
    }

    private void skip(int count, int size) throws IOException {
        if (count < 0 || count > input.remaining() / size) throw new IOException();
        input.position(input.position() + count * size);
    }

    private void string() throws IOException {
        skip(Short.toUnsignedInt(input.getShort()), 1);
    }

    private void value(int type, int depth) throws IOException {
        if (depth > 60 || ++tags > 1_000_000) throw new IOException();
        switch (type) {
            case 1 -> skip(1, 1);
            case 2 -> skip(1, 2);
            case 3, 5 -> skip(1, 4);
            case 4, 6 -> skip(1, 8);
            case 7 -> skip(input.getInt(), 1);
            case 8 -> string();
            case 9 -> {
                int element = input.get();
                int count = input.getInt();
                if (count < 0 || element != 3 && count > 1_000_000 - tags) throw new IOException();
                if (element == 3) skip(count, 4);
                else for (int i = 0; i < count; i++) value(element, depth + 1);
            }
            case 10 -> {
                int child;
                while ((child = input.get()) != 0) {
                    string();
                    value(child, depth + 1);
                }
            }
            case 11 -> skip(input.getInt(), 4);
            case 12 -> skip(input.getInt(), 8);
            default -> throw new IOException();
        }
    }
}
