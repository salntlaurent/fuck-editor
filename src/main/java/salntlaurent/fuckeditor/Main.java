package salntlaurent.fuckeditor;

import cn.nukkit.plugin.PluginBase;
import cn.nukkit.command.Command;
import salntlaurent.fuckeditor.brush.BrushCommand;
import salntlaurent.fuckeditor.brush.BrushService;
import salntlaurent.fuckeditor.clipboard.ClipboardCommand;
import salntlaurent.fuckeditor.clipboard.ClipboardService;
import salntlaurent.fuckeditor.command.EditorCommand;
import salntlaurent.fuckeditor.command.DestroyCommand;
import salntlaurent.fuckeditor.schematic.FormatCommand;
import salntlaurent.fuckeditor.command.MoveCommand;
import salntlaurent.fuckeditor.config.Messages;
import salntlaurent.fuckeditor.config.Settings;
import salntlaurent.fuckeditor.engine.EditQueue;
import salntlaurent.fuckeditor.figure.FigureCommand;
import salntlaurent.fuckeditor.figure.FigureType;
import salntlaurent.fuckeditor.schematic.SchematicCommand;
import salntlaurent.fuckeditor.schematic.SchematicService;
import salntlaurent.fuckeditor.selection.Selections;
import salntlaurent.fuckeditor.world.Blocks;
import salntlaurent.fuckeditor.world.LeafDecayListener;
import java.util.ArrayList;
import java.util.List;

public final class Main extends PluginBase {
    public static final String PERMISSION = "fuckeditor.use";

    private final List<Command> commands = new ArrayList<>();
    private Selections selections;
    private EditQueue queue;
    private ClipboardService clipboard;
    private SchematicService schematics;
    private LeafDecayListener leafDecay;

    @Override
    public void onEnable() {
        Settings settings = Settings.load(this);
        if (settings.preventLeafDecay()) {
            leafDecay = new LeafDecayListener();
            getServer().getPluginManager().registerEvents(leafDecay, this);
        }
        Messages messages = Messages.load(this, settings.language());
        Blocks blocks = new Blocks(settings.legacyIds());
        selections = new Selections(messages, settings.outline());
        queue = new EditQueue(settings, messages, selections);
        clipboard = new ClipboardService(settings, messages, selections, queue);
        schematics = new SchematicService(getDataFolder().toPath().resolve("schematics"), settings, messages, clipboard, blocks.fingerprints());
        commands.add(new SchematicCommand(messages, schematics));
        commands.add(new FormatCommand(messages, schematics));
        commands.add(new DestroyCommand(messages, selections, queue, blocks, settings.destroyChunks()));
        getServer().getScheduler().scheduleRepeatingTask(this, schematics, 1);
        getServer().getPluginManager().registerEvents(clipboard, this);
        BrushService brushes = new BrushService(settings, messages, selections, clipboard, queue);
        getServer().getPluginManager().registerEvents(brushes, this);
        commands.add(new BrushCommand(messages, brushes, settings.brushRadius()));
        if (settings.brushPreview()) getServer().getScheduler().scheduleRepeatingTask(this, brushes, 2);
        for (String name : List.of("copy", "cut", "paste")) {
            commands.add(new ClipboardCommand(name, messages, clipboard));
        }
        getServer().getPluginManager().registerEvents(selections, this);
        for (String name : List.of("wand", "pos1", "pos2", "deselect", "compress", "set", "walls", "faces", "undo", "redo")) {
            commands.add(new EditorCommand(name, messages, selections, queue, blocks));
        }
        commands.add(new MoveCommand(messages, selections, queue));
        for (FigureType type : FigureType.values()) {
            commands.add(new FigureCommand(type, messages, queue, blocks));
        }
        for (Command command : commands) {
            getServer().getCommandMap().register("fuckeditor", command);
        }
        getServer().getScheduler().scheduleRepeatingTask(this, queue, 1);
        getServer().getScheduler().scheduleRepeatingTask(this, clipboard, 1);
    }

    @Override
    public void onDisable() {
        if (leafDecay != null) {
            getServer().getEventBus().unsubscribe(leafDecay);
            leafDecay = null;
        }
        if (schematics != null) schematics.close();
        if (queue != null) queue.close();
        if (clipboard != null) clipboard.close();
        if (selections != null) selections.close();
        var map = getServer().getCommandMap();
        map.getCommands().values().removeIf(commands::contains);
        commands.forEach(command -> command.unregister(map));
        commands.clear();
    }
}
