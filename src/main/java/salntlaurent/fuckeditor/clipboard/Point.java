package salntlaurent.fuckeditor.clipboard;

import cn.nukkit.math.BlockFace;
import salntlaurent.fuckeditor.selection.Bounds;

public record Point(int x, int y, int z) {
    public Point step(BlockFace face) {
        return new Point(x + face.getXOffset(), y + face.getYOffset(), z + face.getZOffset());
    }

    public static Point base(Bounds b) {
        return new Point(b.minX() + (int) (b.width() - 1) / 2, b.minY(), b.minZ() + (int) (b.depth() - 1) / 2);
    }
}
