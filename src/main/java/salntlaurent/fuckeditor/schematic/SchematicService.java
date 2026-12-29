package salntlaurent.fuckeditor.schematic;

import cn.nukkit.Player;
import cn.nukkit.Server;
import cn.nukkit.command.data.CommandEnum;
import salntlaurent.fuckeditor.Main;
import salntlaurent.fuckeditor.clipboard.Clipboard;
import salntlaurent.fuckeditor.clipboard.ClipboardService;
import salntlaurent.fuckeditor.config.Messages;
import salntlaurent.fuckeditor.config.Settings;
import salntlaurent.fuckeditor.selection.Selections;
import java.io.IOException;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public final class SchematicService implements Runnable, AutoCloseable {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault());
    private final ExecutorService worker = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("FuckEditor-schematics").factory());
    private final ConcurrentLinkedQueue<Runnable> replies = new ConcurrentLinkedQueue<>();
    private final Set<UUID> busy = new HashSet<>();
    private final SchematicStore store;
    private final Messages messages;
    private final Settings settings;
    private final ClipboardService clipboard;
    private volatile List<String> names = List.of();
    private volatile List<String> files = List.of();
    private int refreshTicks;
    final CommandEnum sources = new CommandEnum("FuckEditorSources", () -> java.util.stream.Stream.concat(
            names.stream().map(name -> name + ".fes"), files.stream()).toList());
    final CommandEnum imports = new CommandEnum("FuckEditorImports", () -> files);
    final CommandEnum suggestions = new CommandEnum("FuckEditorSchematics", () -> names);

    public SchematicService(Path directory, Settings settings, Messages messages, ClipboardService clipboard,
                            Map<Integer, Integer> states) {
        this.settings = settings;
        this.messages = messages;
        this.clipboard = clipboard;
        store = new SchematicStore(directory, settings, states);
        worker.execute(this::refresh);
    }

    private boolean refresh() {
        try {
            var current = store.names();
            var available = store.imports();
            replies.add(() -> {
                boolean changed = !available.equals(files) || !current.equals(names);
                if (!available.equals(files)) {
                    files = available;
                    imports.updateSoftEnum();
                }
                if (!current.equals(names)) {
                    names = current;
                    suggestions.updateSoftEnum();
                }
                if (changed) sources.updateSoftEnum();
            });
            return true;
        } catch (IOException | RuntimeException error) {
            replies.add(() -> Server.getInstance().getLogger().logException(error));
            return false;
        }
    }

    void execute(Player player, String action, String name, String target, int page) {
        UUID id = player.getUniqueId();
        if (busy.contains(id) || busy.size() >= settings.maxJobs()) {
            messages.send(player, busy.contains(id) ? "busy" : "queue");
            return;
        }
        Clipboard previous = clipboard.buffer(player);
        if (action.equals("save") && previous == null) {
            messages.send(player, "clipboard-empty");
            return;
        }
        if ((action.equals("load") || action.equals("save") || action.equals("import")) && !clipboard.canLoad(player)) return;
        busy.add(id);
        String author = player.getName();
        worker.execute(() -> {
            SchematicStore.Result result;
            try {
                if (action.equals("list")) {
                    result = new SchematicStore.Result(refresh() ? "schem-list" : "schem-error");
                } else {
                    result = store.execute(action, name, target, previous, author);
                    if (!action.equals("load") && !action.equals("info")) refresh();
                }
            } catch (IOException | RuntimeException error) {
                replies.add(() -> Server.getInstance().getLogger().logException(error));
                result = new SchematicStore.Result("schem-error");
            }
            var response = result;
            replies.add(() -> {
                busy.remove(id);
                if (!Selections.real(player) || !player.hasPermission(Main.PERMISSION)) return;
                if (response.message().equals("schem-list")) list(player, page);
                else respond(player, response, previous, name, target);
            });
        });
    }

    private void respond(Player player, SchematicStore.Result result, Clipboard previous, String name, String target) {
        var data = result.data();
        if (data != null && result.message().equals("schem-info")) {
            var area = data.copy().relativeBounds();
            messages.send(player, result.message(), "name", name, "author", data.author(), "date", DATE.format(data.created()),
                    "width", area.width(), "height", area.height(), "depth", area.depth(), "count", data.count());
            return;
        }
        if (data != null && !clipboard.load(player, previous, data.copy())) return;
        if (data != null) {
            var area = data.copy().relativeBounds();
            if (!area.fits(settings.warnVolume(), settings.warnChunks())) {
                messages.send(player, "edit-warning", "volume", area.width() * area.height() * area.depth(), "chunks", area.chunks());
            }
        }
        messages.send(player, result.message(), "name", name, "target", target,
                "limit", settings.schematicLimit(), "mb", settings.schematicFileMb(), "skipped", result.skipped());
    }

    private void list(Player player, int page) {
        if (names.isEmpty()) {
            messages.send(player, "schem-empty");
            return;
        }
        int size = settings.schematicPageSize();
        int pages = Math.ceilDiv(names.size(), size);
        if (page < 1 || page > pages) {
            messages.send(player, "schem-page-error", "pages", pages);
            return;
        }
        int start = (page - 1) * size;
        messages.send(player, "schem-list", "page", page, "pages", pages,
                "names", String.join(", ", names.subList(start, Math.min(names.size(), start + size))));
    }

    @Override
    public void run() {
        if (++refreshTicks >= 100) {
            refreshTicks = 0;
            if (busy.isEmpty()) worker.execute(this::refresh);
        }
        Runnable reply;
        while ((reply = replies.poll()) != null) reply.run();
    }

    @Override
    public void close() {
        worker.close();
        replies.clear();
        busy.clear();
    }
}
