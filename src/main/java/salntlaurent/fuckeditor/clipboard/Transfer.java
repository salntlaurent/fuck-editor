package salntlaurent.fuckeditor.clipboard;

import salntlaurent.fuckeditor.selection.Bounds;

public record Transfer(Kind kind, Bounds area, Point anchor, Clipboard clipboard, int turns, boolean ignoreAir) {
    public enum Kind { COPY, CUT, PASTE }

    public static Transfer capture(Bounds area, Point anchor, Kind kind, boolean ignoreAir) {
        return new Transfer(kind, area, anchor, null, 0, ignoreAir);
    }

    public static Transfer paste(Clipboard clipboard, Point at, int turns) {
        return new Transfer(Kind.PASTE, clipboard.bounds(at, turns), at, clipboard, turns, false);
    }
}
