package salntlaurent.fuckeditor.config;

import cn.nukkit.command.CommandSender;
import cn.nukkit.plugin.PluginBase;
import cn.nukkit.utils.Config;
import java.io.File;

public final class Messages {
    private final Config config;

    private Messages(File folder) {
        config = new Config(new File(folder, "message.yml"), Config.YAML);
    }

    public static Messages load(PluginBase plugin) {
        plugin.saveResource("message.yml", false);
        return new Messages(plugin.getDataFolder());
    }

    public String text(String key) {
        return config.getString(key, key);
    }

    public String chat(String key, Object... values) {
        String message = text(key);
        for (int i = 0; i < values.length; i += 2) {
            message = message.replace("{" + values[i] + "}", values[i + 1].toString());
        }
        String prefix = text("prefix").stripTrailing();
        return prefix.isEmpty() ? message : prefix + " " + message;
    }

    public void send(CommandSender sender, String key, Object... values) {
        sender.sendMessage(chat(key, values));
    }
}
