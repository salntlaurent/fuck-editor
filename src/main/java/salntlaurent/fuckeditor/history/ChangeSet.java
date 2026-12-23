package salntlaurent.fuckeditor.history;

import salntlaurent.fuckeditor.engine.Plan;
import salntlaurent.fuckeditor.selection.Move;
import salntlaurent.fuckeditor.world.TileData;
import java.util.Map;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;

public final class ChangeSet {
    private static final int PAGE_SIZE = 1024;
    private final int target;
    private final Move move;
    private final int stride;
    private int lastLocal = -1;
    private boolean shiftSelection = true;
    private final List<Plan.Section> sections = new ArrayList<>();
    private final List<long[]> states = new ArrayList<>();
    private record Tiles(TileData before, TileData after) {}
    private final Map<Integer, Tiles> tiles = new HashMap<>();
    private long tileBytes;
    private int size;
    private int cursor;
    private int firstSection;

    public ChangeSet(int target, Move move) {
        this(target, move, move != null);
    }

    public ChangeSet(int target, Move move, boolean variable) {
        this.target = target;
        this.move = move;
        this.stride = variable ? 2 : 1;
    }

    public boolean variable() {
        return stride == 2;
    }

    public ChangeSet replay() {
        return new ChangeSet(target, move, variable());
    }

    public long target() {
        return variable() ? states.get(cursor / PAGE_SIZE)[cursor % PAGE_SIZE * stride + 1] : target;
    }

    public Move move() {
        return move;
    }

    public Move selectionMove() {
        return shiftSelection ? move : null;
    }

    public void keepSelection() {
        shiftSelection = false;
    }

    public TileData previousTile() {
        var entry = tiles.isEmpty() ? null : tiles.get(cursor);
        return entry == null ? null : entry.before();
    }

    public TileData targetTile() {
        var entry = tiles.isEmpty() ? null : tiles.get(cursor);
        return entry == null ? null : entry.after();
    }

    public void record(Plan.Section section, int local, long previous, long next, TileData before, TileData after) {
        if (before != null || after != null) {
            tiles.put(size, new Tiles(before, after));
            tileBytes += 128L + (before == null ? 0 : before.size()) + (after == null ? 0 : after.size());
        }
        Plan.Section last = sections.isEmpty() ? null : sections.getLast();
        if (last == null || local <= lastLocal || last.x() != section.x() || last.y() != section.y() || last.z() != section.z()) {
            last = new Plan.Section(section.x(), section.y(), section.z(), new long[64]);
            sections.add(last);
        }
        last.mask()[local >>> 6] |= 1L << (local & 63);
        lastLocal = local;
        if (size % PAGE_SIZE == 0) states.add(new long[PAGE_SIZE * stride]);
        int offset = size % PAGE_SIZE * stride;
        states.getLast()[offset] = previous;
        if (variable()) states.getLast()[offset + 1] = next;
        size++;
    }

    public Plan plan() {
        return new Plan(sections.subList(firstSection, sections.size()));
    }

    public long previous() {
        return states.get(cursor / PAGE_SIZE)[cursor % PAGE_SIZE * stride];
    }

    public void advance() {
        cursor++;
    }

    public void finishSection() {
        firstSection++;
    }

    public boolean empty() {
        return cursor == size;
    }

    long bytes() {
        return tileBytes + 256L + sections.size() * 600L + states.size() * (PAGE_SIZE * stride * Long.BYTES + 32L);
    }
}
