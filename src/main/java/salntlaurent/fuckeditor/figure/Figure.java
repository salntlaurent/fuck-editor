package salntlaurent.fuckeditor.figure;

import salntlaurent.fuckeditor.engine.Plan;
import salntlaurent.fuckeditor.selection.Bounds;

public record Figure(FigureType type, int x, int y, int z, int radius, int height, boolean hollow) implements Plan.Row {
    public Bounds bounds() {
        int base = type == FigureType.SPHERE ? Math.subtractExact(y, radius) : y;
        return new Bounds(Math.subtractExact(x, radius), base, Math.subtractExact(z, radius),
                Math.addExact(x, radius), Math.addExact(base, height - 1), Math.addExact(z, radius));
    }

    private int halfWidth(int dy, int dz) {
        if (type != FigureType.SPHERE && (dy < 0 || dy >= height)) return -1;
        if (type == FigureType.PYRAMID) {
            int extent = radius - dy;
            return Math.abs(dz) <= extent ? extent : -1;
        }
        long square = (long) radius * (radius + 1L) - (long) dz * dz;
        if (type == FigureType.SPHERE) square -= (long) dy * dy;
        return square < 0 ? -1 : (int) Math.sqrt(square);
    }

    private int span(int left, int right, int extent) {
        if (extent < 0) return 0;
        int start = Math.max(left, x - extent);
        int end = Math.min(right, x + extent);
        return start > end ? 0 : (2 << (end & 15)) - (1 << (start & 15));
    }

    @Override
    public int mask(int left, int right, int worldY, int worldZ) {
        int dy = worldY - y;
        int dz = worldZ - z;
        int width = halfWidth(dy, dz);
        int outer = span(left, right, width);
        if (!hollow || outer == 0 || width == 0) return outer;
        int inner = Math.min(width - 1, Math.min(halfWidth(dy - 1, dz), halfWidth(dy + 1, dz)));
        inner = Math.min(inner, Math.min(halfWidth(dy, dz - 1), halfWidth(dy, dz + 1)));
        return outer & ~span(left, right, inner);
    }
}
