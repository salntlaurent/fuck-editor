package salntlaurent.fuckeditor.schematic;

import cn.nukkit.Player;
import cn.nukkit.command.Command;
import cn.nukkit.command.CommandSender;
import cn.nukkit.command.data.CommandEnum;
import cn.nukkit.command.data.CommandParamType;
import cn.nukkit.command.data.CommandParameter;
import salntlaurent.fuckeditor.Main;
import salntlaurent.fuckeditor.config.Messages;
import salntlaurent.fuckeditor.selection.Selections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class FormatCommand extends Command {
    private static final List<String> FORMATS = List.of("fes", "schem", "mcstructure", "litematic");
    private final Messages messages;
    private final SchematicService service;

    public FormatCommand(Messages messages, SchematicService service) {
        super("format", messages.text("commands.format"));
        this.messages = messages;
        this.service = service;
        setPermission(Main.PERMISSION);
        setPermissionMessage(messages.chat("denied"));
        setUsage(messages.text("format-usage"));
        setCommandParameters(Map.of("default", new CommandParameter[]{
                CommandParameter.newEnum(messages.text("schem-file"), false, service.sources),
                CommandParameter.newEnum(messages.text("format-type"), false, new CommandEnum("FuckEditorFormat", FORMATS, false)),
                CommandParameter.newType(messages.text("schem-new"), true, CommandParamType.STRING)
        }));
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "player");
            return true;
        }
        if (!Selections.real(player) || !testPermission(player)) return true;
        if (args.length < 2 || args.length > 3) {
            messages.send(player, "usage", "usage", getUsage());
            return true;
        }
        String file = args[0].contains(".") ? args[0] : args[0] + ".fes";
        if (file.toLowerCase(Locale.ROOT).endsWith(".fes")) file = file.substring(0, file.length() - 4) + ".fes";
        String format = args[1].toLowerCase(Locale.ROOT);
        String name = args.length == 3 ? args[2] : file.substring(0, file.lastIndexOf('.'));
        if (!SchematicStore.supported(file) || !SchematicStore.valid(name) || !FORMATS.contains(format)) {
            messages.send(player, "usage", "usage", getUsage());
        } else if (file.toLowerCase(Locale.ROOT).endsWith("." + format)) {
            messages.send(player, "format-same");
        } else {
            service.execute(player, "format", file, name + "." + format, 1);
        }
        return true;
    }
}
