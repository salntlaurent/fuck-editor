package salntlaurent.fuckeditor.selection;

public record Bounds(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
    public long width() { return (long) maxX - minX + 1; }
    public long height() { return (long) maxY - minY + 1; }
    public long depth() { return (long) maxZ - minZ + 1; }

    public boolean fits(int volume, int chunks) {
        long columns = (long) (maxX >> 4) - (minX >> 4) + 1;
        long rows = (long) (maxZ >> 4) - (minZ >> 4) + 1;
        return columns * rows <= chunks && width() <= volume / height() / depth();
    }
}
