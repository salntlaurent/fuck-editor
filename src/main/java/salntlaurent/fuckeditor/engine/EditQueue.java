package salntlaurent.fuckeditor.engine;

import cn.nukkit.Player;
import cn.nukkit.Server;
import java.util.ArrayDeque;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import salntlaurent.fuckeditor.config.Messages;
import salntlaurent.fuckeditor.config.Settings;
import salntlaurent.fuckeditor.selection.Bounds;
import salntlaurent.fuckeditor.selection.Selections;

public final class EditQueue implements Runnable {
    private final ArrayDeque<EditJob> jobs = new ArrayDeque<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("FuckEditor-plan").factory());
    private final Messages messages;
    private final Settings settings;

    public EditQueue(Settings settings, Messages messages) {
        this.settings = settings;
        this.messages = messages;
    }

    public void submit(Player player, Bounds area, Plan.Shape shape, int target, String name) {
        if (!area.fits(settings.maxVolume(), settings.maxChunks())) {
            messages.send(player, "limit", "volume", settings.maxVolume(), "chunks", settings.maxChunks());
        } else if (jobs.stream().anyMatch(job -> job.owner.equals(player.getUniqueId()))) {
            messages.send(player, "busy");
        } else if (jobs.size() >= settings.maxJobs()) {
            messages.send(player, "queue");
        } else {
            var plan = CompletableFuture.supplyAsync(() -> Plan.prepare(area, shape), worker);
            jobs.add(new EditJob(player.getUniqueId(), player.getLevel().getId(), target, plan));
            messages.send(player, "start", "block", name);
        }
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
            if (!Selections.real(player) || player.getLevel().getId() != job.world || !player.hasPermission("fuckeditor.edit")) {
                job.future.cancel(false);
                job.updates.flush(server.getLevel(job.world));
                if (Selections.real(player)) messages.send(player, "failed", "count", job.changed);
                continue;
            }
            if (job.updates.waiting()) {
                if (job.updates.sent(player)) {
                    messages.send(player, "done", "count", job.changed, "skipped", job.skipped);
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
            idle = 0;
            int batch = Math.min(remaining, 256);
            remaining -= batch;
            try {
                switch (job.apply(player.getLevel(), batch, deadline)) {
                    case MORE -> jobs.addLast(job);
                    case UNLOADED -> {
                        job.updates.flush(player.getLevel());
                        messages.send(player, "unloaded", "count", job.changed);
                    }
                    case DONE -> {
                        if (job.changed == 0) {
                            messages.send(player, "done", "count", job.changed, "skipped", job.skipped);
                        } else {
                            job.updates.finish(player.getLevel(), server.getTick());
                            jobs.addLast(job);
                        }
                    }
                }
            } catch (RuntimeException error) {
                job.updates.flush(player.getLevel());
                server.getLogger().logException(error);
                messages.send(player, "failed", "count", job.changed);
            }
        }
    }

    public void close() {
        worker.shutdownNow();
        for (EditJob job : jobs) job.updates.flush(Server.getInstance().getLevel(job.world));
        jobs.clear();
    }
}
