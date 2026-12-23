package salntlaurent.fuckeditor.command;

import cn.nukkit.Player;
import cn.nukkit.command.Command;
import cn.nukkit.command.CommandSender;
import cn.nukkit.command.data.CommandParameter;
import salntlaurent.fuckeditor.config.Messages;
import salntlaurent.fuckeditor.engine.EditQueue;
import salntlaurent.fuckeditor.engine.Plan;
import salntlaurent.fuckeditor.selection.Selections;
import salntlaurent.fuckeditor.world.Blocks;
import java.util.Locale;
import java.util.Map;

public final class EditorCommand extends Command {
    private final Messages messages;
    private final Selections selections;
    private final EditQueue queue;
    private final Blocks blocks;
    private final Plan.Shape shape;

    public EditorCommand(String name, Messages messages, Selections selections, EditQueue queue, Blocks blocks) {
        super(name, messages.text("commands." + name));
        this.messages = messages;
        this.selections = selections;
        this.queue = queue;
        this.blocks = blocks;
        shape = switch (name) {
            case "wand", "pos1", "pos2", "deselect" -> null;
            default -> Plan.Shape.valueOf(name.toUpperCase(Locale.ROOT));
        };
        setPermission(shape == null ? "fuckeditor.selection" : "fuckeditor.edit");
        setPermissionMessage(messages.chat("denied"));
        String argument = messages.text("argument");
        setUsage("/" + name + (shape == null ? "" : " <" + argument + ">"));
        setCommandParameters(Map.of("default", shape == null ? new CommandParameter[0]
                : new CommandParameter[]{CommandParameter.newEnum(argument, blocks.suggestions())}));
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "player");
            return true;
        }
        if (!Selections.real(player) || !testPermission(sender)) return true;
        if (args.length != (shape == null ? 0 : 1)) {
            messages.send(player, "usage", "usage", getUsage());
        } else if (shape == null) {
            switch (getName()) {
                case "wand" -> selections.give(player);
                case "pos1", "pos2" -> selections.select(player, player, getName().equals("pos1"));
                case "deselect" -> messages.send(player, selections.clear(player) ? "deselected" : "no-selection");
            }
        } else {
            var bounds = selections.bounds(player);
            Integer block = blocks.resolve(args[0]);
            if (block == null) messages.send(player, "unknown");
            else if (bounds == null) messages.send(player, "missing");
            else queue.submit(player, bounds, shape, block, args[0]);
        }
        return true;
    }
}
