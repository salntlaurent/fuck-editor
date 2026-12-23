package salntlaurent.fuckeditor.history;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.UUID;

public final class History {
    public enum Action { EDIT, UNDO, REDO }

    private record Key(UUID player, int world) {}

    private static final class Steps {
        final ArrayDeque<ChangeSet> undo = new ArrayDeque<>();
        final ArrayDeque<ChangeSet> redo = new ArrayDeque<>();

        ArrayDeque<ChangeSet> stack(Action action) {
            return action == Action.REDO ? redo : undo;
        }

        boolean empty() {
            return undo.isEmpty() && redo.isEmpty();
        }
    }

    private final LinkedHashMap<Key, Steps> sessions = new LinkedHashMap<>(16, 0.75f, true);
    private final int depth;
    private final long budget;
    private long used;

    public History(int depth, long budget) {
        this.depth = depth;
        this.budget = budget;
    }

    public ChangeSet take(UUID player, int world, Action action) {
        Key key = new Key(player, world);
        Steps steps = sessions.get(key);
        if (steps == null) return null;
        ChangeSet entry = steps.stack(action).pollLast();
        if (entry != null) used -= entry.bytes();
        if (steps.empty()) sessions.remove(key);
        return entry;
    }

    public boolean finish(UUID player, int world, Action action, ChangeSet source, ChangeSet applied) {
        Key key = new Key(player, world);
        if (source != null && !source.empty()) push(key, action, source);
        if (applied.empty()) return true;
        Steps steps = sessions.get(key);
        if (action == Action.EDIT && steps != null) {
            while (!steps.redo.isEmpty()) used -= steps.redo.removeLast().bytes();
            if (steps.empty()) sessions.remove(key);
        }
        if (applied.bytes() > budget) return false;
        push(key, action == Action.UNDO ? Action.REDO : Action.UNDO, applied);
        return true;
    }

    private void push(Key key, Action action, ChangeSet entry) {
        Steps steps = sessions.computeIfAbsent(key, ignored -> new Steps());
        var stack = steps.stack(action);
        stack.addLast(entry);
        used += entry.bytes();
        if (stack.size() > depth) used -= stack.removeFirst().bytes();
        while (used > budget) {
            Steps oldest = sessions.firstEntry().getValue();
            var discard = oldest.undo.size() > oldest.redo.size() ? oldest.undo : oldest.redo;
            if (discard == stack && stack.size() == 1) {
                discard = stack == steps.undo ? steps.redo : steps.undo;
            }
            used -= discard.removeFirst().bytes();
            if (oldest.empty()) sessions.pollFirstEntry();
        }
    }
}
