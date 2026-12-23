package salntlaurent.fuckeditor.clipboard;

import cn.nukkit.Player;

public record Aim(Point hit, Point adjacent) {
    public static Aim trace(Player player, int range) {
        var direction = player.getDirectionVector();
        double dx = direction.x;
        double dy = direction.y;
        double dz = direction.z;
        double eye = player.y + player.getEyeHeight();
        int x = player.getFloorX();
        int y = (int) Math.floor(eye);
        int z = player.getFloorZ();
        int sx = dx > 0 ? 1 : -1;
        int sy = dy > 0 ? 1 : -1;
        int sz = dz > 0 ? 1 : -1;
        double tx = first(player.x, x, dx);
        double ty = first(eye, y, dy);
        double tz = first(player.z, z, dz);
        double stepX = Math.abs(1 / dx);
        double stepY = Math.abs(1 / dy);
        double stepZ = Math.abs(1 / dz);
        var level = player.getLevel();
        Point previous = new Point(x, y, z);
        while (Math.min(tx, Math.min(ty, tz)) <= range) {
            if (tx <= ty && tx <= tz) {
                x += sx;
                tx += stepX;
            } else if (ty <= tz) {
                y += sy;
                ty += stepY;
            } else {
                z += sz;
                tz += stepZ;
            }
            if (!level.isYInRange(y)) break;
            var chunk = level.getChunkIfLoaded(x >> 4, z >> 4);
            if (chunk == null) break;
            Point point = new Point(x, y, z);
            if (chunk.getFullBlock(x & 15, y, z & 15) != 0) return new Aim(point, previous);
            previous = point;
        }
        return new Aim(null, previous);
    }

    private static double first(double origin, int cell, double direction) {
        if (direction == 0) return Double.POSITIVE_INFINITY;
        return (cell + (direction > 0 ? 1 : 0) - origin) / direction;
    }
}
