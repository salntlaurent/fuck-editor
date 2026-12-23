package salntlaurent.fuckeditor.selection;

import cn.nukkit.math.BlockFace;

public record Move(Bounds from, Bounds to) {
    public static Move of(Bounds from, BlockFace face, int distance) {
        return new Move(from, from.shift(face.getXOffset() * distance, face.getYOffset() * distance,
                face.getZOffset() * distance));
    }

    public Move reverse() {
        return new Move(to, from);
    }

    public long chunks() {
        long overlapX = Math.max(0, (Math.min(from.maxX(), to.maxX()) >> 4) - (Math.max(from.minX(), to.minX()) >> 4) + 1);
        long overlapZ = Math.max(0, (Math.min(from.maxZ(), to.maxZ()) >> 4) - (Math.max(from.minZ(), to.minZ()) >> 4) + 1);
        return from.chunks() + to.chunks() - overlapX * overlapZ;
    }

    public Bounds vacated() {
        return new Bounds(
                to.maxX() < from.maxX() ? Math.max(from.minX(), to.maxX() + 1) : from.minX(),
                to.maxY() < from.maxY() ? Math.max(from.minY(), to.maxY() + 1) : from.minY(),
                to.maxZ() < from.maxZ() ? Math.max(from.minZ(), to.maxZ() + 1) : from.minZ(),
                to.minX() > from.minX() ? Math.min(from.maxX(), to.minX() - 1) : from.maxX(),
                to.minY() > from.minY() ? Math.min(from.maxY(), to.minY() - 1) : from.maxY(),
                to.minZ() > from.minZ() ? Math.min(from.maxZ(), to.minZ() - 1) : from.maxZ());
    }
}
