package salntlaurent.fuckeditor;

import cn.nukkit.plugin.PluginBase;
import salntlaurent.fuckeditor.command.EditorCommand;
import salntlaurent.fuckeditor.engine.EditQueue;
import salntlaurent.fuckeditor.selection.Selections;
import salntlaurent.fuckeditor.world.Blocks;
import java.util.ArrayList;
import java.util.List;

public final class FuckEditor extends PluginBase {
    private final List<EditorCommand> commands = new ArrayList<>();
    private Selections selections;
    private EditQueue queue;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        saveResource("message.yml", false);
        Messages messages = new Messages(getDataFolder());
        Blocks blocks = new Blocks();
        selections = new Selections(messages, getConfig().getBoolean("selection.outline", true));
        queue = new EditQueue(getConfig(), messages);
        getServer().getPluginManager().registerEvents(selections, this);
        for (String name : List.of("wand", "pos1", "pos2", "set", "walls", "faces")) {
            var command = new EditorCommand(name, messages, selections, queue, blocks);
            commands.add(command);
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
