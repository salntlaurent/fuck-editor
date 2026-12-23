package salntlaurent.fuckeditor.config;

import cn.nukkit.command.CommandSender;
import cn.nukkit.plugin.PluginBase;
import cn.nukkit.utils.Config;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

public final class Messages {
    private final Config config;
    private final Config defaults = new Config(Config.YAML);

    private Messages(PluginBase plugin, String path) {
        config = new Config(new File(plugin.getDataFolder(), path), Config.YAML);
        defaults.load(plugin.getResource(path));
    }

    public static Messages load(PluginBase plugin, String language) {
        var root = plugin.getDataFolder().toPath();
        var legacy = root.resolve("message.yml");
        var russian = root.resolve("message/ru.yml");
        if (Files.isRegularFile(legacy)) {
            try {
                Files.createDirectories(russian.getParent());
                Files.move(legacy, Files.exists(russian) ? russian.resolveSibling("ru.yml.bak") : russian);
            } catch (IOException error) {
                plugin.getServer().getLogger().logException(error);
            }
        }
        plugin.saveResource("message/ru.yml", false);
        plugin.saveResource("message/eng.yml", false);
        return new Messages(plugin, "message/" + language + ".yml");
    }

    public String text(String key) {
        return config.getString(key, defaults.getString(key, key));
    }

    public String chat(String key, Object... values) {
        String prefix = text("prefix").stripTrailing();
        String message = format(key, values);
        return prefix.isEmpty() ? message : prefix + " " + message;
    }

    public String format(String key, Object... values) {
        String message = text(key);
        for (int i = 0; i < values.length; i += 2) {
            message = message.replace("{" + values[i] + "}", values[i + 1].toString());
        }
        return message;
    }

    public void send(CommandSender sender, String key, Object... values) {
        sender.sendMessage(chat(key, values));
    }
}
