package salntlaurent.fuckeditor.history;

import salntlaurent.fuckeditor.engine.Plan;
import java.util.ArrayList;
import java.util.List;

public final class ChangeSet {
    private static final int PAGE_SIZE = 1024;
    private final int target;
    private final List<Plan.Section> sections = new ArrayList<>();
    private final List<int[]> states = new ArrayList<>();
    private int size;
    private int cursor;
    private int firstSection;

    public ChangeSet(int target) {
        this.target = target;
    }

    public int target() {
        return target;
    }

    public void record(Plan.Section section, int local, int previous) {
        Plan.Section last = sections.isEmpty() ? null : sections.getLast();
        if (last == null || last.x() != section.x() || last.y() != section.y() || last.z() != section.z()) {
            last = new Plan.Section(section.x(), section.y(), section.z(), new long[64]);
            sections.add(last);
        }
        last.mask()[local >>> 6] |= 1L << (local & 63);
        if (size % PAGE_SIZE == 0) states.add(new int[PAGE_SIZE]);
        states.getLast()[size % PAGE_SIZE] = previous;
        size++;
    }

    public Plan plan() {
        return new Plan(sections.subList(firstSection, sections.size()));
    }

    public int previous() {
        return states.get(cursor / PAGE_SIZE)[cursor % PAGE_SIZE];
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
        return 256L + sections.size() * 600L + states.size() * (PAGE_SIZE * Integer.BYTES + 32L);
    }
}
