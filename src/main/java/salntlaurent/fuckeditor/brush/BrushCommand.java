package salntlaurent.fuckeditor.brush;

import cn.nukkit.Player;
import cn.nukkit.command.Command;
import cn.nukkit.command.CommandSender;
import cn.nukkit.command.data.CommandEnum;
import cn.nukkit.command.data.CommandParameter;
import salntlaurent.fuckeditor.Main;
import salntlaurent.fuckeditor.config.Messages;
import salntlaurent.fuckeditor.selection.Selections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.stream.IntStream;

public final class BrushCommand extends Command {
    private final Messages messages;
    private final BrushService brushes;
    private final int maxRadius;

    public BrushCommand(Messages messages, BrushService brushes, int maxRadius) {
        super("brush", messages.text("commands.brush"));
        this.messages = messages;
        this.brushes = brushes;
        this.maxRadius = maxRadius;
        setPermission(Main.PERMISSION);
        setPermissionMessage(messages.chat("denied"));
        String radius = messages.text("brush-radius");
        String strength = messages.text("brush-strength");
        setUsage("/brush smooth <" + radius + "> [" + strength + "] | /brush gravity <" + radius + "> | /brush clipboard | /brush off");
        var sizes = CommandParameter.newEnum(radius, false, numbers("FuckEditorBrushRadius", maxRadius));
        var power = CommandParameter.newEnum(strength, true, numbers("FuckEditorBrushStrength", Terrain.MAX_STRENGTH));
        var forms = new LinkedHashMap<String, CommandParameter[]>();
        forms.put("smooth", new CommandParameter[]{mode("smooth"), sizes, power});
        forms.put("gravity", new CommandParameter[]{mode("gravity"), sizes});
        forms.put("clipboard", new CommandParameter[]{mode("clipboard")});
        forms.put("off", new CommandParameter[]{mode("off")});
        setCommandParameters(forms);
    }

    private CommandParameter mode(String name) {
        return CommandParameter.newEnum(messages.text("brush-type"), false, new CommandEnum("FuckEditorBrush_" + name, name));
    }

    private static CommandEnum numbers(String name, int max) {
        return new CommandEnum(name, IntStream.rangeClosed(1, max).mapToObj(Integer::toString).toList(), true);
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "player");
            return true;
        }
        if (!Selections.real(player) || !testPermission(player)) return true;
        String mode = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (mode.equals("off") && args.length == 1) {
            brushes.off(player);
        } else if (mode.equals("clipboard") && args.length == 1) {
            brushes.activate(player, mode, 0, 0);
        } else if (mode.equals("smooth") && (args.length == 2 || args.length == 3)
                || mode.equals("gravity") && args.length == 2) {
            int radius = number(args[1]);
            int strength = args.length == 3 ? number(args[2]) : 1;
            if (radius < 1 || radius > maxRadius || strength < 1 || strength > Terrain.MAX_STRENGTH) {
                messages.send(player, "brush-size", "max", maxRadius, "strength", Terrain.MAX_STRENGTH);
            } else {
                brushes.activate(player, mode, radius, mode.equals("gravity") ? 0 : strength);
            }
        } else {
            messages.send(player, "usage", "usage", getUsage());
        }
        return true;
    }

    private static int number(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }
}
