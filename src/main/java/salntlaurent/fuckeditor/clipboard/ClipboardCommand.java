package salntlaurent.fuckeditor.clipboard;

import cn.nukkit.Player;
import cn.nukkit.command.Command;
import cn.nukkit.command.CommandSender;
import cn.nukkit.command.data.CommandEnum;
import cn.nukkit.command.data.CommandParameter;
import salntlaurent.fuckeditor.config.Messages;
import salntlaurent.fuckeditor.selection.Selections;
import java.util.Map;

public final class ClipboardCommand extends Command {
    private final Messages messages;
    private final ClipboardService service;

    public ClipboardCommand(String name, Messages messages, ClipboardService service) {
        super(name, messages.text("commands." + name));
        this.messages = messages;
        this.service = service;
        setPermission("fuckeditor.edit");
        setPermissionMessage(messages.chat("denied"));
        if (name.equals("paste")) {
            setUsage("/paste [lock|confirm]");
            var actions = new CommandEnum("FuckEditorPasteAction", "lock", "confirm");
            setCommandParameters(Map.of("default", new CommandParameter[]{
                    CommandParameter.newEnum(messages.text("paste-action"), true, actions)
            }));
        } else {
            setUsage("/" + name);
            setCommandParameters(Map.of("default", new CommandParameter[0]));
        }
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "player");
        } else if (Selections.real(player) && testPermission(player)) {
            if (args.length == 0) {
                switch (getName()) {
                    case "paste" -> service.paste(player);
                    case "copy" -> service.capture(player, Transfer.Kind.COPY);
                    case "compress" -> service.capture(player, Transfer.Kind.COMPRESS);
                    case "cut" -> service.capture(player, Transfer.Kind.CUT);
                }
            } else if (getName().equals("paste") && args.length == 1
                    && (args[0].equalsIgnoreCase("lock") || args[0].equalsIgnoreCase("confirm"))) {
                service.pasteAction(player, args[0].equalsIgnoreCase("confirm"));
            } else {
                messages.send(player, "usage", "usage", getUsage());
            }
        }
        return true;
    }
}
