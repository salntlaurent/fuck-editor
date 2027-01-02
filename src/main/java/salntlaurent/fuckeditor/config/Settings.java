package salntlaurent.fuckeditor.config;

import cn.nukkit.plugin.PluginBase;
import cn.nukkit.utils.Config;
import salntlaurent.fuckeditor.clipboard.AirMode;
import java.util.concurrent.TimeUnit;

public record Settings(
        String language,
        boolean preventLeafDecay,
        boolean outline,
        boolean legacyIds,
        int warnVolume,
        int warnChunks,
        int maxJobs,
        long tickBudgetNanos,
        int maxBlocksPerTick,
        int pauseBelowTps,
        int historyDepth,
        long historyBytes,
        int previewRange,
        int confirmDelay,
        int brushRadius,
        int brushCooldown,
        boolean brushPreview,
        AirMode airMode,
        int schematicLimit,
        int schematicFileMb,
        int schematicPageSize,
        int destroyChunks
) {
    public static Settings load(PluginBase plugin) {
        plugin.saveDefaultConfig();
        Config config = plugin.getConfig();
        if (!config.exists("language")) {
            config.set("language", "eng");
            plugin.saveConfig();
        }
        int milliseconds = Math.clamp(config.getInt("edit.milliseconds-per-tick", 3), 1, 40);
        return new Settings(
                "ru".equalsIgnoreCase(config.getString("language", "eng").strip()) ? "ru" : "eng",
                config.getBoolean("world.prevent-leaf-decay", true),
                config.getBoolean("selection.outline", true),
                config.getBoolean("edit.legacy-ids", false),
                Math.max(1, config.getInt("edit.warn-volume", config.getInt("edit.max-volume", 1000000))),
                Math.max(1, config.getInt("edit.warn-chunks", config.getInt("edit.max-chunks", 256))),
                Math.clamp(config.getInt("edit.max-jobs", 8), 1, 32),
                TimeUnit.MILLISECONDS.toNanos(milliseconds),
                Math.max(1, config.getInt("edit.max-blocks-per-tick", 4096)),
                Math.clamp(config.getInt("edit.pause-below-tps", 17), 0, 20),
                Math.clamp(config.getInt("history.max-steps", 20), 1, 1000),
                Math.max(1, config.getInt("history.memory-mb", 128)) * 1024L * 1024L,
                Math.clamp(config.getInt("clipboard.range", 32), 1, 128),
                Math.clamp(config.getInt("clipboard.confirm-delay-ticks", 8), 4, 60),
                Math.clamp(config.getInt("brush.max-radius", 12), 1, 48),
                Math.clamp(config.getInt("brush.cooldown-ticks", 6), 0, 1200),
                config.getBoolean("brush.preview", true),
                AirMode.parse(config.getString("schematics.air-mode", "smart")),
                Math.clamp(config.getInt("schematics.max-files", 256), 1, 4096),
                Math.max(1, config.getInt("schematics.max-file-mb", 16)),
                Math.clamp(config.getInt("schematics.page-size", 10), 1, 30),
                Math.clamp(config.getInt("destroy.max-chunks", 25), 1, 4096)
        );
    }
}
