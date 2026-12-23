package salntlaurent.fuckeditor;

import cn.nukkit.plugin.PluginBase;
import cn.nukkit.command.Command;
import salntlaurent.fuckeditor.command.EditorCommand;
import salntlaurent.fuckeditor.command.MoveCommand;
import salntlaurent.fuckeditor.config.Messages;
import salntlaurent.fuckeditor.config.Settings;
import salntlaurent.fuckeditor.engine.EditQueue;
import salntlaurent.fuckeditor.figure.FigureCommand;
import salntlaurent.fuckeditor.figure.FigureType;
import salntlaurent.fuckeditor.selection.Selections;
import salntlaurent.fuckeditor.world.Blocks;
import java.util.ArrayList;
import java.util.List;

public final class Main extends PluginBase {
    private final List<Command> commands = new ArrayList<>();
    private Selections selections;
    private EditQueue queue;

    @Override
    public void onEnable() {
        Settings settings = Settings.load(this);
        Messages messages = Messages.load(this);
        Blocks blocks = new Blocks(settings.legacyIds());
        selections = new Selections(messages, settings.outline());
        queue = new EditQueue(settings, messages, selections);
        getServer().getPluginManager().registerEvents(selections, this);
        for (String name : List.of("wand", "pos1", "pos2", "deselect", "set", "walls", "faces", "undo", "redo")) {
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
    }

    @Override
    public void onDisable() {
        if (queue != null) queue.close();
        if (selections != null) selections.close();
        var map = getServer().getCommandMap();
        map.getCommands().values().removeIf(commands::contains);
        commands.forEach(command -> command.unregister(map));
        commands.clear();
    }
}
