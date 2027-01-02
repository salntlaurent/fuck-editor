package salntlaurent.fuckeditor.engine;

import java.util.List;

final class PlanCursor {
    private final List<Plan.Section> sections;
    private int section;
    private int word;
    private long bits;

    PlanCursor(List<Plan.Section> sections) {
        this.sections = sections;
        seek();
    }

    boolean done() {
        return section == sections.size();
    }

    Plan.Section section() {
        return sections.get(section);
    }

    int local() {
        return (word << 6) + Long.numberOfTrailingZeros(bits);
    }

    void advance() {
        bits &= bits - 1;
        if (bits != 0) return;
        word++;
        seek();
    }

    private void seek() {
        while (!done()) {
            long[] mask = section().mask();
            while (word < mask.length) {
                bits = mask[word];
                if (bits != 0) return;
                word++;
            }
            section++;
            word = 0;
        }
    }
}
