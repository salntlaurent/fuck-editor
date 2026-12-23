package salntlaurent.fuckeditor.engine;

import cn.nukkit.Player;
import cn.nukkit.Server;
import cn.nukkit.utils.Config;
import java.util.ArrayDeque;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import salntlaurent.fuckeditor.Messages;
import salntlaurent.fuckeditor.selection.Bounds;
import salntlaurent.fuckeditor.selection.Selections;

public final class EditQueue implements Runnable {
    private final ArrayDeque<EditJob> jobs = new ArrayDeque<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("FuckEditor-plan").factory());
    private final Messages messages;
    private final int volume;
    private final int chunks;
    private final int capacity;
    private final long budget;
    private final int blocks;
    private final int pause;

    public EditQueue(Config config, Messages messages) {
        this.messages = messages;
        volume = Math.max(1, config.getInt("edit.max-volume", 1000000));
        chunks = Math.clamp(config.getInt("edit.max-chunks", 256), 1, 4096);
        capacity = Math.clamp(config.getInt("edit.max-jobs", 8), 1, 32);
        budget = Math.clamp(config.getInt("edit.milliseconds-per-tick", 3), 1, 40) * 1000000L;
        blocks = Math.max(1, config.getInt("edit.max-blocks-per-tick", 4096));
        pause = Math.clamp(config.getInt("edit.pause-below-tps", 17), 0, 20);
    }

    public void submit(Player player, Bounds area, Plan.Shape shape, int target, String name) {
        if (!area.fits(volume, chunks)) {
            messages.send(player, "limit", "volume", volume, "chunks", chunks);
        } else if (jobs.stream().anyMatch(job -> job.owner.equals(player.getUniqueId()))) {
            messages.send(player, "busy");
        } else if (jobs.size() >= capacity) {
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
        long deadline = System.nanoTime() + budget;
        int remaining = blocks;
        int idle = 0;
        while (!jobs.isEmpty() && remaining > 0 && idle < jobs.size() && System.nanoTime() < deadline) {
            EditJob job = jobs.removeFirst();
            Player player = server.getPlayer(job.owner).orElse(null);
            if (!Selections.real(player) || player.getLevel().getId() != job.world || !player.hasPermission("fuckeditor.edit")) {
                job.future.cancel(false);
                if (Selections.real(player)) messages.send(player, "failed", "count", job.changed);
                continue;
            }
            if (!job.future.isDone() || server.getTicksPerSecond() < pause) {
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
                    case UNLOADED -> messages.send(player, "unloaded", "count", job.changed);
                    case DONE -> messages.send(player, "done", "count", job.changed, "skipped", job.skipped);
                }
            } catch (RuntimeException error) {
                server.getLogger().logException(error);
                messages.send(player, "failed", "count", job.changed);
            }
        }
    }

    public void close() {
        worker.shutdownNow();
        jobs.clear();
    }
}
