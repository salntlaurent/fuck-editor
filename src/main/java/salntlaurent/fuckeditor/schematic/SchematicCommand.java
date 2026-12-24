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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

public final class SchematicCommand extends Command {
    private static final List<String> ACTIONS = List.of("save", "load", "list", "delete", "rename", "info", "import");
    private final Messages messages;
    private final SchematicService service;

    public SchematicCommand(Messages messages, SchematicService service) {
        super("schem", messages.text("commands.schem"));
        this.messages = messages;
        this.service = service;
        setPermission(Main.PERMISSION);
        setPermissionMessage(messages.chat("denied"));
        setUsage(messages.text("schem-usage"));
        var forms = new LinkedHashMap<String, CommandParameter[]>();
        for (String action : ACTIONS) {
            var mode = CommandParameter.newEnum(messages.text("schem-action"), false, new CommandEnum("FuckEditorSchem_" + action, action));
            var existing = CommandParameter.newEnum(messages.text("schem-name"), false, service.suggestions);
            var fresh = CommandParameter.newType(messages.text("schem-new"), CommandParamType.STRING);
            forms.put(action, switch (action) {
                case "save" -> new CommandParameter[]{mode, fresh};
                case "import" -> new CommandParameter[]{mode,
                        CommandParameter.newEnum(messages.text("schem-file"), false, service.imports),
                        CommandParameter.newType(messages.text("schem-new"), true, CommandParamType.STRING)};
                case "rename" -> new CommandParameter[]{mode, existing, fresh};
                case "list" -> new CommandParameter[]{mode, CommandParameter.newType(messages.text("schem-page"), true, CommandParamType.INT)};
                default -> new CommandParameter[]{mode, existing};
            });
        }
        setCommandParameters(forms);
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "player");
            return true;
        }
        if (!Selections.real(player) || !testPermission(player)) return true;
        String action = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (action.equals("list") && args.length <= 2) {
            try {
                service.execute(player, action, "", "", args.length == 1 ? 1 : Integer.parseInt(args[1]));
                return true;
            } catch (NumberFormatException ignored) {
                messages.send(player, "usage", "usage", getUsage());
                return true;
            }
        }
        if (action.equals("import") && (args.length == 2 || args.length == 3)) {
            if (!SchematicStore.external(args[1]) || args.length == 3 && !SchematicStore.valid(args[2])) {
                messages.send(player, "schem-import-usage");
            } else {
                String target = args.length == 3 ? args[2] : args[1].substring(0, args[1].lastIndexOf('.'));
                service.execute(player, action, args[1], target, 1);
            }
        } else if (!ACTIONS.contains(action) || args.length != (action.equals("rename") ? 3 : 2)) {
            messages.send(player, "usage", "usage", getUsage());
        } else if (!SchematicStore.valid(args[1]) || args.length == 3 && !SchematicStore.valid(args[2])) {
            messages.send(player, "schem-bad-name");
        } else {
            service.execute(player, action, args[1], args.length == 3 ? args[2] : "", 1);
        }
        return true;
    }
}
