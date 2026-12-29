package salntlaurent.fuckeditor.command;

import cn.nukkit.Player;
import cn.nukkit.command.Command;
import cn.nukkit.command.CommandSender;
import cn.nukkit.command.data.CommandEnum;
import cn.nukkit.command.data.CommandParameter;
import salntlaurent.fuckeditor.Main;
import salntlaurent.fuckeditor.config.Messages;
import salntlaurent.fuckeditor.engine.EditQueue;
import salntlaurent.fuckeditor.selection.Bounds;
import salntlaurent.fuckeditor.selection.Selections;
import salntlaurent.fuckeditor.world.Blocks;
import java.util.ArrayList;
import java.util.Map;

public final class DestroyCommand extends Command {
    private final Messages messages;
    private final Selections selections;
    private final EditQueue queue;
    private final Blocks blocks;
    private final int radius;

    public DestroyCommand(Messages messages, Selections selections, EditQueue queue, Blocks blocks, int chunks) {
        super("destroy", messages.text("commands.destroy"));
        this.messages = messages;
        this.selections = selections;
        this.queue = queue;
        this.blocks = blocks;
        radius = ((int) Math.sqrt(chunks) - 1) / 2;
        setPermission(Main.PERMISSION);
        setPermissionMessage(messages.chat("denied"));
        setUsage(messages.text("destroy-usage"));
        var options = new ArrayList<String>();
        options.add("selection");
        for (int i = 0; i <= radius; i++) options.add(Integer.toString(i));
        setCommandParameters(Map.of("default", new CommandParameter[]{
                CommandParameter.newEnum(messages.text("argument"), false, blocks.destroySuggestions()),
                CommandParameter.newEnum(messages.text("destroy-area"), true, new CommandEnum("FuckEditorArea", options, false))
        }));
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "player");
            return true;
        }
        if (!Selections.real(player) || !testPermission(player)) return true;
        if (args.length < 1 || args.length > 2) {
            messages.send(player, "usage", "usage", getUsage());
            return true;
        }
        var filter = blocks.destroyFilter(args[0]);
        if (filter == null) {
            messages.send(player, "destroy-invalid");
            return true;
        }
        Bounds area;
        if (args.length == 2 && args[1].equalsIgnoreCase("selection")) {
            area = selections.bounds(player);
            if (area == null) {
                messages.send(player, "missing");
                return true;
            }
        } else {
            int r;
            try {
                r = args.length == 1 ? 0 : Integer.parseInt(args[1]);
                if (r < 0 || r > radius) throw new NumberFormatException();
            } catch (NumberFormatException error) {
                messages.send(player, "destroy-radius", "max", radius);
                return true;
            }
            int x = player.getFloorX() & ~15;
            int z = player.getFloorZ() & ~15;
            var level = player.getLevel();
            area = new Bounds(x - r * 16, level.getMinBlockY(), z - r * 16,
                    x + r * 16 + 15, level.getMaxBlockY(), z + r * 16 + 15);
        }
        queue.destroy(player, area, filter, args[0]);
        return true;
    }
}
