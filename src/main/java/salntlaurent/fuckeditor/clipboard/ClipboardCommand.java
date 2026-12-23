package salntlaurent.fuckeditor.clipboard;

import cn.nukkit.Player;
import cn.nukkit.command.Command;
import cn.nukkit.command.CommandSender;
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
        setUsage("/" + name);
        setCommandParameters(Map.of("default", new CommandParameter[0]));
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "player");
        } else if (Selections.real(player) && testPermission(player)) {
            if (args.length != 0) messages.send(player, "usage", "usage", getUsage());
            else if (getName().equals("paste")) service.paste(player);
            else service.capture(player, getName().equals("cut"));
        }
        return true;
    }
}
