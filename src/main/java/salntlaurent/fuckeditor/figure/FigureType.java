package salntlaurent.fuckeditor.figure;

import java.util.Locale;

public enum FigureType {
    SPHERE, CYLINDER, PYRAMID;

    public String command() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Figure create(int x, int y, int z, int size, int height, boolean hollow) {
        if (size < 1 || height < 1) throw new IllegalArgumentException();
        return switch (this) {
            case SPHERE -> new Figure(this, x, y, z, size, Math.addExact(Math.multiplyExact(size, 2), 1), hollow);
            case CYLINDER -> new Figure(this, x, y, z, size, height, hollow);
            case PYRAMID -> new Figure(this, x, y, z, size - 1, size, hollow);
        };
    }
}
