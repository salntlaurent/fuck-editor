package salntlaurent.fuckeditor;

import cn.nukkit.command.CommandSender;
import cn.nukkit.utils.Config;
import java.io.File;

public final class Messages {
    private final Config config;

    public Messages(File folder) {
        config = new Config(new File(folder, "message.yml"), Config.YAML);
    }

    public String text(String key) {
        return config.getString(key, key);
    }

    public void send(CommandSender sender, String key, Object... values) {
        String message = text(key);
        for (int i = 0; i < values.length; i += 2) {
            message = message.replace("{" + values[i] + "}", values[i + 1].toString());
        }
        sender.sendMessage(text("prefix") + message);
    }
}
