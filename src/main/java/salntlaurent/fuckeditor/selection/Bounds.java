package salntlaurent.fuckeditor.selection;

public record Bounds(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
    public long width() { return (long) maxX - minX + 1; }
    public long height() { return (long) maxY - minY + 1; }
    public long depth() { return (long) maxZ - minZ + 1; }

    public Bounds shift(int dx, int dy, int dz) {
        return new Bounds(Math.addExact(minX, dx), Math.addExact(minY, dy), Math.addExact(minZ, dz),
                Math.addExact(maxX, dx), Math.addExact(maxY, dy), Math.addExact(maxZ, dz));
    }

    public boolean contains(int x, int y, int z) {
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    public int index(int x, int y, int z) {
        return (int) (((y - minY) * depth() + z - minZ) * width() + x - minX);
    }

    public long chunks() {
        long columns = (long) (maxX >> 4) - (minX >> 4) + 1;
        long rows = (long) (maxZ >> 4) - (minZ >> 4) + 1;
        return columns * rows;
    }

    public boolean fits(int volume, int chunks) {
        return chunks() <= chunks && width() <= volume / height() / depth();
    }
}
