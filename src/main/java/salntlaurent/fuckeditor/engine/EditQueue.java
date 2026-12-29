package salntlaurent.fuckeditor.engine;

import cn.nukkit.Player;
import cn.nukkit.Server;
import java.util.ArrayDeque;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.function.Supplier;
import java.util.function.Consumer;
import salntlaurent.fuckeditor.Main;
import salntlaurent.fuckeditor.brush.Terrain;
import salntlaurent.fuckeditor.clipboard.Clipboard;
import salntlaurent.fuckeditor.clipboard.Transfer;
import salntlaurent.fuckeditor.config.Messages;
import salntlaurent.fuckeditor.config.Settings;
import salntlaurent.fuckeditor.figure.Figure;
import salntlaurent.fuckeditor.history.History;
import salntlaurent.fuckeditor.selection.Bounds;
import salntlaurent.fuckeditor.selection.Move;
import salntlaurent.fuckeditor.selection.Selections;

public final class EditQueue implements Runnable {
    private final ArrayDeque<EditJob> jobs = new ArrayDeque<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("FuckEditor-plan").factory());
    private final Messages messages;
    private final Settings settings;
    private final History history;
    private final Selections selections;

    public EditQueue(Settings settings, Messages messages, Selections selections) {
        this.selections = selections;
        this.settings = settings;
        this.messages = messages;
        history = new History(settings.historyDepth(), settings.historyBytes());
    }

    public void submit(Player player, Bounds area, Plan.Shape shape, int target, String name) {
        submit(player, area, () -> Plan.prepare(area, shape), target, name, "start", selections.ignoresAir(player));
    }

    private boolean outsideWorld(Player player, Bounds area) {
        var level = player.getLevel();
        return !level.isYInRange(area.minY()) || !level.isYInRange(area.maxY())
                || area.minX() < -30000000 || area.minZ() < -30000000 || area.maxX() >= 30000000 || area.maxZ() >= 30000000;
    }

    public void figure(Player player, Figure figure, int target, String name) {
        Bounds area = figure.bounds();
        if (outsideWorld(player, area)) {
            messages.send(player, "figure-outside");
            return;
        }
        submit(player, area, () -> Plan.prepare(area, figure), target, name, "figure-start", false);
    }

    private void submit(Player player, Bounds area, Supplier<Plan> prepare, int target, String name, String start, boolean ignoreAir) {
        if (canEdit(player, area, "height")) {
            var plan = CompletableFuture.supplyAsync(prepare, worker);
            jobs.add(new EditJob(player.getUniqueId(), player.getLevel().getId(), target, plan, ignoreAir));
            messages.send(player, start, "block", name);
        }
    }

    public void destroy(Player player, Bounds area, java.util.function.IntPredicate filter, String name) {
        if (area.chunks() > settings.destroyChunks()) {
            messages.send(player, "destroy-limit", "chunks", settings.destroyChunks());
        } else if (canEdit(player, area, "height")) {
            var plan = CompletableFuture.supplyAsync(() -> Plan.prepare(area, Plan.Shape.SET), worker);
            jobs.add(new EditJob(player.getUniqueId(), player.getLevel().getId(), plan, filter));
            messages.send(player, "destroy-start", "block", name, "chunks", area.chunks());
        }
    }

    public void move(Player player, Move move) {
        var level = player.getLevel();
        if (outsideWorld(player, move.to())) {
            messages.send(player, "move-outside");
        } else if (canEdit(player, move.from(), move.chunks(), 2)) {
            var plan = CompletableFuture.supplyAsync(() -> Plan.prepare(move), worker);
            jobs.add(new EditJob(player.getUniqueId(), level.getId(), move, plan));
            messages.send(player, "move-start");
        }
    }

    public boolean transfer(Player player, Transfer transfer, Consumer<Clipboard> store) {
        var area = transfer.area();
        if (!canEdit(player, area, "paste-outside")) return false;
        var plan = CompletableFuture.supplyAsync(() -> ClipboardSnapshot.prepare(transfer, store), worker);
        jobs.add(new EditJob(player.getUniqueId(), player.getLevel().getId(), transfer.kind(), plan));
        messages.send(player, switch (transfer.kind()) {
            case COPY -> "copy-start";
            case CUT -> "cut-start";
            case PASTE -> "paste-start";
        });
        return true;
    }

    public void brush(Player player, Terrain terrain) {
        var area = terrain.area();
        if (!canEdit(player, area, "height")) return;
        var plan = CompletableFuture.supplyAsync(() -> new Plan(Plan.prepare(area, Plan.Shape.SET).sections(),
                new TerrainSnapshot(terrain, worker)), worker);
        jobs.add(new EditJob(player.getUniqueId(), player.getLevel().getId(), plan));
    }

    private boolean canEdit(Player player, Bounds area, String outside) {
        if (outsideWorld(player, area)) {
            messages.send(player, outside);
            return false;
        }
        return canEdit(player, area, area.chunks(), 1);
    }

    private boolean canEdit(Player player, Bounds area, long chunks, int layers) {
        if (!available(player)) return false;
        long sections = chunks * ((area.maxY() >> 4) - (area.minY() >> 4) + 1L);
        long maskBytes = sections * 64 * Long.BYTES;
        if (!area.fits(Integer.MAX_VALUE - 8, Integer.MAX_VALUE)
                || (maskBytes + area.width() * area.height() * area.depth() * Long.BYTES) * layers > Runtime.getRuntime().maxMemory()) {
            messages.send(player, "edit-capacity");
            return false;
        }
        if (!area.fits(settings.warnVolume(), settings.warnChunks()) || chunks > settings.warnChunks()) {
            messages.send(player, "edit-warning", "volume", area.width() * area.height() * area.depth(), "chunks", chunks);
        }
        return true;
    }

    public boolean available(Player player) {
        if (jobs.stream().anyMatch(job -> job.owner.equals(player.getUniqueId()))) {
            messages.send(player, "busy");
            return false;
        }
        if (jobs.size() >= settings.maxJobs()) {
            messages.send(player, "queue");
            return false;
        }
        return true;
    }

    public void replay(Player player, History.Action action) {
        if (!available(player)) return;
        int world = player.getLevel().getId();
        var entry = history.take(player.getUniqueId(), world, action);
        if (entry == null) {
            messages.send(player, action == History.Action.UNDO ? "undo-empty" : "redo-empty");
            return;
        }
        jobs.add(new EditJob(player.getUniqueId(), world, action, entry));
        messages.send(player, action == History.Action.UNDO ? "undo-start" : "redo-start");
    }

    private void done(Player player, EditJob job) {
        if (job.kind != null) {
            String key = switch (job.kind) {
                case COPY -> "copy-done";
                case CUT -> "cut-done";
                case PASTE -> "paste-done";
            };
            messages.send(player, key, "count", job.changed);
            if (job.skipped > 0) messages.send(player, "clipboard-skipped", "skipped", job.skipped);
            return;
        }
        String key = switch (job.action) {
            case EDIT -> job.selectionMove() == null ? "done" : "move-done";
            case UNDO -> "undo-done";
            case REDO -> "redo-done";
        };
        messages.send(player, key, "count", job.changed, "skipped", job.skipped);
    }

    @Override
    public void run() {
        Server server = Server.getInstance();
        long deadline = System.nanoTime() + settings.tickBudgetNanos();
        int remaining = settings.maxBlocksPerTick();
        int idle = 0;
        while (!jobs.isEmpty() && remaining > 0 && idle < jobs.size() && System.nanoTime() < deadline) {
            EditJob job = jobs.removeFirst();
            Player player = server.getPlayer(job.owner).orElse(null);
            if (!Selections.real(player) || player.getLevel().getId() != job.world || !player.hasPermission(Main.PERMISSION)) {
                job.future.cancel(false);
                job.releaseChunks();
                if (!job.updates.waiting()) job.save(history);
                job.updates.flush(server.getLevel(job.world));
                if (Selections.real(player)) messages.send(player, "failed", "count", job.changed);
                continue;
            }
            if (job.updates.waiting()) {
                if (job.updates.sent(player)) {
                    done(player, job);
                } else if (job.updates.timedOut(server.getTick())) {
                    messages.send(player, "sync-pending", "count", job.changed, "skipped", job.skipped);
                } else {
                    jobs.addLast(job);
                    idle++;
                }
                continue;
            }
            if (!job.future.isDone() || server.getTicksPerSecond() < settings.pauseBelowTps()) {
                jobs.addLast(job);
                idle++;
                continue;
            }
            int batch = Math.min(remaining, 256);
            remaining -= batch;
            EditJob.Status status;
            try {
                status = job.apply(player.getLevel(), batch, deadline);
            } catch (RuntimeException error) {
                job.releaseChunks();
                if (!job.save(history)) messages.send(player, "history-full");
                job.updates.flush(player.getLevel());
                server.getLogger().logException(error);
                messages.send(player, "failed", "count", job.changed);
                continue;
            }
            if (status == EditJob.Status.LOADING) {
                jobs.addLast(job);
                break;
            }
            idle = status == EditJob.Status.WAITING ? idle + 1 : 0;
            if (status == EditJob.Status.MORE || status == EditJob.Status.WAITING) {
                jobs.addLast(job);
                continue;
            }
            job.releaseChunks();
            if (!job.save(history)) messages.send(player, "history-full");
            if (status != EditJob.Status.DONE) {
                job.updates.flush(player.getLevel());
                String key = switch (status) {
                    case EMPTY -> "compress-empty";
                    case CONFLICT -> job.kind != null ? "clipboard-conflict"
                            : job.future.join().snapshot() instanceof TerrainSnapshot ? "brush-conflict" : "move-conflict";
                    default -> "chunk-timeout";
                };
                messages.send(player, key, "count", job.changed);
                continue;
            }
            if (job.selectionMove() != null) selections.shift(player, job.selectionMove());
            if (job.changed == 0) {
                done(player, job);
            } else {
                job.updates.finish(player.getLevel(), server.getTick());
                jobs.addLast(job);
            }
        }
    }

    public void close() {
        worker.shutdownNow();
        for (EditJob job : jobs) {
            job.releaseChunks();
            job.updates.flush(Server.getInstance().getLevel(job.world));
        }
        jobs.clear();
    }
}
