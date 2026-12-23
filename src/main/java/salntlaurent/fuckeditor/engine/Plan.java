package salntlaurent.fuckeditor.engine;

import java.util.ArrayList;
import java.util.List;
import salntlaurent.fuckeditor.selection.Bounds;
import salntlaurent.fuckeditor.selection.Move;

public record Plan(List<Section> sections, BlockSnapshot snapshot) {
    public Plan(List<Section> sections) {
        this(sections, null);
    }

    static Plan prepare(Move move) {
        var sections = prepare(move.to(), Shape.SET).sections();
        sections.addAll(prepare(move.vacated(), Shape.SET).sections());
        return new Plan(sections, new MoveSnapshot(move));
    }

    public enum Shape { SET, WALLS, FACES }

    public record Section(int x, int y, int z, long[] mask) {}

    @FunctionalInterface
    public interface Row {
        int mask(int left, int right, int y, int z);
    }

    public static Plan prepare(Bounds b, Shape shape) {
        return prepare(b, (left, right, y, z) -> {
            int start = left & 15;
            int end = right & 15;
            boolean cap = shape == Shape.FACES && (y == b.minY() || y == b.maxY());
            if (shape == Shape.SET || cap || z == b.minZ() || z == b.maxZ()) {
                return (2 << end) - (1 << start);
            }
            return (left == b.minX() ? 1 << start : 0) | (right == b.maxX() ? 1 << end : 0);
        });
    }

    public static Plan prepare(Bounds b, Row row) {
        List<Section> sections = new ArrayList<>();
        for (int cx = b.minX() >> 4; cx <= b.maxX() >> 4; cx++) {
            for (int cz = b.minZ() >> 4; cz <= b.maxZ() >> 4; cz++) {
                for (int cy = b.minY() >> 4; cy <= b.maxY() >> 4; cy++) {
                    if (Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
                    long[] mask = new long[64];
                    boolean used = false;
                    int left = Math.max(b.minX(), cx << 4);
                    int right = Math.min(b.maxX(), (cx << 4) + 15);
                    for (int dy = 0; dy < 16; dy++) {
                        int y = (cy << 4) + dy;
                        if (y < b.minY() || y > b.maxY()) continue;
                        for (int dz = 0; dz < 16; dz++) {
                            int z = (cz << 4) + dz;
                            if (z < b.minZ() || z > b.maxZ()) continue;
                            long bits = row.mask(left, right, y, z);
                            mask[dy * 4 + dz / 4] |= bits << (16 * (dz % 4));
                            used |= bits != 0;
                        }
                    }
                    if (used) sections.add(new Section(cx, cy, cz, mask));
                }
            }
        }
        return new Plan(sections);
    }
}
