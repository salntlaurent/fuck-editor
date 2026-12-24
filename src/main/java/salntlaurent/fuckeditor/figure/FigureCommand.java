package salntlaurent.fuckeditor.figure;

import cn.nukkit.Player;
import cn.nukkit.command.Command;
import cn.nukkit.command.CommandSender;
import cn.nukkit.command.data.CommandEnum;
import cn.nukkit.command.data.CommandParameter;
import salntlaurent.fuckeditor.Main;
import salntlaurent.fuckeditor.config.Messages;
import salntlaurent.fuckeditor.engine.EditQueue;
import salntlaurent.fuckeditor.selection.Selections;
import salntlaurent.fuckeditor.world.Blocks;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class FigureCommand extends Command {
    private static final CommandEnum SIZES = new CommandEnum("FuckEditorSize", List.of("1", "2", "3", "5", "8", "10", "16", "24", "32"), true);
    private static final CommandEnum MODES = new CommandEnum("FuckEditorMode", "solid", "hollow");
    private final FigureType type;
    private final Messages messages;
    private final EditQueue queue;
    private final Blocks blocks;
    private final int required;

    public FigureCommand(FigureType type, Messages messages, EditQueue queue, Blocks blocks) {
        super(type.command(), messages.text("commands." + type.command()));
        this.type = type;
        this.messages = messages;
        this.queue = queue;
        this.blocks = blocks;
        setPermission(Main.PERMISSION);
        setPermissionMessage(messages.chat("denied"));
        String block = messages.text("argument");
        String height = messages.text("figure-height");
        String size = type == FigureType.PYRAMID ? height : messages.text("figure-radius");
        String mode = messages.text("figure-mode");
        var params = new ArrayList<CommandParameter>();
        params.add(CommandParameter.newEnum(block, blocks.suggestions()));
        params.add(CommandParameter.newEnum(size, SIZES));
        String usage = "/" + getName() + " <" + block + "> <" + size + ">";
        if (type == FigureType.CYLINDER) {
            params.add(CommandParameter.newEnum(height, SIZES));
            usage += " <" + height + ">";
        }
        required = params.size();
        params.add(CommandParameter.newEnum(mode, true, MODES));
        setUsage(usage + " [solid|hollow]");
        setCommandParameters(Map.of("default", params.toArray(CommandParameter[]::new)));
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "player");
            return true;
        }
        if (!Selections.real(player) || !testPermission(sender)) return true;
        if (args.length < required || args.length > required + 1) {
            messages.send(player, "usage", "usage", getUsage());
            return true;
        }
        Integer target = blocks.resolve(args[0]);
        if (target == null) {
            messages.send(player, "unknown");
            return true;
        }
        String mode = args.length == required ? "solid" : args[required];
        if (!mode.equalsIgnoreCase("solid") && !mode.equalsIgnoreCase("hollow")) {
            messages.send(player, "usage", "usage", getUsage());
            return true;
        }
        try {
            int size = Integer.parseInt(args[1]);
            int height = type == FigureType.CYLINDER ? Integer.parseInt(args[2]) : 1;
            var figure = type.create(player.getFloorX(), player.getFloorY(), player.getFloorZ(),
                    size, height, mode.equalsIgnoreCase("hollow"));
            queue.figure(player, figure, target, args[0]);
        } catch (IllegalArgumentException error) {
            messages.send(player, "figure-size");
        } catch (ArithmeticException error) {
            messages.send(player, "figure-outside");
        }
        return true;
    }
}
