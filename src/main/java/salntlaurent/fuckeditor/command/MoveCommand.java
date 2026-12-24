package salntlaurent.fuckeditor.command;

import cn.nukkit.Player;
import cn.nukkit.command.Command;
import cn.nukkit.command.CommandSender;
import cn.nukkit.command.data.CommandEnum;
import cn.nukkit.command.data.CommandParameter;
import cn.nukkit.math.BlockFace;
import salntlaurent.fuckeditor.Main;
import salntlaurent.fuckeditor.config.Messages;
import salntlaurent.fuckeditor.engine.EditQueue;
import salntlaurent.fuckeditor.selection.Move;
import salntlaurent.fuckeditor.selection.Selections;

import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class MoveCommand extends Command {
    private final Messages messages;
    private final Selections selections;
    private final EditQueue queue;

    public MoveCommand(Messages messages, Selections selections, EditQueue queue) {
        super("move", messages.text("commands.move"));
        this.messages = messages;
        this.selections = selections;
        this.queue = queue;
        setPermission(Main.PERMISSION);
        setPermissionMessage(messages.chat("denied"));
        String count = messages.text("move-count");
        String direction = messages.text("move-direction");
        setUsage("/move [" + count + "] [" + direction + "]");
        var distances = new CommandEnum("FuckEditorDistance", List.of("1", "2", "3", "5", "10", "16", "32"), true);
        var directions = new CommandEnum("FuckEditorDirection", "up", "down", "north", "south", "west", "east");
        setCommandParameters(Map.of("default", new CommandParameter[]{
                CommandParameter.newEnum(count, true, distances),
                CommandParameter.newEnum(direction, true, directions)
        }));
    }

    private BlockFace facing(Player player) {
        if (player.pitch <= -45) return BlockFace.UP;
        if (player.pitch >= 45) return BlockFace.DOWN;
        return player.getDirection();
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "player");
            return true;
        }
        if (!Selections.real(player) || !testPermission(sender)) return true;
        int distance;
        BlockFace direction;
        try {
            distance = args.length == 0 ? 1 : Integer.parseInt(args[0]);
            if (args.length > 2 || distance < 1) throw new IllegalArgumentException();
            direction = args.length == 2 ? BlockFace.valueOf(args[1].toUpperCase(Locale.ROOT)) : facing(player);
        } catch (IllegalArgumentException error) {
            messages.send(player, "usage", "usage", getUsage());
            return true;
        }
        var bounds = selections.bounds(player);
        if (bounds == null) {
            messages.send(player, "missing");
            return true;
        }
        try {
            queue.move(player, Move.of(bounds, direction, distance));
        } catch (ArithmeticException error) {
            messages.send(player, "move-outside");
        }
        return true;
    }
}
